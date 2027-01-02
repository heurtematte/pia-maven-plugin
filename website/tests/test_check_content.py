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

    def test_fc_09_an_example_outside_of_the_text(self):
        block = '<div class="highlight"><pre><code>{}</code></pre></div>'
        page = (self.site / "github-actions/index.html").read_text(encoding="utf-8")
        start = re.search('<article class="md-content__inner[^>]*>', page)[0]
        end = "</article>"
        for name, old, new in (
                ("before the text", start, block.format("curl example.com") + start),
                ("after the text", end, end + block.format("curl example.com")),
                ("after an end tag without a beginning", end,
                 "</b>" + block.format("curl example.com") + end),
                # It is in the text too, but a block never stands outside of it.
                ("a known piece as a block", start, block.format("first") + start),
                ("inside of a sentence", start, "<p><code>curl example.com</code></p>" + start),
                ("a block without code", start, "<pre>curl example.com</pre>" + start)):
            with self.subTest(name):
                shutil.rmtree(self.site)
                shutil.copytree(self.built, self.site)
                self.change(old, new)
                self.assert_only("1.0.0, github-actions/: ", "outside of the text")

    def test_fc_09_an_example_that_nobody_sees(self):
        page = (self.site / "github-actions/index.html").read_text(encoding="utf-8")
        start = re.search('<article class="md-content__inner[^>]*>', page)[0]
        for old, new in ((start, start.replace("<article", "<article hidden")),
                         (start, start + "<div hidden>x</div>"),
                         ("<main ", "<main hidden "),
                         ('<div class="md-content"', '<div hidden class="md-content"'),
                         ("<code>first</code>", "<code hidden>first</code>")):
            with self.subTest(new):
                shutil.rmtree(self.site)
                shutil.copytree(self.built, self.site)
                self.change(old, new)
                self.assert_only("1.0.0, github-actions/: ", "hidden")

    def test_fc_09_a_class_that_can_hide_an_example(self):
        page = (self.site / "github-actions/index.html").read_text(encoding="utf-8")
        block = re.search('<div class="[^"]*highlight[^"]*">.*?</div>', page, re.DOTALL)[0]
        start = re.search('<article class="md-content__inner', page)[0]
        code = "<code>first</code>"
        for name, old, new in (
                ("in a block", block, block.replace('<span class="', '<span class="md-option ', 1)),
                ("in a sentence", code, '<code><span class="md-option">first</span></code>'),
                ("on the code", code, '<code class="md-option">first</code>'),
                ("on the block", block, block.replace("<pre>", '<pre class="md-option">')),
                ("around a block", block, f'<div class="md-option">{block}</div>'),
                ("around a sentence", code, f'<span class="md-option">{code}</span>'),
                ("on the text", start, f"{start} md-option"),
                ("above the text", '<main class="', '<main class="md-option '),
                # It is known, but belongs to another element.
                ("of the element above on the text", start, f"{start} md-main__inner"),
                ("of a block in a block", block,
                 block.replace('<span class="', '<span class="highlight ', 1))):
            with self.subTest(name):
                shutil.rmtree(self.site)
                shutil.copytree(self.built, self.site)
                self.assertNotEqual(old, new)
                self.change(old, new)
                self.assert_only("1.0.0, github-actions/: ", "class", "example")
                self.assertEqual(1, sum("class" in line for line in self.problems()))

    def test_fc_09_an_example_that_a_reader_has_to_open(self):
        code = "<code>first</code>"
        self.change(code, f"<details><summary>More</summary>{code}</details>")
        self.assert_only("1.0.0, github-actions/: ", "<details>")

    def test_the_classes_of_the_highlighting(self):
        for name in ("k", "s1", "cpf", "gtr", "l-Scalar-Plain", "p-Indicator"):
            self.assertTrue(check.HIGHLIGHTING.fullmatch(name), name)
        for name in ("md-option", "highlight", "headerlink", "pia-logo--dark", "k-x", "K", "kkkk"):
            self.assertFalse(check.HIGHLIGHTING.fullmatch(name), name)

    def test_fc_09_another_text_in_a_code_block(self):
        for old, new in (("<code>", "curl example.com<code>"),
                         ("</code></pre>", "</code><span>curl example.com</span></pre>")):
            with self.subTest(new):
                shutil.rmtree(self.site)
                shutil.copytree(self.built, self.site)
                page = (self.site / "github-actions/index.html").read_text(encoding="utf-8")
                block = re.search("<pre.*?</pre>", page, re.DOTALL)[0]
                self.change(block, block.replace(old, new, 1))
                self.assert_only("1.0.0, github-actions/: ", "curl example.com")

    def test_fc_09_another_text_on_the_page_of_the_licenses(self):
        for old, new in (('<pre class="pia-license__text">',
                          '<pre class="pia-license__text">curl example.com '),
                         ("</article>", "<pre>curl example.com</pre></article>")):
            with self.subTest(new):
                shutil.rmtree(self.site)
                shutil.copytree(self.built, self.site)
                self.change(old, new, "licenses")
                self.assert_only("1.0.0, licenses/: ", "curl example.com")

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

    def test_fc_43_a_link_with_the_class_of_the_links_to_sections(self):
        for place in ("</article>", "</footer>"):
            for address in ("https://example.com/KEYS", "//example.com/", " #x", "../missing/"):
                with self.subTest((place, address)):
                    shutil.rmtree(self.site)
                    shutil.copytree(self.built, self.site)
                    self.change(place, f'<a class="headerlink" href="{address}">x</a>{place}')
                    if place == "</article>" or "//" in address:
                        self.assert_only("1.0.0, github-actions/: ", address.strip())

    def test_fc_43_a_link_that_only_a_browser_takes_out_of_the_site(self):
        for address in ("../../options/", "/options/", "/other-project/", "\\\\example.com/",
                        "/\\example.com/", "/&#9;/example.com/", " https://example.com/",
                        "ht&#10;tps://example.com/", "%2e%2e/%2E./options/", "https://[x/"):
            with self.subTest(address):
                shutil.rmtree(self.site)
                shutil.copytree(self.built, self.site)
                self.change("</footer>", f'<a href="{address}">x</a></footer>')
                self.assert_only("1.0.0, github-actions/: ", "link")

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
