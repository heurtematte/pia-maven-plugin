"""The finished pages of the real documents. Needs Docker or Podman, PyPI and the npm registry."""

import json
import re
import shutil
import unittest

from support import ADDRESS, Folder, Page, Repository, work_folder

import build
import documents
from documents import Problems, Source, State

NAME = "Eclipse PIA Maven Plugin™"
GITHUB = "https://github.com/example-org/example"


class RealDocuments(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.folder = work_folder(cls)
        cls.source = documents.Source()
        cls.state = State(commit=cls.source.commit, address=ADDRESS)
        cls.files, cls.warnings = build.site(cls.source, cls.state, work=cls.folder)
        cls.documents = documents.find(cls.source, "main")

    def page(self, name=""):
        return Page(self.files / name / "index.html")

    def test_every_document_is_a_page_and_in_the_menu(self):
        self.assertEqual([], self.warnings)
        home = self.page().all("a", "href")
        for document in self.documents:
            with self.subTest(document.source):
                page = self.page(document.page)
                self.assertIn(f"{document.page}/", home)
                self.assertTrue(any(f"../{other.page}/" in page.all("a", "href")
                                    for other in self.documents if other != document))

    def test_fc_30_the_home_page_begins_with_the_banner(self):
        page = self.page()
        self.assertEqual(NAME, page.text("title"))
        self.assertTrue(page.text("section", "pia-hero").startswith(NAME))
        banner = page.text("div", "pia-hero__text")
        self.assertTrue(banner.startswith(NAME), banner)
        self.assertEqual(1, banner.count("."), banner)
        self.assertTrue(banner.endswith("Get started Documentation"), banner)
        self.assertIn("assets/logo-white.png", page.all("img", "src"))
        self.assertIn("get-started/", page.all("a", "href"))
        self.assertIn("#documentation", page.all("a", "href"))
        self.assertIn("documentation", page.all("h2", "id"))
        self.assertIn("From your first SBOM to every release", page.text("h2"))

    def test_the_menu_stands_once_and_above_the_banner(self):
        for name in ("", "options"):
            with self.subTest(name):
                classes = [(attributes.get("class") or "").split(" ")[0]
                           for _, attributes in self.page(name).tags]
                self.assertEqual(1, classes.count("md-tabs"))
                if not name:
                    self.assertLess(classes.index("md-tabs"), classes.index("pia-hero"))

    def test_the_header_has_the_emblem_for_each_theme(self):
        for name, folder in (("", ""), ("options", "../")):
            with self.subTest(name):
                pictures = self.page(name).all("img", "src")
                for picture in ("emblem.png", "emblem-white.png"):
                    self.assertIn(f"{folder}assets/{picture}", pictures)

    def test_every_picture_of_the_style_exists(self):
        style = self.files / "assets/style.css"
        names = re.findall(r"url\(\"?([^)\"]+)", style.read_text(encoding="utf-8"))
        self.assertIn("hero-traces.svg", names)
        for name in names:
            self.assertTrue((style.parent / name).is_file(), name)

    def test_the_home_page_has_an_entry_for_each_area(self):
        areas = self.page().text("section", "pia-area")
        places = [areas.find(title) for title in (
            "Get started", "Guides", "Publish from your CI platform", "Set up your project",
            "Reference", "Security", "Contribute", "For maintainers")]
        self.assertNotIn(-1, places)
        self.assertEqual(sorted(places), places)

    def test_each_area_has_an_icon_and_a_sentence(self):
        page = self.page()
        menu = documents.read_menu(self.source.read("website/menu.json"))
        for area in menu:
            self.assertIn(area.text, page.text("p", "pia-area__text"))
        icons = [parents for tag, parents in page.tags if tag == "span"
                 and parents.get("class") == "pia-icon"]
        self.assertGreaterEqual(len(icons), len(menu))
        self.assertTrue(all(icon.get("aria-hidden") == "true" for icon in icons))

    def test_without_a_release_the_pages_say_so(self):
        for name in ("", "get-started", "options"):
            with self.subTest(name):
                self.assertIn("No version has been released yet.",
                              self.page(name).text("aside", "md-banner"))

    def test_every_page_has_the_formal_name_in_its_title_and_header(self):
        for document in self.documents:
            with self.subTest(document.source):
                page = self.page(document.page)
                title = document.title.replace("`", "")
                self.assertEqual(f"{title} - {NAME}", page.text("title"))
                self.assertIn(NAME, page.text("header", "md-header"))

    def test_the_menu_has_short_titles_and_the_page_keeps_the_one_of_the_document(self):
        for page in (self.page(), self.page("options")):
            self.assertIn("GitHub Actions", page.text("nav", "md-nav--primary"))
            self.assertNotIn("Publishing from GitHub Actions", page.text("nav", "md-nav--primary"))
        page = self.page("github-actions")
        self.assertIn("Publishing from GitHub Actions", page.text("h1"))

    def test_the_supported_versions_are_those_of_the_readme(self):
        text = self.page("supported-versions").text("article")
        self.assertIn("3.9 (from 3.9.0 on), 3.10", text)
        self.assertNotIn("Before the first publication", text)

    def test_beginners_find_an_explanation_and_how_to_create_an_sbom(self):
        home = self.page().all("a", "href")
        self.assertLess(home.index("how-it-works/"), home.index("github-actions/"))
        self.assertIn("create-sbom/", home)
        self.assertIn("../create-sbom/", self.page("get-started").all("a", "href"))
        self.assertIn("<goal>makeBom</goal>", self.page("create-sbom").text("code"))

    def test_get_started_leads_to_the_guide_of_each_platform(self):
        page = self.page("get-started")
        text = page.text("article")
        for part in ("Before the first publication", "-Dpia.dryRun=true", "<endpoint>"):
            self.assertIn(part, text)
        for guide in ("github-actions", "gitlab-ci", "jenkins", "other-platforms"):
            self.assertIn(f"../{guide}/", page.all("a", "href"))

    def test_the_sections_have_the_names_that_github_gives_them(self):
        for document in self.documents:
            if document.source.startswith("README.md"):
                continue
            with self.subTest(document.source):
                page = self.page(document.page)
                found = [name for tag in ("h1", "h2", "h3", "h4", "h5", "h6")
                         for name in page.all(tag, "id")]
                expected = documents.headings(self.source.read(document.source))
                self.assertEqual([], sorted(set(expected) - set(found)))

    def test_every_page_says_where_to_ask_a_question(self):
        issues = f"{documents.repository(self.source)}/issues"
        pages = {"": "", **{document.page: "../" for document in self.documents}}
        for name, folder in pages.items():
            with self.subTest(name):
                page = self.page(name)
                text = page.text("p", "pia-contact")
                self.assertIn("Ask a question", text)
                self.assertIn("never write a token", text)
                self.assertIn(issues, page.all("a", "href"))
                # The page for reports leads to itself.
                private = "./" if name == "reporting" else f"{folder}reporting/"
                self.assertIn(private, page.all("a", "href"))
        self.assertIn(issues, Page(self.files / "404.html").all("a", "href"))

    def test_every_page_has_the_footer_of_the_foundation(self):
        foundation = "https://www.eclipse.org/"
        links = [foundation, *(f"{foundation}legal/{name}" for name in (
            "", "epl-2.0/", "privacy/", "terms-of-use/", "compliance/", "copyright/"))]
        links.append(documents.repository(self.source))
        files = {"404.html": "/pia-maven-plugin/", "index.html": ""}
        files |= {f"{document.page}/index.html": "../" for document in self.documents}
        for name, folder in files.items():
            with self.subTest(name):
                page = Page(self.files / name)
                text = page.text("footer", "md-footer")
                for part in (
                        "pia-maven-plugin is an Eclipse Foundation project licensed under the "
                        "Eclipse Public License 2.0",
                        "Copyright © Eclipse Foundation AISBL",
                        f"{NAME} are trademarks of Eclipse Foundation AISBL"):
                    self.assertIn(part, text)
                self.assertEqual([], sorted(set(links) - set(page.all("a", "href"))))
                for logo in ("foundation.svg", "foundation-white.svg"):
                    self.assertIn(f"{folder}assets/{logo}", page.all("img", "src"))

    def test_the_documents_lead_to_the_same_issues(self):
        issues = f"{documents.repository(self.source)}/issues"
        self.assertGreaterEqual(self.page("troubleshooting").all("a", "href").count(issues), 2)

    def test_only_a_page_with_a_diagram_loads_mermaid(self):
        for document in self.documents:
            with self.subTest(document.source):
                scripts = self.page(document.page).all("script", "src")
                self.assertEqual(document.diagram, "../assets/mermaid.min.js" in scripts)

    def test_nothing_is_loaded_from_another_address(self):
        for file in self.files.rglob("*.html"):
            page = Page(file)
            for tag, name in (("script", "src"), ("img", "src"), ("link", "href")):
                for address in filter(None, page.all(tag, name)):
                    if re.match(r"(https?:)?//", address):
                        self.assertTrue(address.startswith(ADDRESS), f"{file}: {address}")

    def test_an_unknown_address_shows_the_menu(self):
        links = Page(self.files / "404.html").all("a", "href")
        self.assertIn("/pia-maven-plugin/options/", links)

    def test_two_builds_give_the_same_files(self):
        def content():
            return {file.relative_to(self.files): file.read_bytes()
                    for file in self.files.rglob("*") if file.is_file()}

        before = content()
        build.site(self.source, self.state, work=self.folder)
        self.assertEqual(before, content())


class TwoVersions(unittest.TestCase):
    """The real documents as a release, and again as the main branch."""

    @classmethod
    def setUpClass(cls):
        cls.source = Source()
        cls.github = documents.repository(cls.source)
        cls.state = State(commit=cls.source.commit, address=ADDRESS, release="1.0.0",
                          release_commit=cls.source.commit, default="release", versions="a" * 64,
                          run=f"{cls.github}/actions/runs/1")
        cls.files, cls.warnings = build.site(cls.source, cls.state, work=work_folder(cls))
        cls.documents = documents.find(cls.source, "main")

    def page(self, name):
        return Page(self.files / name / "index.html")

    def test_every_page_names_its_version_and_leads_to_the_other_one(self):
        self.assertEqual([], self.warnings)
        for page in ("", *(document.page + "/" for document in self.documents)):
            up = "../" if page else ""
            with self.subTest(page):
                release, main = self.page(page), self.page("main/" + page)
                self.assertIn("describes version 1.0.0", release.text("p", "pia-version"))
                self.assertIn("describes the main branch", main.text("p", "pia-version"))
                self.assertIn(f"{up}main/{page}", release.all("a", "href"))
                self.assertIn(f"{up}../{page}", main.all("a", "href"))
                self.assertIn("1.0.0", release.text("header", "md-header"))
                self.assertIn("Main branch", main.text("header", "md-header"))
                for one in (release, main):
                    self.assertIn(self.github, one.all("a", "href"))
                    self.assertIn(f"{self.github}/tags", one.all("a", "href"))

    def test_only_the_main_branch_says_that_it_is_not_released(self):
        for name in ("", "options/"):
            with self.subTest(name):
                self.assertNotIn("md-banner", self.page(name).all("aside", "class"))
                text = self.page("main/" + name).text("aside", "md-banner")
                self.assertIn("not released yet", text)
                self.assertIn("1.0.0", text)

    def test_every_page_has_a_link_to_its_source(self):
        for place, ref in (("", "v1.0.0"), ("main/", self.source.commit)):
            for document in self.documents:
                with self.subTest(place + document.page):
                    self.assertIn(f"{self.github}/blob/{ref}/{document.source}",
                                  self.page(place + document.page).all("a", "href"))
            self.assertIn(f"{self.github}/blob/{self.source.commit}/website/theme/home.html",
                          self.page(place).all("a", "href"))

    def test_the_page_for_an_unknown_address_exists_once_and_works_everywhere(self):
        page = Page(self.files / "404.html")
        self.assertFalse((self.files / "main/404.html").exists())
        for name in ("options", "main"):
            self.assertIn(f"/pia-maven-plugin/{name}/", page.all("a", "href"))
        self.assertIn(f"{self.github}/blob/{self.source.commit}/website/theme/404.html",
                      page.all("a", "href"))
        self.assertIn("does not exist", page.text("article"))
        self.assertIn(NAME, page.text("title"))
        for name in ("href", "src"):
            for tag in ("a", "link", "script", "img"):
                for address in filter(None, page.all(tag, name)):
                    self.assertRegex(address, r"^(/pia-maven-plugin/|https://|#)")

    def test_the_search_of_a_version_has_its_own_documents(self):
        pages = {"", *(f"{document.page}/" for document in self.documents)}
        for place in ("", "main/"):
            index = json.loads((self.files / place / "search.json").read_text())
            found = {item["location"].partition("#")[0] for item in index["items"]}
            self.assertEqual(pages - {""}, found - {""}, place)

    def test_the_site_names_its_state(self):
        values = json.loads((self.files / "state.json").read_text())
        self.assertEqual(
            {"commit": self.source.commit, "release": "1.0.0", "default": "release",
             "releaseCommit": self.source.commit, "address": ADDRESS,
             "run": f"{self.github}/actions/runs/1"}, values)

    def test_the_addresses_for_search_engines_have_their_version(self):
        for place in ("", "main/"):
            self.assertIn(f"{ADDRESS}{place}options/",
                          self.page(place + "options").all("link", "href"))
            self.assertIn(f"<loc>{ADDRESS}{place}options/</loc>",
                          (self.files / place / "sitemap.xml").read_text())


class SmallRepository(Folder):
    """A small repository in place of ours, with a real tag."""

    @classmethod
    def setUpClass(cls):
        cls.work = work_folder(cls)

    def setUp(self):
        super().setUp()
        self.repository = Repository(self.folder / "r")

    def build(self, notices="[]", **fields):
        source = Source(self.repository.folder, "HEAD")
        state = State(commit=source.commit, address=ADDRESS, **fields)
        website = self.folder / "website"
        shutil.copytree(build.WEBSITE, website, dirs_exist_ok=True,
                        ignore=shutil.ignore_patterns("tests", "__pycache__"))
        (website / "security-notices.json").write_text(notices)
        self.files, _ = build.site(source, state, work=self.work, website=website)

    def page(self, name=""):
        return Page(self.files / name / "index.html")

    def release(self, **fields):
        return {"release": "1.0.0", "release_commit": self.repository.first, **fields}

    def test_a_page_that_the_other_version_lacks_leads_to_its_home_page(self):
        self.repository.write({"docs/troubleshooting.md": "# Troubleshooting\n\n"
                                                          "```mermaid\nflowchart\n```\n"})
        self.repository.commit()
        self.build(**self.release(default="release"))
        self.assertFalse((self.files / "troubleshooting").exists())
        self.assertIn("../../", self.page("main/troubleshooting").all("a", "href"))
        self.assertIn("../../options/", self.page("main/options").all("a", "href"))
        # Mermaid is large, so a version without a diagram does not contain it.
        self.assertFalse((self.files / "assets/mermaid.min.js").exists())
        self.assertTrue((self.files / "main/assets/mermaid.min.js").exists())

    def test_fc_23_without_get_started_in_the_tag_the_main_branch_stays_the_default(self):
        self.build(**self.release(default="main"))
        self.assertFalse((self.files / "main").exists())
        self.assertTrue(self.page().text("section", "pia-hero").startswith(NAME))
        self.assertIn("get-started/", self.page().all("a", "href"))
        for name in ("", "options"):
            self.assertIn("describes the main branch", self.page(name).text("p", "pia-version"))
            self.assertIn(f"{GITHUB}/tree/v1.0.0/docs", self.page(name).all("a", "href"))

    def test_fc_25_a_notice_stands_above_the_release_that_it_names(self):
        notice = {"date": "2027-02-03", "versions": ["1.0.0"], "link": f"{GITHUB}/security",
                  "text": "The key <1> was revoked."}
        fields = self.release(default="release")
        self.build(**fields)
        before = self.page("options").text("article")
        self.build(json.dumps([notice]), **fields)
        for name in ("", "options"):
            text = self.page(name).text("aside", "md-banner")
            self.assertIn("The key <1> was revoked.", text)
            self.assertIn("2027-02-03", text)
            self.assertIn(notice["link"], self.page(name).all("a", "href"))
            self.assertNotIn("revoked", self.page("main/" + name).text("aside", "md-banner"))
        self.assertEqual(before, self.page("options").text("article"))
        self.build(json.dumps([notice | {"versions": ["1.0.1"]}]), **fields)
        self.assertEqual("", self.page("options").text("aside", "md-banner"))


class Notices(unittest.TestCase):
    def test_fc_25_a_notice_has_exactly_its_fields(self):
        good = {"date": "2027-02-03", "versions": ["1.0.0"], "text": "A text.",
                "link": "https://www.eclipse.org/security/"}
        self.assertEqual([good], documents.notices(json.dumps([good]), GITHUB))
        for wrong in ({"date": "2027-02-30"}, {"date": "3.2.2027"}, {"versions": []},
                      {"versions": "1.0.0"}, {"versions": ["1.0.0-beta.1"]}, {"text": ""},
                      {"text": "x" * 301}, {"text": "a\nb"}, {"link": "http://www.eclipse.org/"},
                      {"link": "https://www.eclipse.org.example.org/"}, {"link": GITHUB + "x/"},
                      {"link": f'{GITHUB}/"x'}, {"more": 1}, {"text": 1}):
            with self.subTest(wrong), self.assertRaises(Problems):
                documents.notices(json.dumps([good | wrong]), GITHUB)
        for text in ("{}", "[1]", "["):
            with self.subTest(text), self.assertRaises(Problems):
                documents.notices(text, GITHUB)

    def test_the_real_file_is_right(self):
        text = (build.WEBSITE / "security-notices.json").read_text()
        documents.notices(text, documents.repository(Source()))


if __name__ == "__main__":
    unittest.main()
