"""Reading documents and the menu, and making "Get started"."""

import json
import unittest

from support import FILES, Folder, Repository, WEBSITE

import documents
from documents import Area, Entry, Problems, Source

MENU = [
    Area("Get started", (Entry("README.md", "First steps"),)),
    Area("Guides", (Area("A group", (Entry("docs/options.md"),)),)),
    Area("More", tuple(map(Entry, ("CONTRIBUTING.md", "SECURITY.md", "CHANGELOG.md")))),
]


class Reading(Folder):
    def setUp(self):
        super().setUp()
        self.repository = Repository(self.folder / "r")

    def found(self, source=None, version="main"):
        source = source or Source(self.repository.folder)
        return {document.source: document for document in documents.find(source, version)}

    def problems(self, files):
        self.repository.write(files)
        with self.assertRaises(Problems) as caught:
            self.found()
        return "\n".join(caught.exception.lines)

    def test_a_commit_is_read_from_git_and_not_from_the_folder(self):
        self.repository.write({"docs/options.md": "# Changed\n", "docs/new.md": "# New\n"})
        commit = Source(self.repository.folder, self.repository.first)
        self.assertEqual("Options", self.found(commit)["docs/options.md"].title)
        self.assertNotIn("docs/new.md", self.found(commit))
        self.assertEqual(self.repository.first, commit.commit)

    def test_the_working_tree_contains_new_files_but_none_that_git_ignores(self):
        self.repository.write({"docs/new.md": "# New\n", ".gitignore": "ignored.md\n",
                               "docs/ignored.md": "# Ignored\n"})
        (self.repository.folder / "docs/options.md").unlink()
        found = self.found()
        self.assertIn("docs/new.md", found)
        self.assertNotIn("docs/ignored.md", found)
        self.assertNotIn("docs/options.md", found)

    def test_a_link_in_the_working_tree_is_no_document(self):
        outside = self.folder / "outside.md"
        outside.write_text("# Outside\n")
        (self.repository.folder / "docs/link.md").symlink_to(outside)
        self.assertNotIn("docs/link.md", self.found())

    def test_every_document_has_its_page_title_and_version(self):
        self.repository.write({"docs/drawn.md": "# Drawn `x`\n\n```mermaid\nflowchart\n```\n"})
        found = self.found(version="release")
        self.assertEqual(
            {"README.md": "get-started", "CONTRIBUTING.md": "contributing",
             "SECURITY.md": "reporting", "CHANGELOG.md": "changelog", "docs/options.md": "options",
             "docs/drawn.md": "drawn"},
            {name: document.page for name, document in found.items()})
        self.assertEqual("Get started", found["README.md"].title)
        self.assertEqual("Drawn `x`", found["docs/drawn.md"].title)
        self.assertEqual([True, False],
                         [found[name].diagram for name in ("docs/drawn.md", "docs/options.md")])
        self.assertEqual({"release"}, {document.version for document in found.values()})

    def test_the_supported_versions_of_the_readme_are_a_page(self):
        readme = FILES["README.md"] + "\n## Supported versions\n\nJava 17.\n\n## More\n\nText.\n"
        self.repository.write({"README.md": readme})
        document = self.found()["README.md#supported-versions"]
        self.assertEqual(("supported-versions", "Supported versions"),
                         (document.page, document.title))
        self.assertEqual("# Supported versions\n\nJava 17.\n", documents.supported(readme))
        self.assertIn("docs/supported-versions.md",
                      self.problems({"docs/supported-versions.md": "# Another one\n"}))

    def test_two_documents_cannot_have_the_same_page(self):
        text = self.problems({"docs/changelog.md": "# Another one\n"})
        self.assertIn("CHANGELOG.md", text)
        self.assertIn("docs/changelog.md", text)

    def test_a_page_cannot_take_an_address_of_the_site(self):
        self.assertIn("docs/main.md", self.problems({"docs/main.md": "# Main\n"}))

    def test_a_document_needs_a_title(self):
        self.assertIn("docs/empty.md", self.problems({"docs/empty.md": "```\n# no title\n```\n"}))

    def test_the_address_of_the_repository_comes_from_the_pom(self):
        self.assertEqual("https://github.com/example-org/example",
                         documents.repository(Source(self.repository.folder)))
        self.repository.write({"pom.xml": "<project/>"})
        with self.assertRaises(Problems):
            documents.repository(Source(self.repository.folder))


class Menu(Folder):
    def setUp(self):
        super().setUp()
        self.repository = Repository(self.folder / "r")
        self.documents = documents.find(Source(self.repository.folder), "main")

    def problems(self, menu):
        with self.assertRaises(Problems) as caught:
            documents.check_menu(menu, self.documents)
        return "\n".join(caught.exception.lines)

    def test_every_document_is_in_exactly_one_area(self):
        self.assertEqual([], documents.check_menu(MENU, self.documents))
        self.assertIn("docs/options.md", self.problems([MENU[0], MENU[2]]))
        self.assertIn("docs/options.md", self.problems([*MENU, MENU[1]]))

    def test_an_entry_without_a_document_is_only_a_warning(self):
        old = Area("Old", (Entry("docs/old.md"),))
        warnings = documents.check_menu([*MENU, old], self.documents)
        self.assertEqual(1, len(warnings))
        self.assertIn("docs/old.md", warnings[0])

    def test_the_file_has_only_known_fields(self):
        home = {"text": "About A.", "icon": "book-open"}
        good = [home | {"title": "A", "documents": [
            "README.md", {"title": "B", "document": "b.md"},
            {"title": "C", "documents": ["c.md", {"title": "D", "document": "d.md"}]}]}]
        self.assertEqual(
            [Area("A", (Entry("README.md"), Entry("b.md", "B"),
                        Area("C", (Entry("c.md"), Entry("d.md", "D")))), "About A.", "book-open")],
            documents.read_menu(json.dumps(good)))
        group = {"title": "A", "documents": []}
        for wrong in ({"title": "A"}, {"title": "A", "documents": [], "more": 1}, {"documents": []},
                      {"title": 1, "documents": []}, {"title": "A", "documents": "README.md"}, "A",
                      {"title": "A", "document": "README.md"},
                      {"title": "A", "documents": [{"document": "b.md"}]},
                      {"title": "A", "documents": [group | {"documents": [group]}]}):
            with self.subTest(wrong), self.assertRaises(Problems):
                area = home | wrong if isinstance(wrong, dict) else wrong
                documents.read_menu(json.dumps([area]))
        area = {"title": "A", "documents": []}
        for wrong in ({}, {"text": "x"}, {"icon": "x"}, {"text": 1, "icon": "x"},
                      {"text": "x", "icon": "../x"}):
            with self.subTest(wrong), self.assertRaises(Problems):
                documents.read_menu(json.dumps([area | wrong]))
        with self.assertRaises(Problems):
            documents.read_menu("[")

    def test_the_real_menu_fits_the_real_documents(self):
        menu = documents.read_menu((WEBSITE / "menu.json").read_text(encoding="utf-8"))
        self.assertEqual([], documents.check_menu(menu, documents.find(Source(), "main")))
        self.assertEqual(
            [("Get started", []),
             ("Guides", ["Publish from your CI platform", "Set up your project"]),
             ("Reference", []), ("Security", []), ("Contribute", ["For maintainers"])],
            [(area.title, [entry.title for entry in area.documents if isinstance(entry, Area)])
             for area in menu])


class GetStarted(Folder):
    def make(self, readme, guides=()):
        repository = Repository(self.folder / "r", FILES | {"README.md": readme})
        return documents.get_started(Source(repository.folder).read("README.md"), guides)

    def test_contains_both_sections_unchanged_and_then_the_guides(self):
        readme = FILES["README.md"]
        text = self.make(readme, [("options", "Options"), ("other", "Other")])
        sections = readme[readme.index("## Before"):readme.index("## License")].strip()
        self.assertEqual("# Get started\n\n" + sections
                         + "\n\n## Guides\n\n- [Options](options.md)\n- [Other](other.md)\n", text)

    def test_a_heading_inside_of_an_example_ends_no_section(self):
        example = "```sh\n## a comment\necho\n```"
        readme = FILES["README.md"].replace("Somebody registers the project.", example)
        self.assertIn(example, self.make(readme))

    def test_a_readme_without_a_section_is_incomplete(self):
        for title in documents.SECTIONS:
            with self.subTest(title), self.assertRaises(Problems) as caught:
                documents.get_started(FILES["README.md"].replace(title, "Other"), [])
            self.assertIn(title, caught.exception.lines[0])


if __name__ == "__main__":
    unittest.main()
