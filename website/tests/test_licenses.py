"""The command that collects the licenses of others, with small archives from a local server."""

import base64
import hashlib
import json
import unittest

from support import Folder, Server, WEBSITE
from test_packages import archive

import documents
import licenses
from documents import Problems

MIT = "MIT License\n\nCopyright (c) 2020 Somebody\n\nPermission is granted.\n"
GOOD = {"name": "a", "version": "1.2.3", "license": "MIT", "copyright": "Copyright 2020 Somebody",
        "text": "The text.", "files": ["assets/a.js"]}


class Collect(Folder):
    def setUp(self):
        super().setUp()
        ui = self.folder / "packages/zensical_ui/templates"
        self.write(ui / ".icons/lucide/LICENSE", "ISC License\n\nCopyright (c) 2026 Icons\n")
        self.write(ui / ".icons/octicons/LICENSE", "Not used\n")
        self.write(ui / "assets/javascripts/LICENSE", "Third-Party licenses\n")
        self.write(ui / "assets/javascripts/bundle.min.js", "x")
        self.write(ui / "partials/top.html", '{% include ".icons/lucide/sun.svg" %}')
        self.info = self.folder / "packages/zensical_ui-0.0.1.dist-info"
        self.write(self.info / "METADATA", "Name: zensical-ui\nVersion: 0.0.1\n"
                                           "License-Expression: MIT\n\nA text.\n")
        self.write(self.info / "licenses/LICENSE", MIT)
        website = self.folder / "website"
        self.write(website / "requirements.txt", "zensical-ui==0.0.1 \\\n    --hash=sha256:1\n")
        self.write(website / "zensical.toml", 'icon = "lucide/sun"')
        self.write(website / "menu.json", "[]")
        self.write(website / "build.py", "")
        self.write(website / "theme/main.html", "")
        self.write(website / "assets/README.md", "`@fontsource/montserrat` 6.0.2 from the npm")
        self.write(website / "assets/montserrat-license.txt", MIT)
        self.write(website / "assets/montserrat-latin-400-normal.woff2", "x")

    def write(self, file, text):
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(text)

    def collect(self, packages, previous=(), resolved=None, **limits):
        """`packages` names for each package its files, and more fields of its entry."""
        answers, lock = {}, {}
        for name, (files, fields) in packages.items():
            data = archive({path: text.encode() for path, text in files.items()})
            digest = base64.b64encode(hashlib.sha512(data).digest()).decode()
            answers[f"/{name}.tgz"] = (200, data)
            lock[f"node_modules/{name}"] = {
                "version": "1.2.3", "license": "MIT", "integrity": f"sha512-{digest}",
                "resolved": f"{name}.tgz"} | fields
        self.server = Server(self, answers)
        for entry in lock.values():
            entry["resolved"] = (resolved or self.server.address) + entry["resolved"]
        self.write(self.folder / "website/package-lock.json",
                   json.dumps({"packages": {"": {}, **lock}}))
        found, warnings = licenses.collect(
            self.folder / "website", self.folder / "packages", previous,
            registry=self.server.address, **limits)
        return {part.name: part for part in found}, warnings

    def test_takes_the_license_of_each_package_that_the_site_contains(self):
        found, warnings = self.collect({
            "mermaid": ({"package/LICENSE": MIT, "package/NOTICE": "A notice.\r\n",
                         "package/license-update.mjs": "no", "package/x/LICENSE": "no"}, {}),
            "b": ({"b/license.md": MIT}, {}),
            "axe": ({"package/LICENSE": MIT}, {"dev": True})})
        self.assertEqual({"mermaid", "b", "zensical-ui", "zensical-ui: lucide",
                          "@fontsource/montserrat"}, set(found))
        self.assertEqual(f"{MIT.strip()}\n\nA notice.", found["mermaid"].text)
        self.assertEqual(("1.2.3", "MIT", "Copyright (c) 2020 Somebody"),
                         (found["b"].version, found["b"].license, found["b"].copyright))
        self.assertEqual(("assets/mermaid.min.js",), found["b"].files)
        self.assertEqual(("assets/javascripts/LICENSE", "assets/javascripts/bundle.min.js"),
                         found["zensical-ui"].files)
        self.assertIn("Third-Party licenses", found["zensical-ui"].text)
        self.assertEqual(("lucide/*",), found["zensical-ui: lucide"].files)
        self.assertEqual("6.0.2", found["@fontsource/montserrat"].version)
        self.assertEqual(("assets/montserrat-latin-400-normal.woff2",),
                         found["@fontsource/montserrat"].files)
        self.assertNotIn("/axe.tgz", self.server.asked)
        # What nobody names in the metadata is left to a person.
        self.assertEqual(2, len(warnings))

    def test_a_license_that_a_person_has_named_stays_while_its_text_is_the_same(self):
        packages = {"mermaid": ({"package/LICENSE": MIT}, {"license": None})}
        found, warnings = self.collect(packages)
        self.assertEqual(documents.NO_LICENSE, found["mermaid"].license)
        self.assertTrue(any("mermaid" in line for line in warnings))
        named = [documents.Part(**vars(found["mermaid"]) | {"license": "MIT"})]
        found, warnings = self.collect(packages, named)
        self.assertEqual("MIT", found["mermaid"].license)
        self.assertFalse(any("mermaid" in line for line in warnings))
        packages["mermaid"][0]["package/LICENSE"] = MIT + "And more.\n"
        self.assertEqual(documents.NO_LICENSE, self.collect(packages, named)[0]["mermaid"].license)

    def test_a_package_without_a_copyright_or_a_text(self):
        found, _ = self.collect({"mermaid": (
            {"package/LICENSE": "Apache License\n\nCopyright [yyyy] [name]\n",
             "package/package.json": '{"author": {"name": "Somebody"}}'}, {})})
        self.assertEqual("Author: Somebody", found["mermaid"].copyright)
        with self.assertRaisesRegex(Problems, "mermaid.*no text of a license"):
            self.collect({"mermaid": ({"package/a.js": "x"}, {})})

    def test_another_host_another_checksum_and_large_archives_are_refused(self):
        packages = {"mermaid": ({"package/LICENSE": MIT, "package/z": "z" * 9000}, {})}
        other = Server(self, {})
        with self.assertRaises(Problems):
            self.collect(packages, resolved=other.address)
        self.assertEqual([], other.asked)
        for limits in ({"limit": 20}, {"unpacked_limit": 5000}):
            with self.subTest(limits), self.assertRaises(Problems):
                self.collect(packages, **limits)
        wrong = {"mermaid": (packages["mermaid"][0], {"integrity": "sha512-" + "A" * 86 + "=="})}
        with self.assertRaises(Problems):
            self.collect(wrong)


class Fields(unittest.TestCase):
    def test_a_part_has_exactly_its_fields(self):
        self.assertEqual("a", documents.parts(json.dumps([GOOD]))[0].name)
        for wrong in ({"name": ""}, {"version": ""}, {"license": ""}, {"license": "MIT <b>"},
                      {"license": None}, {"copyright": ""}, {"text": " "}, {"text": "a\x1b"},
                      {"files": []}, {"files": "a"}, {"files": [1]}, {"more": "x"}):
            with self.subTest(wrong), self.assertRaises(Problems):
                documents.parts(json.dumps([GOOD | wrong]))
        for text in ("{}", "[1]", "[", json.dumps([GOOD, GOOD])):
            with self.subTest(text[:20]), self.assertRaises(Problems):
                documents.parts(text)

    def test_the_real_file_is_right_and_complete(self):
        found = {(part.name, part.version) for part in documents.parts(
            (WEBSITE / "third-party.json").read_text(encoding="utf-8"))}
        packages = {(name, entry["version"]) for name, entry in
                    documents.packages_of_mermaid(WEBSITE)}
        # Mermaid contains two versions of some packages.
        self.assertGreater(len(packages), len({name for name, _ in packages}))
        self.assertEqual(set(), packages - found)
        self.assertIn("zensical-ui", {name for name, _ in found})


if __name__ == "__main__":
    unittest.main()
