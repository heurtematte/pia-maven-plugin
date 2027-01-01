#!/usr/bin/env bash
# Story 8, scenario 11: a project without access to the namespace publishes a test version.
source "$(dirname "$0")/../lib/case.sh"

say "Another run for this version has ended before it reached Maven Central"
change '.central.namespaces = []'
release v1.1.0-beta.1 maven-central
stopped release "The account has no access to the namespace"
no_token_of_central

say "A test version, only on GitHub Packages"
release v1.1.0-beta.1 github-packages
succeeded check build verify release record packages
maven sign pack
requests "$UPLOAD|$PUBLICATION|$REMOVAL" 0
requests "$STORED" 24
stored 1.1.0-beta.1 24
same_on_packages 1.1.0-beta.1
github_release 1.1.0-beta.1 immutable
is "A test version" true "$(get '.releases[0].prerelease')"
grep --quiet --line-regexp "Published on Maven Central: no" <<<"$(record_of 1.1.0-beta.1)" || fail "The record does not say that Maven Central has no such version."
in_summary check "**A test version**, which is stored only on GitHub Packages."

say "The number is recorded before the first file is stored"
recorded=$(grep --line-number '^PATCH api.github.com' "$TEST_FOLDER/requests.log" | cut -d: -f1)
first=$(grep --max-count=1 --line-number '^PUT maven.pkg.github.com' "$TEST_FOLDER/requests.log" | cut -d: -f1)
[ "$recorded" -lt "$first" ] || fail "A file was stored in line $first, and the version recorded in line $recorded."

say "A version that is no test version"
release v1.0.0 github-packages
stopped check "1.0.0 is no test version."
skipped build verify release record packages
nothing_sent

say "The approval and the authorization are the same as for every release"
change '.packages = {} | .releases = [] | .reviews = []'
release v1.1.0-beta.1 github-packages
stopped check "No maintainer other than the author has approved the last commit of pull request #3."
nothing_sent
