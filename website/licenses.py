"""Collects the licenses of everything from others that the site contains (R14).

It reads archives and folders. Nothing from them ever runs.
"""

import email.parser
import json
import re
from concurrent.futures import ThreadPoolExecutor

import documents
import network
from documents import Part, Problems, clean

TEXTS = re.compile(r"(?i)((un)?licen[sc]e|copying|notice|copyright)([.-][\w-]+)?(\.(md|txt))?")
SCRIPTS = re.compile(r"(?i).*\.(c|m)?(j|t)s(on)?")
# "Copyright [yyyy]" and "Copyright License" stand in the text of every Apache License.
OWNER = re.compile(r"(?m)^\W*(Copyright (?:\([cC]\)|©|\d|(?!License|Notice|Holder|Owner)[A-Z]).*)$")
FONT = "@fontsource/montserrat"
THEME = "zensical-ui"


def collect(website, packages, previous=(), registry=network.REGISTRY,
            limit=network.ARCHIVE_LIMIT, unpacked_limit=network.UNPACKED_LIMIT):
    """The parts, and a warning for each license that no metadata names.

    `packages` is the folder with the installed theme. A person names the license of such a part in
    third-party.json. It stays in `previous` as long as the text of the license is the same.
    """
    entries = documents.packages_of_mermaid(website)

    def one(package):
        try:
            return from_npm(*package, registry, limit, unpacked_limit)
        except Problems as error:
            return error

    with ThreadPoolExecutor(8) as pool:
        found = list(pool.map(one, entries))
    if problems := [line for error in found if isinstance(error, Problems)
                    for line in error.lines]:
        raise Problems(*problems)
    found = [*from_theme(website, packages), from_font(website), *found]

    known = {(part.name, part.text): part.license for part in previous}
    parts, warnings = [], []
    for name, version, license, copyright, text, files in found:
        license = license or known.get((name, text), documents.NO_LICENSE)
        if license == documents.NO_LICENSE:
            warnings.append(f"{name} names no license. Read its text in website/third-party.json, "
                            "and write the license there.")
        parts.append(Part(name, version, license, copyright, text, tuple(files)))
    return parts, warnings


def write(parts):
    values = [vars(part) | {"files": list(part.files)} for part in parts]
    return json.dumps(values, ensure_ascii=False, indent=1) + "\n"


def from_npm(name, entry, registry, limit, unpacked_limit):
    data = network.package(name, entry, registry, limit)
    texts, author = {}, None
    for path, file in network.unpacked(name, data, unpacked_limit):
        # The first folder has another name in some packages.
        inside = path.partition("/")[2]
        if TEXTS.fullmatch(inside) and not SCRIPTS.fullmatch(inside):
            texts[inside] = file.read().decode("utf-8", "replace")
        elif inside == "package.json":
            author = json.loads(file.read()).get("author")
    text = joined(texts[file] for file in sorted(texts))
    if not text:
        raise Problems(f"{name}: the archive has no text of a license")
    author = author.get("name") if isinstance(author, dict) else author
    # All of them are inside of the one file of Mermaid.
    return (name, entry["version"], entry.get("license"), owners(text, author), text,
            ["assets/mermaid.min.js"])


def from_theme(website, packages):
    """The theme, and the sets of icons that come with it."""
    folder = packages / THEME.replace("-", "_")
    [info] = packages.glob(f"{folder.name}-*.dist-info")
    fields = email.parser.HeaderParser().parsestr(
        (info / "METADATA").read_text(encoding="utf-8"))
    templates = folder / "templates"
    files = sorted(file.relative_to(templates).as_posix()
                   for file in (templates / "assets").rglob("*") if file.is_file())
    text = joined(file.read_text(encoding="utf-8") for file in
                  (*sorted((info / "licenses").iterdir()), templates / "assets/javascripts/LICENSE"))
    yield (THEME, fields["Version"], fields["License-Expression"],
           owners(text, fields["Author-email"]), text, files)

    ours = {file.relative_to(website / "theme") for file in (website / "theme").rglob("*.html")}
    theirs = [file.read_text(encoding="utf-8") for file in templates.rglob("*.html")
              if file.relative_to(templates) not in ours]
    for name in sorted(documents.icon_sets(*theirs, *documents.icon_users(website))):
        [file] = (templates / ".icons" / name).glob("LICENSE*")
        text = joined([file.read_text(encoding="utf-8")])
        yield (f"{THEME}: {name}", fields["Version"], None, owners(text, None), text,
               [f"{name}/*"])


def from_font(website):
    assets = website / "assets"
    text = joined([(assets / "montserrat-license.txt").read_text(encoding="utf-8")])
    files = sorted(f"assets/{file.name}" for file in assets.glob("montserrat-*.woff2"))
    [version] = [version for name, version in documents.locked(website) if name == FONT]
    return FONT, version, None, owners(text, None), text, files


def joined(texts):
    """Several texts in one, without characters that are neither text nor the end of a line."""
    text = "\n\n".join(text.strip("\ufeff \r\n") for text in texts)
    lines = (line.replace("\t", "    ").rstrip() for line in text.replace("\r\n", "\n").split("\n"))
    return "\n".join(clean(line, len(line)) for line in lines).strip()


def owners(text, author):
    found = list(dict.fromkeys(clean(one.strip()) for one in OWNER.findall(text)))
    if found:
        return clean("; ".join(found), 500)
    return f"Author: {clean(author)}" if author else "No owner is named. See the text."
