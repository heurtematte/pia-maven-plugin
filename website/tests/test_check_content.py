"""`check` compares examples, links and the menu of finished pages with the repository."""

import html
import re
import shutil
import unittest

from support import ADDRESS, FILES, Folder, Repository, work_folder

import build
import check
from documents import Problems, Source, State

EXAMPLE = """# GitHub Actions

Set `first` and then `second`, see [the keys](https://example.org/KEYS) and
[the options](options.md#the-first-option).

```yaml
uses: example-org/action@1111111111111111111111111111111111111111
with: ${{ env.VALUE }}
```

- A list:

  ```sh
  curl https://example.org/install
    indented <b>
  ```

| A | B |
| --- | --- |
| `a` | `` `c` `` |

Another `third
part`, and [inside of the repository](../pom.xml).
"""


class Content(Folder):
    @classmethod
    def setUpClass(cls):
        work = work_folder(cls)
        repository = Repository(work / "r", FILES | {"docs/github-actions.md": EXAMPLE})
        cls.source = Source(repository.folder, "HEAD")
        cls.state = State(commit=cls.source.commit, address=ADDRESS, release="1.0.0",
                          release_commit=cls.source.commit, default="release")
        cls.built, _ = build.site(cls.source, cls.state, work=work)

    def setUp(self):
        super().setUp()
        self.site = self.folder / "site"
        shutil.copytree(self.built, self.site)

    def change(self, old, new, page="github-actions", count=1):
        file = self.site / page / "index.html" if "." not in page else self.site / page
        text = file.read_text(encoding="utf-8")
        self.assertIn(old, text)
        file.write_text(text.replace(old, new, count), encoding="utf-8")

    def problems(self):
        with self.assertRaises(Problems) as caught:
            check.check(self.site, self.source, self.state)
        return caught.exception.lines

    def assert_only(self, page, *parts):
        lines = self.problems()
        self.assertTrue(any(line.startswith(page) for line in lines), lines)
        for line in lines:
            # The search index and the site map of a version are compared with its pages.
            self.assertTrue(line.startswith(page) or re.match(
                r"[^:]+ (main/)?(search\.json|sitemap\.xml): ", line), line)
        for part in parts:
            self.assertIn(part, "\n".join(lines))

    def test_a_site_without_a_change_passes(self):
        warnings = check.check(self.site, self.source, self.state)
        # A license that only a person can name is a warning, until a person has named it.
        self.assertEqual([], [one for one in warnings if "read its text" not in one])

    def test_fc_09_a_changed_code_block(self):
        self.change("1" * 40, "2" * 40)
        self.assert_only("1.0.0, github-actions/: ", "2" * 40)

    def test_fc_09_a_changed_address_in_the_other_version(self):
        self.change("example.org/install", "example.com/install", "main/github-actions")
        self.assert_only("main branch, main/github-actions/: ", "example.com")

    def test_fc_09_a_changed_piece_of_code_in_a_sentence(self):
        self.change("<code>first</code>", "<code>frist</code>")
        self.assert_only("1.0.0, github-actions/: ", "frist")

    def test_fc_09_a_removed_an_added_and_an_exchanged_example(self):
        for old, new in (
                ("<code>second</code>", "second"),
                ("<code>second</code>", "<code>second</code> <code>more</code>"),
                ("<code>first</code> and then <code>second</code>",
                 "<code>second</code> and then <code>first</code>")):
            with self.subTest(new):
                shutil.rmtree(self.site)
                shutil.copytree(self.built, self.site)
                self.change(old, new)
                self.assert_only("1.0.0, github-actions/: ", "example")

    def test_fc_09_an_example_on_the_home_page(self):
        self.change("</article>", "<p><code>curl</code></p></article>", "index.html")
        self.assert_only("1.0.0, home page: ", "curl")

    def test_a_link_without_a_target(self):
        for old, new in (("../options/#the-first-option", "../optoins/"),
                         ("../options/#the-first-option", "../options/#the-second-option")):
            with self.subTest(new):
                shutil.rmtree(self.site)
                shutil.copytree(self.built, self.site)
                self.change(old, new)
                self.assert_only("1.0.0, github-actions/: ", new)

    def test_a_link_to_another_page_than_in_the_source(self):
        self.change("../options/#the-first-option", "../changelog/")
        self.assert_only("1.0.0, github-actions/: ", "changelog")

    def test_a_document_without_a_page(self):
        shutil.rmtree(self.site / "options")
        self.assertTrue(any("docs/options.md has no page" in line for line in self.problems()))

    def test_a_page_without_a_document(self):
        shutil.copytree(self.site / "options", self.site / "more")
        self.assert_only("1.0.0, more/: ", "no document")

    def test_a_page_without_the_menu_or_with_another_one(self):
        for page in ("github-actions", "404.html", "index.html", "main/index.html"):
            with self.subTest(page):
                shutil.rmtree(self.site)
                shutil.copytree(self.built, self.site)
                self.change("md-nav--primary", "md-nav--other", page)
                self.assertTrue(any("menu" in line for line in self.problems()))

    def test_fc_43_a_changed_link_to_another_site(self):
        self.change('href="https://example.org/KEYS"', 'href="https://example.com/KEYS"')
        self.assert_only("1.0.0, github-actions/: ", "https://example.com/KEYS")

    def test_fc_43_a_changed_link_outside_of_the_text(self):
        for address in ("https://example.com/", "//example.com/", "mailto:a@example.org"):
            with self.subTest(address):
                shutil.rmtree(self.site)
                shutil.copytree(self.built, self.site)
                self.change('href="https://www.eclipse.org/legal/privacy/"', f'href="{address}"')
                self.assert_only("1.0.0, github-actions/: ", address)

    def test_a_bar_in_a_table_has_to_look_as_on_github(self):
        # GitHub shows a|b. The tool would show the backslash, and a reader would copy it.
        self.assertEqual([("inline", "a|b")], check.codes("| `a\\|b` |\n"))
        self.assertEqual([("inline", "a\\|b")], check.codes("Text `a\\|b`.\n"))

    def test_a_text_of_a_page_is_cleaned(self):
        self.change("<code>first</code>", "<code>" + html.escape("\x1b[31m") + "\n::error::</code>")
        self.assertNotIn("\x1b", "".join(self.problems()))
        self.assertNotIn("\n", "".join(self.problems()))


if __name__ == "__main__":
    unittest.main()
