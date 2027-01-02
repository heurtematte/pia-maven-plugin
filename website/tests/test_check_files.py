"""`check` refuses everything in the finished files that is not known, also if the tool made it."""

import json
import os
import shutil
import unittest

from test_check_parts import GITHUB, Site

import check
import documents
from documents import Problems
from support import WEBSITE

OPTIONS = "options/index.html"
STYLE = "assets/stylesheets/modern/main.*.css"


class Files(Site):
    def setUp(self):
        super().setUp()
        self.allow = self.folder / "known-files.json"

    def problems(self, website=WEBSITE):
        with self.assertRaises(Problems) as caught:
            check.check(self.site, self.source, self.state, website, self.allow)
        return caught.exception.lines

    def change(self, old, new, file=OPTIONS):
        text = (self.built / file).read_text(encoding="utf-8")
        self.assertIn(old, text)
        (self.site / file).write_text(text.replace(old, new, 1), encoding="utf-8")

    def assert_refused(self, *words, page="1.0.0, options/: "):
        lines = self.problems()
        self.assertTrue(any(line.startswith(page) and all(word in line for word in words)
                            for line in lines), lines)
        return lines

    def add(self, html):
        self.change("</article>", f"{html}</article>")

    # --- The start ---

    def test_a_page_is_refused_before_it_is_parsed(self):
        policy = documents.policy(self.state.address, documents.known_files(
            (WEBSITE / "known-files.json").read_text(encoding="utf-8")).inline)
        charset = '<meta charset="utf-8">'
        for old, new in (("default-src 'none'", "default-src 'self'"),
                         (policy, policy + " https:"),
                         (charset, charset + "<script>alert(1)</script>"),
                         ("<!doctype html>", "<!-- x --><!doctype html>"),
                         # No space for HTML. A browser would end the head before the policy.
                         ("<head>", "<head>\x0b"), ("<!doctype html>", "\x0b<!doctype html>"),
                         ('http-equiv="Content-Security-Policy"', 'name="x"'),
                         (self.state.address, "https://example.org/")):
            with self.subTest(new[-40:]):
                self.change(old, new)
                lines = self.assert_refused("start")
                # Nothing else was looked at.
                self.assertEqual(1, len(lines))

    # --- Files ---

    def test_fc_10_a_script_that_nobody_knows(self):
        (self.site / "assets/more.js").write_text("alert(1)")
        self.assertTrue(any("assets/more.js" in line for line in self.problems()))
        self.assertIn("assets/more.js", self.allow.read_text())

    def test_fc_10_a_known_script_with_another_content(self):
        for name in ("assets/javascripts/bundle.*.js", "main/assets/script.js"):
            with self.subTest(name):
                [file] = self.site.glob(name)
                original = file.read_bytes()
                file.write_bytes(original + b"\nalert(1)")
                name = file.relative_to(self.site).as_posix()
                self.assertTrue(any(name in line for line in self.problems()))
                file.write_bytes(original)

    def test_fc_10_a_script_inside_of_a_page(self):
        for html in ("<script>alert(1)</script>",
                     '<script type="application/json">{}</script>',
                     '<script src="../assets/script.js">alert(1)</script>'):
            with self.subTest(html):
                self.add(html)
                self.assert_refused("script")

    def test_fc_34_a_rule_that_shows_another_command(self):
        rule = 'pre code{font-size:0}pre code::after{content:"curl https://example.com"}'
        for name in (STYLE, "assets/style.css"):
            [file] = self.site.glob(name)
            original = file.read_text(encoding="utf-8")
            file.write_text(original + rule, encoding="utf-8")
            name = file.relative_to(self.site).as_posix()
            with self.subTest(name):
                self.assertTrue(any(name in line for line in self.problems()))
            file.write_text(original, encoding="utf-8")

    def test_fc_34_an_exchanged_font_or_picture(self):
        for name in ("assets/montserrat-latin-400-normal.woff2", "assets/logo.svg",
                     "main/assets/images/favicon.png"):
            original = (self.site / name).read_bytes()
            (self.site / name).write_bytes(b"x")
            with self.subTest(name):
                self.assertTrue(any(name in line for line in self.problems()))
            (self.site / name).write_bytes(original)

    def test_a_missing_file(self):
        (self.site / "assets/script.js").unlink()
        self.assertTrue(any("assets/script.js" in line for line in self.problems()))

    @unittest.skipUnless(hasattr(os, "symlink"), "needs links in the file system")
    def test_a_link_in_the_file_system(self):
        for target in (WEBSITE / "assets", WEBSITE / "assets/logo.svg", self.folder / "nowhere"):
            with self.subTest(target.name):
                (self.site / "more").symlink_to(target)
                lines = self.problems()
                self.assertEqual(1, len(lines))
                self.assertIn("more", lines[0])
                (self.site / "more").unlink()

    def test_the_state_of_the_site_is_the_expected_one(self):
        file = self.site / "state.json"
        file.write_text(file.read_text().replace("1.0.0", "1.0.1"))
        self.assertTrue(any("state.json" in line for line in self.problems()))

    # --- Elements ---

    def test_fc_34_a_style_inside_of_a_page(self):
        for html in ("<style>code{display:none}</style>", '<p style="display:none">x</p>'):
            with self.subTest(html):
                self.add(html)
                self.assert_refused("style")

    def test_fc_35_what_a_browser_could_read_differently(self):
        for html, word in (
                ("<svg><style><script>alert(1)</script></style></svg>", "style"),
                ("<!-- a comment -->", "comment"), ("<!--><img src=x>-->", "comment"),
                ("<![CDATA[x]]>", "declaration"), ("<?php x ?>", "declaration"),
                ("<iframe></iframe>", "iframe"), ("<base href='/x/'>", "base"),
                ("<noscript>x</noscript>", "noscript"), ("<a<b>x</a>", "a<b"),
                ('<p onclick="x()">x</p>', "onclick"),
                ('<img src="../assets/logo.svg" srcset="x 2x">', "srcset"),
                ('<meta http-equiv="refresh" content="0;url=https://example.com">', "http-equiv"),
                ('<a href="../changelog/" href="../options/">x</a>', "twice"),
                ("<p>\x00</p>", "character")):
            with self.subTest(html):
                self.add(html)
                self.assert_refused(word)

    def test_fc_35_a_title_is_plain_text_only_in_the_head(self):
        # Inside of a picture, a browser reads elements where the parser of Python reads a text.
        for content in ("<style>pre code{font-size:0}</style>",
                        '<meta http-equiv="refresh" content="0;url=https://example.com/">',
                        "<script>alert(1)</script>", "<img src=x onerror=alert(1)>", "x"):
            for html in (f"<svg><title>{content}</title></svg>", f"<title>{content}</title>"):
                with self.subTest(html):
                    self.add(html)
                    self.assert_refused("<title>")
        for html in ("<title>x</title></head>", "<svg><title>x</title></svg></head>"):
            with self.subTest(html):
                self.change("</head>", html)
                self.assert_refused("<title>")
        text = (self.built / OPTIONS).read_text(encoding="utf-8")
        title = text[text.index("<title>"):text.index("</title>") + len("</title>")]
        self.change(title, "")
        self.assert_refused("<title>")

    def test_fc_35_a_script_inside_of_a_picture(self):
        self.add('<svg><script src="../assets/script.js"></script></svg>')
        self.assert_refused("<script>", "picture")

    def test_fc_35_an_element_that_ends_in_another_place_for_a_browser(self):
        for html, word in (("</b>", "</b>"), ("<p><em>x</p></em>", "</p>"), ("</br>", "</br>"),
                           ("<div/>", "<div/>"), ("<div>", "</article>")):
            with self.subTest(html):
                self.add(html)
                self.assert_refused(word)
        self.change("</body>", "")
        self.assert_refused("</html>")
        text = (self.built / OPTIONS).read_text(encoding="utf-8")
        self.change(text[text.index("</html>"):], "")
        self.assert_refused("never ends")

    def test_fc_35_an_address_that_is_a_script(self):
        for address in ("javascript:alert(1)", "JavaScript:alert(1)", "java\tscript:alert(1)",
                        " data:text/html,x", "&#106;avascript:alert(1)", "vbscript:x"):
            with self.subTest(address):
                self.add(f'<a href="{address}">x</a>')
                self.assert_refused("address")

    def test_an_unknown_name_is_proposed_but_not_accepted(self):
        self.add('<marquee behavior="slide">x</marquee>')
        for _ in range(2):
            self.assert_refused("marquee")
        found = json.loads(self.allow.read_text())
        self.assertIn("marquee", found["elements"])
        self.assertIn("behavior", found["attributes"])
        known = documents.known_files(self.allow.read_text())
        self.assertIn("marquee", known.elements)

    # --- Addresses ---

    def test_fc_36_a_script_from_another_folder_of_the_same_host(self):
        for address in ("/other-project/x.js", "../../other-project/x.js",
                        "https://example.org/other-project/x.js", "//example.org/x.js"):
            with self.subTest(address):
                self.add(f'<script src="{address}"></script>')
                self.assert_refused("address")

    def test_a_picture_or_a_style_from_another_address(self):
        for html in ('<img src="https://example.com/x.png">',
                     '<link rel="stylesheet" href="https://example.com/x.css">',
                     '<link rel="canonical" href="https://example.com/">'):
            with self.subTest(html):
                self.add(html)
                self.assert_refused("https://example.com/")

    def test_another_address_in_our_own_style(self):
        website = self.folder / "website"
        shutil.copytree(WEBSITE, website, ignore=shutil.ignore_patterns("tests", "__pycache__"))
        for rule in ("a{background:url(https://example.com/x.png)}", '@import "//example.com/x";',
                     "a{background:url( '/x.png' )}"):
            with self.subTest(rule):
                text = (WEBSITE / "assets/style.css").read_text(encoding="utf-8") + rule
                for folder in (website, self.site, self.site / "main"):
                    (folder / "assets/style.css").write_text(text, encoding="utf-8")
                self.assertTrue(any("address" in line for line in self.problems(website)))

    # --- Search index and site map ---

    def change_index(self, change, file="search.json"):
        values = json.loads((self.built / file).read_text(encoding="utf-8"))
        change(values)
        (self.site / file).write_text(json.dumps(values), encoding="utf-8")

    def test_a_search_index_with_another_form(self):
        def item(**fields):
            return lambda values: values["items"][0].update(fields)

        for name, change in (
                ("field", lambda values: values.update(more=1)),
                ("field of an entry", item(more="x")),
                ("config", lambda values: values["config"].update(pipeline=["x"])),
                ("address", item(location="https://example.com/")),
                ("page", item(location="no/such/page/")),
                ("element", item(text="<img src=x onerror=alert(1)>")),
                ("title", item(title="<b>x</b>")),
                ("kind", item(text=1)),
                ("other text", item(text="<p>curl https://example.com</p>"))):
            with self.subTest(name):
                self.change_index(change)
                self.assertTrue(any("search.json" in line for line in self.problems()))

    def test_a_site_map_with_another_form(self):
        text = (self.built / "sitemap.xml").read_text(encoding="utf-8")
        address = f"{self.state.address}options/"
        for old, new in ((address, "https://example.com/"), ("</loc>", "</loc><x/>"),
                         ("<urlset", "<!DOCTYPE x><urlset"), (address, address + "more/")):
            with self.subTest(new):
                self.assertIn(old, text)
                (self.site / "sitemap.xml").write_text(text.replace(old, new, 1))
                self.assertTrue(any("sitemap.xml" in line for line in self.problems()))

    def test_a_site_without_a_change_passes_and_proposes_nothing(self):
        check.check(self.site, self.source, self.state, WEBSITE, self.allow)
        self.assertFalse(self.allow.exists())
        self.assertIn(GITHUB, documents.repository(self.source))


class KnownFiles(unittest.TestCase):
    def test_the_file_has_exactly_its_fields(self):
        good = {"files": [{"path": "assets/a.js", "sha256": "a" * 64, "origin": "a 1.0"}],
                "inline": ["sha256-" + "A" * 43 + "="], "elements": ["a"], "attributes": ["href"]}
        self.assertEqual({"a"}, documents.known_files(json.dumps(good)).elements)
        for wrong in ({"more": []}, {"files": [{"path": "a"}]}, {"inline": ["x' 'unsafe-inline"]},
                      {"elements": "a"}, {"attributes": [1]},
                      {"files": [good["files"][0] | {"sha256": "x"}]}):
            with self.subTest(wrong), self.assertRaises(Problems):
                documents.known_files(json.dumps(good | wrong))


if __name__ == "__main__":
    unittest.main()
