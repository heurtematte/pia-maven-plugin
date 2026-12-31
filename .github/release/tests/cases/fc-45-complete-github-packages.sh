#!/usr/bin/env bash
# FC-45 and scenario 10 of Story 8: GitHub Packages gets the files of Maven Central.
source "$(dirname "$0")/../lib/case.sh"

say "The version is only on Maven Central"
release v1.0.0 maven-central
succeeded check build verify release record
skipped packages
stored 1.0.0 0

say "The next run needs neither the key nor the token"
secrets_of_environment '{}'
release v1.0.0 "$BOTH"
succeeded check release record packages
skipped build verify
in_summary check "\`complete\`"
maven
is "The calls of Maven in all jobs" "" "$(cat "$TEST_FOLDER/maven.log")"
requests '^[A-Z]+ central.sonatype.com' 0
requests "$STORED" 24
same_everywhere 1.0.0 packages

say "A third run has nothing to do"
release v1.0.0 "$BOTH"
succeeded check release record packages
nothing_sent
