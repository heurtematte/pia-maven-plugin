"""Plays GitHub, Maven Central, GitHub Packages and a download server for one case.

    server.py FOLDER

It listens only on 127.0.0.1, on a free port, and writes the address into FOLDER/address. The first
part of a path is the name of the host that it plays. The program `gh` uses it as a proxy instead.

FOLDER/state.json contains everything that the hosts know. A case can read and change it between two
steps. The content of each stored file stands in FOLDER/blobs under its SHA-256. FOLDER/requests.log
gets one line for each request, without any credential.
"""

import base64
import hashlib
import io
import json
import os
import re
import subprocess
import sys
import threading
import zipfile
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qsl, unquote, urlencode, urlsplit
from xml.sax.saxutils import escape

FOLDER = sys.argv[1]
STATE = os.path.join(FOLDER, "state.json")
LOCK = threading.Lock()
CHECKSUMS = ("md5", "sha1", "sha256", "sha512")

# The right that the token of a job needs for a request to GitHub. The first pattern that fits counts.
RIGHTS = [
    (r"\w+ /repos/[^/]+/[^/]+/(collaborators|rulesets|rules)\b", None, None),
    (r"GET /repos/[^/]+/[^/]+/(commits/[^/]+/pulls|pulls/)", "pull-requests", "read"),
    (r"GET /repos/[^/]+/[^/]+/(actions|environments)/", "actions", "read"),
    (r"(GET|HEAD) /repos/|POST /graphql", "contents", "read"),
    (r"(POST|PATCH|DELETE) /repos/[^/]+/[^/]+/releases", "contents", "write"),
]


def store(content):
    name = hashlib.sha256(content).hexdigest()
    os.makedirs(os.path.join(FOLDER, "blobs"), exist_ok=True)
    with open(os.path.join(FOLDER, "blobs", name), "wb") as blob:
        blob.write(content)
    return name


def load(name):
    with open(os.path.join(FOLDER, "blobs", name), "rb") as blob:
        return blob.read()


def git(origin, *arguments):
    result = subprocess.run(["git", "-C", origin, *arguments], capture_output=True, check=False)
    return result.stdout if result.returncode == 0 else None


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *arguments):
        pass

    # ---- One request -----------------------------------------------------------------------------

    def handle_request(self):
        address = urlsplit(self.path)
        if address.scheme:  # as a proxy, for `gh`
            self.host = address.netloc.replace("github.localhost", "github.com")
            self.route = unquote(address.path)
        else:
            _, self.host, *rest = unquote(address.path).split("/", 2)
            self.route = "/" + "/".join(rest)
        self.query = dict(parse_qsl(address.query))
        self.content = self.read_content()
        self.note = ""
        with LOCK:
            with open(STATE, encoding="utf-8") as file:
                self.state = json.load(file)
            before = json.dumps(self.state)
            fault = self.next_fault()
            if fault.get("do") == "drop":  # nothing happens, and there is no answer
                answer = None
            elif "code" in fault:
                answer = (fault["code"], fault.get("body", "prepared answer").encode(), {})
            else:
                answer = self.answer()
            if fault.get("do") == "lose":  # it happens, but the answer gets lost
                answer = None
            if json.dumps(self.state) != before:
                with open(STATE + ".new", "w", encoding="utf-8") as file:
                    json.dump(self.state, file, indent=1)
                os.replace(STATE + ".new", STATE)
            line = f"{self.command} {self.host}{self.route}{'?' + address.query if address.query else ''}"
            line += f" -> {answer[0] if answer else 'no answer'}{self.note}\n"
            with open(os.path.join(FOLDER, "requests.log"), "a", encoding="utf-8") as log:
                log.write(line)
        if answer is None:
            self.close_connection = True
            self.connection.close()
            return
        self.send(*answer)

    do_GET = do_HEAD = do_POST = do_PUT = do_PATCH = do_DELETE = handle_request

    def do_CONNECT(self):  # a program that wants to reach a real host
        with open(os.path.join(FOLDER, "requests.log"), "a", encoding="utf-8") as log:
            log.write(f"CONNECT {self.path} -> refused\n")
        self.send(403, b"", {})

    def read_content(self):
        if self.headers.get("Transfer-Encoding", "").lower() != "chunked":
            return self.rfile.read(int(self.headers.get("Content-Length") or 0))
        content = b""
        while size := int(self.rfile.readline().split(b";")[0], 16):
            content += self.rfile.read(size)
            self.rfile.readline()
        self.rfile.readline()
        return content

    def send(self, code, content, headers):
        if not isinstance(content, bytes):
            content = json.dumps(content).encode()
            headers = {"Content-Type": "application/json; charset=utf-8", **headers}
        self.send_response(code)
        for name, value in headers.items():
            self.send_header(name, value)
        if code != 204:
            self.send_header("Content-Length", str(len(content)))
        self.end_headers()
        if code != 204 and self.command != "HEAD":
            self.wfile.write(content)

    # A fault has a pattern for "METHOD host/path?query", the number of requests that still pass
    # ("after"), how often it happens ("times"), and a code, or "do": "lose" or "drop".
    def next_fault(self):
        request = f"{self.command} {self.host}{self.route}?{urlencode(self.query)}"
        for fault in self.state["faults"]:
            if not re.search(fault["request"], request) or fault.get("times", 1) == 0:
                continue
            if fault.get("after", 0) > 0:
                fault["after"] -= 1
                continue
            if "times" in fault:
                fault["times"] -= 1
            return fault
        return {}

    def answer(self):
        hosts = {
            "api.github.com": self.github,
            "uploads.github.com": self.github,
            "central.sonatype.com": self.portal,
            "repo1.maven.org": self.repository,
            "maven.pkg.github.com": self.packages,
            "storage.example.org": self.storage,
            "repo.maven.apache.org": self.download,
        }
        return hosts.get(self.host, self.not_found)()

    def not_found(self, message="Not Found"):
        return 404, {"message": message, "status": "404"}, {}

    def base64_login(self):
        try:
            return base64.b64decode(self.headers.get("Authorization", "").split(" ", 1)[1]).decode()
        except (IndexError, ValueError):
            return ""

    # ---- GitHub ----------------------------------------------------------------------------------

    def github(self):
        token = self.headers.get("Authorization", " ").split(" ", 1)[1]
        rights = self.state["tokens"].get(token)
        if rights is None:
            return 401, {"message": "Bad credentials", "status": "401"}, {}
        for pattern, right, level in RIGHTS:
            if re.match(pattern, f"{self.command} {self.route}"):
                if right and rights.get(right) not in (level, "write"):
                    self.note = f" (needs {right}: {level})"
                    return 403, {"message": "Resource not accessible by integration", "status": "403"}, {}
                break
        if self.route == "/graphql":
            return self.graphql()
        begin = f"/repos/{self.state['repository']}/"
        if not self.route.startswith(begin):
            return self.not_found()
        path = self.route.removeprefix(begin)
        for pattern, method in self.PATHS:
            if found := re.fullmatch(pattern, path):
                return method(self, *found.groups())
        return self.not_found()

    # GitHub answers a list in pages of 30 entries by default, and of 100 at most.
    def pages(self, entries, name=None):
        size = min(int(self.query.get("per_page", 30)), 100)
        page = int(self.query.get("page", 1))
        part = entries[(page - 1) * size : page * size]
        headers = {}
        if len(entries) > page * size:
            following = urlencode({**self.query, "page": page + 1})
            headers["Link"] = f'<http://api.github.localhost{self.route}?{following}>; rel="next"'
        return 200, {"total_count": len(entries), name: part} if name else part, headers

    def role(self, login):
        role = self.state["roles"].get(login)
        return (200, {"role_name": role, "user": {"login": login}}, {}) if role else self.not_found()

    def tag(self, name):
        found = git(self.state["origin"], "rev-parse", "--quiet", "--verify", f"refs/tags/{name}")
        return self.git_object(found.decode().strip()) if found else self.not_found()

    def tag_object(self, number):
        content = git(self.state["origin"], "cat-file", "tag", number)
        return self.git_object(content.split()[1].decode()) if content else self.not_found()

    def git_object(self, number):
        kind = git(self.state["origin"], "cat-file", "-t", number).decode().strip()
        return 200, {"object": {"type": kind, "sha": number}}, {}

    def file(self, path):
        content = git(self.state["origin"], "show", f"{self.query.get('ref', 'main')}:{path}")
        return (200, content, {}) if content is not None else self.not_found()

    def environment(self):
        return 200, self.state["environment"], {}

    def environment_branches(self):
        return self.pages(self.state["environment_branches"], "branch_policies")

    def main_rules(self):
        return self.pages(self.state["main_rules"])

    def rule_sets(self):
        fields = ("id", "enforcement", "target")
        return self.pages([{field: rule[field] for field in fields} for rule in self.state["tag_rules"]])

    def rule_set(self, number):
        found = [rule for rule in self.state["tag_rules"] if rule["id"] == int(number)]
        return (200, found[0], {}) if found else self.not_found()

    def pull_requests(self, commit):
        return self.pages([pull for pull in self.state["pulls"] if commit in pull["commits"]])

    def reviews(self, number):
        return self.pages([r for r in self.state["reviews"] if r["pull"] == int(number)])

    def checks(self):
        wanted = {"head_sha": "head_sha", "event": "event", "branch": "head_branch"}
        return self.pages([
            run for run in self.state["checks"]
            if all(run[field] == self.query.get(name, run[field]) for name, field in wanted.items())
        ], "workflow_runs")

    def release_runs(self):
        return self.pages([
            {"id": run["id"], "display_title": run["title"], "run_attempt": len(run["attempts"])}
            for run in self.state["runs"]
        ], "workflow_runs")

    def run(self, number):
        return next((run for run in self.state["runs"] if run["id"] == int(number)), None)

    def approvals(self, number):
        run = self.run(number)
        return (200, run["approvals"], {}) if run else self.not_found()

    def jobs(self, number, attempt):
        run = self.run(number)
        return self.pages(run["attempts"][int(attempt) - 1], "jobs") if run else self.not_found()

    def releases(self):
        if self.command == "GET":
            return self.pages([self.shown(release) for release in self.state["releases"]])
        wanted = json.loads(self.content)
        tag = wanted["tag_name"]
        if any(r["tag_name"] == tag and not r["draft"] for r in self.state["releases"]):
            return 422, {"message": "Validation Failed", "status": "422"}, {}
        release = {"id": self.number(), "tag_name": tag, "assets": [], "immutable": False}
        release.update({key: wanted.get(key) for key in ("name", "body", "draft", "prerelease")})
        self.state["releases"].insert(0, release)
        return 201, self.shown(release), {}

    def number(self):
        self.state["last_number"] += 1
        return self.state["last_number"]

    def shown(self, release):
        begin = f"/repos/{self.state['repository']}/releases"
        return {
            **release,
            "url": f"http://api.github.localhost{begin}/{release['id']}",
            "html_url": f"http://github.localhost/{self.state['repository']}/releases/tag/{release['tag_name']}",
            "upload_url": f"http://uploads.github.localhost{begin}/{release['id']}/assets{{?name,label}}",
            "assets": [
                {**asset, "url": f"http://api.github.localhost{begin}/assets/{asset['id']}", "state": "uploaded"}
                for asset in release["assets"]
            ],
        }

    def release_of_tag(self, tag):  # GitHub does not name a draft here
        for release in self.state["releases"]:
            if release["tag_name"] == tag and not release["draft"]:
                return 200, self.shown(release), {}
        return self.not_found()

    def release(self, number):
        release = next((r for r in self.state["releases"] if r["id"] == int(number)), None)
        if release is None:
            return self.not_found()
        if self.command == "DELETE":
            self.state["releases"].remove(release)
            return 204, b"", {}
        if self.command == "PATCH":
            release.update({k: v for k, v in json.loads(self.content).items() if k in ("draft", "prerelease")})
            release["immutable"] = not release["draft"] and self.state["immutable_releases"]
        return 200, self.shown(release), {}

    def attach(self, number):
        release = next((r for r in self.state["releases"] if r["id"] == int(number)), None)
        if release is None or release["immutable"]:
            return 422, {"message": "Cannot upload assets to an immutable release.", "status": "422"}, {}
        asset = {"id": self.number(), "name": self.query["name"], "blob": store(self.content)}
        release["assets"].append(asset)
        return 201, asset, {}

    def asset(self, number):
        for release in self.state["releases"]:
            for asset in release["assets"]:
                if asset["id"] == int(number):
                    return 200, load(asset["blob"]), {"Content-Type": "application/octet-stream"}
        return self.not_found()

    # `gh release create --verify-tag` and `gh release download` ask for a tag and for a draft here.
    def graphql(self):
        question = json.loads(self.content)
        repository = {}
        if "release(" in question["query"]:
            repository["release"] = None
        if "ref(" in question["query"]:
            names = [str(name) for name in question["variables"].values() if str(name).startswith("refs/tags/")]
            found = [name for name in names if git(self.state["origin"], "rev-parse", "--quiet", "--verify", name)]
            repository["ref"] = {"id": found[0]} if found else None
        return 200, {"data": {"repository": repository}}, {}

    PATHS = [
        (r"collaborators/([^/]+)/permission", role),
        (r"git/ref/tags/(.+)", tag),
        (r"git/tags/([0-9a-f]{40})", tag_object),
        (r"contents/(.+)", file),
        (r"environments/release", environment),
        (r"environments/release/deployment-branch-policies", environment_branches),
        (r"rules/branches/main", main_rules),
        (r"rulesets", rule_sets),
        (r"rulesets/(\d+)", rule_set),
        (r"commits/([0-9a-f]{40})/pulls", pull_requests),
        (r"pulls/(\d+)/reviews", reviews),
        (r"actions/workflows/ci\.yml/runs", checks),
        (r"actions/workflows/release\.yml/runs", release_runs),
        (r"actions/runs/(\d+)/approvals", approvals),
        (r"actions/runs/(\d+)/attempts/(\d+)/jobs", jobs),
        (r"releases", releases),
        (r"releases/tags/(.+)", release_of_tag),
        (r"releases/(\d+)", release),
        (r"releases/(\d+)/assets", attach),
        (r"releases/assets/(\d+)", asset),
    ]

    # ---- Maven Central ---------------------------------------------------------------------------

    # An upload has the states of the documentation: PENDING, VALIDATING, VALIDATED, PUBLISHING,
    # PUBLISHED and FAILED. Each question about it is one step on its way.
    def portal(self):
        central = self.state["central"]
        begin = "/api/v1/publisher/"
        if not self.route.startswith(begin):
            return self.not_found()
        kind = self.headers.get("Authorization", "").split(" ")[0]
        if kind not in ("Bearer", "UserToken") or self.base64_login() != central["login"]:
            self.note = " (wrong login)"
            return 401, {"message": "Authentication required"}, {}
        path = self.route.removeprefix(begin)
        if (self.command, path) == ("POST", "upload"):
            return self.upload(central)
        if (self.command, path) == ("POST", "status"):
            return self.status(central)
        if (self.command, path) == ("GET", "deployments"):
            return self.deployments(central)
        if (self.command, path) == ("GET", "published"):
            wanted = "pkg:maven/{namespace}/{name}@{version}".format(**self.query)
            return 200, {"published": any(u["component"] == wanted for u in self.published())}, {}
        if found := re.fullmatch(r"deployment/([^/]+)", path):
            return self.change(central, found.group(1))
        return self.not_found()

    def published(self):
        return [upload for upload in self.state["central"]["uploads"] if upload["state"] == "PUBLISHED"]

    def upload(self, central):
        package = re.search(rb"\r\n\r\n(PK.*)\r\n--", self.content, re.DOTALL).group(1)
        with zipfile.ZipFile(io.BytesIO(package)) as archive:
            files = {name: archive.read(name) for name in archive.namelist() if not name.endswith("/")}
        *group, artifact, version, _ = next(iter(files)).split("/")
        number = "upload-%d" % self.number()
        central["uploads"].append({
            "id": number,
            "name": self.query.get("name", ""),
            "state": "PENDING",
            "component": f"pkg:maven/{'.'.join(group)}/{artifact}@{version}",
            "errors": self.mistakes(files) or central["refuses"],
            "files": {name: store(content) for name, content in files.items()},
            "hidden": central["lists_late"],
            "steps": 0,
        })
        if self.query.get("publishingType") != "USER_MANAGED":
            self.note = " (publishes by itself)"
        return 201, number.encode(), {}

    @staticmethod
    def mistakes(files):
        errors = {}
        for name, content in files.items():
            if re.search(r"\.(asc|md5|sha1|sha256|sha512)$", name):
                continue
            if name + ".asc" not in files:
                errors.setdefault(name, []).append("Missing signature")
            for kind in CHECKSUMS:
                if files.get(f"{name}.{kind}", b"").decode().strip() != hashlib.new(kind, content).hexdigest():
                    errors.setdefault(name, []).append(f"Wrong or missing {kind}")
        return errors

    def status(self, central):
        upload = next((u for u in central["uploads"] if u["id"] == self.query.get("id")), None)
        if upload is None:
            return 404, {"message": "Deployment not found"}, {}
        upload["steps"] += 1
        if upload["state"] in ("PENDING", "VALIDATING"):
            done = upload["steps"] > central["validates_after"]
            upload["state"] = ("FAILED" if upload["errors"] else "VALIDATED") if done else "VALIDATING"
        elif upload["state"] == "PUBLISHING" and upload["steps"] > central["publishes_after"]:
            upload["state"] = "PUBLISHED"
        self.note = f" ({upload['state']})"
        return 200, {
            "deploymentId": upload["id"],
            "deploymentName": upload["name"],
            "deploymentState": upload["state"],
            "purls": [upload["component"]],
            "errors": upload["errors"] if upload["state"] == "FAILED" else {},
        }, {}

    def deployments(self, central):
        if self.query.get("namespace") not in central["namespaces"]:
            return 404, {"message": "Namespace not found"}, {}
        listed = []
        for upload in central["uploads"]:
            if upload.get("hidden", 0) > 0:
                upload["hidden"] -= 1
                continue
            validated = upload["state"] not in ("PENDING", "VALIDATING")
            listed.append({
                "deploymentId": upload["id"],
                "deploymentName": upload["name"],
                "deploymentState": upload["state"],
                "deploymentComponents": [{"purl": upload["component"]}] if validated else [],
            })
        size, page = int(self.query["size"]), int(self.query["page"])
        return 200, {
            "deployments": listed[page * size : (page + 1) * size],
            "page": page,
            "pageCount": -(-len(listed) // size),
        }, {}

    def change(self, central, number):
        upload = next((u for u in central["uploads"] if u["id"] == number), None)
        if upload is None:
            return 404, {"message": "Deployment not found"}, {}
        if self.command == "DELETE" and upload["state"] in ("VALIDATED", "FAILED"):
            central["uploads"].remove(upload)
            return 204, b"", {}
        if self.command == "POST" and upload["state"] == "VALIDATED":
            upload["state"], upload["steps"] = "PUBLISHING", 0
            return 204, b"", {}
        return 400, {"message": f"Not possible in the state {upload['state']}"}, {}

    def repository(self):
        path = self.route.removeprefix("/maven2/")
        if path.endswith("/maven-metadata.xml"):
            *group, artifact, _ = path.split("/")
            begin = f"pkg:maven/{'.'.join(group)}/{artifact}@"
            versions = [u["component"].removeprefix(begin) for u in self.published() if u["component"].startswith(begin)]
            if not versions:
                return self.not_found()
            listed = "".join(f"<version>{escape(version)}</version>" for version in versions)
            return 200, f"<metadata><versioning><versions>{listed}</versions></versioning></metadata>".encode(), {}
        for upload in self.published():
            if path in upload["files"]:
                return 200, load(upload["files"][path]), {}
        return self.not_found()

    # ---- GitHub Packages and downloads -----------------------------------------------------------

    # It keeps every file once, and delivers it from a storage on another host.
    def packages(self):
        _, token = (self.base64_login() + ":").split(":", 2)[:2]
        rights = self.state["tokens"].get(token)
        writes = self.command == "PUT"
        if rights is None:
            return 401, b"", {}
        if rights.get("packages") not in (("write",) if writes else ("read", "write")):
            self.note = f" (needs packages: {'write' if writes else 'read'})"
            return 403, b"", {}
        files = self.state["packages"]
        path = self.route.removeprefix("/")
        if writes:
            if path in files:
                return 409, b"Conflict", {}
            files[path] = store(self.content)
            return 201, b"", {}
        if path not in files:
            return 404, b"", {}
        # Another name for the same computer, so that a program sees another host.
        port = self.server.server_address[1]
        return 302, b"", {"Location": f"http://localhost:{port}/storage.example.org/{files[path]}"}

    def storage(self):
        if "Authorization" in self.headers:
            self.note = " (GOT A CREDENTIAL)"
            return 400, b"Only one authentication mechanism is allowed", {}
        return 200, load(self.route.removeprefix("/")), {}

    def download(self):
        blob = self.state["downloads"].get(self.route)
        return (200, load(blob), {}) if blob else self.not_found()


class Server(ThreadingHTTPServer):
    daemon_threads = True

    def handle_error(self, request, client_address):
        kind, error, _ = sys.exc_info()
        if not issubclass(kind, ConnectionError):
            with open(os.path.join(FOLDER, "requests.log"), "a", encoding="utf-8") as log:
                log.write(f"THE SERVER OF THE TESTS HAS FAILED: {kind.__name__}: {error}\n")


if __name__ == "__main__":
    server = Server(("127.0.0.1", 0), Handler)
    with open(os.path.join(FOLDER, "address.new"), "w", encoding="utf-8") as address:
        address.write(f"127.0.0.1:{server.server_address[1]}")
    os.replace(os.path.join(FOLDER, "address.new"), os.path.join(FOLDER, "address"))
    server.serve_forever()
