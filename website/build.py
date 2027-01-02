"""Builds the website. The only program that starts the tool, and it keeps the tool apart.

One container installs the packages and runs none of their code. Another one runs the tool, without
a network and without rights. What it leaves is looked at before anything else touches it.
"""

import functools
import hashlib
import json
import os
import re
import shutil
import stat
import subprocess
import sys
import tempfile
import tomllib
from pathlib import Path

import documents
import network
from documents import Problems, Unusable, clean

WEBSITE = Path(__file__).resolve().parent
WORK = documents.ROOT / "target" / "website"

MERMAID_FILE = "package/dist/mermaid.min.js"

TOOL = ["python", "-m", "zensical", "build", "--strict", "--config-file", "zensical.toml"]
TIME_LIMIT = 300


class ToolFailed(Exception):
    """A program in a container has failed. Its text comes from others and has to be cleaned."""

    def __init__(self, message, text):
        super().__init__(message)
        self.text = text


# --- The containers ---


def container_program():
    for name in ("docker", "podman"):
        if path := shutil.which(name):
            return path
    raise Unusable("The website is built in a container. Install Docker or Podman.")


def image(website=WEBSITE):
    """The image that the Dockerfile names. Without a checksum, its content could change."""
    text = (website / "Dockerfile").read_text(encoding="utf-8")
    found = re.findall(r"(?m)^FROM (\S+@sha256:[0-9a-f]{64})$", text)
    if len(found) != 1:
        raise Problems("website/Dockerfile: it has to name one image with its checksum")
    return found[0]


def container(command, folders, *options, website=WEBSITE):
    """Runs a command in a container and returns its exit code and its text.

    `folders` names for each folder of the machine its place inside, and whether it can be changed.
    """
    program = container_program()
    # Windows has no numbers for users. Root is never right, also if it starts this program.
    user = f"{os.getuid() or 1000}:{os.getgid() or 1000}" if hasattr(os, "getuid") else "1000:1000"
    arguments = [
        program, "run", "--rm", "--user", user, "--read-only", "--cap-drop", "ALL",
        "--security-opt", "no-new-privileges", "--pids-limit", "512", "--tmpfs", "/tmp", *options,
    ]
    if Path(program).stem == "podman":
        arguments += ["--userns", "keep-id"]
    for folder, (place, writable) in folders.items():
        arguments += ["--volume", f"{folder}:{place}{'' if writable else ':ro'}"]
    # `env -i` also removes what the settings of Docker add, such as the login of a proxy.
    return run([*arguments, image(website), "timeout", str(TIME_LIMIT), *command])


def run(command, **options):
    result = subprocess.run(command, stdin=subprocess.DEVNULL, stdout=subprocess.PIPE,
                            stderr=subprocess.STDOUT, **options)
    return result.returncode, result.stdout.decode("utf-8", "replace")


def environment(path, home, packages):
    return {"PATH": path, "HOME": str(home), "LANG": "C.UTF-8", "PYTHONPATH": str(packages)}


def pip(requirements, target):
    return ["-m", "pip", "install", "--require-hashes", "--only-binary", ":all:", "--no-deps",
            "--no-compile", "--no-cache-dir", "--disable-pip-version-check", "--quiet",
            "--target", str(target), "--requirement", str(requirements)]


def install(work=WORK, website=WEBSITE, isolated=True, names="requirements.txt", kind="packages"):
    """Installs the packages, if the list or the image has changed, and returns their folder.

    `names` is the file that lists them, and `kind` the beginning of the name of their folder.
    """
    requirements = website / names
    content = requirements.read_bytes()
    content += image(website).encode() if isolated else f"{sys.version} {sys.platform}".encode()
    packages = work / f"{kind}-{hashlib.sha256(content).hexdigest()[:16]}"
    if packages.is_dir():
        return packages
    work.mkdir(parents=True, exist_ok=True)
    for old in work.glob(f"{kind}-*"):
        shutil.rmtree(old)
    with tempfile.TemporaryDirectory(dir=work) as folder:
        new = Path(folder) / "packages"
        new.mkdir()
        if isolated:
            code, text = container(
                ["env", "HOME=/tmp", "python", *pip("/requirements.txt", "/packages")],
                {requirements: ("/requirements.txt", False), new: ("/packages", True)},
                website=website)
        else:
            home = Path(folder) / "home"
            home.mkdir()
            code, text = run([sys.executable, *pip(requirements, new)],
                             env=environment(os.environ.get("PATH", ""), home, ""))
        if code:
            raise ToolFailed(f"The packages of {names} could not be installed.", text)
        new.rename(packages)
    return packages


def run_isolated(folder, packages, output, command=None, website=WEBSITE):
    """Runs the tool on a prepared folder, in a container that reaches nothing else."""
    for place in ("site", ".cache"):
        (folder / place).mkdir(exist_ok=True)
    variables = environment("/usr/local/bin:/usr/bin:/bin", "/tmp", "/packages")
    return container(
        ["env", "-i", *(f"{name}={value}" for name, value in variables.items()),
         *(command or TOOL)],
        {packages: ("/packages", False), folder: ("/input", False), output: ("/input/site", True)},
        "--network", "none", "--workdir", "/input", "--tmpfs", "/input/.cache:mode=1777",
        website=website)


def run_without_isolation(folder, packages, output, command=None):
    """Runs the tool with the rights of the user, who has asked for it."""
    (folder / "site").mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory() as home:
        result = run(command or [sys.executable, *TOOL[1:]], cwd=folder, timeout=TIME_LIMIT,
                     env=environment(os.environ.get("PATH", ""), home, packages))
    for entry in (folder / "site").iterdir():
        shutil.move(entry, output / entry.name)
    return result


def refuse_links(output):
    """Refuses everything but files and folders, and follows no link to find out."""
    problems = []

    def fail(error):
        raise Problems(f"{error.filename}: the output of the tool cannot be read")

    for folder, folders, files in os.walk(output, onerror=fail):
        for name in (*folders, *files):
            entry = Path(folder, name)
            mode = entry.lstat().st_mode
            if not (stat.S_ISREG(mode) or stat.S_ISDIR(mode)):
                place = clean(entry.relative_to(output).as_posix())
                problems.append(f"{place}: the tool has left something that is no normal file")
    if problems:
        raise Problems(*sorted(problems))


def run_tool(folder, packages, target, tool=run_isolated):
    """Runs the tool and puts its output to `target`, but only if all of it is right."""
    with tempfile.TemporaryDirectory(dir=folder.parent) as place:
        output = Path(place) / "output"
        output.mkdir()
        code, text = tool(folder, packages, output)
        refuse_links(output)
        if code:
            raise ToolFailed("The tool could not build the website.", text)
        shutil.copytree(output, target, dirs_exist_ok=True)
    return text


# --- Mermaid ---


def mermaid(work, lock, **options):
    """The one file of Mermaid that the site contains."""
    return script(work, lock, "mermaid", MERMAID_FILE, **options)


def script(work, lock, package, wanted, **options):
    """One file of the archive that the lock file names. The archive is kept below `work`."""
    unpacked = {"limit": options.pop("unpacked_limit")} if "unpacked_limit" in options else {}
    store = work / f"{package}.tgz"
    stored = store.read_bytes() if store.is_file() else b""
    data = network.package(package, json.loads(lock)["packages"][f"node_modules/{package}"],
                           stored=stored, **options)
    for name, file in network.unpacked(package, data, **unpacked):
        if name == wanted:
            content = file.read()
            break
    else:
        raise Problems(f"{package}: the archive has no {wanted}")
    if data != stored:
        work.mkdir(parents=True, exist_ok=True)
        store.write_bytes(data)
    return content


# --- The site ---


def toml(value):
    """Writes a value as TOML. A text in JSON is also one in TOML."""
    if isinstance(value, dict):
        return "{" + ", ".join(f"{json.dumps(k)} = {toml(v)}" for k, v in value.items()) + "}"
    if isinstance(value, (list, tuple)):
        return "[" + ", ".join(map(toml, value)) + "]"
    return json.dumps(value, ensure_ascii=False)


def navigation(entries):
    """The entries of the menu as the tool wants them."""
    return [{title: f"{to}.md" if isinstance(to, str) else navigation(to)} for title, to in entries]


def for_home(entries):
    """The entries of the menu for the template of the home page."""
    return [{"title": title, "page": to} if isinstance(to, str)
            else {"title": title, "entries": for_home(to)} for title, to in entries]


def prepare(folder, version, other, menu, state, github, script, parts=(), website=WEBSITE):
    """Writes everything that the tool needs for the documents of one version.

    `other` is the other version of the site, if there is one, and `github` the repository. `parts`
    are those from others, for the page about their licenses.
    """
    by_source = {document.source: document for document in version.documents}
    others = {document.page for document in other.documents} | documents.OWN_PAGES.keys() \
        if other else set()

    def listed(area):
        """The entries that this version has: (title, page), or (title, entries) for a group."""
        for entry in area.documents:
            if isinstance(entry, documents.Area):
                if group := list(listed(entry)):
                    yield entry.title, group
            elif entry.source in by_source:
                document = by_source[entry.source]
                yield entry.title or document.title, document.page

    def elsewhere(page=""):
        """The same page of the other version, or its home page, as a relative address."""
        if not other:
            return ""
        up = "../" * (f"{version.place}{page}".strip("/").count("/") + 1)
        up = up if version.place or page else ""
        return f"{up}{other.place}" + (f"{page}/" if page in others else "")

    # An area without a document in this version would become an entry that leads nowhere.
    areas = [(area, entries) for area in menu if (entries := list(listed(area)))]

    shutil.rmtree(folder, ignore_errors=True)
    shutil.copytree(website / "theme", folder / "theme")
    content = folder / "docs"
    shutil.copytree(website / "assets", content / "assets",
                    ignore=shutil.ignore_patterns("README.md"))
    if any(document.diagram for document in version.documents):
        (content / "assets/mermaid.min.js").write_bytes(script)

    problems = []
    for document in version.documents:
        try:
            text = documents.body(version, document, menu, github)
        except Problems as error:
            problems += [f"{version.label}: {line}" for line in error.lines]
            continue
        # Without the title here, the page would get the shorter one of the menu.
        head = {"title": document.title.replace("`", ""), "diagram": document.diagram,
                "source": f"{github}/blob/{version.ref}/{document.source}",
                "other": elsewhere(document.page)}
        (content / f"{document.page}.md").write_text(front_matter(head) + text, encoding="utf-8")
    if problems:
        raise Problems(*problems)
    ours = f"{github}/blob/{state.commit}"
    (content / "index.md").write_text(front_matter({
        "template": "home.html", "hide": ["navigation", "toc"],
        "source": f"{ours}/{documents.HOME}", "other": elsewhere()}), encoding="utf-8")
    texts = {}
    for part in parts:
        texts.setdefault(part.text, []).append(vars(part))
    for page, (title, file) in documents.OWN_PAGES.items():
        head = {"title": title, "template": f"{page}.html", "hide": ["toc"],
                "source": f"{ours}/{file}", "other": elsewhere(page)}
        if page == "licenses":
            head["texts"] = [{"text": text, "parts": [
                {name: part[name] for name in ("name", "version", "license", "copyright")}
                for part in group]} for text, group in texts.items()]
        (content / f"{page}.md").write_text(front_matter(head), encoding="utf-8")

    settings = tomllib.loads((website / "zensical.toml").read_text(encoding="utf-8"))
    project = settings["project"]
    project["site_url"] = state.address + version.place
    # Our own partials/source.html shows it. The one of the theme asks GitHub for stars.
    project["repo_url"] = github
    project["nav"] = [{"Home": "index.md"}] + [
        {area.title: navigation(entries)} for area, entries in areas]
    text = (website / "security-notices.json").read_text(encoding="utf-8")
    notices = documents.notices(text, github) if version.name == "release" else []
    project["extra"] |= {
        "shown": version.name,
        "release": state.release or "",
        "commit": state.commit,
        "policy": documents.policy(state.address, documents.known_files(
            (website / "known-files.json").read_text(encoding="utf-8")).inline),
        "run": state.run or "",
        "notices": [one for one in notices if state.release in one["versions"]],
        "github": github,
        "pages": [document.page for document in version.documents],
        "unknown": {"source": f"{ours}/{documents.UNKNOWN}",
                    "other": documents.PATH + other.place if other else ""},
        "social": [{"icon": "material/github", "name": "This project on GitHub", "link": github},
                   *project["extra"]["social"]],
        "areas": [{"title": area.title, "text": area.text, "icon": area.icon,
                   "entries": for_home(entries)} for area, entries in areas],
    }
    (folder / "zensical.toml").write_text(f"project = {toml(project)}\n", encoding="utf-8")


def front_matter(fields):
    # Each value is written as JSON, which YAML understands.
    lines = (f"{name}: {json.dumps(value, ensure_ascii=False)}" for name, value in fields.items())
    return "\n".join(("---", *lines, "---", "", ""))


def site(source, state, work=WORK, isolated=True, website=WEBSITE, name="files"):
    """Builds both versions below `work`, and returns the folder of the site and the warnings."""
    if isolated:
        container_program()
    versions = documents.versions(source, state)
    menu = documents.read_menu((website / "menu.json").read_text(encoding="utf-8"))
    warnings = documents.check_menu(menu, *(version.documents for version in versions))
    github = documents.repository(source)
    parts = documents.parts((website / "third-party.json").read_text(encoding="utf-8"))
    diagrams = mermaid(work, (website / "package-lock.json").read_text(encoding="utf-8"))
    packages = install(work, website, isolated=isolated)
    for number, version in enumerate(versions):
        other = versions[1 - number] if len(versions) == 2 else None
        prepare(work / f"input-{version.name}", version, other, menu, state, github, diagrams,
                parts, website)
    files = work / name
    shutil.rmtree(files, ignore_errors=True)
    tool = functools.partial(run_isolated, website=website) if isolated else run_without_isolation
    for version in versions:
        run_tool(work / f"input-{version.name}", packages, files / version.place, tool)
        if version.place:
            # GitHub Pages shows only the one at the root.
            (files / version.place / "404.html").unlink()
    (files / "state.json").write_text(state.public(), encoding="utf-8")
    return files, warnings
