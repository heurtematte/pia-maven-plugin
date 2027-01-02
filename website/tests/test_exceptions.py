"""A page of the latest release that nobody can correct can have an exception with a reason."""

import json
import shutil
import unittest

from support import WEBSITE
from test_check_parts import Site

import check
import documents
from documents import Problems

GOOD = {"release": "1.0.0", "page": "options/", "check": "parts",
        "reason": "The tag has an older name."}


class Exceptions(Site):
    def check(self, *exceptions):
        website = self.folder / "website"
        shutil.copytree(WEBSITE, website, dirs_exist_ok=True,
                        ignore=shutil.ignore_patterns("tests", "__pycache__"))
        (website / "exceptions.json").write_text(json.dumps(exceptions))
        return check.check(self.site, self.source, self.state, website,
                           self.folder / "known-files.json")

    def break_page(self, file, old="describes", new="tells about"):
        text = (self.site / file).read_text(encoding="utf-8")
        self.assertIn(old, text)
        (self.site / file).write_text(text.replace(old, new), encoding="utf-8")

    def assert_fails(self, *exceptions, page="1.0.0, options/: "):
        with self.assertRaises(Problems) as caught:
            self.check(*exceptions)
        self.assertTrue(any(line.startswith(page) for line in caught.exception.lines),
                        caught.exception.lines)

    def test_fc_21_a_page_of_the_release_that_breaks_a_rule(self):
        self.break_page("options/index.html")
        with self.assertRaises(Problems) as caught:
            self.check()
        for line in caught.exception.lines:
            self.assertTrue(line.startswith("1.0.0, options/: "), line)

    def test_fc_22_an_exception_lets_this_page_pass_and_is_shown(self):
        self.break_page("options/index.html")
        text = "\n".join(self.check(GOOD))
        self.assertIn("1.0.0, options/", text)
        self.assertIn(GOOD["reason"], text)

    def test_fc_22_it_counts_for_nothing_else(self):
        self.break_page("options/index.html")
        for other in ({"release": "1.0.1"}, {"page": "changelog/"}, {"check": "links"}):
            with self.subTest(other):
                self.assert_fails(GOOD | other)

    def test_fc_22_one_for_a_link_never_allows_another_site(self):
        exception = GOOD | {"check": "links"}
        good = (self.site / "options/index.html").read_text(encoding="utf-8")
        for place in ("</article>", "</footer>"):
            for address in ("https://example.com/KEYS", "//example.com/", "/\\example.com/",
                            "/other-project/", "../../options/", " https://example.com/",
                            "mailto:a@example.com"):
                with self.subTest((place, address)):
                    link = f'<a href="{address}">x</a>{place}'
                    (self.site / "options/index.html").write_text(
                        good.replace(place, '<a href="../missing/">x</a>' + link, 1),
                        encoding="utf-8")
                    with self.assertRaises(Problems) as caught:
                        self.check(exception)
                    self.assertIn(address.strip(), "\n".join(caught.exception.lines))
                    # The broken link is allowed, and nothing else.
                    self.assertNotIn("missing", "\n".join(caught.exception.lines))

    def test_fc_22_it_never_counts_for_the_main_branch(self):
        self.break_page("main/options/index.html")
        self.assert_fails(GOOD | {"page": "main/options/"}, page="main branch, main/options/: ")

    def test_fc_22_one_that_is_not_needed_is_a_warning(self):
        for exception in (GOOD, GOOD | {"release": "0.9.0"}):
            self.assertTrue(any("not needed" in line and "options/" in line
                                for line in self.check(exception)))


class Fields(unittest.TestCase):
    def test_every_field_is_required_and_some_checks_have_no_exception(self):
        self.assertEqual([GOOD], documents.exceptions(json.dumps([GOOD])))
        for wrong in ({"reason": ""}, {"release": "main"}, {"more": "x"}, {"page": 1},
                      *({"check": name} for name in ("start", "files", "elements", "examples",
                                                     "addresses", "x"))):
            with self.subTest(wrong), self.assertRaises(Problems):
                documents.exceptions(json.dumps([GOOD | wrong]))
        for field in GOOD:
            with self.subTest(field), self.assertRaises(Problems):
                documents.exceptions(json.dumps([{k: v for k, v in GOOD.items() if k != field}]))

    def test_the_real_file_is_right(self):
        documents.exceptions((WEBSITE / "exceptions.json").read_text())


if __name__ == "__main__":
    unittest.main()
