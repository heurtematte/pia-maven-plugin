#!/usr/bin/env bash
# SEC-012b: the summary names a version on Maven Central that nobody has recorded. The release goes on.
source "$(dirname "$0")/../lib/case.sh"

say "Maven Central does not know the plugin yet"
release v1.1.0-beta.1 "$BOTH" --only check
succeeded check
in_summary check "Every version on Maven Central has an immutable GitHub Release."

say "Four versions, and only one of them is recorded in a GitHub Release that nobody can change"
for version in 0.7.0 0.8.0 0.9.0; do published "$version"; done
published '0.9.1<b>`x`](y)'
recorded 0.7.0 yes
recorded 0.8.0 yes changeable
release v1.0.0 "$BOTH"
succeeded check build verify release record packages
in_summary check "Maven Central has these versions, but no immutable GitHub Release records them: 0.8.0, 0.9.0, 0.9.1_b__x___y_."
same_everywhere 1.0.0 packages

say "Maven Central does not list its versions"
fault '^GET repo1.maven.org/.*/maven-metadata.xml' '{"code": 500}'
release v1.1.0-beta.1 "$BOTH"
unknown check "Maven Central does not say which versions of $COORDINATES it has (HTTP 500)."
skipped build verify release record packages
no_faults
fault '^GET repo1.maven.org/.*/maven-metadata.xml' '{"code": 200, "body": "<html>Try again</html>"}'
release v1.1.0-beta.1 "$BOTH"
unknown check "The list of versions of $COORDINATES on Maven Central cannot be read."
