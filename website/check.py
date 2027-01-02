"""Checks the finished files against the repository. It never runs or imports the tool.

What is known is allowed, and everything else is refused (R19). The start of a page comes first,
because it contains the policy that protects its reader.

The expected texts, links and menus are read from Git, and not from anything that `build` has
written. Only the names of the versions come from the state, and they are compared with Git too.
"""

import base64
import difflib
import hashlib
import html
import html.parser
import itertools
import json
import os
import re
import stat
import urllib.parse
from dataclasses import dataclass, field
from pathlib import Path

import documents
from documents import Problems, clean

WEBSITE = Path(__file__).resolve().parent
VOID = {"area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "source",
        "track", "wbr"}
NAME = "Eclipse PIA Maven Plugin™"
FOUNDATION = "https://www.eclipse.org/"
# The texts and links that FR-016 demands in the footer of every page.
LEGAL_TEXTS = {
    "the sentence about the license": "pia-maven-plugin is an Eclipse Foundation project licensed "
                                      "under the Eclipse Public License 2.0",
    "the copyright": "Copyright © Eclipse Foundation AISBL",
    "the sentence about the trademarks": f"{NAME} are trademarks of Eclipse Foundation AISBL",
}
LEGAL_LINKS = (FOUNDATION, *(f"{FOUNDATION}legal/{name}" for name in (
    "", "epl-2.0/", "privacy/", "terms-of-use/", "compliance/", "copyright/")))
LOGOS = ("assets/foundation.svg", "assets/foundation-white.svg")
# The parts of a page whose text or links are compared: the tag and the class of each.
PLACES = {
    "title": ("title", ""),
    "header": ("header", "md-header"),
    "banner": ("section", "pia-hero"),
    "about": ("section", "pia-about"),
    "footer": ("footer", "md-footer"),
}
# What comes from others has one of these endings. Pictures in website/assets/ are our own.
CODE_OR_FONT = (".js", ".mjs", ".css", ".woff", ".woff2", ".ttf", ".otf", ".eot", ".wasm")
OWN_CODE = ("assets/style.css", "assets/script.js")
# Spaces do not count, because a browser ignores them here. `\s` would allow a vertical tab, which
# is no space in HTML: a browser ends the head there, and ignores a policy that follows.
SPACE = r"[ \t\r\n]*"
START = SPACE + SPACE.join(("<!doctype html>", '<html lang="en" class="no-js">', "<head>",
                            '<meta charset="utf-8">', ""))
# Many classes of the theme hide an element or a part of it. Therefore only these may stand on an
# example and on the elements around it, up to the whole page, each on its own element. In an
# example, only those of the highlighting are allowed, such as s1 or l-Scalar-Plain.
AROUND_EXAMPLES = re.compile(
    "[a-z0-9]+|main md-main|article md-content__inner md-typeset|section pia-license"
    "|div (?:md-container|md-main__inner md-grid|md-content|(?:language-[a-z0-9+#-]+ )?highlight)"
    "|pre (?:mermaid|pia-license__text)")
HIGHLIGHTING = re.compile("[a-z][a-z0-9]{0,2}(?:-[A-Z][A-Za-z]*)*")
# An address with one of these beginnings is a script or a whole page.
DANGEROUS = ("javascript:", "data:", "vbscript:", "blob:", "file:")
CONTROL = re.compile(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f-\x9f]")
IN_STYLES = re.compile(r"""url\(\s*["']?([^"')]*)|@import\s+["']([^"']*)""", re.IGNORECASE)
INDEX_TAG = re.compile(r"</?(?:p|code|pre|ul|ol|li)>")
SITE_MAP = re.compile(
    r"""<\?xml version="1\.0" encoding="UTF-8"\?>\s*"""
    r"""<urlset xmlns="http://www\.sitemaps\.org/schemas/sitemap/0\.9">"""
    r"""(?:\s*<url>\s*<loc>[^<>&]+</loc>\s*</url>)+\s*</urlset>\s*""")
AUTOLINK = re.compile(r"<(https?://[^>\s]+)>")


@dataclass(frozen=True)
class Problem:
    version: str
    page: str
    check: str
    text: str

    def __str__(self):
        return f"{self.version}, {self.page or 'home page'}: {clean(self.text)}"


@dataclass
class Page(html.parser.HTMLParser):
    """What the checks need from a finished page. `text` begins after the policy."""

    text: str
    elements: set = field(default_factory=set)
    attributes: set = field(default_factory=set)
    # The checksum of each script inside of the page, with its text.
    scripts: dict = field(default_factory=dict)
    # (element, attribute, address) of everything that a browser loads or opens.
    addresses: list = field(default_factory=list)
    # What no page needs, and what a browser can read in another way than this parser.
    odd: list = field(default_factory=list)
    ids: set = field(default_factory=set)
    # (address, place), where the place is "article", "menu", one of PLACES or "theme".
    links: list = field(default_factory=list)
    # (address, place) of the pictures.
    pictures: list = field(default_factory=list)
    # The text of each place.
    texts: dict = field(default_factory=dict)
    # ("block" or "inline", text) of the code in the text, in the order of the page.
    codes: list = field(default_factory=list)
    # The same for the code outside of the text.
    outside: list = field(default_factory=list)
    # The text of each <pre> that is not in its <code>.
    uncoded: list = field(default_factory=list)

    def __post_init__(self):
        super().__init__()
        # The open elements: the name, the classes, and whether it is hidden. The start of the page
        # has opened the first two.
        self._open = [("html", [], False), ("head", [], False)]
        self._titles = 0
        self._code = None
        self._script = None
        if CONTROL.search(self.text):
            self.odd.append("a character that controls something")
        self.feed(self.text)
        self.close()
        if self._open:
            self.odd.append(f"<{self._open[-1][0]}> never ends")
        if self._titles != 1:
            self.odd.append("the page does not have exactly one <title>")

    def _inside(self, tag, name=""):
        return any(tag == one and (not name or name in names) for one, names, _ in self._open)

    def _place(self):
        if self._inside("article", "md-content__inner"):
            return "article"
        if self._inside("nav", "md-nav--primary"):
            return "menu"
        return next((place for place, (tag, name) in PLACES.items() if self._inside(tag, name)),
                    "theme")

    def text_of(self, place):
        return " ".join(self.texts.get(place, "").split())

    def handle_starttag(self, tag, attributes):
        values = dict(attributes)
        if len(values) != len(attributes):
            self.odd.append(f"an attribute that stands twice in <{tag}>")
        self.elements.add(tag)
        self.attributes |= values.keys()
        self.addresses += [(tag, name, values[name] or "") for name in ("src", "href")
                           if name in values]
        if tag == "script":
            self._script = ""
        # Inside of a picture, a browser reads elements in them, and this parser only a text.
        if tag == "script" and self._inside("svg"):
            self.odd.append("a <script> inside of a picture")
        if tag == "title":
            self._titles += 1
            if [one[0] for one in self._open] != ["html", "head"]:
                self.odd.append("a <title> outside of the head")
        names = (values.get("class") or "").split()
        if values.get("id"):
            self.ids.add(values["id"])
        # The tool adds a link to each section, which leads to the section itself.
        address = values.get("href")
        if tag == "a" and address is not None and not (
                "headerlink" in names and address.startswith("#")):
            self.links.append((address, self._place()))
        if tag == "img" and values.get("src"):
            self.pictures.append((values["src"], self._place()))
        if tag not in VOID:
            self._open.append((tag, names, "hidden" in values))
        inside = self._inside("article", "md-content__inner")
        if inside and ("hidden" in values or tag == "article" and any(
                hidden for _, _, hidden in self._open)):
            self.odd.append(f"a hidden <{tag}>, so that a reader does not see the text")
        if inside:
            self._find_what_can_hide(tag, names)
        if tag == "pre":
            self.uncoded.append("")
            if not inside:
                self.odd.append("a <pre> outside of the text")
        if tag == "code" and self._code is None:
            self._code = [self.codes if inside else self.outside,
                          "block" if self._inside("pre") else "inline", ""]

    def _find_what_can_hide(self, tag, names):
        """Notes a class that could hide an example, and an example that is closed at first."""
        found = []
        if tag in ("pre", "code"):
            found = [" ".join(around) for one, around, _ in self._open
                     if not AROUND_EXAMPLES.fullmatch(" ".join((one, *around)))]
        elif self._inside("pre") or self._inside("code"):
            found = [name for name in names if not HIGHLIGHTING.fullmatch(name)]
        for name in found:
            text = f"the class {name} in a place where it could hide an example"
            # The element around many examples is named once.
            if text not in self.odd:
                self.odd.append(text)
        if tag == "code" and self._inside("details"):
            self.odd.append("an example in <details>, which a reader does not see at first")

    def handle_startendtag(self, tag, attributes):
        # A browser ignores the slash, except inside of a picture.
        if tag not in VOID and not self._inside("svg"):
            self.odd.append(f"<{tag}/>, which a browser does not end here")
        self.handle_starttag(tag, attributes)
        if tag not in VOID:
            self.handle_endtag(tag)

    def handle_comment(self, data):
        self.odd.append(f"a comment: {data}")

    def _declaration(self, data):
        self.odd.append(f"a declaration: {data}")

    handle_decl = handle_pi = unknown_decl = _declaration

    def handle_endtag(self, tag):
        if tag == "script" and self._script:
            checksum = base64.b64encode(hashlib.sha256(self._script.encode()).digest()).decode()
            self.scripts[f"sha256-{checksum}"] = self._script
        self._script = None
        # A browser ignores such a tag, or ends other elements than this parser.
        if not self._open or self._open[-1][0] != tag:
            self.odd.append(f"</{tag}> in a place where it does not fit")
        while self._open:
            if self._open.pop()[0] == tag:
                break
        if tag == "code" and self._code and not self._inside("code"):
            codes, kind, text = self._code
            codes.append((kind, text if kind == "block" else one_line(text)))
            self._code = None

    def handle_data(self, data):
        if self._script is not None:
            self._script += data
            return
        place = self._place()
        self.texts[place] = self.texts.get(place, "") + data
        if self._code:
            self._code[2] += data
        elif self._inside("pre"):
            self.uncoded[-1] += data


def name_of(file):
    """The name of a page in the addresses: options/index.html is options/."""
    return file.removesuffix("index.html")


class Site:
    def __init__(self, folder, source, state, website=WEBSITE):
        self.folder, self.source, self.state, self.website = folder, source, state, website
        self.versions = documents.versions(source, state)
        self.github = documents.repository(source)
        self.menu = documents.read_menu((website / "menu.json").read_text(encoding="utf-8"))
        self.parts = documents.parts((website / "third-party.json").read_text(encoding="utf-8"))
        self.known = documents.known_files(
            (website / "known-files.json").read_text(encoding="utf-8"))
        # What would have to be known to let this site pass.
        self.unknown = {"files": {}, "inline": set(), "elements": set(), "attributes": set()}
        self.problems = []
        self.files = set()
        self.find_files()
        self.pages = {}

    def report(self, version, page, check, text):
        self.problems.append(Problem(version.label, page, check, text))

    def version_of(self, file):
        return next(version for version in reversed(self.versions)
                    if file.startswith(version.place))

    def find_files(self):
        """Every file. A link in the file system is a problem, and nobody follows it."""
        def fail(error):
            raise Problems(f"{error.filename}: cannot be read")

        problems = []
        for folder, folders, files in os.walk(self.folder, onerror=fail):
            for name in (*folders, *files):
                entry = Path(folder, name)
                mode, path = entry.lstat().st_mode, entry.relative_to(self.folder).as_posix()
                if stat.S_ISREG(mode):
                    self.files.add(path)
                elif not stat.S_ISDIR(mode):
                    problems.append(f"{clean(path)}: this is no normal file")
        if problems:
            raise Problems(*sorted(problems))

    # --- Start ---

    def read(self):
        """Compares the start of every page, and only then reads the pages."""
        policy = html.escape(documents.policy(self.state.address, self.known.inline), quote=False)
        start = re.compile(START + re.escape(
            f'<meta http-equiv="Content-Security-Policy" content="{policy}">'), re.ASCII)
        texts = {}
        for file in sorted(self.files):
            if file.endswith(".html"):
                text = (self.folder / file).read_bytes().decode("utf-8", "replace")
                if match := start.match(text):
                    texts[file] = text[match.end():]
                else:
                    self.report(self.version_of(file), name_of(file), "start",
                                "the start of the page, up to the end of the Content Security "
                                "Policy, is not the expected one")
        if self.problems:
            raise Problems(*map(str, self.problems))
        self.pages = {file: Page(text) for file, text in texts.items()}

    # --- Files ---

    def check_files(self):
        places = [version.place for version in self.versions]
        own = {f"assets/{file.name}": hashlib.sha256(file.read_bytes()).hexdigest()
               for file in (self.website / "assets").iterdir() if file.name != "README.md"}
        made = {f"{place}{name}" for place in places for name in ("search.json", "sitemap.xml")}
        for file in sorted(self.files - self.pages.keys() - made - {"state.json"}):
            version = self.version_of(file)
            name = file.removeprefix(version.place)
            found = hashlib.sha256((self.folder / file).read_bytes()).hexdigest()
            if found != own.get(name, self.known.files.get(name)):
                known = name in own or name in self.known.files
                self.report(version, file, "files",
                            f"{file} has another content than the known file" if known
                            else f"{file} is no known file")
                if name not in own:
                    self.unknown["files"][name] = found
        for version in self.versions:
            # Mermaid and the license of the scripts are not in every version.
            needed = {*own, *(name for name in self.known.files if name.endswith((".css", ".js")))}
            needed -= {"assets/mermaid.min.js"}
            for name in sorted(f"{version.place}{one}" for one in needed):
                if name not in self.files:
                    self.report(version, name, "files", f"{name} is missing")
            self.check_index(version, f"{version.place}search.json")
            self.check_site_map(version, f"{version.place}sitemap.xml")
        state = self.folder / "state.json"
        if not state.is_file() or state.read_text(encoding="utf-8") != self.state.public():
            self.report(self.versions[0], "state.json", "files",
                        "state.json does not contain the state of this site")

    def check_index(self, version, file):
        """The index of the search may contain only what stands on the pages."""
        def texts(value):
            return isinstance(value, list) and all(isinstance(one, str) for one in value)

        try:
            index = json.loads((self.folder / file).read_text(encoding="utf-8"))
            config = index["config"]
            right = (index.keys() == {"config", "items"} and isinstance(index["items"], list)
                     and config.keys() == {"lang", "separator"} and config["lang"] == ["en"]
                     and isinstance(config["separator"], str))
        except (OSError, ValueError, AttributeError, KeyError, TypeError):
            right = False
        if not right:
            self.report(version, file, "files", f"{file} is missing or has another form")
            return
        words = {}
        for item in index["items"]:
            fields = {"location": str, "level": int, "title": str, "text": str}
            if not (isinstance(item, dict) and item.keys() == {*fields, "path", "tags"}
                    and all(type(item[name]) is kind for name, kind in fields.items())
                    and texts(item["path"]) and texts(item["tags"])
                    and not re.search("[<>]", "".join((*item["path"], *item["tags"])))):
                self.report(version, file, "files", f"{file} has an entry with another form")
                continue
            page, _, section = item["location"].partition("#")
            page = f"{version.place}{page}index.html"
            if page not in self.pages or section and section not in self.pages[page].ids:
                self.report(version, file, "files",
                            f"{file} has an address that does not exist: {item['location']}")
                continue
            if page not in words:
                words[page] = squeezed(self.pages[page].texts.get("article", ""))
            for text in (item["title"], item["text"]):
                if squeezed(html.unescape(INDEX_TAG.sub("", text))) not in words[page]:
                    self.report(version, file, "files", f"{file} has another text than "
                                f"{item['location']}: {clean(text, 80)}")

    def check_site_map(self, version, file):
        path = self.folder / file
        text = path.read_text(encoding="utf-8") if path.is_file() else ""
        if not SITE_MAP.fullmatch(text):
            self.report(version, file, "files", f"{file} is missing or has another form")
            return
        other = [one.place for one in self.versions if one.place and not version.place]
        pages = {f"{self.state.address}{name_of(page)}" for page in self.pages
                 if page.startswith(version.place) and page != "404.html"
                 and not page.startswith(tuple(other))}
        for address in sorted(set(re.findall("<loc>(.*?)</loc>", text)) ^ pages):
            self.report(version, file, "files",
                        f"{file} and the pages differ in this address: {address}")

    # --- Elements of HTML ---

    def check_elements(self):
        for file, page in self.pages.items():
            def refuse(text):
                self.report(self.version_of(file), name_of(file), "elements", text)

            for text in page.odd:
                refuse(text)
            for kind, names, known in (("element", page.elements, self.known.elements),
                                       ("attribute", page.attributes, self.known.attributes)):
                for name in sorted(names - known):
                    refuse(f"the {kind} {name} is not known")
                    if re.fullmatch("[a-z][a-z0-9-]*", name):
                        self.unknown[f"{kind}s"].add(name)
            for checksum in sorted(page.scripts.keys() - set(self.known.inline)):
                refuse(f"a script inside of the page is not known: {page.scripts[checksum]}")
                self.unknown["inline"].add(checksum)
            for tag, name, address in page.addresses:
                if re.sub(r"[\x00-\x20]", "", address).lower().startswith(DANGEROUS):
                    refuse(f"{name} of <{tag}> is an address that can contain a script: {address}")

    # --- Addresses ---

    def check_addresses(self):
        for file, page in self.pages.items():
            version = self.version_of(file)
            canonical = f"{self.state.address}{name_of(file)}"
            for tag, name, address in page.addresses:
                if tag != "a" and address != canonical and not self.is_inside(file, address):
                    self.report(version, name_of(file), "addresses",
                                f"{name} of <{tag}> is the address of no file of this site: "
                                f"{address}")
        for file in sorted(self.files):
            if file.endswith(".css"):
                text = (self.folder / file).read_text(encoding="utf-8")
                for first, second in IN_STYLES.findall(text):
                    address = first or second
                    if not (address.startswith("data:image/svg+xml") or
                            self.is_inside(file, address)):
                        self.report(self.version_of(file), file, "addresses",
                                    f"{file} uses an address outside of this site: {address}")

    def is_inside(self, file, address):
        return (not is_absolute(address) and not address.startswith("\\")
                and (not address.startswith("/") or address.startswith(documents.PATH))
                and self.target(file, address) in self.files)

    def proposal(self):
        """known-files.json as it would have to be, or nothing. A person has to compare it."""
        if not any(self.unknown.values()):
            return None
        old = json.loads((self.website / "known-files.json").read_text(encoding="utf-8"))
        origins = {path: f"{part.name} {part.version}" for part in reversed(self.parts)
                   for path in part.files}
        origins["assets/mermaid.min.js"] = next(
            (f"{part.name} {part.version}" for part in self.parts if part.name == "mermaid"), "")
        # A file that the site has no longer is left out.
        names = {file.removeprefix(self.version_of(file).place) for file in self.files}
        files = {one["path"]: one for one in old["files"] if one["path"] in names}
        files |= {path: {"path": path, "sha256": found, "origin": origins.get(path, "unknown")}
                  for path, found in self.unknown["files"].items()}
        found = {"files": [files[path] for path in sorted(files)],
                 "inline": [*old["inline"], *sorted(self.unknown["inline"])]}
        for name in ("elements", "attributes"):
            found[name] = sorted({*old[name], *self.unknown[name]})
        return json.dumps(found, indent=2) + "\n"

    def documents(self):
        """Every document of every version, with its page, if the page exists."""
        for version in self.versions:
            for document in version.documents:
                file = f"{version.place}{document.page}/index.html"
                if file in self.pages:
                    yield version, document, file, self.pages[file]

    def expected_text(self, version, document):
        return documents.body(version, document, self.menu, self.github)

    # --- Examples ---

    def check_examples(self):
        for version, document, file, page in self.documents():
            expected = codes(self.expected_text(version, document))
            for text in differences(expected, page.codes):
                self.report(version, name_of(file), "examples", text)
        known = {file for _, _, file, _ in self.documents()}
        licenses = {squeezed(part.text) for part in self.parts}
        for file, page in self.pages.items():
            version = self.version_of(file)
            if file not in known and page.codes:
                self.report(version, name_of(file), "examples",
                            f"an example that no document has: {page.codes[0][1]}")
            # The menu and the table of contents repeat the code of a heading.
            for kind, text in page.outside:
                if kind == "block" or ("inline", text) not in page.codes:
                    self.report(version, name_of(file), "examples",
                                f"an example outside of the text: {text}")
            allowed = licenses if file == f"{version.place}licenses/index.html" else set()
            for text in page.uncoded:
                if text.strip() and squeezed(text) not in allowed:
                    self.report(version, name_of(file), "examples",
                                f"a <pre> with a text that is no example: {clean(text, 80)}")

    # --- Links ---

    def check_links(self):
        for file, page in self.pages.items():
            version = self.version_of(file)
            allowed = self.links_of_the_theme(version)
            ours = not any(file == one for _, _, one, _ in self.documents())
            for address, place in page.links:
                # A link to another site belongs to "addresses", which has no exceptions.
                if not is_absolute(address):
                    if self.leaves(file, address):
                        self.report(version, name_of(file), "addresses",
                                    f"a link that leads out of this site: {address}")
                    elif text := self.broken(file, address):
                        self.report(version, name_of(file), "links", text)
                elif (ours or place != "article") and address not in allowed:
                    self.report(version, name_of(file), "addresses",
                                f"a link that is not in the theme: {address}")
        for version, document, file, page in self.documents():
            expected, free = links(self.expected_text(version, document))
            found = [self.target(file, address) for address, place in page.links
                     if place == "article"]
            expected = [self.expected_target(version, document, address) for address in expected]
            found = [address for address in found if address not in free]
            expected = [address for address in expected if address not in free]
            for name, text in changed_links(expected, found):
                self.report(version, name_of(file), name, text)

    def leaves(self, file, address):
        """Whether a browser leaves the site. It ignores some spaces and takes \\ for /."""
        address = re.sub(r"[\x00-\x20]", "", address).replace("\\", "/")
        address = re.sub("%2e", ".", address, flags=re.IGNORECASE)
        try:
            found = urllib.parse.urljoin(f"{self.state.address}{file}", address)
        except ValueError:
            return True
        return not found.startswith(self.state.address)

    def target(self, file, address):
        """Where a link leads: an absolute address, or a file of the site with its section."""
        if is_absolute(address):
            return address
        path, _, section = address.partition("#")
        if address.startswith(documents.PATH):
            base = path.removeprefix(documents.PATH)
        else:
            base = urllib.parse.urljoin(f"/{file}", path).removeprefix("/") if path else file
        base = urllib.parse.unquote(base)
        if base == "" or base.endswith("/"):
            base += "index.html"
        return f"{base}#{section}" if section else base

    def expected_target(self, version, document, address):
        if is_absolute(address):
            return address
        page, _, section = address.partition("#")
        page = urllib.parse.unquote(page).removesuffix(".md") or document.page
        return f"{version.place}{page}/index.html" + (f"#{section}" if section else "")

    def broken(self, file, address):
        target, _, section = self.target(file, address).partition("#")
        if target not in self.files:
            return f"the link {address} leads to nothing"
        if section and target in self.pages and section not in self.pages[target].ids:
            return f"the link {address} leads to a section that does not exist"
        return None

    def links_of_the_theme(self, version):
        """The addresses in our own files, and those that are made from the state."""
        found = set()
        files = (*(self.website / "theme").rglob("*.html"), self.website / "zensical.toml")
        for file in files:
            text = file.read_text(encoding="utf-8")
            found |= set(re.findall(r"https://[^\s\"'<>{}]+(?=\")", text))
        github, release = self.github, self.state.release
        found |= {github, f"{github}/issues", f"{github}/tags"}
        if release:
            found.add(f"{github}/tree/v{release}/docs")
        ours = f"{github}/blob/{self.state.commit}"
        found |= {f"{ours}/{file}" for file in (documents.HOME, documents.UNKNOWN)}
        found |= {f"{ours}/{file}" for _, file in documents.OWN_PAGES.values()}
        found |= set(self.links_of_the_state())
        found |= {f"{github}/blob/{version.ref}/{one.source}" for one in version.documents}
        if version.name == "release":
            text = (self.website / "security-notices.json").read_text(encoding="utf-8")
            found |= {one["link"] for one in documents.notices(text, github)}
        return found

    def links_of_the_state(self):
        """Where the footer leads, so that everybody can compare the site with the repository."""
        state = self.state
        found = [f"{self.github}/commit/{state.commit}"]
        found += [f"{self.github}/tree/v{state.release}"] if state.release else []
        return found + ([state.run] if state.run else [])

    # --- Parts of a page ---

    def check_parts(self):
        sources = {file: f"{self.github}/blob/{version.ref}/{document.source}"
                   for version, document, file, _ in self.documents()}
        ours = f"{self.github}/blob/{self.state.commit}"
        sources["404.html"] = f"{ours}/{documents.UNKNOWN}"
        for version in self.versions:
            sources[f"{version.place}index.html"] = f"{ours}/{documents.HOME}"
            for name, (_, file) in documents.OWN_PAGES.items():
                sources[f"{version.place}{name}/index.html"] = f"{ours}/{file}"
        for file, source in sources.items():
            if file in self.pages:
                version = self.version_of(file)
                for text in self.missing_parts(version, file, self.pages[file], source):
                    self.report(version, name_of(file), "parts", text)

    def missing_parts(self, version, file, page, source):
        def links(*places):
            return {self.target(file, address) for address, place in page.links
                    if place in places}

        home = file == f"{version.place}index.html"
        for place in ("title", "header", *(["banner"] if home else [])):
            if NAME not in page.text_of(place):
                yield f"the {place} does not contain {NAME}"
        if self.github not in links("header"):
            yield f"the header has no link to the repository {self.github}"

        text = (f"describes version {self.state.release}." if version.name == "release"
                else "describes the main branch.")
        about = links("about")
        if text not in page.text_of("about"):
            yield f"the page does not say its version: {text}"
        if source not in about:
            yield f"no link to the source {source}"
        for other in self.versions:
            if other.name != version.name:
                same = other.place + file.removeprefix(version.place)
                target = same if same in self.pages and file != "404.html" \
                    else f"{other.place}index.html"
                if target not in about:
                    yield f"no link to the other version, {target}"
        for target in (f"{self.github}/issues", f"{version.place}reporting/index.html"):
            if target not in about:
                yield f"the sentence about questions has no link to {target}"

        words, footer = page.text_of("footer"), links("footer")
        for name, text in LEGAL_TEXTS.items():
            if text not in words:
                yield f"the footer lacks {name}: {text}"
        own = (f"{version.place}{name}/index.html" for name in documents.OWN_PAGES)
        for target in (*LEGAL_LINKS, *own, *self.links_of_the_state()):
            if target not in footer:
                yield f"the footer has no link to {target}"
        pictures = {self.target(file, address) for address, place in page.pictures
                    if place == "footer"}
        for logo in LOGOS:
            if f"{version.place}{logo}" not in pictures:
                yield f"the footer has no logo {logo}"

    # --- Licenses ---

    def check_licenses(self):
        """Returns the warnings about licenses that a person still has to name."""
        listed = {file for part in self.parts for file in part.files}
        own = {f"assets/{file.name}" for file in (self.website / "assets").iterdir()}
        for file in sorted(self.files):
            version = self.version_of(file)
            name = file.removeprefix(version.place)
            if file.endswith(".html") or name in listed:
                continue
            if name in OWN_CODE or name in own and not name.endswith(CODE_OR_FONT):
                continue
            if name.startswith("assets/") or name.endswith(CODE_OR_FONT):
                self.report(version, file, "licenses", f"{file} is not in website/third-party.json")
        for name in sorted(documents.icon_sets(*documents.icon_users(self.website))):
            if f"{name}/*" not in listed:
                self.report(self.versions[0], "", "licenses",
                            f"the icons {name} are not in website/third-party.json")
        locked = documents.locked(self.website)
        for part in self.parts:
            # A set of icons has the version of the package that contains it.
            if (part.name.partition(":")[0], part.version) not in locked:
                self.report(self.versions[0], "licenses/", "licenses",
                            f"{part.name} {part.version} is in website/third-party.json, but the "
                            "website uses another version or does not use it")
        needed = {(name, entry["version"])
                  for name, entry in documents.packages_of_mermaid(self.website)}
        for name, version in sorted(needed - {(part.name, part.version) for part in self.parts}):
            self.report(self.versions[0], "licenses/", "licenses",
                        f"{name} {version} is not in website/third-party.json")
        return [f"website/third-party.json: {part.name} names no license. A person has to read "
                f"its text." for part in self.parts if part.license == documents.NO_LICENSE]

    # --- Menu ---

    def check_menu(self):
        allowed = {"404.html"}
        for version in self.versions:
            expected = []
            for area in self.menu:
                for entry in documents.entries(area):
                    expected += [f"{version.place}{one.page}/index.html"
                                 for one in version.documents if one.source == entry.source]
            home = f"{version.place}index.html"
            own = {home, *expected} | ({"404.html"} if not version.place else set())
            for name, (title, _) in documents.OWN_PAGES.items():
                file = f"{version.place}{name}/index.html"
                own.add(file)
                if file not in self.pages:
                    self.report(version, name_of(file), "menu", f'the page "{title}" is missing')
            for document in version.documents:
                file = f"{version.place}{document.page}/index.html"
                own.add(file)
                if file not in self.pages:
                    self.report(version, name_of(file), "menu", f"{document.source} has no page")
                if file not in expected:
                    self.report(version, name_of(file), "menu",
                                f"{document.source} is not in website/menu.json")
            for file in sorted({home} - self.pages.keys()):
                self.report(version, name_of(file), "menu", "the home page is missing")
            for file in sorted(own & self.pages.keys()):
                found = [self.target(file, address) for address, place in self.pages[file].links
                         if place == "menu" and not is_absolute(address)]
                # The entry of an area and its first document can lead to the same page.
                found = [one for one in dict.fromkeys(one.partition("#")[0] for one in found)
                         if one != home]
                for missing in [one for one in expected if one not in found]:
                    self.report(version, name_of(file), "menu",
                                f"the menu has no entry for {name_of(missing)}")
                if not set(expected) - set(found) and found != expected:
                    self.report(version, name_of(file), "menu",
                                "the menu has other entries or another order than "
                                "website/menu.json")
            allowed |= own
        for file in sorted(self.pages.keys() - allowed):
            self.report(self.version_of(file), name_of(file), "menu", "no document has this page")
        if "404.html" not in self.pages:
            self.report(self.versions[0], "404.html", "menu",
                        "the page for an unknown address is missing")


def is_absolute(address):
    return bool(re.match(r"[A-Za-z][A-Za-z0-9+.-]*:|//", address))


def squeezed(text):
    """A text without spaces and without the sign of the links to sections."""
    return re.sub(r"[\s¶]+", "", text)


def one_line(text):
    """A piece of code inside a sentence, as a reader sees it."""
    return re.sub(r"\s*\n\s*", " ", text).strip()


def codes(text):
    """The code blocks and the pieces of code of a document, as a page has to show them."""
    found, fence, start, lines, column = [], None, 0, [], 0
    place = 0
    for line in text.splitlines(keepends=True):
        if fence:
            if re.fullmatch(rf"\s*{re.escape(fence[0])}{{{len(fence)},}}\s*", line):
                found.append((start, "block", "".join(lines)))
                fence = None
            else:
                indent = len(line) - len(line.lstrip(" "))
                lines.append(line[min(indent, column):])
        elif match := documents.FENCE.match(line):
            fence, start, lines, column = match[1], place, [], match.start(1)
        place += len(line)
    visible = documents.without_fences(text)
    for match in documents.CODE.finditer(visible):
        code = one_line(match[2])
        begin = visible.rfind("\n", 0, match.start()) + 1
        if visible[begin:].lstrip().startswith("|"):
            code = code.replace("\\|", "|")
        found.append((match.start(), "inline", code))
    return [(kind, code) for _, kind, code in sorted(found)]


def links(text):
    """The links of a document in their order, and those whose place is not compared."""
    visible = documents.without_code(text)

    def target(match):
        group = "quoted" if match.groupdict().get("quoted") is not None else "plain"
        return text[match.start(group):match.end(group)]

    inline = [target(match) for match in documents.LINK.finditer(visible) if not match["picture"]]
    free = {target(match) for match in documents.REFERENCE.finditer(visible)}
    return inline, free | {match[1] for match in AUTOLINK.finditer(visible)}


def differences(expected, found):
    """One text for each example that is not the one of the source."""
    def normal(codes):
        return [(kind, text.removesuffix("\n")) for kind, text in codes]

    expected, found = normal(expected), normal(found)
    matcher = difflib.SequenceMatcher(None, expected, found, autojunk=False)
    for action, a, b, c, d in matcher.get_opcodes():
        old, new = expected[a:b], found[c:d]
        if action == "equal":
            continue
        for index in range(max(len(old), len(new))):
            before = old[index][1] if index < len(old) else None
            after = new[index][1] if index < len(new) else None
            if before is None:
                yield f"an example that the source does not have here: {after}"
            elif after is None:
                yield f"an example of the source is missing here: {before}"
            else:
                yield f"an example differs from its source: {changed_part(before, after)}"


def changed_part(before, after):
    """The first line that differs."""
    for old, new in itertools.zip_longest(before.splitlines(), after.splitlines(), fillvalue=""):
        if old != new:
            return f"{clean(new.strip(), 80)} instead of {clean(old.strip(), 80)}"
    return clean(after.strip(), 80)


def changed_links(expected, found):
    """(check, text) for each link that is not the one of the source."""
    matcher = difflib.SequenceMatcher(None, expected, found, autojunk=False)
    for action, a, b, c, d in matcher.get_opcodes():
        if action == "equal":
            continue
        for address in found[c:d]:
            yield ("addresses" if is_absolute(address) else "links",
                   f"a link that the source does not have here: {address}")
        for address in expected[a:b]:
            yield "links", f"a link of the source is missing here: {address}"


def check(folder, source, state, website=WEBSITE, allow=None):
    """Raises everything that is wrong, and returns warnings.

    If something in the files is not known, `allow` is where the list goes that would let it pass.
    """
    site = Site(Path(folder), source, state, website)
    site.read()
    site.check_files()
    site.check_elements()
    site.check_addresses()
    site.check_examples()
    site.check_links()
    site.check_menu()
    site.check_parts()
    warnings = site.check_licenses()
    if allow and (proposal := site.proposal()):
        allow.parent.mkdir(parents=True, exist_ok=True)
        allow.write_text(proposal, encoding="utf-8")
        warnings.append(f"The list that would allow the unknown files and names is in "
                        f"{os.path.relpath(allow, documents.ROOT)}. Compare it before you use it.")
    exceptions = documents.exceptions((website / "exceptions.json").read_text(encoding="utf-8"))
    problems, excused = without_exceptions(site.problems, exceptions, state.release)
    if problems:
        raise Problems(*map(str, problems), *(one for one in warnings if "would allow" in one))
    return warnings + excused


def without_exceptions(problems, exceptions, release):
    """The problems for which there is no exception, and a warning for each exception."""
    left, warnings = list(problems), []
    for exception in exceptions:
        # The name of a release is never the one of the main branch.
        found = [one for one in left if (one.version, one.page, one.check) == (
            exception["release"], exception["page"], exception["check"])
            and one.version == release]
        left = [one for one in left if one not in found]
        place = f"website/exceptions.json: {exception['release']}, {exception['page']}"
        warnings += [f"{one} This is allowed, because: {exception['reason']}" for one in found]
        if not found:
            warnings.append(f"{place}: the exception for the check {exception['check']} is not "
                            "needed any more")
    return left, warnings
