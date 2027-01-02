"""Downloads from one fixed address. Nobody who answers can lead it to another host."""

import base64
import hashlib
import io
import tarfile
import urllib.error
import urllib.request

from documents import Problems, clean

REGISTRY = "https://registry.npmjs.org/"
# Version 12.4.1 of Mermaid has 131 MB in an archive of 25 MB.
ARCHIVE_LIMIT = 60_000_000
UNPACKED_LIMIT = 300_000_000


class NotFound(Problems):
    """The server answers that it does not have this."""


def get(name, address, prefix, limit, timeout=60, headers=None):
    """The complete answer, or a problem that begins with `name`.

    `prefix` is the beginning that every address needs, also after a redirect.
    """
    class SameHost(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, request, file, code, message, headers, new):
            if not new.startswith(prefix):
                raise Problems(f"{name}: the server leads to another host: {clean(new)}")
            return super().redirect_request(request, file, code, message, headers, new)

    request = urllib.request.Request(address, headers=headers or {})
    try:
        with urllib.request.build_opener(SameHost).open(request, timeout=timeout) as answer:
            data = answer.read(limit + 1)
            announced = answer.headers.get("Content-Length")
    except urllib.error.HTTPError as error:
        error.close()
        kind = NotFound if error.code == 404 else Problems
        raise kind(f"{name}: the server answered {error.code}") from None
    except (OSError, urllib.error.URLError) as error:
        raise Problems(f"{name}: {error}") from None
    if len(data) > limit:
        raise Problems(f"{name}: the answer has more than {limit} bytes")
    if announced and int(announced) != len(data):
        raise Problems(f"{name}: the answer is not complete")
    return data


def package(name, entry, registry=REGISTRY, limit=ARCHIVE_LIMIT, stored=b""):
    """The archive of a package from npm that an entry of the lock file names.

    `stored` is a copy of an earlier run. It is taken only if its checksum is right.
    """
    algorithm, _, expected = entry["integrity"].partition("-")
    if algorithm != "sha512":
        raise Problems(f"website/package-lock.json: {name} has no SHA-512")
    if not entry["resolved"].startswith(registry):
        raise Problems(f"website/package-lock.json: {name} does not come from {registry}")

    def is_right(data):
        return base64.b64encode(hashlib.sha512(data).digest()).decode() == expected

    if is_right(stored):
        return stored
    data = get(name, entry["resolved"], registry, limit)
    if not is_right(data):
        raise Problems(f"{name}: the archive has another checksum than the lock file")
    return data


def unpacked(name, data, limit=UNPACKED_LIMIT):
    """The name of each file in an archive, and the file, which has to be read at once."""
    total = 0
    try:
        # As a stream, so that the sizes are added up before the content is read.
        with tarfile.open(fileobj=io.BytesIO(data), mode="r|gz") as archive:
            for entry in archive:
                total += entry.size
                if total > limit:
                    raise Problems(f"{name}: the archive contains more than {limit} bytes")
                if entry.isfile():
                    yield entry.name, archive.extractfile(entry)
    except tarfile.TarError as error:
        raise Problems(f"{name}: {error}") from None
