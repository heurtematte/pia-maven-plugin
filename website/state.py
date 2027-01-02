"""Finds the state of the site: what a build shows and what a run publishes."""

import hashlib
import json
import time
import xml.etree.ElementTree

import documents
import network
from documents import ADDRESS, COMMIT, VERSION, Problems, State, clean

CENTRAL = "https://repo1.maven.org/maven2/"
PLUGIN = ("org.eclipse.csi", "pia-maven-plugin")
LIST = f"{PLUGIN[0].replace('.', '/')}/{PLUGIN[1]}/maven-metadata.xml"
LIST_LIMIT = 1_000_000
ATTEMPTS = 3
PAUSE = 5
API = "https://api.github.com/"
ANSWER_LIMIT = 1_000_000
ENVIRONMENT = "github-pages"
BRANCH = "main"


class Outdated(Exception):
    """A newer run publishes the site. This one ends, but it has not failed."""


def published(central, pause, timeout):
    """All versions of the plugin on Maven Central. An error never counts as an empty list."""
    problem = None
    for attempt in range(ATTEMPTS):
        if attempt:
            pause(PAUSE)
        try:
            return parse(network.get("Maven Central", central + LIST, central, LIST_LIMIT, timeout))
        except network.NotFound:
            return []
        except Problems as error:
            problem = error
    raise problem


def parse(data):
    if b"<!" in data:
        raise Problems("Maven Central: the list of versions contains a declaration")
    try:
        root = xml.etree.ElementTree.fromstring(data)
    except xml.etree.ElementTree.ParseError as error:
        raise Problems(f"Maven Central: the list of versions cannot be read: {error}") from None
    if (root.findtext("groupId"), root.findtext("artifactId")) != PLUGIN:
        raise Problems("Maven Central: the list of versions belongs to another plugin")
    found = [entry.text or "" for entry in root.iterfind("versioning/versions/version")]
    if not found:
        raise Problems("Maven Central: the list of versions is empty")
    return found


def number(version):
    """No release is lower than every release."""
    return [int(part) for part in version.split(".")] if version else []


def latest(source, central=CENTRAL, pause=time.sleep, timeout=30):
    """The latest release, its commit, and the checksum of all versions without a pre-release."""
    found = sorted({name for name in published(central, pause, timeout)
                    if VERSION.fullmatch(name)})
    checksum = hashlib.sha256("".join(f"{name}\n" for name in found).encode()).hexdigest()
    if not found:
        return None, None, checksum
    tags = source.tags()
    known = [name for name in found if f"v{name}" in tags]
    if not known:
        raise Problems("Maven Central has the versions " + ", ".join(found)
                       + ", but none of their tags is on the main branch")
    release = max(known, key=number)
    return release, tags[f"v{release}"], checksum


def default(source, release_commit):
    """Which version the site shows first, and what the release lacks for it."""
    if not release_commit:
        return "main", []
    lacks = documents.incomplete(source.at(release_commit))
    return "main" if lacks else "release", lacks


class GitHub:
    """Questions to the interface of GitHub. Only these requests have the token."""

    def __init__(self, repository, token, api, timeout):
        self.start, self.api, self.timeout = f"{api}repos/{repository}/", api, timeout
        self.headers = {"Accept": "application/vnd.github+json"}
        if token:
            self.headers["Authorization"] = f"Bearer {token}"

    def ask(self, path, *names):
        """The value under these names, or nothing if the answer does not have it."""
        name = f"GitHub, {path}"
        data = network.get(name, self.start + path, self.api, ANSWER_LIMIT, self.timeout,
                           self.headers)
        try:
            found = json.loads(data)
        except ValueError:
            raise Problems(f"{name}: the answer cannot be read") from None
        if not isinstance(found, dict):
            raise Problems(f"{name}: the answer has another form")
        for key in names:
            found = found.get(key) if isinstance(found, dict) else None
        return found

    def has_release(self, version):
        try:
            self.ask(f"releases/tags/v{version}")
        except network.NotFound:
            return False
        return True


def check_environment(github):
    """Only the main branch can publish, and nobody can bypass this (SEC-005)."""
    path = f"environments/{ENVIRONMENT}"
    try:
        settings = github.ask(path)
    except network.NotFound:
        raise Problems(f"The environment {ENVIRONMENT} does not exist, or this run cannot "
                       "read it. docs/maintaining.md contains its settings.") from None
    if settings.get("can_admins_bypass") is not False:
        raise Problems(f"The environment {ENVIRONMENT} has to switch off 'Allow administrators to "
                       "bypass configured protection rules'.")
    policy = settings.get("deployment_branch_policy")
    accepted = None
    if isinstance(policy, dict) and policy.get("custom_branch_policies") is True:
        rules = github.ask(f"{path}/deployment-branch-policies?per_page=100", "branch_policies")
        if isinstance(rules, list) and all(isinstance(rule, dict) for rule in rules):
            accepted = [(rule.get("type"), rule.get("name")) for rule in rules]
    if accepted != [("branch", BRANCH)]:
        raise Problems(f"The environment {ENVIRONMENT} has to use 'Selected branches and tags' "
                       f"with the branch {BRANCH} and nothing else.")


def check_commit(github, commit):
    newest = github.ask(f"git/ref/heads/{BRANCH}", "object", "sha")
    if not isinstance(newest, str) or not COMMIT.fullmatch(newest):
        raise Problems(f"GitHub does not name the newest commit of {BRANCH}")
    if newest != commit:
        raise Outdated(f"The branch {BRANCH} has the newer commit {newest}. Its own run publishes "
                       "the site.")


def address_of_site(github):
    """Both addresses of the specification have the same path, so nothing changes with a move."""
    found = github.ask("pages", "html_url")
    address = found.rstrip("/") + "/" if isinstance(found, str) else ""
    if not ADDRESS.fullmatch(address):
        raise Problems("GitHub names another address for the site than https://.../pia-maven-plugin/"
                       f": {clean(str(found))}. 'Enforce HTTPS' has to be on.")
    return address


def awaited(source, github, release):
    """Versions that the release workflow has recorded, and that are higher than the latest one.

    Their tag alone says nothing: a rehearsal and a refused release leave one behind.
    """
    versions = [tag.removeprefix("v") for tag in source.tags() if tag.startswith("v")]
    return [version for version in versions
            if VERSION.fullmatch(version) and number(version) > number(release)
            and github.has_release(version)]


def present(address, reach, timeout):
    """What the site says about itself, or nothing if there is no site yet.

    Whoever changes the fields of `State` has to read the old form here for one more time.
    """
    def get(name):
        return network.get(f"The present site, {name or 'home page'}", reach(address + name),
                           reach(address), ANSWER_LIMIT, timeout)

    try:
        text = get("state.json")
    except network.NotFound:
        try:
            get("")
        except network.NotFound:
            return None
        raise Problems("The present site has a home page, but no state.json") from None
    try:
        return State.read(text.decode("utf-8"), local=True)
    except (Problems, UnicodeDecodeError) as error:
        raise Problems(f"The present site, state.json: {error}") from None


def check_present(shown, release, commit):
    """The site never goes back (FC-19), and no tag has moved (FC-40)."""
    if not shown or not shown.release:
        return
    if number(release) < number(shown.release):
        raise Problems(f"The site shows version {shown.release}, but the latest release that was "
                       f"found is {release or 'no release'}.")
    if release == shown.release and commit != shown.release_commit:
        raise Problems(f"The tag v{release} leads to {commit}, but the site was built from "
                       f"{shown.release_commit}. Somebody has moved the tag. docs/release.md says "
                       "how to put it back.")


def find(source, repository, run, *, token=None, wait=0, api=API, central=CENTRAL,
         pause=time.sleep, timeout=30, reach=lambda address: address):
    """The state that has to be published. `reach` is only for the tests."""
    github = GitHub(repository, token, api, timeout)
    check_environment(github)
    check_commit(github, source.commit)
    for minute in range(wait + 1):
        release, commit, versions = latest(source, central, pause, timeout)
        missing = awaited(source, github, release) if wait else []
        if not missing:
            break
        if minute == wait:
            raise Problems(f"Maven Central does not show version {', '.join(missing)} after {wait} "
                           "minutes. Repeat this run later.")
        pause(60)
    address = address_of_site(github)
    check_present(present(address, reach, timeout), release, commit)
    first, lacks = default(source, commit)
    for lack in lacks:
        print(f"Warning: version {release} cannot be the first one: {clean(lack)}")
    return State(commit=source.commit, release=release, release_commit=commit, versions=versions,
                 default=first, address=address, run=run)
