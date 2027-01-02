"""Finding the latest release: the versions on Maven Central and the tags of the main branch."""

import hashlib
import json
import unittest

from support import Folder, ROOT, Repository, Server

import documents
import state
from documents import Problems, Source, State

LIST = "/" + state.LIST


def metadata(*versions, artifact="pia-maven-plugin"):
    names = "".join(f"<version>{version}</version>" for version in versions)
    return (f"<metadata><groupId>org.eclipse.csi</groupId><artifactId>{artifact}</artifactId>"
            f"<versioning><versions>{names}</versions></versioning></metadata>")


class LatestRelease(Folder):
    def setUp(self):
        super().setUp()
        self.repository = Repository(self.folder / "r")
        self.pauses = []

    def tag(self, *names, commit="HEAD"):
        for name in names:
            self.repository.git("tag", "--annotate", "--message", name, name, commit)

    def find(self, *answer):
        self.server = Server(self, {LIST: answer} if answer else {})
        return state.latest(Source(self.repository.folder), central=self.server.address,
                            pause=self.pauses.append, timeout=1)

    def problems(self, *answer):
        with self.assertRaises(Problems) as caught:
            self.find(*answer)
        return "\n".join(caught.exception.lines)

    def test_the_highest_version_is_found_by_number_and_without_pre_releases(self):
        self.tag("v1.9.0", "v2.0.0-beta.1")
        self.repository.write({"docs/new.md": "# New\n"})
        commit = self.repository.commit()
        self.tag("v1.10.0")
        found = self.find(200, metadata("1.9.0", "1.10.0", "2.0.0-beta.1", "2.0.0-SNAPSHOT"))
        self.assertEqual(("1.10.0", commit), found[:2])
        self.assertEqual(hashlib.sha256(b"1.10.0\n1.9.0\n").hexdigest(), found[2])

    def test_an_unknown_plugin_has_no_release(self):
        empty = hashlib.sha256(b"").hexdigest()
        self.assertEqual((None, None, empty), self.find())
        self.assertEqual(1, len(self.server.asked))
        self.assertEqual((None, None, empty), self.find(200, metadata("1.0.0-beta.1")))

    def test_versions_without_any_tag_on_the_main_branch_fail(self):
        self.assertIn("1.0.0", self.problems(200, metadata("1.0.0")))

    def test_the_address_is_the_one_of_this_plugin(self):
        pom = (ROOT / "pom.xml").read_text(encoding="utf-8")
        group, artifact = state.PLUGIN
        self.assertIn(f"<groupId>{group}</groupId>\n  <artifactId>{artifact}</artifactId>", pom)
        self.assertEqual("org/eclipse/csi/pia-maven-plugin/maven-metadata.xml", state.LIST)
        self.assertEqual("https://repo1.maven.org/maven2/", state.CENTRAL)

    def test_fc_05_only_maven_central_and_the_tags_count(self):
        # Nothing else is asked, so a GitHub Release that was added or deleted changes nothing.
        self.tag("v1.0.0", "v1.1.0")
        self.assertEqual("1.0.0", self.find(200, metadata("1.0.0"))[0])
        self.assertEqual([LIST], self.server.asked)

    def test_fc_06_a_tag_outside_of_the_main_branch_is_not_taken(self):
        self.tag("v1.0.0")
        self.repository.git("checkout", "--quiet", "-b", "other")
        self.repository.write({"docs/other.md": "# Other\n"})
        self.repository.commit()
        self.tag("99.0.0", "v99.0.0")
        self.repository.git("checkout", "--quiet", "main")
        self.assertEqual(("1.0.0", self.repository.first),
                         self.find(200, metadata("1.0.0", "99.0.0"))[:2])

    def test_fc_07_an_incomplete_answer_is_never_no_release(self):
        self.tag("v1.0.0")
        good = metadata("1.0.0")
        for name, answer in {
            "an error": (500, ""), "a limit": (429, ""), "a timeout": ("silent", ""),
            "half of the list": ("broken", good), "a cut list": (200, good[:-20]),
            "an empty list": (200, metadata()), "nothing": (200, ""),
            "another plugin": (200, metadata("1.0.0", artifact="other")),
            "a declaration": (200, "<!DOCTYPE metadata>" + good),
            "too much": (200, good + " " * state.LIST_LIMIT),
            "another host": (302, "", {"Location": "http://localhost:1/"}),
        }.items():
            with self.subTest(name):
                self.pauses.clear()
                self.assertIn("Maven Central", self.problems(*answer))
                self.assertEqual(3, len(self.server.asked))
                self.assertEqual(2, len(self.pauses))

    def test_fc_20_tags_are_enough_without_any_github_release(self):
        self.tag("v0.9.0", "v1.0.0")
        self.assertEqual("1.0.0", self.find(200, metadata("0.9.0", "1.0.0"))[0])


class StateFile(Folder):
    GOOD = {"commit": "a" * 40, "release": "1.0.0", "releaseCommit": "b" * 40,
            "versions": "c" * 64, "default": "release",
            "address": "https://example.org/pia-maven-plugin/",
            "run": "https://github.com/example-org/example/actions/runs/1"}

    def test_a_state_can_be_written_and_read_again(self):
        good = State.read(json.dumps(self.GOOD))
        self.assertEqual(self.GOOD, json.loads(good.text()))
        self.assertEqual(self.GOOD.keys() - {"versions"},
                         json.loads(good.public()).keys())
        none = self.GOOD | {"release": None, "releaseCommit": None, "default": "main"}
        self.assertIsNone(State.read(json.dumps(none)).release)

    def test_every_field_has_its_rule(self):
        for wrong in ({"commit": "main"}, {"commit": "A" * 40}, {"release": "1.0.0-beta.1"},
                      {"release": None}, {"releaseCommit": None}, {"versions": "x"},
                      {"default": "other"}, {"address": "http://example.org/pia-maven-plugin/"},
                      {"address": "https://example.org/other/"}, {"more": 1},
                      {"address": "https://example.org/x/../pia-maven-plugin/"},
                      {"run": "https://example.org/"}, {"commit": 1},
                      {"release": None, "releaseCommit": None}):
            with self.subTest(wrong), self.assertRaises(Problems):
                State.read(json.dumps(self.GOOD | wrong))
        for text in ("", "[]", "{}", "null"):
            with self.subTest(text), self.assertRaises(Problems):
                State.read(text)


class Default(Folder):
    def test_fc_23_a_tag_needs_everything_that_the_site_needs(self):
        repository = Repository(self.folder / "r")
        self.assertEqual([], documents.incomplete(Source(repository.folder)))
        for name in ("CONTRIBUTING.md", "SECURITY.md", "CHANGELOG.md", "README.md",
                     "docs/options.md"):
            with self.subTest(name):
                file = repository.folder / name
                text = file.read_text()
                file.unlink()
                self.assertEqual(1, len(documents.incomplete(Source(repository.folder))))
                file.write_text(text)
        repository.write({"README.md": "# Example\n\n## A first publication\n\nText.\n"})
        self.assertIn("Before the first", documents.incomplete(Source(repository.folder))[0])


if __name__ == "__main__":
    unittest.main()
