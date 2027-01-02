"""What the tests share: small repositories and local servers. Every name is invented."""

import html.parser
import http.server
import os
import shutil
import subprocess
import sys
import tempfile
import threading
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
WEBSITE = ROOT / "website"
sys.path.insert(0, str(WEBSITE))

# Below target/, because a container program does not see every temporary folder of the system.
WORK = ROOT / "target" / "website-tests"

POM = "<project><scm><url>https://github.com/example-org/example</url></scm></project>"
README = """# Example

## Before the first publication

Somebody registers the project.

## A first publication

Call `mvn example:run`, see [docs/options.md](docs/options.md#the-first-option).

## License

The license.
"""
FILES = {
    "pom.xml": POM,
    "README.md": README,
    "CONTRIBUTING.md": "# Contributing\n",
    "SECURITY.md": "# Security\n",
    "CHANGELOG.md": "# Changelog\n",
    "docs/options.md": "# Options\n\n## The first option\n\nText.\n",
}


ADDRESS = "https://example.org/pia-maven-plugin/"


class Page(html.parser.HTMLParser):
    """The texts and attributes of a page that the tests ask for."""

    def __init__(self, file):
        super().__init__()
        self.open, self.tags, self.texts = [], [], []
        self.feed(file.read_text(encoding="utf-8"))

    def handle_starttag(self, tag, attributes):
        attributes = dict(attributes)
        self.tags.append((tag, attributes))
        if tag not in ("meta", "link", "img", "input", "br", "hr"):
            self.open.append((tag, attributes))

    def handle_endtag(self, tag):
        while self.open and self.open.pop()[0] != tag:
            pass

    def handle_data(self, data):
        self.texts.append((data, list(self.open)))

    def text(self, tag, name=""):
        """The text inside of the elements with this name and class."""
        return " ".join("".join(
            data for data, parents in self.texts
            if any(t == tag and name in (a.get("class") or "").split(" ") + [""]
                   for t, a in parents)).split())

    def all(self, tag, name):
        values = (attributes.get(name) for t, attributes in self.tags if t == tag)
        return [value.removeprefix("./") if value else value for value in values]


def work_folder(test):
    """A folder for builds. It has the packages and Mermaid of the normal build."""
    import build
    # Otherwise every class would load them again.
    build.install()
    build.mermaid(build.WORK, (WEBSITE / "package-lock.json").read_text(encoding="utf-8"))
    WORK.mkdir(parents=True, exist_ok=True)
    folder = Path(tempfile.mkdtemp(dir=WORK))
    test.addClassCleanup(shutil.rmtree, folder)
    for stored in (*build.WORK.glob("packages-*"), *build.WORK.glob("mermaid.tgz")):
        (shutil.copytree if stored.is_dir() else shutil.copy)(stored, folder / stored.name)
    return folder


class Folder(unittest.TestCase):
    """A test with an empty folder of its own."""

    def setUp(self):
        WORK.mkdir(parents=True, exist_ok=True)
        self.folder = Path(tempfile.mkdtemp(dir=WORK))
        self.addCleanup(shutil.rmtree, self.folder)


class Repository:
    """A Git repository that no settings of the machine can influence."""

    def __init__(self, folder, files=None):
        self.folder = folder
        folder.mkdir(parents=True, exist_ok=True)
        self.git("init", "--quiet", "--initial-branch=main")
        self.write(FILES if files is None else files)
        self.first = self.commit()

    def git(self, *arguments):
        names = {"GIT_AUTHOR_NAME": "A", "GIT_AUTHOR_EMAIL": "a@example.org"}
        names |= {"GIT_COMMITTER_NAME": "A", "GIT_COMMITTER_EMAIL": "a@example.org"}
        settings = {"GIT_CONFIG_GLOBAL": os.devnull, "GIT_CONFIG_NOSYSTEM": "1"}
        return subprocess.run(
            ["git", "-C", self.folder, *arguments],
            check=True, capture_output=True, text=True, env=os.environ | names | settings,
        ).stdout.strip()

    def write(self, files):
        for name, text in files.items():
            file = self.folder / name
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_text(text, encoding="utf-8")

    def commit(self):
        self.git("add", "--all")
        self.git("commit", "--quiet", "--message", "change")
        return self.git("rev-parse", "HEAD")


class Server:
    """Answers each path with a given status, text and headers. Another path is unknown.

    The status "broken" announces more than it sends, and "silent" sends nothing at all.
    """

    def __init__(self, test, answers):
        self.answers = answers = dict(answers)
        self.asked = asked = []
        # The login that came with each question, or nothing.
        self.logins = logins = []

        class Handler(http.server.BaseHTTPRequestHandler):
            def do_GET(self):
                asked.append(self.path)
                logins.append(self.headers.get("Authorization"))
                status, body, headers = (*answers.get(self.path, (404, b"")), {})[:3]
                body = body.encode() if isinstance(body, str) else body
                if status == "silent":
                    stop.wait(20)
                    return
                self.send_response(200 if status == "broken" else status)
                for name, value in headers.items():
                    self.send_header(name, value)
                size = len(body) * (2 if status == "broken" else 1)
                self.send_header("Content-Length", str(size))
                self.end_headers()
                self.wfile.write(body)

            def log_message(self, *_):
                pass

        stop = threading.Event()
        server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        server.daemon_threads = True
        # The end of a server waits for the next look at its own flag.
        threading.Thread(target=server.serve_forever, args=(0.01,), daemon=True).start()
        self.port = server.server_port
        self.address = f"http://127.0.0.1:{self.port}/"
        test.addCleanup(server.server_close)
        test.addCleanup(server.shutdown)
        test.addCleanup(stop.set)
