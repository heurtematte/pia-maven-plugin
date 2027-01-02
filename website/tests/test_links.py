"""The table "Links in the documents" in contracts/pages.md of specification 004."""

import unittest

from support import Folder, Repository

import documents
from documents import Problems, Source

GITHUB = "https://github.com/example-org/example"


class Links(Folder):
    def setUp(self):
        super().setUp()
        self.repository = Repository(self.folder / "r")
        self.repository.write({"src/A.java": "class A {}\n", "docs/examples/a.yml": "a: b\n",
                               "LICENSE": "text\n", "specs/plan.md": "# Plan\n\n## Part\n",
                               "docs/space name.md": "# Space\n"})
        self.commit = self.repository.commit()

    def rewritten(self, text, document="docs/options.md"):
        source = Source(self.repository.folder, self.commit)
        found = documents.find(source, "main")
        pages = {page.source: page.page for page in found}
        text = "# Options\n\n## The first option\n\n" + text
        result = documents.rewrite(source, document, text, pages, GITHUB, self.commit)
        return result.removeprefix("# Options\n\n## The first option\n\n")

    def problem(self, text, document="docs/options.md"):
        with self.assertRaises(Problems) as caught:
            self.rewritten(text, document)
        self.assertEqual(1, len(caught.exception.lines), caught.exception.lines)
        return caught.exception.lines[0]

    def test_a_link_to_the_supported_versions_leads_to_their_page(self):
        link = "[x](../README.md#supported-versions)"
        readme = self.repository.folder / "README.md"
        readme.write_text(readme.read_text() + "\n## Supported versions\n\nJava 17.\n")
        self.commit = self.repository.commit()
        self.assertEqual("[x](supported-versions.md)", self.rewritten(link))

    def test_each_kind_of_link(self):
        blob, tree = f"{GITHUB}/blob/{self.commit}", f"{GITHUB}/tree/{self.commit}"
        for before, after in (
            ("#the-first-option", "#the-first-option"),
            ("options.md", "options.md"),
            ("../CONTRIBUTING.md", "contributing.md"),
            ("../SECURITY.md#security", "reporting.md#security"),
            ("../README.md", "get-started.md"),
            ("../README.md#a-first-publication", "get-started.md#a-first-publication"),
            ("../README.md#license", f"{blob}/README.md#license"),
            ("../src/A.java", f"{blob}/src/A.java"),
            ("../src/A.java#L1", f"{blob}/src/A.java#L1"),
            ("../specs/plan.md#part", f"{blob}/specs/plan.md#part"),
            ("examples/", f"{tree}/docs/examples"),
            ("examples/a.yml", f"{blob}/docs/examples/a.yml"),
            ("../LICENSE", f"{blob}/LICENSE"),
            ("../../../security/advisories/new", f"{GITHUB}/security/advisories/new"),
            ("https://example.org/a#b", "https://example.org/a#b"),
            ("mailto:a@example.org", "mailto:a@example.org"),
            ("space%20name.md", "space%20name.md"),
        ):
            with self.subTest(before):
                self.assertEqual(f"See [it]({after}).", self.rewritten(f"See [it]({before})."))

    def test_a_document_in_the_main_folder(self):
        text = self.rewritten("[a](docs/options.md) [b](../../issues)", "CONTRIBUTING.md")
        self.assertEqual(f"[a](options.md) [b]({GITHUB}/issues)", text)

    def test_every_way_to_write_a_link(self):
        for before, after in (
            ("[`code` and [more]](../LICENSE)", "[`code` and [more]]({})"),
            ('[a](../LICENSE "A title")', '[a]({} "A title")'),
            ("[a](<../LICENSE>)", "[a]({})"),
            ("[a\nb](../LICENSE)", "[a\nb]({})"),
            ("[a][b]\n\n[b]: ../LICENSE", "[a][b]\n\n[b]: {}"),
        ):
            with self.subTest(before):
                expected = after.format(f"{GITHUB}/blob/{self.commit}/LICENSE")
                self.assertEqual(expected, self.rewritten(before))

    def test_nothing_inside_of_code_is_a_link(self):
        for text in ("`[a](missing.md)`", "``[a](missing.md) ` ``", "```\n[a](missing.md)\n```",
                     "- x\n\n  ```md\n  [a](missing.md)\n  ```", "~~~\n[a](missing.md)\n```\n~~~",
                     "`a\nb [a](missing.md)`"):
            with self.subTest(text):
                self.assertEqual(text, self.rewritten(text))

    def test_what_follows_code_is_still_a_link(self):
        self.assertIn(GITHUB, self.rewritten("A ` alone.\n\n[a](../LICENSE) and `b`"))
        self.assertIn(GITHUB, self.rewritten("```\nx\n```\n[a](../LICENSE)"))

    def test_a_missing_target_names_the_document_and_the_line(self):
        for target in ("missing.md", "#missing", "options.md#missing", "../SECURITY.md#missing",
                       "../README.md#missing", "../specs/plan.md#missing", "../../outside"):
            with self.subTest(target):
                problem = self.problem(f"```\nx\n```\n[a]({target})")
                self.assertTrue(problem.startswith("docs/options.md:8: "), problem)
                self.assertIn(target, problem)

    def test_all_problems_are_reported(self):
        with self.assertRaises(Problems) as caught:
            self.rewritten("[a](missing.md)\n[b](#missing)")
        self.assertEqual(2, len(caught.exception.lines))

    def test_a_picture_of_the_repository_needs_a_decision_first(self):
        self.assertIn("picture", self.problem("![a](../LICENSE)"))

    def test_fc_24_an_absolute_link_to_the_keys_stays_as_it_is(self):
        text = "[KEYS](https://github.com/example-org/example/blob/main/KEYS)"
        self.assertEqual(text, self.rewritten(text))


class Headings(unittest.TestCase):
    def test_are_named_as_on_github(self):
        text = ("# A `b` c\n## What's new?\n## What's new?\n### [Link](x.md) – end ##\n"
                "```\n# none\n```\n## a_b - c\n")
        self.assertEqual(["a-b-c", "whats-new", "whats-new-1", "link--end", "a_b---c"],
                         documents.headings(text))


if __name__ == "__main__":
    unittest.main()
