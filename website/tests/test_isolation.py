"""What the tool can reach, and what happens with its output. Needs Docker or Podman."""

import json
import os
import shutil
import subprocess
import sys
import unittest
from pathlib import Path
from unittest import mock

from support import Folder, Server, WEBSITE

import build
from documents import Problems, Unusable

# Takes the place of the tool. Each line of its answer is one attempt.
# Everybody can write to /var/tmp, unless the whole system is read-only.
PROBE = """
import glob, json, os, pathlib, socket, sys
given = json.loads(pathlib.Path("/input/given.json").read_text())
def attempt(action):
    try:
        action()
        return "possible"
    except OSError as error:
        return "refused"
def connect(host):
    socket.create_connection((host, given["port"]), 3).close()
status = dict(line.split(":\\t", 1) for line in open("/proc/self/status").read().splitlines())
result = {
    "connect": [attempt(lambda: connect(host)) for host in given["hosts"]],
    "interfaces": [name for _, name in socket.if_nameindex()],
    "processes": len(glob.glob("/proc/[0-9]*")),
    "first process": pathlib.Path("/proc/1/environ").read_text(),
    "memory": attempt(lambda: open("/dev/mem", "rb")),
    "marker": attempt(lambda: open(given["marker"])),
    "container program": attempt(lambda: os.stat("/var/run/docker.sock")),
    "write": [attempt(lambda: open(folder + "/x", "w"))
              for folder in ("/var/tmp", "/input", "/packages")],
    "root": attempt(lambda: os.setuid(0)),
    "user": os.getuid(),
    "rights": [int(status["CapEff"], 16), int(status["CapBnd"], 16), status["NoNewPrivs"]],
    "environment": dict(os.environ),
}
pathlib.Path("/input/site/result.json").write_text(json.dumps(result))
"""


class Isolation(Folder):
    def setUp(self):
        super().setUp()
        for name in ("input", "packages", "output"):
            (self.folder / name).mkdir()

    def run_program(self, text, given=None):
        (self.folder / "input/probe.py").write_text(text)
        (self.folder / "input/given.json").write_text(json.dumps(given))
        return build.run_isolated(self.folder / "input", self.folder / "packages",
                                  self.folder / "output", ["python", "/input/probe.py"])

    def test_fc_32_the_tool_reaches_nothing_outside(self):
        marker = self.folder / "marker"
        marker.write_text("invented")
        server = Server(self, {"/": (200, "")})
        given = {"port": server.port, "marker": str(marker),
                 "hosts": ["127.0.0.1", "172.17.0.1", "host.docker.internal"]}
        with mock.patch.dict(os.environ, {"EXAMPLE_TOKEN": "invented-token"}):
            code, text = self.run_program(PROBE, given)
        self.assertEqual(0, code, text)
        result = json.loads((self.folder / "output/result.json").read_text())
        self.assertEqual(["refused"] * 3, result["connect"])
        self.assertEqual([], server.asked)
        self.assertEqual(["lo"], result["interfaces"])
        self.assertLess(result["processes"], 5)
        for name in ("memory", "marker", "container program", "root"):
            self.assertEqual("refused", result[name], name)
        self.assertEqual(["refused"] * 3, result["write"])
        self.assertNotEqual(0, result["user"])
        self.assertEqual([0, 0, "1"], result["rights"])
        self.assertEqual({"HOME", "LANG", "PATH", "PYTHONPATH"},
                         set(result["environment"]) - {"LC_CTYPE", "PWD", "SHLVL", "_"})
        self.assertNotIn("invented-token", result["first process"])

    def test_fc_45_a_link_in_the_output_is_refused_before_anything_reads_it(self):
        secret = self.folder / "secret.txt"
        secret.write_text("invented-secret")
        code, text = self.run_program(f"""
import os
os.chdir("/input/site")
open("page.html", "w").close()
os.symlink({str(secret)!r}, "a.txt")
os.symlink("/proc/self/environ", "b.txt")
os.symlink({str(self.folder)!r}, "c")
os.mkdir("d")
os.mkfifo("d/e")
""")
        self.assertEqual(0, code, text)
        with mock.patch("builtins.open", side_effect=AssertionError("a file was read")):
            with self.assertRaises(Problems) as caught:
                build.refuse_links(self.folder / "output")
        lines = caught.exception.lines
        self.assertEqual(["a.txt", "b.txt", "c", "d/e"], [line.split(":")[0] for line in lines])

    def test_an_output_of_files_and_folders_passes(self):
        (self.folder / "output/a").mkdir()
        (self.folder / "output/a/b.html").write_text("text")
        build.refuse_links(self.folder / "output")

    def test_the_build_looks_at_the_output_before_it_copies_it(self):
        def tool(_, __, output):
            os.symlink("/etc/hostname", output / "x.txt")
            return 0, ""

        target = self.folder / "files"
        with self.assertRaises(Problems):
            build.run_tool(self.folder / "input", self.folder / "packages", target, tool)
        self.assertFalse(target.exists())

    def test_a_failure_of_the_tool_fails_the_build_and_keeps_its_text(self):
        def tool(_, __, output):
            (output / "index.html").write_text("half")
            return 3, "::error::something"

        target = self.folder / "files"
        with self.assertRaises(build.ToolFailed) as caught:
            build.run_tool(self.folder / "input", self.folder / "packages", target, tool)
        self.assertEqual("::error::something", caught.exception.text)
        self.assertFalse(target.exists())


class WithoutContainerProgram(Folder):
    """FC-37."""

    def website(self, *arguments, **variables):
        # Only Git is in the path.
        (self.folder / "bin").mkdir(exist_ok=True)
        git = self.folder / "bin/git"
        if not git.exists():
            git.symlink_to(shutil.which("git"))
        return subprocess.run(
            [sys.executable, WEBSITE / "website.py", *arguments], capture_output=True, text=True,
            timeout=60, env={"PATH": str(self.folder / "bin"), **variables})

    def test_fc_37_both_commands_stop_and_explain(self):
        for command in ("serve", "build"):
            with self.subTest(command):
                result = self.website(command)
                self.assertEqual(2, result.returncode, result.stdout + result.stderr)
                self.assertIn("Docker or Podman", result.stderr)
                self.assertEqual(command == "serve", "--without-isolation" in result.stderr)

    def test_fc_37_the_option_is_only_for_serve_and_never_on_a_ci_platform(self):
        self.assertEqual(2, self.website("build", "--without-isolation").returncode)
        result = self.website("serve", "--without-isolation", CI="true")
        self.assertEqual(2, result.returncode)
        self.assertIn("CI", result.stderr)

    def test_fc_37_the_tool_gets_an_empty_home_folder_and_no_variables(self):
        for name in ("input", "packages", "output"):
            (self.folder / name).mkdir()
        (self.folder / "input/probe.py").write_text(
            "import json, os, pathlib\n"
            "home = pathlib.Path(os.environ['HOME'])\n"
            "result = [dict(os.environ), [str(f) for f in home.iterdir()], os.getcwd()]\n"
            "pathlib.Path('site/result.json').write_text(json.dumps(result))\n")
        with mock.patch.dict(os.environ, {"EXAMPLE_TOKEN": "invented-token"}):
            code, text = build.run_without_isolation(
                self.folder / "input", self.folder / "packages", self.folder / "output",
                [sys.executable, "probe.py"])
        self.assertEqual(0, code, text)
        variables, home, _ = json.loads((self.folder / "output/result.json").read_text())
        self.assertEqual({"HOME", "LANG", "PATH", "PYTHONPATH"}, set(variables) - {"LC_CTYPE"})
        self.assertEqual([], home)
        self.assertNotEqual(str(Path.home()), variables["HOME"])

    def test_a_missing_program_is_no_problem_of_the_documents(self):
        with mock.patch("shutil.which", return_value=None), self.assertRaises(Unusable):
            build.container_program()


if __name__ == "__main__":
    unittest.main()
