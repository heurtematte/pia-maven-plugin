"""FC-28: the site moves to another address. Needs Docker or Podman, PyPI and the npm registry."""

import dataclasses
import json
import re
import unittest

from support import work_folder

import build
import check
import documents
from documents import Problems, State

NOW = "https://example-org.github.io/pia-maven-plugin/"
LATER = "https://csi.eclipse.dev/pia-maven-plugin/"


def contents(files):
    return {file.relative_to(files).as_posix(): file.read_bytes()
            for file in files.rglob("*") if file.is_file()}


class Move(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        folder = work_folder(cls)
        cls.source = documents.Source()
        commit = cls.source.commit
        cls.state = State(commit=commit, address=NOW, release="1.0.0", release_commit=commit,
                          default="release")
        cls.sites = {}
        for name, address in {"now": NOW, "later": LATER}.items():
            state = dataclasses.replace(cls.state, address=address)
            files, _ = build.site(cls.source, state, work=folder, name=name)
            cls.sites[address] = files

    def test_only_the_address_itself_differs(self):
        now, later = (contents(self.sites[address]) for address in (NOW, LATER))
        self.assertEqual(now.keys(), later.keys())
        different = {name for name in now if now[name] != later[name]}
        for name in different:
            with self.subTest(name):
                self.assertRegex(name, r"(^|/)(index\.html|404\.html|sitemap\.xml|state\.json)$")
        for name in different - {"state.json"}:
            self.assertEqual(now[name].replace(NOW.encode(), LATER.encode()), later[name])
        for name in filter(lambda name: name.endswith(".html"), different):
            with self.subTest(name):
                page = later[name].decode("utf-8")
                rest = re.sub(r'<meta http-equiv="Content-Security-Policy"[^>]*>'
                              r'|<link rel="canonical"[^>]*>', "", page)
                self.assertIn(LATER, page)
                self.assertNotIn(LATER, rest)

    def test_both_sites_pass_the_check(self):
        for address, files in self.sites.items():
            with self.subTest(address):
                check.check(files, self.source, dataclasses.replace(self.state, address=address))

    def test_a_site_for_another_address_does_not_pass(self):
        with self.assertRaises(Problems):
            check.check(self.sites[NOW], self.source,
                        dataclasses.replace(self.state, address=LATER))

    def test_another_path_or_http_is_refused(self):
        good = {"commit": "a" * 40, "release": None, "releaseCommit": None, "versions": "c" * 64,
                "default": "main", "address": LATER,
                "run": "https://github.com/example-org/example/actions/runs/1"}
        self.assertEqual(LATER, State.read(json.dumps(good)).address)
        for wrong in (LATER.replace("https", "http"), "https://csi.eclipse.dev/",
                      "https://csi.eclipse.dev/other/", LATER + "x/", LATER[:-1]):
            with self.subTest(wrong), self.assertRaises(Problems):
                State.read(json.dumps(good | {"address": wrong}))


if __name__ == "__main__":
    unittest.main()
