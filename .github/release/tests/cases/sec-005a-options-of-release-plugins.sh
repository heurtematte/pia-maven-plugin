#!/usr/bin/env bash
# SEC-005a: a POM that could reach the signing key or the token does not get past `verify`.
source "$(dirname "$0")/../lib/case.sh"

say "Every wrong POM"
python3 -I "$LIB/wrong_poms.py" "$TEST_SCRIPTS/check-pom.py" "$ORIGIN/pom.xml" options || fail "check-pom.py does not refuse every wrong POM."

say "The workflow stops before a job with a secret starts"
branch release-3.0.0
set_version 3.0.0
sed --in-place 's|<properties>|<properties><autoPublish>true</autoPublish>|' "$ORIGIN/pom.xml"
commit "Release 3.0.0"
merge 6 release-3.0.0
repo tag v3.0.0
release v3.0.0 "$BOTH"
ended "The POM is not ready for a release" verify "The property autoPublish is not in the list of allowed properties."
skipped release record packages
nothing_sent
