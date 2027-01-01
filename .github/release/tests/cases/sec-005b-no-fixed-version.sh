#!/usr/bin/env bash
# SEC-005b: each release plugin has one fixed version.
source "$(dirname "$0")/../lib/case.sh"

say "Every wrong POM"
python3 -I "$LIB/wrong_poms.py" "$TEST_SCRIPTS/check-pom.py" "$ORIGIN/pom.xml" versions || fail "check-pom.py does not refuse every wrong POM."

say "The workflow stops before a job with a secret starts"
branch release-3.0.0
set_version 3.0.0
python3 -I - "$ORIGIN/pom.xml" <<'P'
import re, sys
with open(sys.argv[1], encoding="utf-8") as file:
    old = file.read()
new = re.sub(r"(<artifactId>maven-gpg-plugin</artifactId>)\s*<version>[^<]*</version>", r"\1", old)
assert new != old
with open(sys.argv[1], "w", encoding="utf-8") as file:
    file.write(new)
P
commit "Release 3.0.0"
merge 6 release-3.0.0
repo tag v3.0.0
release v3.0.0 "$BOTH"
ended "The POM is not ready for a release" verify "The entry of org.apache.maven.plugins:maven-gpg-plugin has no fixed version."
skipped release record packages
nothing_sent
