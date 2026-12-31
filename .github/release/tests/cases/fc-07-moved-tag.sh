#!/usr/bin/env bash
# FC-07: only files built from the checked commit are published, wherever the tag points later.
source "$(dirname "$0")/../lib/case.sh"

checked=$(commit_of v1.0.0)
other=$(commit_of 'main^{/Merge pull request #2}')

say "The tag moves after the checks"
release v1.0.0 "$BOTH" --before "build=move_tag v1.0.0 $other"
stopped release "The tag v1.0.0 points to $other, but this run releases $checked."
skipped record packages
maven
nothing_sent

say "The tag moves after the authorization, before the publication"
move_tag v1.0.0 "$checked"
release v1.0.0 "$BOTH" --before "release/Maven Central, publish=move_tag v1.0.0 $other"
stopped release "The tag v1.0.0 points to $other, but this run releases $checked."
skipped record packages
requests "$PUBLICATION" 0
requests "$REMOVAL" 1
uploads 1.0.0 ""

say "The tag points to the other commit only while the files are built"
move_tag v1.0.0 "$checked"
release v1.0.0 "$BOTH" --fresh --before "build=move_tag v1.0.0 $other" --before "release=move_tag v1.0.0 $checked"
succeeded check build verify release record packages
same_everywhere 1.0.0 packages
grep --quiet --line-regexp "Commit: $checked" <<<"$(record_of 1.0.0)" || fail "The record names another commit."
unzip -p "$(files_of_run)/pia-maven-plugin-1.0.0-sources.jar" "org/eclipse/csi/pia/maven/PublishSbomMojo.java" >"$TEST_FOLDER/source"
is "The published source" "$(repo show "$checked:src/main/java/org/eclipse/csi/pia/maven/PublishSbomMojo.java")" "$(cat "$TEST_FOLDER/source")"
