"""The command `state`, with local servers in place of GitHub, Maven Central and the site."""

import contextlib
import io
import json
import os
import unittest
from unittest import mock

from support import Folder, Repository, Server
from test_release import LIST, metadata

import state
import website
from build import WORK
from documents import Problems, Source, State, Unusable

NAME = "example-org/example"
API = f"/repos/{NAME}/"
ENVIRONMENT = API + "environments/github-pages"
BRANCHES = ENVIRONMENT + "/deployment-branch-policies?per_page=100"
NEWEST = API + "git/ref/heads/main"
PAGES = API + "pages"
TOKEN = "invented-token"
SITE = "/pia-maven-plugin/"
ADDRESS = "https://example-org.github.io/pia-maven-plugin/"
RUN = f"https://github.com/{NAME}/actions/runs/7"


class StateOfTheSite(Folder):
    def setUp(self):
        super().setUp()
        self.repository = Repository(self.folder / "r")
        self.commit = self.repository.first
        self.pauses = []
        self.github = {
            ENVIRONMENT: (200, json.dumps({
                "can_admins_bypass": False,
                "deployment_branch_policy": {"protected_branches": False,
                                             "custom_branch_policies": True}})),
            BRANCHES: (200, json.dumps({
                "total_count": 1, "branch_policies": [{"name": "main", "type": "branch"}]})),
            PAGES: (200, json.dumps({"html_url": ADDRESS})),
        }
        self.central = {}
        self.site = {}
        self.newest(self.commit)

    def newest(self, commit):
        self.github[NEWEST] = (200, json.dumps({"object": {"type": "commit", "sha": commit}}))

    def change(self, file="docs/new.md"):
        self.repository.write({file: "# New\n"})
        self.commit = self.repository.commit()
        self.newest(self.commit)
        return self.commit

    def tag(self, version, commit="HEAD", release=False):
        self.repository.git("tag", "--annotate", "--force", "--message", "x", f"v{version}", commit)
        if release:
            self.github[f"{API}releases/tags/v{version}"] = (200, json.dumps({"draft": False}))

    def publish(self, *versions):
        self.central[LIST] = (200, metadata(*versions))

    def shows(self, release=None, commit=None):
        """What the present site says about itself."""
        shown = State(commit="d" * 40, address=ADDRESS, release=release, release_commit=commit,
                      run=RUN)
        self.site = {SITE: (200, "home"), SITE + "state.json": (200, shown.public())}

    def find(self, wait=0, pause=None, run=RUN):
        self.servers = [Server(self, answers)
                        for answers in (self.github, self.central, self.site)]
        api, central, site = (server.address for server in self.servers)
        return state.find(
            Source(self.repository.folder), NAME, run, token=TOKEN, wait=wait, api=api,
            central=central, pause=pause or self.pauses.append, timeout=1,
            reach=lambda address: address.replace("https://example-org.github.io/", site))

    def problems(self, **options):
        with self.assertRaises(Problems) as caught:
            self.find(**options)
        return "\n".join(caught.exception.lines)


class Found(StateOfTheSite):
    def test_the_first_publication_without_any_release(self):
        found = self.find()
        self.assertEqual((self.commit, None, "main", ADDRESS, RUN),
                         (found.commit, found.release, found.default, found.address, found.run))
        self.assertEqual(found, State.read(found.text()))

    def test_fc_03_a_repeated_run_finds_the_same_state(self):
        self.tag("1.0.0", release=True)
        self.publish("1.0.0")
        first = self.find(wait=20)
        self.shows("1.0.0", self.commit)
        again = self.find(wait=20, run=RUN + "1")
        self.assertEqual("1.0.0", first.release)
        self.assertEqual({"run"}, {
            name for name in vars(first) if getattr(first, name) != getattr(again, name)})
        self.assertEqual([], self.pauses)

    def test_a_release_after_the_one_on_the_site_is_taken(self):
        self.tag("1.9.0")
        old = self.commit
        self.change()
        self.tag("1.10.0")
        self.publish("1.9.0", "1.10.0")
        self.shows("1.9.0", old)
        self.assertEqual(("1.10.0", self.commit),
                         (self.find().release, self.find().release_commit))

    def test_a_newer_commit_ends_the_run_without_a_failure(self):
        old = self.commit
        new = self.change()
        self.repository.git("checkout", "--quiet", old)
        with self.assertRaises(state.Outdated) as caught:
            self.find()
        self.assertIn(new, str(caught.exception))
        self.assertEqual([], self.servers[1].asked + self.servers[2].asked)

    def test_the_token_goes_only_to_github(self):
        self.tag("1.0.0", release=True)
        self.publish("1.0.0")
        self.shows("1.0.0", self.commit)
        self.find(wait=1)
        github, central, site = self.servers
        self.assertEqual({f"Bearer {TOKEN}"}, set(github.logins))
        self.assertEqual({None}, set(central.logins + site.logins))
        self.assertTrue(central.logins and site.logins)
        self.assertEqual("https://api.github.com/", state.API)


class Waiting(StateOfTheSite):
    def setUp(self):
        super().setUp()
        self.tag("1.0.0", release=True)
        self.publish("1.0.0")
        self.old = self.commit
        self.change()

    def test_fc_04_a_release_that_has_not_happened_is_not_awaited(self):
        # A rehearsal and a failure leave a tag without a GitHub Release. A test version does not
        # count.
        self.tag("1.1.0")
        self.tag("1.1.0-beta.1", release=True)
        found = self.find(wait=20)
        self.assertEqual(("1.0.0", self.old), (found.release, found.release_commit))
        self.assertEqual([], self.pauses)

    def test_fc_08_a_version_appears_while_the_run_waits(self):
        self.tag("1.1.0", release=True)

        def pause(seconds):
            self.pauses.append(seconds)
            if len(self.pauses) == 2:
                self.publish("1.0.0", "1.1.0")
                self.servers[1].answers.update(self.central)

        self.assertEqual("1.1.0", self.find(wait=20, pause=pause).release)
        self.assertEqual([60, 60], self.pauses)

    def test_fc_08_a_version_never_appears(self):
        self.tag("1.1.0", release=True)
        text = self.problems(wait=20)
        self.assertIn("1.1.0", text)
        self.assertIn("20 minutes", text)
        self.assertEqual([60] * 20, self.pauses)

    def test_the_first_release_is_awaited_too(self):
        self.central.clear()
        self.assertIn("1.0.0", self.problems(wait=1))

    def test_a_change_of_the_main_branch_does_not_wait(self):
        self.tag("1.1.0", release=True)
        self.assertEqual("1.0.0", self.find().release)
        self.assertEqual([], self.pauses)

    def test_an_unclear_answer_about_a_release_fails(self):
        self.tag("1.1.0")
        self.github[f"{API}releases/tags/v1.1.0"] = (500, "")
        self.assertIn("GitHub", self.problems(wait=20))


class PresentSite(StateOfTheSite):
    def setUp(self):
        super().setUp()
        self.tag("1.0.0")
        self.publish("1.0.0")

    def test_fc_19_a_lower_release_fails(self):
        self.shows("1.1.0", "b" * 40)
        text = self.problems()
        self.assertIn("1.1.0", text)
        self.assertIn("1.0.0", text)

    def test_fc_19_no_release_fails_if_the_site_has_one(self):
        self.central.clear()
        self.shows("1.1.0", "b" * 40)
        text = self.problems()
        self.assertIn("1.1.0", text)
        self.assertIn("no release", text)

    def test_fc_40_a_moved_tag_fails(self):
        self.shows("1.0.0", "b" * 40)
        text = self.problems()
        self.assertIn("b" * 40, text)
        self.assertIn(self.commit, text)
        self.assertIn("docs/release.md", text)

    def test_only_two_missing_pages_mean_that_there_is_no_site(self):
        self.assertEqual("1.0.0", self.find().release)
        self.site = {SITE: (200, "home")}
        self.assertIn("state.json", self.problems())
        for status in (500, 403, "silent", "broken"):
            for answers in ({SITE + "state.json": (status, "x")}, {SITE: (status, "x")}):
                with self.subTest(status=status, answers=answers):
                    self.site = answers
                    self.assertIn("The present site", self.problems())

    def test_an_unreadable_state_fails(self):
        for text in ("", "{}", "<html>", "null", json.dumps({"release": None})):
            with self.subTest(text):
                self.site = {SITE: (200, "x"), SITE + "state.json": (200, text)}
                self.assertIn("The present site", self.problems())

    def test_the_site_may_not_lead_to_another_host(self):
        self.site = {SITE + "state.json": (302, "", {"Location": "http://localhost:1/"})}
        self.assertIn("another host", self.problems())


class Settings(StateOfTheSite):
    """FC-38: nothing else is asked as long as the environment is not protected."""

    def refused(self, *words, **answers):
        for path, answer in {"settings": ENVIRONMENT, "branches": BRANCHES}.items():
            if path in answers:
                self.github[answer] = answers[path]
        text = self.problems()
        for word in ("github-pages", *words):
            self.assertIn(word, text)
        self.assertNotIn(NEWEST, self.servers[0].asked)
        self.assertEqual([], self.servers[1].asked + self.servers[2].asked)

    def branches(self, *names, kind="branch"):
        found = [{"name": name, "type": kind} for name in names]
        return 200, json.dumps({"total_count": len(found), "branch_policies": found})

    def settings(self, bypass=False, policy=None):
        return 200, json.dumps({"can_admins_bypass": bypass, "deployment_branch_policy": policy})

    def test_another_branch_or_a_tag(self):
        for answer in (self.branches("main", "dev"), self.branches("dev"), self.branches("*"),
                       self.branches(), self.branches("main", kind="tag")):
            with self.subTest(answer):
                self.refused("Selected branches and tags", branches=answer)

    def test_every_branch_or_every_protected_branch(self):
        for policy in (None, {"protected_branches": True, "custom_branch_policies": False}):
            with self.subTest(policy):
                self.refused("Selected branches and tags", settings=self.settings(policy=policy))

    def test_administrators_who_can_bypass_the_rule(self):
        policy = {"protected_branches": False, "custom_branch_policies": True}
        self.refused("bypass", settings=self.settings(True, policy))
        self.refused("bypass", settings=self.settings(None, policy))

    def test_no_environment_and_no_answer(self):
        self.refused("does not exist", settings=(404, "{}"))
        for answer in ((500, ""), (403, "{}"), ("silent", ""), (200, "no json"), (200, "[]"),
                       (200, "{}")):
            with self.subTest(answer):
                self.refused(settings=answer)
        self.setUp()
        for answer in ((500, ""), (200, "no json"), (200, "[]"), (200, "{}"), (404, "")):
            with self.subTest(answer):
                self.refused(branches=answer)


class Answers(StateOfTheSite):
    def test_an_unusable_answer_of_github_fails(self):
        for path in (NEWEST, PAGES):
            good = self.github[path]
            for answer in ((500, ""), (404, ""), (200, "x"), (200, "[]"), (200, "{}"),
                           (200, '{"object": null, "html_url": null}'),
                           (200, '{"object": {"sha": "main"}, "html_url": "x"}')):
                with self.subTest(path=path, answer=answer):
                    self.github[path] = answer
                    self.assertIn("GitHub", self.problems())
            self.github[path] = good

    def test_no_message_contains_the_token(self):
        for path in (ENVIRONMENT, BRANCHES, NEWEST, PAGES):
            with self.subTest(path):
                good, self.github[path] = self.github[path], (401, TOKEN)
                self.assertNotIn(TOKEN, self.problems())
                self.github[path] = good


class Command(Folder):
    """What the workflow sees: an exit code, a file, and a message that says why there is none."""

    VARIABLES = {"GITHUB_REPOSITORY": NAME, "GITHUB_SERVER_URL": "https://github.com",
                 "GITHUB_RUN_ID": "7", "GITHUB_TOKEN": TOKEN}

    def run_command(self, answer, variables=None):
        output = io.StringIO()
        variables = self.VARIABLES if variables is None else variables
        clean = {name: value for name, value in os.environ.items()
                 if not name.startswith("GITHUB_")}
        with mock.patch.dict(os.environ, clean | variables, clear=True), \
                mock.patch.object(state, "find", side_effect=[answer]) as find, \
                mock.patch.object(website.build, "WORK", self.folder), \
                contextlib.redirect_stdout(output), contextlib.redirect_stderr(output):
            code = website.main(["state", "--wait", "20"])
        self.assertNotIn(TOKEN, output.getvalue())
        self.asked = find.call_args
        return code, output.getvalue()

    def test_the_state_is_written(self):
        good = State(commit="a" * 40, address=ADDRESS, versions="c" * 64, run=RUN)
        self.assertEqual(0, self.run_command(good)[0])
        self.assertEqual(good.text(), (self.folder / "state.json").read_text())
        self.assertEqual((NAME, RUN), self.asked.args[1:])
        self.assertEqual({"token": TOKEN, "wait": 20}, self.asked.kwargs)
        self.assertEqual("target", WORK.parent.name)

    def test_an_outdated_run_leaves_no_file_and_does_not_fail(self):
        (self.folder / "state.json").write_text("of an earlier run")
        code, output = self.run_command(state.Outdated("a newer commit"))
        self.assertEqual(0, code)
        self.assertIn("a newer commit", output)
        self.assertFalse((self.folder / "state.json").exists())

    def test_a_failure_leaves_no_file(self):
        (self.folder / "state.json").write_text("of an earlier run")
        self.assertEqual(1, self.run_command(Problems("x"))[0])
        self.assertFalse((self.folder / "state.json").exists())

    def test_outside_of_a_workflow_it_says_what_is_missing(self):
        code, output = self.run_command(Unusable("x"), {})
        self.assertEqual(2, code)
        self.assertIn("GITHUB_REPOSITORY", output)


if __name__ == "__main__":
    unittest.main()
