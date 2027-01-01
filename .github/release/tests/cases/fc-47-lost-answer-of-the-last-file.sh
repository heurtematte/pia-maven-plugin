#!/usr/bin/env bash
# FC-47: the last file was stored, but the answer to it was lost.
source "$(dirname "$0")/../lib/case.sh"

POM='^PUT maven.pkg.github.com/.*\.pom\?'

say "The answer gets lost, and GitHub Packages does not deliver the file for a while"
fault "$POM" '{"do": "lose", "times": 1}'
release v1.0.0 "$BOTH" --before "packages=fault '^GET maven.pkg.github.com/.*[.]pom[?]' '{\"code\": 500, \"after\": 1}'"
unknown packages "GitHub Packages does not say whether it has pia-maven-plugin-1.0.0.pom"
stored 1.0.0 24
no_faults

say "The job runs again"
repeat failed
succeeded check build verify release record packages
requests '^PUT' 0
in_summary packages "1.0.0 is complete"
same_everywhere 1.0.0 packages

say "If GitHub Packages delivers the file, the first run finds out by itself"
change '.packages = {}'
fault "$POM" '{"do": "lose", "times": 1}'
release v1.0.0 "$BOTH"
succeeded check release record packages
requests '^PUT' 24
same_everywhere 1.0.0 packages
