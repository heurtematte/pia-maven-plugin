"""The command line, and how it shows texts from others."""

import contextlib
import dataclasses
import io
import os
import socket
import subprocess
import sys
import threading
import unittest
import urllib.request
from unittest import mock

from support import FILES, Folder, POM, Repository, WEBSITE

import website
from documents import Problems, Source, Unusable, clean

COMMANDS = ("serve", "state", "build", "check", "licenses", "accessibility")


def run(*arguments):
    return subprocess.run([sys.executable, WEBSITE / "website.py", *arguments],
                          capture_output=True, text=True, timeout=60)


def printed(action, *arguments):
    out, err = io.StringIO(), io.StringIO()
    with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
        action(*arguments)
    return out.getvalue() + err.getvalue()


class CommandLine(unittest.TestCase):
    def test_the_help_names_every_command(self):
        result = run("--help")
        self.assertEqual(0, result.returncode)
        for command in COMMANDS:
            self.assertIn(command, result.stdout)
            self.assertEqual(0, run(command, "--help").returncode, command)

    def test_wrong_use_ends_with_2(self):
        for arguments in ((), ("publish",), ("serve", "--unknown"), ("check",),
                          ("accessibility", "--release", "1.0.0"),
                          ("build", "--release", "1.0.0", "--rehearse-release"),
                          ("build", "--release", "../x")):
            with self.subTest(arguments):
                self.assertEqual(2, run(*arguments).returncode)

    def test_serve_builds_nothing_if_another_one_uses_the_port(self):
        # A build would replace the files that the other one shows.
        with socket.create_server(("127.0.0.1", 0)) as other:
            port = other.getsockname()[1]
            with (mock.patch.object(website, "PORT", port),
                  mock.patch.object(website.build, "container_program"),
                  mock.patch.object(website, "make") as make,
                  self.assertRaisesRegex(Unusable, f"Port {port}")):
                website.serve(website.parser().parse_args(["serve"]))
        make.assert_not_called()


class LocalState(Folder):
    def setUp(self):
        super().setUp()
        pom = POM.replace("<scm>", "<version>1.2.0-SNAPSHOT</version><scm>")
        self.repository = Repository(self.folder / "r", FILES | {"pom.xml": pom})
        self.source = Source(self.repository.folder)

    def find(self, *arguments):
        return website.local_state(website.parser().parse_args(["build", *arguments]), self.source)

    def test_without_a_release_maven_central_is_not_asked(self):
        with mock.patch.object(website.states, "latest") as latest:
            self.assertEqual((None, "main"), (self.find("--release", "none").release,
                                              self.find("--release", "none").default))
        latest.assert_not_called()

    def test_a_rehearsal_takes_the_present_commit_as_the_next_version(self):
        found = self.find("--rehearse-release")
        self.assertEqual(("1.2.0", self.source.commit, "release"),
                         (found.release, found.release_commit, found.default))

    def test_a_named_release_needs_its_tag(self):
        with self.assertRaisesRegex(Problems, "v1.0.0"):
            self.find("--release", "1.0.0")
        self.repository.git("tag", "v1.0.0")
        self.assertEqual("release", self.find("--release", "1.0.0").default)

    def test_fc_23_a_release_that_lacks_something_is_named_but_not_first(self):
        (self.repository.folder / "CHANGELOG.md").unlink()
        self.repository.commit()
        self.repository.git("tag", "v1.0.0")
        self.source = Source(self.repository.folder)
        text = printed(lambda: self.assertEqual(
            ("1.0.0", "main"), (self.find("--release", "1.0.0").release,
                                self.find("--release", "1.0.0").default)))
        self.assertIn("CHANGELOG.md is missing", text)

    def test_the_state_of_a_finished_site_is_compared_with_git(self):
        site = self.folder / "site"
        site.mkdir()
        with self.assertRaises(Unusable):
            website.finished_state(site, self.source)
        found = self.find("--rehearse-release")
        (site / "state.json").write_text(found.public())
        self.assertEqual(found, website.finished_state(site, self.source))
        for wrong in ({"commit": "a" * 40}, {"release_commit": "a" * 40}):
            (site / "state.json").write_text(dataclasses.replace(found, **wrong).public())
            with self.subTest(wrong), self.assertRaises(Problems):
                website.finished_state(site, self.source)


class Serve(Folder):
    def test_the_browser_keeps_no_old_file(self):
        (self.folder / "style.css").write_text("a {}")
        with website.server(self.folder, 0) as running:
            threading.Thread(target=running.serve_forever, daemon=True).start()
            address = f"http://127.0.0.1:{running.server_port}{website.PATH}style.css"
            with urllib.request.urlopen(address, timeout=10) as answer:
                self.assertEqual("no-store", answer.headers["Cache-Control"])
            running.shutdown()


class TextsFromOthers(unittest.TestCase):
    def test_fc_42_a_text_is_cleaned(self):
        self.assertEqual("a?b?c?d?", clean("a\nb\rc\x1bd\u202e"))
        self.assertEqual("é – ✓", clean("é – ✓"))
        long = clean("x" * 10_000)
        self.assertEqual(200, len(long))
        self.assertTrue(long.endswith("…"))

    def test_fc_42_no_problem_begins_a_line_with_a_command(self):
        text = printed(website.report, Problems("::error::x\n::set-output name=a::b", "::stop"))
        self.assertEqual(2, len(text.splitlines()))
        for line in text.splitlines():
            self.assertFalse(line.lstrip().startswith("::"), line)

    def test_fc_42_on_github_commands_are_switched_off_around_the_output_of_the_tool(self):
        with mock.patch.dict(os.environ, {"GITHUB_ACTIONS": "true"}):
            first, second = (printed(website.show, "a\n::error::x\n").splitlines()
                             for _ in range(2))
        word = first[0].removeprefix("::stop-commands::")
        self.assertRegex(word, r"^[0-9a-f]{32}$")
        self.assertEqual(f"::{word}::", first[-1])
        self.assertEqual(["| a", "| ::error::x"], first[1:-1])
        self.assertNotEqual(first[0], second[0])

    def test_fc_42_elsewhere_the_output_is_only_cleaned(self):
        with mock.patch.dict(os.environ):
            os.environ.pop("GITHUB_ACTIONS", None)
            self.assertEqual("| a?[31m\n", printed(website.show, "a\x1b[31m"))


if __name__ == "__main__":
    unittest.main()
