#!/usr/bin/env bash
# Story 8, scenario 1: a version is reported as published only when Maven Central says so.
source "$(dirname "$0")/../lib/case.sh"

commit=$(commit_of v1.0.0)

say "alice starts the release, bob authorizes it, and Maven Central needs some time"
change '.central += {validates_after: 3, publishes_after: 5}'
release v1.0.0 maven-central
succeeded check build verify release record
skipped packages
maven sign pack upload
requests "$UPLOAD" 1
requests "$PUBLICATION" 1
requests '^PUT' 0
uploads 1.0.0 PUBLISHED
stored 1.0.0 0
same_everywhere 1.0.0
printed release "Authorized by: bob"
printed release "Maven Central states that $COORDINATES:1.0.0 is published."
grep --quiet 'publishes by itself' "$TEST_FOLDER/requests.log" && fail "The plugin was allowed to publish by itself."
states=$(sed --quiet --regexp-extended 's/^POST .*\/status.* \(([A-Z]+)\)$/\1/p' "$TEST_FOLDER/requests.log" | uniq | paste --serial --delimiters=' ')
is "The states that the job has seen" "VALIDATING VALIDATED PUBLISHING PUBLISHED" "$states"

say "The person who authorizes has seen what is released"
in_summary check "| \`1.0.0\` | \`maven-central\` | \`new\` |"
in_summary check "Nobody can ever change or remove it."
in_summary verify "Tag \`v1.0.0\`, commit [\`$commit\`]"
in_summary verify "A second build without the tests gave the same three files."
in_summary verify "$(sha256sum <"$(files_of_run)/pia-maven-plugin-1.0.0.jar" | cut -d' ' -f1)"
in_summary verify "Has somebody compared the contract baseline with the current PIA?"
in_summary release "**Maven Central:** 1.0.0 is published."

say "The GitHub Release"
github_release 1.0.0 immutable
is "A test version" false "$(get '.releases[0].prerelease')"
record_of 1.0.0 >"$TEST_FOLDER/record"
for line in "Version: $COORDINATES:1.0.0" "Commit: $commit" "Published on Maven Central: yes" \
  "Run: https://github.com/example-org/pia-maven-plugin/actions/runs/$(basename "$RUN")"; do
  grep --quiet --line-regexp --fixed-strings "$line" "$TEST_FOLDER/record" || fail "The record has no line: $line"
done
(cd "$(files_of_run)" && sed --quiet '/^SHA-256:$/,/^$/p' "$TEST_FOLDER/record" | sed '1d;$d' | sha256sum --check --strict --quiet)
is "The files with a SHA-256" 8 "$(grep --count --extended-regexp '^[0-9a-f]{64}  ' "$TEST_FOLDER/record")"
for kind in jar pom; do
  grep --quiet --line-regexp "$(sha1sum <"$(files_of_run)/pia-maven-plugin-1.0.0.$kind" | cut -d' ' -f1)  $PLUGIN_PATH/1.0.0/pia-maven-plugin-1.0.0.$kind" \
    "$TEST_FOLDER/record" || fail "The record has no SHA-1 for the $kind."
done

say "A rehearsal of another version publishes nothing"
release v1.1.0-beta.1 rehearsal
succeeded check build verify release
skipped record packages
requests "$UPLOAD" 1
requests "$PUBLICATION" 0
requests "$REMOVAL" 1
uploads 1.1.0-beta.1 ""
github_release 1.1.0-beta.1 none
in_summary check "**A rehearsal.**"
in_summary release "nothing is published, and the upload is removed"

say "The published version is not released again"
release v1.0.0 maven-central
stopped check "$COORDINATES:1.0.0 is already published on Maven Central. This run changes nothing."
