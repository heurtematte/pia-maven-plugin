"""`check` finds every page that lacks a part which the Eclipse Foundation or the spec demands."""

import json
import re
import shutil
import unittest

from support import ADDRESS, Folder, Page, Repository, WEBSITE, work_folder

import build
import check
import documents
from documents import Problems, Source, State

GITHUB = "https://github.com/example-org/example"
RUN = f"{GITHUB}/actions/runs/7"
LEGAL = "https://www.eclipse.org/legal/"
PAGES = ("options/index.html", "index.html", "404.html", "main/options/index.html",
         "licenses/index.html", "main/privacy/index.html")

# What is removed, as a pattern, and a word from the message about it.
FOOTER = {
    "the sentence about the license": ("is an Eclipse Foundation project", "Foundation project"),
    "the link to the license": (f'href="{LEGAL}epl-2.0/"', "epl-2.0"),
    "the copyright": ("Copyright © Eclipse Foundation AISBL", "Copyright"),
    "the logo": (r"<img [^>]*foundation\.svg[^>]*>", "logo"),
    "the other logo": (r"<img [^>]*foundation-white\.svg[^>]*>", "logo"),
    "the Foundation": ('href="https://www.eclipse.org/"', "https://www.eclipse.org/"),
    "the privacy policy": (f'href="{LEGAL}privacy/"', "legal/privacy"),
    "the terms of use": (f'href="{LEGAL}terms-of-use/"', "terms-of-use"),
    "the compliance page": (f'href="{LEGAL}compliance/"', "compliance"),
    "the copyright agent": (f'href="{LEGAL}copyright/"', "legal/copyright"),
    "the legal resources": (f'href="{LEGAL}"', "eclipse.org/legal/ "),
    "the trademarks": ("trademarks of Eclipse Foundation AISBL", "trademarks"),
    "the licenses of others": (r'href="[^"]*"(?=>Third-party)', "licenses/"),
    "the note about privacy": (r'href="[^"]*"(?=>Privacy on)', "privacy/"),
    "the commit": (rf'href="{GITHUB}/commit/[0-9a-f]+"', "/commit/"),
    "the release": (rf'href="{GITHUB}/tree/v1\.0\.0"', "/tree/v1.0.0"),
    "the run": (f'href="{RUN}"', "/actions/runs/7"),
}
ELSEWHERE = {
    "the name in the title": (r"<title>.*?</title>", "title"),
    "the version": (r"describes (version 1\.0\.0|the main branch)", "version"),
    "the link to the source": (rf'href="{GITHUB}/blob/[^"]+"(?=>Source)', "source"),
    "the repository": (rf'href="{GITHUB}"', "repository"),
    "the issues": (f'href="{GITHUB}/issues"', "/issues"),
}


class Site(Folder):
    """A small site that was really built."""

    @classmethod
    def setUpClass(cls):
        work = work_folder(cls)
        repository = Repository(work / "r")
        cls.source = Source(repository.folder, "HEAD")
        cls.state = State(commit=cls.source.commit, address=ADDRESS, release="1.0.0",
                          release_commit=cls.source.commit, default="release", run=RUN)
        cls.built, _ = build.site(cls.source, cls.state, work=work)

    def setUp(self):
        super().setUp()
        self.site = self.folder / "site"
        shutil.copytree(self.built, self.site)

    def problems(self, website=WEBSITE):
        with self.assertRaises(Problems) as caught:
            check.check(self.site, self.source, self.state, website)
        return caught.exception.lines

    def assert_found(self, patterns, word):
        """`patterns` says for each page what is removed. `check` names each page and the part."""
        for file, pattern in patterns.items():
            original = (self.built / file).read_text(encoding="utf-8")
            text, count = re.subn(pattern, "", original, flags=re.DOTALL)
            self.assertGreater(count, 0, f"{file} never had this part")
            (self.site / file).write_text(text, encoding="utf-8")
        lines = self.problems()
        for file in patterns:
            shutil.copy(self.built / file, self.site / file)
            version = "main branch" if file.startswith("main/") else "1.0.0"
            name = file.removesuffix("index.html") or "home page"
            found = [line for line in lines if line.startswith(f"{version}, {name}: ")]
            self.assertTrue(any(word in line + " " for line in found), f"{file}: {lines}")


class Parts(Site):

    def test_a_site_without_a_change_passes(self):
        warnings = check.check(self.site, self.source, self.state)
        # A license that only a person can name is a warning, until a person has named it.
        self.assertEqual([], [one for one in warnings if "read its text" not in one])

    def test_fc_29_a_page_without_an_element_of_the_footer(self):
        for name, (pattern, word) in FOOTER.items():
            with self.subTest(name):
                self.assert_found(dict.fromkeys(PAGES, pattern), word)

    def test_fc_29_a_page_without_the_name_the_version_or_the_source(self):
        for name, (pattern, word) in ELSEWHERE.items():
            with self.subTest(name):
                self.assert_found(dict.fromkeys(PAGES, pattern), word)

    def test_fc_29_a_page_without_the_link_to_the_other_version(self):
        addresses = {"options/index.html": "../main/options/", "index.html": "main/",
                     "404.html": "/pia-maven-plugin/main/",
                     "main/options/index.html": "../../options/",
                     "main/privacy/index.html": "../../privacy/"}
        self.assert_found({file: f'href="{address}"' for file, address in addresses.items()},
                          "other version")

    def test_fc_29_a_page_without_the_whole_footer(self):
        self.assert_found(dict.fromkeys(PAGES, r'<footer class="md-footer">.*?</footer>'),
                          "trademarks")

    def test_fc_29_the_name_without_its_symbol(self):
        self.assert_found(dict.fromkeys(PAGES, "™(?=</title>)"), "title")
        self.assert_found(dict.fromkeys(PAGES, r"™(?=\s*</span>)"), "header")
        self.assert_found({"index.html": "™(?=</h1>)"}, "banner")

    def test_an_element_in_another_place_does_not_count(self):
        file = self.site / "options/index.html"
        text = file.read_text(encoding="utf-8")
        link = f'<a href="{LEGAL}compliance/">Compliance</a>'
        self.assertIn(link, text)
        text = text.replace(link, "").replace("</article>", f"{link}</article>")
        file.write_text(text, encoding="utf-8")
        self.assertTrue(any("compliance" in line for line in self.problems()))

    def test_a_missing_page_about_licenses_or_privacy(self):
        for name in ("licenses", "main/privacy"):
            with self.subTest(name):
                shutil.rmtree(self.site / name)
                self.assertTrue(any(f"{name}/: " in line and "missing" in line
                                    for line in self.problems()))

    def test_fc_30_the_home_page_has_every_part(self):
        for name in ("index.html", "main/index.html"):
            page = Page(self.built / name)
            self.assertEqual("Eclipse PIA Maven Plugin™", page.text("title"))
            self.assertEqual("Eclipse PIA Maven Plugin™", page.text("h1"))
            text = page.text("footer", "md-footer")
            for part in ("is an Eclipse Foundation project", "Copyright ©", "trademarks",
                         "Third-party licenses", "Privacy", self.source.commit[:7], "1.0.0"):
                self.assertIn(part, text)
            links = page.all("a", "href")
            for link in (RUN, f"{GITHUB}/commit/{self.source.commit}", f"{LEGAL}epl-2.0/",
                         "licenses/", "privacy/"):
                self.assertIn(link, links)

    def test_the_licenses_page_has_every_part_from_others(self):
        parts = json.loads((WEBSITE / "third-party.json").read_text(encoding="utf-8"))
        for name in ("licenses", "main/licenses"):
            text = Page(self.built / name / "index.html").text("article")
            for part in parts:
                self.assertIn(f"{part['name']} {part['version']}", text)
                for field in ("license", "copyright", "text"):
                    if part[field] != documents.NO_LICENSE:
                        self.assertIn(" ".join(part[field].split()), text, part["name"])

    def test_the_privacy_page_names_the_facts(self):
        text = Page(self.built / "privacy/index.html").text("article")
        for fact in ("GitHub", "IP address", "theme", "cookie"):
            self.assertIn(fact, text)

    def test_a_changed_link_on_our_own_pages(self):
        file = self.site / "privacy/index.html"
        text = file.read_text(encoding="utf-8")
        self.assertIn("https://docs.github.com/", text)
        file.write_text(text.replace("https://docs.github.com/", "https://example.com/"),
                        encoding="utf-8")
        self.assertTrue(any("example.com" in line for line in self.problems()))


class Licenses(Site):
    """What the site contains has to stand in third-party.json."""

    def website(self, change):
        folder = self.folder / "website"
        shutil.copytree(WEBSITE, folder, dirs_exist_ok=True,
                        ignore=shutil.ignore_patterns("tests", "__pycache__"))
        change(folder)
        return folder

    def change_parts(self, change):
        def apply(folder):
            file = folder / "third-party.json"
            parts = json.loads(file.read_text(encoding="utf-8"))
            file.write_text(json.dumps(change(parts)), encoding="utf-8")
        return self.website(apply)

    def assert_line(self, website, *words):
        lines = self.problems(website)
        self.assertTrue(any(all(word in line for word in words) for line in lines), lines)

    def test_a_font_a_script_or_a_style_that_is_not_listed(self):
        for name in ("assets/other.woff2", "assets/other.js", "main/assets/other.css"):
            with self.subTest(name):
                (self.site / name).write_text("x")
                self.assert_line(WEBSITE, name, "third-party.json")

    def test_a_font_in_our_folder_that_is_not_listed(self):
        website = self.website(lambda folder: (folder / "assets/more.woff2").write_text("x"))
        shutil.copy(website / "assets/more.woff2", self.site / "assets")
        self.assert_line(website, "more.woff2", "third-party.json")

    def test_icons_of_a_set_that_is_not_listed(self):
        def change(folder):
            file = folder / "zensical.toml"
            file.write_text(file.read_text().replace("lucide/landmark", "simple/eclipseide"))
        self.assert_line(self.website(change), "simple", "third-party.json")

    def test_another_version_than_in_the_lock_files(self):
        for name in ("mermaid", "zensical-ui", "zensical-ui: lucide", "@fontsource/montserrat"):
            with self.subTest(name):
                def change(parts):
                    self.assertIn(name, [part["name"] for part in parts])
                    return [part | {"version": "0.0.1"} if part["name"] == name else part
                            for part in parts]
                self.assert_line(self.change_parts(change), name, "0.0.1")

    def test_a_package_of_the_lock_file_that_is_missing(self):
        website = self.change_parts(lambda parts: [one for one in parts if one["name"] != "khroma"])
        self.assert_line(website, "khroma")


class NewLink(Folder):
    def test_fc_31_a_new_link_in_the_footer_reaches_the_pages_of_an_older_release(self):
        repository = Repository(self.folder / "r")
        repository.write({"docs/options.md": "# Options\n\n## The first option\n\nNew.\n"})
        commit = repository.commit()
        website = self.folder / "website"
        shutil.copytree(WEBSITE, website, ignore=shutil.ignore_patterns("tests", "__pycache__"))
        footer = website / "theme/partials/copyright.html"
        text = footer.read_text(encoding="utf-8")
        self.assertIn(f"{LEGAL}compliance/", text)
        footer.write_text(text.replace(f"{LEGAL}compliance/", f"{LEGAL}new/"), encoding="utf-8")
        state = State(commit=commit, address=ADDRESS, release="1.0.0",
                      release_commit=repository.first, default="release")
        work = work_folder(type(self))
        files, _ = build.site(Source(repository.folder, "HEAD"), state, work=work, website=website)
        page = Page(files / "options/index.html")
        self.assertNotIn("New.", page.text("article"))
        self.assertIn(f"{LEGAL}new/", page.all("a", "href"))


if __name__ == "__main__":
    unittest.main()
