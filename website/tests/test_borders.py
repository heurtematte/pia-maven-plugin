"""The borders between the units, as plan.md of specification 004 names them."""

import ast
import sys
import unittest

from support import WEBSITE

MAY_USE = {
    "website": {"state", "network", "documents", "build", "check", "licenses", "accessibility"},
    "state": {"documents", "network"},
    "documents": set(),
    "network": {"documents"},
    "build": {"documents", "network"},
    "check": {"documents"},
    "licenses": {"documents", "network"},
    "accessibility": {"documents", "playwright"},
}


def imports(text):
    """The first part of the name of each module, also inside of a function."""
    for node in ast.walk(ast.parse(text)):
        if isinstance(node, ast.Import):
            yield from (name.name.split(".")[0] for name in node.names)
        elif isinstance(node, ast.ImportFrom):
            yield "." if node.level else node.module.split(".")[0]


class Borders(unittest.TestCase):
    def test_each_unit_uses_only_what_it_may(self):
        files = sorted(WEBSITE.glob("*.py"))
        self.assertIn("documents", [file.stem for file in files])
        for file in files:
            with self.subTest(file.name):
                used = set(imports(file.read_text(encoding="utf-8")))
                # Only these two look up a module by its name at run time. Nobody needs them here.
                self.assertFalse(used & {"importlib", "runpy"})
                self.assertEqual(set(), used - sys.stdlib_module_names - MAY_USE[file.stem])

    def test_finds_every_kind_of_import(self):
        text = "import a.b, c\nfrom d.e import f\ndef g():\n    import h\nfrom . import i\n"
        self.assertEqual({"a", "c", "d", "h", "."}, set(imports(text)))


if __name__ == "__main__":
    unittest.main()
