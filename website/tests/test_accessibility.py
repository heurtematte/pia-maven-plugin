"""The parts of the accessibility check that need no browser."""

import os
import unittest
from unittest import mock

from support import Folder, WEBSITE

import accessibility
import website
from documents import Unusable


class Views(Folder):
    def test_every_page_has_both_themes_and_both_widths(self):
        for name in ("index.html", "404.html", "options/index.html", "main/index.html", "a.js"):
            file = self.folder / name
            file.parent.mkdir(exist_ok=True)
            file.write_text("")
        views = accessibility.views(self.folder)
        self.assertEqual({"", "options/", "main/", accessibility.UNKNOWN},
                         {view.page for view in views})
        self.assertEqual({("light", 360), ("light", 1280), ("dark", 360), ("dark", 1280)},
                         {(view.theme, view.width) for view in views})
        self.assertEqual(16, len(views))
        self.assertEqual(16, len(set(views)))


class Browser(Folder):
    def program(self, name):
        file = self.folder / name
        file.write_text("#!/bin/sh\n")
        file.chmod(0o755)
        return file

    def test_finds_an_installed_browser(self):
        with mock.patch.dict(os.environ, {"PATH": str(self.folder)}):
            chrome = self.program("google-chrome")
            self.assertEqual(str(chrome), accessibility.browser(None))
            chromium = self.program("chromium")
            self.assertEqual(str(chromium), accessibility.browser(None))

    def test_takes_the_one_that_is_named(self):
        named = self.program("mine")
        self.assertEqual(str(named), accessibility.browser(named))
        with self.assertRaisesRegex(Unusable, "missing"):
            accessibility.browser(self.folder / "missing")

    def test_without_a_browser_nothing_is_downloaded_or_built(self):
        options = website.parser().parse_args(["accessibility"])
        with (mock.patch.dict(os.environ, {"PATH": str(self.folder)}),
              mock.patch.object(accessibility, "PLACES", ()),
              mock.patch.object(website.build, "install") as install,
              mock.patch.object(website.build, "site") as site,
              self.assertRaisesRegex(Unusable, "--browser")):
            website.execute(options)
        install.assert_not_called()
        site.assert_not_called()

    def test_playwright_is_never_told_to_install_a_browser(self):
        for file in WEBSITE.glob("*.py"):
            self.assertNotIn("playwright install", file.read_text(encoding="utf-8"))


class Findings(unittest.TestCase):
    VIEW = accessibility.View("options/", "dark", 360)
    GOOD = {"violations": [], "cookies": [], "others": [], "refused": [], "overflow": 0,
            "stored": [], "logos": [["header", 1], ["menu", 1]]}

    def test_a_page_without_a_mistake(self):
        self.assertEqual([], accessibility.findings(self.VIEW, self.GOOD))

    def test_each_mistake_names_the_page_the_theme_and_the_width(self):
        for field, value, word in (
                ("violations", [["color-contrast", ".a"]], "color-contrast"),
                ("cookies", ["id"], "cookie id"),
                ("others", ["https://example.org/x"], "https://example.org/x"),
                ("refused", ["Content Security Policy x"], "refuses"),
                ("stored", ["/pia-maven-plugin/.__consent"], "__consent"),
                ("overflow", 12, "12 pixels"),
                ("logos", [["header", 1], ["menu", 2]], "menu shows 2 logos"),
                ("logos", [["header", 0], ["menu", 1]], "header shows 0 logos")):
            with self.subTest(field):
                [line] = accessibility.findings(self.VIEW, self.GOOD | {field: value})
                self.assertTrue(line.startswith("options/ (dark, 360 pixels): "), line)
                self.assertIn(word, line)

    def test_the_chosen_theme_may_be_stored(self):
        stored = {"stored": ["/pia-maven-plugin/.__palette", "/pia-maven-plugin/main/.__palette"]}
        self.assertEqual([], accessibility.findings(self.VIEW, self.GOOD | stored))


if __name__ == "__main__":
    unittest.main()
