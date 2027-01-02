"""Reads the documents from Git, and changes their links for the website.

The other programs in this folder share what is here. It uses only the standard library.
"""

import dataclasses
import datetime
import json
import posixpath
import re
import subprocess
import unicodedata
import urllib.parse
import xml.etree.ElementTree
from dataclasses import dataclass
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# The documents outside of docs/, with the names of their pages.
PAGES = {
    "README.md": "get-started",
    "CONTRIBUTING.md": "contributing",
    "SECURITY.md": "reporting",
    "CHANGELOG.md": "changelog",
}
# Addresses that the site needs for something else.
RESERVED = {"index", "404", "main", "assets", "licenses", "privacy", "search", "sitemap", "state"}
# The sections of the README that become "Get started".
SECTIONS = ("Before the first publication", "A first publication")
# Another section of the README, which becomes a page of its own.
SUPPORTED = "Supported versions"
SUPPORTED_SOURCE = "README.md#supported-versions"

HEADING = re.compile(r"(?m)^(#{1,6})[ \t]+(.+?)(?:[ \t]+#+)?[ \t]*$")
FENCE = re.compile(r"^(?:\s|[-*+]\s|\d+[.)]\s)*(`{3,}|~{3,})")
CODE = re.compile(r"(?<!`)(`+)(?!`)((?:(?!\n[ \t]*\n).)+?)(?<!`)\1(?!`)", re.DOTALL)
LINK = re.compile(
    r'(?P<picture>!?)\[(?:[^\[\]]|\[[^\[\]]*\])*\]'
    r'\((?:<(?P<quoted>[^>\n]*)>|(?P<plain>[^)\s]*))(?:\s+"[^"\n]*")?\)')
REFERENCE = re.compile(r"(?m)^ {0,3}\[[^\]\n]+\]:[ \t]*(?P<plain>\S+)")
# Takes the place of each character of code, so that every position stays the same.
CODE_CHARACTER = "\x01"

# The path of the site, at each of its addresses.
PATH = "/pia-maven-plugin/"
# The sources of the two pages that come from no document.
HOME = "website/theme/home.html"
UNKNOWN = "website/theme/404.html"

# Our own pages that every version has, with their titles and sources.
OWN_PAGES = {
    "licenses": ("Third-party licenses", "website/third-party.json"),
    "privacy": ("Privacy", "website/theme/privacy.html"),
}

# The rules for the state of the site.
VERSION = re.compile(r"(?:0|[1-9]\d*)(?:\.(?:0|[1-9]\d*)){2}")
COMMIT = re.compile(r"[0-9a-f]{40}")
CHECKSUM = re.compile(r"[0-9a-f]{64}")
ADDRESS = re.compile(r"https://[a-z0-9.-]+/pia-maven-plugin/")
LOCAL = re.compile(r"http://127\.0\.0\.1:\d+/pia-maven-plugin/")
RUN = re.compile(r"https://github\.com/[\w.-]+/[\w.-]+/actions/runs/\d+(?:/attempts/\d+)?")
# An SPDX expression, and what SPDX says where nobody has named a license.
LICENSE = re.compile(r"[A-Za-z0-9.+()\- ]+")
NO_LICENSE = "NOASSERTION"
# The names of the fields in the file, where they differ.
NAMES = {"release_commit": "releaseCommit"}


class Problems(Exception):
    """Rules that are broken, one line for each. The command ends with 1."""

    def __init__(self, *lines):
        super().__init__("\n".join(lines))
        self.lines = lines


class Unusable(Exception):
    """Wrong use, or a missing program. The command ends with 2."""


@dataclass(frozen=True)
class Document:
    source: str
    version: str
    page: str
    title: str
    diagram: bool


@dataclass(frozen=True)
class Entry:
    source: str
    # The title in the menu, if it is not the one of the document.
    title: str = ""


@dataclass(frozen=True)
class Area:
    """An area of the menu, or a group in it. It contains entries, and an area also groups."""

    title: str
    documents: tuple
    # Only an area has these, for the home page.
    text: str = ""
    icon: str = ""


def clean(text, limit=200):
    """A text from others, on one line and without characters that control a terminal or a log."""
    text = "".join("?" if unicodedata.category(c)[0] in "CZ" and c != " " else c for c in text)
    return text if len(text) <= limit else text[: limit - 1] + "…"


class Source:
    """The files of the repository at a commit, or in the working tree with everything new."""

    def __init__(self, root=ROOT, commit=None):
        self.root = Path(root)
        self.at_commit = commit is not None
        self.commit = self._git("rev-parse", "--verify", "--end-of-options",
                                f"{commit or 'HEAD'}^{{commit}}").strip()
        if self.at_commit:
            names = self._git("ls-tree", "-r", "-z", "--name-only", self.commit)
        else:
            names = self._git("ls-files", "-z", "--cached", "--others", "--exclude-standard")
        files = {name for name in names.split("\0") if name}
        if not self.at_commit:
            # A link could lead out of the repository.
            files = {name for name in files
                     if (self.root / name).is_file() and not (self.root / name).is_symlink()}
        self.files = files
        self.folders = {"."} | {str(folder) for name in files
                                for folder in posixpath_parents(name)}

    def at(self, commit):
        """The same repository at another commit."""
        return Source(self.root, commit)

    def tags(self):
        """The tags in the history of this commit, each with the commit to which it leads."""
        lines = self._git("for-each-ref", f"--merged={self.commit}", "refs/tags",
                          "--format=%(refname:strip=2) %(*objectname) %(objectname)")
        return {parts[0]: parts[1] for parts in map(str.split, lines.splitlines())}

    def read(self, name):
        if self.at_commit:
            return self._git("show", f"{self.commit}:{name}")
        return (self.root / name).read_text(encoding="utf-8")

    def _git(self, *arguments):
        try:
            result = subprocess.run(["git", "-C", self.root, *arguments], capture_output=True)
        except FileNotFoundError:
            raise Unusable("Git is not installed.") from None
        if result.returncode:
            raise Problems("Git: " + result.stderr.decode(errors="replace").strip())
        return result.stdout.decode("utf-8")


def posixpath_parents(name):
    while name := posixpath.dirname(name):
        yield name


def pom(source):
    return xml.etree.ElementTree.fromstring(source.read("pom.xml"))


def repository(source):
    """The address of the repository on GitHub, as the POM names it."""
    for address in pom(source).iterfind("{*}scm/{*}url"):
        if re.fullmatch(r"https://github\.com/[\w.-]+/[\w.-]+", address.text or ""):
            return address.text
    raise Problems("pom.xml: no address of a repository on GitHub in <scm><url>")


def find(source, version):
    """Every document of a version, sorted by its source."""
    problems, found, pages = [], [], {}
    for name in sorted(source.files):
        if name not in PAGES and not (name.startswith("docs/") and name.endswith(".md")):
            continue
        page = PAGES.get(name) or posixpath.basename(name).removesuffix(".md")
        text = source.read(name)
        visible = without_fences(text)
        title = re.search(r"(?m)^# +(.+?) *$", visible)
        if not title:
            problems.append(f"{name}: no title")
        if page in RESERVED:
            problems.append(f"{name}: the site needs the address {page}/ for something else")
        if page in pages:
            problems.append(f"{name}: {pages[page]} has the same page {page}/")
        pages[page] = name
        found.append(Document(
            source=name, version=version, page=page,
            title="Get started" if name == "README.md" else title and title[1],
            diagram=bool(re.search(r"(?m)^\s*```mermaid\s*$", text))))
        if name == "README.md" and section(text, SUPPORTED):
            page = "supported-versions"
            pages[page] = SUPPORTED_SOURCE
            found.append(Document(source=SUPPORTED_SOURCE, version=version, page=page,
                                  title=SUPPORTED, diagram=False))
    if problems:
        raise Problems(*problems)
    return found


def read_menu(text):
    def entry(value, groups=True):
        if isinstance(value, str):
            return Entry(value)
        if isinstance(value, dict) and isinstance(value.get("title"), str):
            if value.keys() == {"title", "document"} and isinstance(value["document"], str):
                return Entry(value["document"], value["title"])
            if (groups and value.keys() == {"title", "documents"}
                    and isinstance(value["documents"], list)):
                return Area(value["title"], tuple(entry(one, False) for one in value["documents"]))
        raise Problems("menu.json: an entry is a document, a title with a document, or a group")

    def area(value):
        if not (isinstance(value, dict) and value.keys() == {"title", "text", "icon", "documents"}
                and all(isinstance(value[name], str) for name in ("title", "text", "icon"))
                and re.fullmatch(r"[a-z0-9-]+", value["icon"])
                and isinstance(value["documents"], list)):
            raise Problems("menu.json: an area has exactly a title, a text, the name of an icon "
                           "and a list of documents")
        return Area(value["title"], tuple(map(entry, value["documents"])), value["text"],
                    value["icon"])

    try:
        areas = json.loads(text)
    except ValueError as error:
        raise Problems(f"menu.json: {error}") from None
    return [area(value) for value in (areas if isinstance(areas, list) else [None])]


def entries(area):
    """Every entry of an area and of its groups, in the order of the menu."""
    for entry in area.documents:
        if isinstance(entry, Area):
            yield from entries(entry)
        else:
            yield entry


def check_menu(menu, *versions):
    """Compares the menu with the documents of each version, and returns warnings."""
    names = [entry.source for area in menu for entry in entries(area)]
    problems = [f"{document.source}: not in the menu, add it to website/menu.json"
                for documents in versions for document in documents
                if document.source not in names]
    problems += [f"{name}: more than once in website/menu.json"
                 for name in dict.fromkeys(names) if names.count(name) > 1]
    if problems:
        raise Problems(*dict.fromkeys(problems))
    known = {document.source for documents in versions for document in documents}
    return [f"website/menu.json: no version has {name}" for name in names if name not in known]


def section(text, title):
    """A section of the second level with its heading, or nothing."""
    found = [match for match in HEADING.finditer(without_fences(text)) if match[1] == "##"]
    for place, match in enumerate(found):
        if match[2] == title:
            end = found[place + 1].start() if place + 1 < len(found) else len(text)
            return text[match.start():end].strip()
    return None


def supported(readme):
    """The page with the supported versions: their section of the README."""
    return section(readme, SUPPORTED).removeprefix("#") + "\n"


def get_started(readme, guides):
    """The page "Get started": two sections of the README, and the guides as (page, title)."""
    parts = ["# Get started"]
    for title in SECTIONS:
        text = section(readme, title)
        if text is None:
            raise Problems(f'README.md: the section "{title}" is missing')
        parts.append(text)
    if guides:
        parts.append("## Guides")
        parts.append("\n".join(f"- [{title}]({page}.md)" for page, title in guides))
    return "\n\n".join(parts) + "\n"


def incomplete(source):
    """What a version lacks to stand at the root of the site."""
    lacks = [f"{name} is missing" for name in PAGES if name not in source.files]
    if "docs" not in source.folders:
        lacks.append("docs/ is missing")
    if "README.md" in source.files:
        readme = source.read("README.md")
        lacks += [f'README.md: the section "{title}" is missing' for title in SECTIONS
                  if section(readme, title) is None]
    return lacks


def hide(text):
    return re.sub(r"[^\n]", CODE_CHARACTER, text)


def without_fences(text):
    """The text with a mark in place of each character of a code block."""
    lines, fence = [], None
    for line in text.splitlines(keepends=True):
        if fence:
            lines.append(hide(line))
            if re.fullmatch(rf"\s*{re.escape(fence[0])}{{{len(fence)},}}\s*", line):
                fence = None
        elif match := FENCE.match(line):
            fence = match[1]
            lines.append(hide(line))
        else:
            lines.append(line)
    return "".join(lines)


def without_code(text):
    """The same, and also for code inside of a sentence."""
    return CODE.sub(lambda match: hide(match[0]), without_fences(text))


def headings(text):
    """The names that GitHub gives to the sections of a document."""
    names, used = [], {}
    visible = without_fences(text)
    for match in HEADING.finditer(visible):
        title = re.sub(r"\[([^\]]*)\]\([^)]*\)", r"\1", text[match.start(2):match.end(2)])
        name = re.sub(r"[^\w\- ]", "", title.lower()).replace(" ", "-")
        used[name] = used.get(name, -1) + 1
        names.append(f"{name}-{used[name]}" if used[name] else name)
    return names


def rewrite(source, document, text, pages, github, ref):
    """Changes the links of a document as the contract for the pages says.

    `pages` names the page of each document of this version, and `ref` is the tag or the commit.
    """
    sections = {}

    def has(name, anchor):
        if name not in sections:
            sections[name] = headings(text if name == document else source.read(name))
        return anchor in sections[name]

    def address(target):
        if re.match(r"[A-Za-z][A-Za-z0-9+.-]*:|//", target):
            return target
        path, _, section = target.partition("#")
        path = urllib.parse.unquote(path)
        folder = "" if path.startswith("/") else posixpath.dirname(document)
        name = posixpath.normpath(posixpath.join(folder, path.lstrip("/"))) if path else document
        if name.startswith("../../"):
            return f"{github}/{name.removeprefix('../../')}"
        if name not in source.files and name not in source.folders:
            return None
        if section and name.endswith(".md") and not has(name, section):
            return None
        if f"{name}#{section}" in pages:
            return f"{pages[f'{name}#{section}']}.md"
        anchor = f"#{section}" if section else ""
        if name in pages and not (name == "README.md" and section and section not in started):
            own = name == document and not path
            return anchor if own else f"{urllib.parse.quote(pages[name])}.md{anchor}"
        kind = "blob" if name in source.files else "tree"
        return f"{github}/{kind}/{ref}/{urllib.parse.quote(name)}".removesuffix("/.") + anchor

    started = []
    if "README.md" in pages:
        readme = text if document == "README.md" else source.read("README.md")
        started = headings(get_started(readme, []))

    visible = without_code(text)
    problems, changes = [], []
    for match in (*LINK.finditer(visible), *REFERENCE.finditer(visible)):
        fields = match.groupdict()
        group = "quoted" if fields.get("quoted") is not None else "plain"
        target = text[match.start(group):match.end(group)]
        line = visible.count("\n", 0, match.start()) + 1
        new = address(target)
        if new is None:
            problems.append((line, f"{document}:{line}: {target} does not exist"))
        elif fields.get("picture") and new != target:
            problems.append((line, f"{document}:{line}: the site cannot show a picture of the "
                                   f"repository yet: {target}"))
        elif new != target:
            wide = group == "quoted"
            changes.append((match.start(group) - wide, match.end(group) + wide, new))
    if problems:
        raise Problems(*(problem for _, problem in sorted(problems)))
    for start, end, new in sorted(changes, reverse=True):
        text = text[:start] + new + text[end:]
    return text


# --- The versions of the site ---


@dataclass(frozen=True)
class State:
    """The rules for the fields are in data-model.md. A local build has no run and no checksum."""

    commit: str
    address: str
    release: str | None = None
    release_commit: str | None = None
    versions: str | None = None
    default: str = "main"
    run: str | None = None

    @classmethod
    def read(cls, text, local=False):
        """A state that `state` has written. Everything in it is checked again.

        With `local`, it is the one that a site on this machine shows about itself.
        """
        names = {NAMES.get(field.name, field.name): field.name for field in dataclasses.fields(cls)}
        try:
            values = json.loads(text)
        except ValueError as error:
            raise Problems(f"state: {error}") from None
        if local:
            del names["versions"]
        if not isinstance(values, dict) or values.keys() != names.keys():
            raise Problems(f"state: it has to have exactly the fields {', '.join(names)}")
        found = cls(**{names[name]: value for name, value in values.items()})

        def fits(pattern, value):
            return isinstance(value, str) and pattern.fullmatch(value)

        rules = {
            "commit": fits(COMMIT, found.commit),
            "address": fits(ADDRESS, found.address) or local and fits(LOCAL, found.address),
            "release": found.release is None or fits(VERSION, found.release),
            "releaseCommit": (fits(COMMIT, found.release_commit) if found.release
                              else found.release_commit is None),
            "versions": local or fits(CHECKSUM, found.versions),
            "default": found.default == "main" or found.default == "release" and found.release,
            "run": fits(RUN, found.run) or local and found.run is None,
        }
        if wrong := [name for name, right in rules.items() if not right]:
            raise Problems(*(f"state: the field {name} is not right" for name in wrong))
        return found

    def text(self, *without):
        values = dataclasses.asdict(self)
        return json.dumps({NAMES.get(name, name): value for name, value in values.items()
                           if name not in without}, indent=2) + "\n"

    def public(self):
        """What the site says about itself."""
        return self.text("versions")


@dataclass(frozen=True)
class Version:
    """One of the versions that the site shows."""

    name: str
    source: Source
    documents: list
    # The name on GitHub: a tag or a commit.
    ref: str
    # Its folder on the site.
    place: str

    @property
    def label(self):
        return "main branch" if self.name == "main" else self.ref.removeprefix("v")


def versions(source, state):
    """The versions of the site. The first one is at its root."""
    main = Version("main", source, find(source, "main"), source.commit, "")
    if state.default == "main":
        return [main]
    # For a rehearsal, the present files take the place of the release.
    tag = source if state.release_commit == source.commit else source.at(state.release_commit)
    return [Version("release", tag, find(tag, "release"), f"v{state.release}", ""),
            dataclasses.replace(main, place="main/")]


def body(version, document, menu, github):
    """The text of a page: the document with the links of the website."""
    pages = {one.source: one.page for one in version.documents}
    file = document.source.partition("#")[0]
    text = rewrite(version.source, file, version.source.read(file), pages, github,
                             version.ref)
    if document.source == "README.md":
        titles = {one.source: one.title for one in version.documents}
        guides = [entry.source for area in menu if area.title == "Guides"
                  for entry in entries(area) if entry.source in pages]
        return get_started(text, [(pages[name], titles[name]) for name in guides])
    if document.source == SUPPORTED_SOURCE:
        return supported(text)
    return text


def notices(text, github):
    """The notices about security, which a maintainer has written."""
    def right(value):
        fields = {"date", "versions", "text", "link"}
        if not isinstance(value, dict) or value.keys() != fields:
            return False
        versions, words, link = value["versions"], value["text"], value["link"]
        if not all(isinstance(one, str) for one in (value["date"], words, link)):
            return False
        try:
            datetime.datetime.strptime(value["date"], "%Y-%m-%d")
        except ValueError:
            return False
        return (re.fullmatch(r"\d{4}-\d\d-\d\d", value["date"])
                and isinstance(versions, list) and versions
                and all(isinstance(one, str) and VERSION.fullmatch(one) for one in versions)
                and 0 < len(words) <= 300 and clean(words, 300) == words
                and link.startswith((f"{github}/", "https://www.eclipse.org/"))
                and re.fullmatch(r"[\w:/.#?=%-]+", link, re.ASCII))

    try:
        values = json.loads(text)
    except ValueError as error:
        raise Problems(f"security-notices.json: {error}") from None
    if not isinstance(values, list) or not all(map(right, values)):
        raise Problems("security-notices.json: a notice has exactly a date, its versions, a text "
                       "of at most 300 characters, and a link to this repository or "
                       "www.eclipse.org")
    return values


# --- What comes from others ---


@dataclass(frozen=True)
class Part:
    """Something from others that the site contains, as data-model.md describes it."""

    name: str
    version: str
    license: str
    copyright: str
    text: str
    # Files of the site, or a set of icons such as "lucide/*".
    files: tuple


def parts(text):
    """The content of third-party.json."""
    fields = {field.name for field in dataclasses.fields(Part)}

    def right(value):
        if not isinstance(value, dict) or value.keys() != fields:
            return False
        texts = [value[name] for name in fields - {"files"}]
        return (all(isinstance(one, str) and one.strip() for one in texts)
                and all(clean(value[name], 1000) == value[name]
                        for name in ("name", "version", "license", "copyright"))
                and LICENSE.fullmatch(value["license"])
                and not re.search(r"[\x00-\x08\x0b-\x1f\x7f-\x9f]", value["text"])
                and isinstance(value["files"], list) and value["files"]
                and all(isinstance(one, str) for one in value["files"]))

    try:
        values = json.loads(text)
    except ValueError as error:
        raise Problems(f"third-party.json: {error}") from None
    if not isinstance(values, list):
        raise Problems("third-party.json: it has to be a list")
    wrong = [value for value in values if not right(value)]
    if wrong:
        raise Problems(*(f"third-party.json: a part has exactly {', '.join(sorted(fields))}, and "
                         f"each of them has a content: {clean(str(value), 80)}"
                         for value in wrong))
    names = [(value["name"], value["version"]) for value in values]
    if len(set(names)) != len(names):
        raise Problems("third-party.json: a part stands there more than once")
    return [Part(**value | {"files": tuple(value["files"])}) for value in values]


def packages_of_mermaid(website):
    """Mermaid and everything that its file contains: (name, entry of the lock file).

    Two versions of the same package can be among them.
    """
    lock = json.loads((website / "package-lock.json").read_text(encoding="utf-8"))["packages"]
    return [(name.rpartition("node_modules/")[2], entry) for name, entry in sorted(lock.items())
            if name and not entry.get("dev")]


def locked(website):
    """(name, version) of each package that the site can contain, from the files that fix it."""
    found = {(name, entry["version"]) for name, entry in packages_of_mermaid(website)}
    text = (website / "requirements.txt").read_text(encoding="utf-8")
    found |= set(re.findall(r"(?m)^([\w.-]+)==([\w.]+)", text))
    # The fonts are files in the repository.
    text = (website / "assets/README.md").read_text(encoding="utf-8")
    return found | set(re.findall(r"`(@[\w/-]+)` (\d+\.\d+\.\d+) from the npm", text))


def icon_sets(*texts):
    """The sets of icons that some templates or settings name."""
    pattern = r"\b(fontawesome|lucide|material|octicons|simple)/"
    return {name for text in texts for name in re.findall(pattern, text)}


def icon_users(website):
    """The texts of our own files that can name an icon."""
    files = (*(website / "theme").rglob("*.html"), website / "zensical.toml", website / "build.py")
    return [file.read_text(encoding="utf-8") for file in files]


# --- What the finished files may contain ---


@dataclass(frozen=True)
class Known:
    """The content of known-files.json."""

    # The checksum of each file from others, by its path in a version.
    files: dict
    inline: tuple
    elements: frozenset
    attributes: frozenset


def known_files(text):
    def strings(value, pattern):
        return isinstance(value, list) and all(
            isinstance(one, str) and re.fullmatch(pattern, one) for one in value)

    def file(value):
        return (isinstance(value, dict) and value.keys() == {"path", "sha256", "origin"}
                and all(isinstance(one, str) and clean(one) == one for one in value.values())
                and CHECKSUM.fullmatch(value["sha256"]))

    try:
        values = json.loads(text)
    except ValueError as error:
        raise Problems(f"known-files.json: {error}") from None
    fields = {field.name for field in dataclasses.fields(Known)}
    if not (isinstance(values, dict) and values.keys() == fields
            and isinstance(values["files"], list) and all(map(file, values["files"]))
            and strings(values["inline"], r"sha256-[A-Za-z0-9+/]{43}=")
            and strings(values["elements"], r"[a-z][a-z0-9-]*")
            and strings(values["attributes"], r"[a-z][a-z0-9-]*")):
        raise Problems("known-files.json: it has exactly the files with their path, checksum and "
                       "origin, the checksums of the inline scripts, and the names of the "
                       "elements and attributes")
    return Known({one["path"]: one["sha256"] for one in values["files"]}, tuple(values["inline"]),
                 frozenset(values["elements"]), frozenset(values["attributes"]))


def policy(address, inline):
    """The Content Security Policy of every page (contracts/pages.md).

    It names the folder of the site, because other projects share the host.
    """
    scripts = " ".join([address, *(f"'{checksum}'" for checksum in inline)])
    return (f"default-src 'none'; script-src {scripts}; style-src {address} 'unsafe-inline'; "
            f"img-src {address} data:; font-src {address}; connect-src {address}; "
            f"worker-src {address} blob:; base-uri 'none'; form-action 'none'")


# The checks for which a page of a release can have an exception. Nothing that could be an attack is
# among them: a link to another site belongs to "addresses", and not to "links".
EXCEPTIONS = ("links", "menu", "parts", "licenses")


def exceptions(text):
    """The content of exceptions.json."""
    def right(value):
        return (isinstance(value, dict)
                and value.keys() == {"release", "page", "check", "reason"}
                and all(isinstance(one, str) and clean(one, 500) == one for one in value.values())
                and VERSION.fullmatch(value["release"]) and value["check"] in EXCEPTIONS
                and value["reason"].strip())

    try:
        values = json.loads(text)
    except ValueError as error:
        raise Problems(f"exceptions.json: {error}") from None
    if not isinstance(values, list) or not all(map(right, values)):
        raise Problems("exceptions.json: an exception has exactly a release, a page, a reason, and "
                       f"one of the checks {', '.join(EXCEPTIONS)}")
    return values
