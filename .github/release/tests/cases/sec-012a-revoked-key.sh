#!/usr/bin/env bash
# SEC-012a: only a signature that is good with the newest KEYS of main counts. The tagged commit and
# the commit with which each run has started still contain the first KEYS.
source "$(dirname "$0")/../lib/case.sh"

SIGNED="release/Check the signatures"
grep --quiet "PUBLIC KEY" "$ORIGIN/KEYS" || fail "The prepared repository has no KEYS."

# with_keys NAME MESSAGE: KEYS on main changes while the run signs.
with_keys() {
  say "KEYS on main becomes: $1"
  release v1.0.0 "$BOTH" --before "$SIGNED=publish_keys $1"
  stopped release "$2"
  skipped record packages
  nothing_sent
  publish_keys good
}
with_keys revoked "The key that signed pia-maven-plugin-1.0.0.pom is revoked."
with_keys revoked-subkey "The key that signed pia-maven-plugin-1.0.0.pom is revoked."
with_keys expired "The key that signed pia-maven-plugin-1.0.0.pom has expired."
with_keys other "pia-maven-plugin-1.0.0.pom is signed with a key that KEYS on the branch main does not contain."

say "KEYS is missing"
release v1.0.0 "$BOTH" --before "$SIGNED=repo rm --quiet KEYS; commit 'Remove KEYS'"
stopped release "The file KEYS with the public key is missing on the branch main"
nothing_sent
publish_keys good

say "Two signatures in one file"
release v1.0.0 "$BOTH" --before "$SIGNED=cd \"\$TEST_FOLDER/job/temp/release/target\"; gpg --dearmor <pia-maven-plugin-1.0.0.jar.asc >one; cat one one | gpg --enarmor | sed 's/PGP ARMORED FILE/PGP SIGNATURE/; /^Comment/d' >pia-maven-plugin-1.0.0.jar.asc; rm one"
stopped release "pia-maven-plugin-1.0.0.jar does not have exactly one good signature. GnuPG says: GOODSIG GOODSIG"
nothing_sent

say "The key was extended"
publish_keys expired
release v1.0.0 "$BOTH" --before "$SIGNED=publish_keys extended" --before "record=fault '^POST api.github.com/.*/releases' '{\"code\": 500}'"
result release success
stopped record "GitHub has not created the GitHub Release v1.0.0."
no_faults

say "It is revoked before the job that records the version is repeated"
publish_keys revoked-subkey
repeat failed
stopped record "The key that signed pia-maven-plugin-1.0.0.pom is revoked."
skipped packages
github_release 1.0.0 none
stored 1.0.0 0

say "It is revoked before the job for GitHub Packages is repeated"
publish_keys good
repeat failed --before "packages=fault '^PUT maven.pkg.github.com' '{\"code\": 500, \"after\": 3}'"
result record success
result packages failure
stored 1.0.0 3
no_faults
publish_keys revoked
repeat failed
stopped packages "The key that signed pia-maven-plugin-1.0.0.pom is revoked."
stored 1.0.0 3

say "Nobody can complete the version"
release v1.0.0 "$BOTH"
stopped release "The key that signed pia-maven-plugin-1.0.0.pom is revoked."
skipped record packages
nothing_sent

say "If the key has only expired, the version waits for a new date"
publish_keys expired
release v1.0.0 "$BOTH"
stopped release "The key that signed pia-maven-plugin-1.0.0.pom has expired."
nothing_sent
publish_keys extended
release v1.0.0 "$BOTH"
succeeded check release record packages
same_everywhere 1.0.0 packages
