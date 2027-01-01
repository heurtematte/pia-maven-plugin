#!/usr/bin/env bash
# FC-26: a missing file is never built again next to the credentials.
source "$(dirname "$0")/../lib/case.sh"

say "The JAR of the plugin is missing"
release v1.0.0 "$BOTH" --before 'release=rm "$ARTIFACTS"/*/pia-maven-plugin-1.0.0.jar'
stopped release "Missing: pia-maven-plugin-1.0.0.jar."
skipped record packages
maven
nothing_sent

say "GitHub has deleted the files"
release v1.0.0 "$BOTH" --before 'release=rm -r "$ARTIFACTS"/*'
result release failure
skipped record packages
maven
nothing_sent
