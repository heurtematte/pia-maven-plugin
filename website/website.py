"""The commands for the website, as contracts/website-commands.md of specification 004 says."""

import argparse
import dataclasses
import functools
import http.server
import os
import re
import secrets
import sys
import threading
from pathlib import Path

import accessibility
import build
import check
import documents
import licenses
import state as states
from documents import Problems, Unusable, clean

PATH = documents.PATH
PORT = 8000


def report(problems):
    """One line for each problem. It never begins with a text from others."""
    for line in problems.lines:
        print("-", clean(line, 400), file=sys.stderr)


def show(text):
    """Shows what a program from others has written."""
    on_github = os.environ.get("GITHUB_ACTIONS") == "true"
    word = secrets.token_hex(16)
    if on_github:
        print(f"::stop-commands::{word}")
    for line in text.splitlines():
        print("|", clean(line))
    if on_github:
        print(f"::{word}::")


def release(text):
    if text != "none" and not re.fullmatch(r"\d+\.\d+\.\d+", text):
        raise argparse.ArgumentTypeError("a version such as 1.0.0, or none")
    return text


def parser():
    main = argparse.ArgumentParser(prog="website.py", description="Builds and checks the website.")
    commands = main.add_subparsers(dest="command", required=True, metavar="COMMAND")

    def command(name, text, *, builds=False):
        new = commands.add_parser(name, help=text, description=text)
        if builds:
            version = new.add_mutually_exclusive_group()
            version.add_argument("--release", type=release, metavar="VERSION",
                                 help="take this release as the latest one, or none")
            version.add_argument("--rehearse-release", action="store_true",
                                 help="treat the current commit as the latest release")
        return new

    serve = command("serve", "Show the files of the working tree as a website.", builds=True)
    serve.add_argument("--without-isolation", action="store_true",
                       help="run the tool without a container, with your own rights")
    state = command("state", "Find the state that has to be published.")
    state.add_argument("--wait", type=int, default=0, metavar="MINUTES")
    command("build", "Build the website.", builds=True).add_argument("--state", type=Path)
    check = command("check", "Check finished files.")
    check.add_argument("folder", type=Path, metavar="FOLDER")
    check.add_argument("--state", type=Path)
    command("licenses", "Renew the list of everything that comes from others.")
    command("accessibility", "Check every page in a browser.").add_argument("--browser", type=Path)
    return main


def make(source, state, isolated=True):
    files, warnings = build.site(source, state, isolated=isolated)
    for warning in warnings:
        print("Warning:", clean(warning))
    return files


class Pages(http.server.SimpleHTTPRequestHandler):
    """Shows the files below the same path as GitHub Pages."""

    def translate_path(self, path):
        inside = path.startswith(PATH)
        return super().translate_path("/" + path.removeprefix(PATH) if inside else "/no/such/file")

    def send_error(self, code, message=None, explain=None):
        if code != 404:
            super().send_error(code, message, explain)
            return
        page = Path(self.directory, "404.html").read_bytes()
        self.send_response(404)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(page)))
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(page)

    def end_headers(self):
        # Otherwise the browser can show an old style after a new build.
        self.send_header("Cache-Control", "no-store")
        super().end_headers()

    def log_message(self, *_):
        pass


def server(files, port):
    try:
        return http.server.ThreadingHTTPServer(
            ("127.0.0.1", port), functools.partial(Pages, directory=str(files)))
    except OSError as error:
        raise Unusable(f"Port {port} cannot be used: {error.strerror}.") from None


def serve(options):
    isolated = not options.without_isolation
    if not isolated:
        if os.environ.get("CI"):
            raise Unusable("--without-isolation is refused on a CI platform (CI is set).")
        print("Warning: the tool runs with your rights and can read your files.", file=sys.stderr)
    if isolated:
        build.container_program()
    # The port comes before the build, which replaces the files that another `serve` may show.
    with server(build.WORK / "files", PORT) as running:
        source = documents.Source()
        state = local_state(options, source)
        make(source, state, isolated)
        print(f"{state.address} (Ctrl+C ends it)", flush=True)
        try:
            running.serve_forever()
        except KeyboardInterrupt:
            print()


def local_state(options, source):
    """The state for a build on this machine, where nothing is published."""
    found = documents.State(commit=source.commit, address=f"http://127.0.0.1:{PORT}{PATH}")
    if options.rehearse_release:
        pom = documents.pom(source)
        release = (pom.findtext("{*}version") or "").removesuffix("-SNAPSHOT")
        if not documents.VERSION.fullmatch(release):
            raise Problems("pom.xml: no version that could be released")
        return dataclasses.replace(found, release=release, release_commit=source.commit,
                                   default="release")
    if options.release == "none":
        return found
    if options.release:
        release, commit = options.release, source.tags().get(f"v{options.release}")
        if not commit:
            raise Problems(f"The tag v{release} is not in the history of this commit.")
    else:
        try:
            release, commit, _ = states.latest(source)
        except Problems as problems:
            raise Problems(*problems.lines, "--release none builds only the present documents"
                           ) from None
    first, lacks = states.default(source, commit)
    for lack in lacks:
        print(f"Warning: version {release} cannot be the first one: {clean(lack)}")
    return dataclasses.replace(found, release=release, release_commit=commit, default=first)


def find_state(options):
    """Writes the state for the other jobs. Without the file, nothing has to be published."""
    names = ("GITHUB_REPOSITORY", "GITHUB_SERVER_URL", "GITHUB_RUN_ID")
    if missing := [name for name in names if not os.environ.get(name)]:
        raise Unusable(f"state is a part of a workflow. {', '.join(missing)} is not set.")
    repository, server, run = (os.environ[name] for name in names)
    file = build.WORK / "state.json"
    file.unlink(missing_ok=True)
    try:
        found = states.find(documents.Source(commit="HEAD"), repository,
                            f"{server}/{repository}/actions/runs/{run}",
                            token=os.environ.get("GITHUB_TOKEN"), wait=options.wait)
    except states.Outdated as reason:
        print("Nothing to publish:", clean(str(reason)))
        return
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(found.text(), encoding="utf-8")
    print(found.text(), end="")


def finished_state(folder, source):
    """The state that a site on this machine names, compared with Git."""
    file = folder / "state.json"
    if not file.is_file():
        raise Unusable(f"{file} does not exist. Use the command build first.")
    found = documents.State.read(file.read_text(encoding="utf-8"), local=True)
    if found.commit != source.commit:
        raise Problems("state.json: the site was built from another commit than the present one")
    if found.release_commit not in (None, source.commit, source.tags().get(f"v{found.release}")):
        raise Problems(f"state.json: the tag v{found.release} leads to another commit")
    return found


def renew_licenses(website=build.WEBSITE):
    file = website / "third-party.json"
    known = documents.parts(file.read_text(encoding="utf-8")) if file.is_file() else ()
    parts, warnings = licenses.collect(website, build.install(website=website), known)
    file.write_text(licenses.write(parts), encoding="utf-8")
    for warning in warnings:
        print("Warning:", clean(warning))
    print(f"Written: website/{file.name}, with {len(parts)} parts")


def check_accessibility(options):
    """Looks at the files of the working tree, as a release and as the main branch."""
    program = accessibility.browser(options.browser)
    lock = (build.WEBSITE / "package-lock.json").read_text(encoding="utf-8")
    axe = build.script(build.WORK, lock, "axe-core", "package/axe.min.js").decode("utf-8")
    # These packages have to fit to the system of the browser, so no container installs them.
    packages = build.install(isolated=False, names="accessibility.txt", kind="playwright")
    # Not the folder of `serve`, which can show its files at the same time.
    files = build.WORK / "accessibility"
    files.mkdir(parents=True, exist_ok=True)
    with server(files, 0) as running:
        source = documents.Source()
        rehearsal = parser().parse_args(["build", "--rehearse-release"])
        state = dataclasses.replace(
            local_state(rehearsal, source),
            address=f"http://127.0.0.1:{running.server_port}{PATH}")
        _, warnings = build.site(source, state, name=files.name)
        for warning in warnings:
            print("Warning:", clean(warning))
        threading.Thread(target=running.serve_forever, daemon=True).start()
        problems, number = accessibility.check(files, state.address, program, axe, packages)
        running.shutdown()
    if problems:
        raise Problems(*problems)
    print(f"Opened {number} views and found nothing. A person has to do the manual part.")


def execute(options):
    if options.command == "state":
        find_state(options)
        return
    if options.command == "accessibility":
        check_accessibility(options)
        return
    if options.command == "licenses":
        renew_licenses()
        return
    if options.command == "serve":
        try:
            serve(options)
        except Unusable as error:
            if "container" in str(error):
                raise Unusable(f"{error} --without-isolation runs the tool with your own rights: "
                               "it can then read your files and use your network.") from None
            raise
        return
    given = None
    if options.state:
        if options.command == "build" and (options.release or options.rehearse_release):
            raise Unusable("--state already names the release.")
        if not options.state.is_file():
            raise Unusable(f"{options.state} does not exist.")
        given = documents.State.read(options.state.read_text(encoding="utf-8"))
    source = documents.Source(commit=given.commit if given else "HEAD")
    if options.command == "build":
        print("Built:", make(source, given or local_state(options, source)))
    elif not options.folder.is_dir():
        raise Unusable(f"{options.folder} is no folder.")
    else:
        found = given or finished_state(options.folder, source)
        for warning in check.check(options.folder, source, found,
                                   allow=build.WORK / "known-files.json"):
            print("Warning:", clean(warning))
        print("Checked:", options.folder)


def main(arguments=None):
    options = parser().parse_args(arguments)
    try:
        execute(options)
    except Problems as problems:
        report(problems)
        return 1
    except build.ToolFailed as error:
        show(error.text)
        print(error, file=sys.stderr)
        return 1
    except Unusable as error:
        print(error, file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main())
