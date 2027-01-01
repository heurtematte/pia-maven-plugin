#!/usr/bin/env bash
# FC-46: an upload to GitHub Packages that stopped halfway is completed, and never with other files.
source "$(dirname "$0")/../lib/case.sh"

say "GitHub Packages stores 10 files and then fails"
fault '^PUT maven.pkg.github.com' '{"code": 500, "after": 10}'
release v1.0.0 "$BOTH"
result record success
unknown packages "GitHub Packages has not stored"
stored 1.0.0 10
no_faults

say "It gives an answer that the script does not know while it compares"
release v1.0.0 "$BOTH" --before "packages=fault '^GET maven.pkg.github.com' '{\"code\": 418}'"
unknown packages "GitHub Packages does not say whether it has"
requests '^PUT' 0
stored 1.0.0 10
no_faults

say "The right to write is missing"
fault '^PUT maven.pkg.github.com' '{"code": 403}'
release v1.0.0 "$BOTH"
stopped packages "GitHub Packages refuses the token of this run (HTTP 403)."
stored 1.0.0 10
no_faults

say "A stored file has another content"
sources="example-org/pia-maven-plugin/$PLUGIN_PATH/1.0.0/pia-maven-plugin-1.0.0-sources.jar"
right=$(get '.packages[$path]' --arg path "$sources")
[ "$right" != null ] || fail "The sources are not among the first 10 files."
change '.packages[$path] = $blob' --arg path "$sources" --arg blob "$(blob "Another content")"
release v1.0.0 "$BOTH"
stopped packages "pia-maven-plugin-1.0.0-sources.jar on GitHub Packages is another file than that of this release."
requests '^PUT' 0
stored 1.0.0 10

say "The next run adds only the missing files"
change '.packages[$path] = $blob' --arg path "$sources" --arg blob "$right"
release v1.0.0 "$BOTH"
succeeded check release record packages
skipped build verify
maven
requests "$STORED" 14
same_everywhere 1.0.0 packages
