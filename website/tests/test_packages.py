"""What the build downloads, and how it compares it."""

import base64
import hashlib
import io
import json
import shutil
import tarfile
import unittest

from support import Folder, Server, WEBSITE

import build
import network
from documents import Problems

SCRIPT = b"the script"


def archive(files):
    data = io.BytesIO()
    with tarfile.open(fileobj=data, mode="w:gz") as tar:
        for name, content in files.items():
            entry = tarfile.TarInfo(name)
            entry.size = len(content)
            tar.addfile(entry, io.BytesIO(content))
    return data.getvalue()


class Mermaid(Folder):
    ARCHIVE = archive({"package/a": b"a", build.MERMAID_FILE: SCRIPT, "package/z": b"z" * 99})

    def fetch(self, answers, resolved=None, content=ARCHIVE, **limits):
        self.server = Server(self, answers)
        digest = base64.b64encode(hashlib.sha512(content).digest()).decode()
        entry = {"version": "1.2.3", "integrity": "sha512-" + digest,
                 "resolved": resolved or self.server.address + "mermaid.tgz"}
        lock = json.dumps({"packages": {"node_modules/mermaid": entry}})
        return build.mermaid(self.folder, lock, registry=self.server.address, **limits)

    def refused(self, *arguments, **named):
        with self.assertRaises(Problems):
            self.fetch(*arguments, **named)
        self.assertEqual([], list(self.folder.iterdir()))

    def test_takes_the_one_file_and_downloads_it_only_once(self):
        answers = {"/mermaid.tgz": (200, self.ARCHIVE)}
        self.assertEqual(SCRIPT, self.fetch(answers))
        self.assertEqual(SCRIPT, self.fetch({}))
        self.assertEqual([], self.server.asked)

    def test_a_changed_copy_of_an_earlier_build_is_not_used(self):
        self.fetch({"/mermaid.tgz": (200, self.ARCHIVE)})
        for file in self.folder.iterdir():
            file.write_bytes(b"changed")
        self.assertEqual(SCRIPT, self.fetch({"/mermaid.tgz": (200, self.ARCHIVE)}))

    def test_fc_44_another_host_in_the_lock_file(self):
        other = Server(self, {"/mermaid.tgz": (200, self.ARCHIVE)})
        self.refused({}, resolved=other.address + "mermaid.tgz")
        self.refused({}, resolved=f"http://127.0.0.1:{other.port}@example.org/mermaid.tgz")
        self.assertEqual([], other.asked)

    def test_fc_44_a_redirect_to_another_host(self):
        other = Server(self, {"/mermaid.tgz": (200, self.ARCHIVE)})
        self.refused({"/mermaid.tgz": (302, "", {"Location": other.address + "mermaid.tgz"})})
        self.assertEqual([], other.asked)

    def test_fc_44_an_archive_above_the_limit(self):
        self.refused({"/mermaid.tgz": (200, self.ARCHIVE)}, limit=len(self.ARCHIVE) - 1)
        self.assertEqual(SCRIPT, self.fetch({"/mermaid.tgz": (200, self.ARCHIVE)},
                                            limit=len(self.ARCHIVE)))

    def test_fc_44_an_archive_that_becomes_too_large(self):
        large = archive({"package/a": b"a" * 5000, build.MERMAID_FILE: SCRIPT})
        self.refused({"/mermaid.tgz": (200, large)}, content=large, unpacked_limit=5000)

    def test_another_checksum_a_missing_file_and_half_an_answer(self):
        self.refused({"/mermaid.tgz": (200, archive({build.MERMAID_FILE: b"other"}))})
        other = archive({"package/a": b"a"})
        self.refused({"/mermaid.tgz": (200, other)}, content=other)
        self.refused({"/mermaid.tgz": ("broken", self.ARCHIVE)})
        self.refused({"/mermaid.tgz": (500, "")})

    def test_the_real_lock_file_names_only_the_registry(self):
        lock = json.loads((WEBSITE / "package-lock.json").read_text())
        for name, entry in lock["packages"].items():
            if name:
                self.assertTrue(entry["resolved"].startswith(network.REGISTRY), name)
                self.assertTrue(entry["integrity"].startswith("sha512-"), name)


class PythonPackages(Folder):
    """Needs Docker or Podman, and PyPI."""

    def test_a_wrong_checksum_fails_and_leaves_nothing(self):
        website = self.folder / "website"
        website.mkdir()
        shutil.copy(WEBSITE / "Dockerfile", website)
        (website / "requirements.txt").write_text(
            "click==8.5.1 --hash=sha256:" + "0" * 64 + "\n")
        with self.assertRaises(build.ToolFailed) as caught:
            build.install(self.folder / "work", website)
        self.assertIn("THESE PACKAGES DO NOT MATCH THE HASHES", caught.exception.text)
        self.assertEqual([], list((self.folder / "work").glob("packages-*")))

    def test_the_image_is_named_by_its_checksum(self):
        self.assertRegex(build.image(WEBSITE), r"^python:3\.\d+\.\d+-slim@sha256:[0-9a-f]{64}$")
        (self.folder / "Dockerfile").write_text("FROM python:3.14\n")
        with self.assertRaises(Problems):
            build.image(self.folder)


if __name__ == "__main__":
    unittest.main()
