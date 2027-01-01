#!/usr/bin/env bash
# FC-08: the files of an earlier run are never published, and uploads of others stay as they are.
source "$(dirname "$0")/../lib/case.sh"

first=$(commit_of v1.0.0)
second=$(commit_of 'main^{/Merge pull request #2}')

say "A first run stops before the publication, and cannot remove its upload"
release v1.0.0 maven-central --before "release/Maven Central, publish=move_tag v1.0.0 $second; fault '^DELETE central' '{\"code\": 500}'"
result release failure
unknown release "could not be removed from Maven Central"
requests "$PUBLICATION" 0
uploads 1.0.0 VALIDATED
old=$(get '.central.uploads[0].id')
no_faults

say "Many other uploads in the same namespace, in a list with more than one page"
change '.central.uploads = [range(120) | {id: "foreign-\(.)", name: "Upload \(.)", state: "VALIDATED",
  component: "pkg:maven/org.eclipse.csi/other-\(.)@1.0.0", errors: {}, files: {}, steps: 0}] + .central.uploads'
has_upload "Try it" 1.0.0 VALIDATED
has_upload "$COORDINATES:1.0.0 run 5.1 commit $first" 1.0.0 VALIDATING
has_upload "Refused" 1.0.0 FAILED
has_upload "Another artifact" 1.0.0 PUBLISHING other-plugin
has_upload "$COORDINATES:1.0.0-rc.1 run 4.1 commit $first" 1.0.0-rc.1 VALIDATED
has_upload "An earlier version" 1.0.0-rc.1 PUBLISHED
others='[.central.uploads[] | select(.component != "pkg:maven/org.eclipse.csi/pia-maven-plugin@1.0.0") | "\(.id) \(.state)"] | join("\n")'
before=$(get "$others")

say "The release is started again from another commit with the same version"
release v1.0.0 maven-central
succeeded check build verify release record
maven sign pack upload
requests "$REMOVAL" 4
requests "$PUBLICATION" 1
uploads 1.0.0 PUBLISHED
[ "$(get '.central.uploads[] | select(.state == "PUBLISHED" and (.component | endswith("@1.0.0"))) | .id')" != "$old" ] ||
  fail "The upload of the first run was published."
is "The uploads of others" "$before" "$(get "$others")"
same_everywhere 1.0.0
grep --quiet --line-regexp "Commit: $second" <<<"$(record_of 1.0.0)" || fail "The record names another commit."
