#!/usr/bin/env bash
# Story 8, scenario 4: an unknown result is reported as unknown, and nothing is published twice.
source "$(dirname "$0")/../lib/case.sh"

say "The answer to the publication gets lost, but its status can be read"
fault "$PUBLICATION" '{"do": "lose", "times": 1}'
release v1.0.0 "$BOTH"
succeeded check build verify release record packages
printed release "Maven Central has not confirmed the request to publish $COORDINATES:1.0.0 (HTTP 000). It is not repeated."
requests "$PUBLICATION" 1
no_faults

say "The request does not even arrive: it is not repeated, and the upload is removed"
fault "$PUBLICATION" '{"do": "drop", "times": 1}'
release v1.1.0-beta.1 "$BOTH"
unknown release "It is not known whether $COORDINATES:1.1.0-beta.1 is published (last state: VALIDATED, HTTP 200)."
unknown release "Take no new number. Start the workflow again later with the same tag: it first finds out."
skipped record packages
requests "$PUBLICATION" 1
requests "$REMOVAL" 1
uploads 1.1.0-beta.1 ""
stored 1.1.0-beta.1 0
github_release 1.1.0-beta.1 none
no_faults

say "The status cannot be read after the publication"
release v1.1.0-beta.1 "$BOTH" --before "release/Maven Central, wait until the version is published=fault '^POST central.*/status' '{\"do\": \"drop\"}'"
unknown release "It is not known whether $COORDINATES:1.1.0-beta.1 is published (last state: not readable, HTTP 000)."
skipped record packages
not_in_summary release "is published"
requests "$PUBLICATION" 1
github_release 1.1.0-beta.1 none
no_faults

say "Maven Central does not say whether it has the version"
fault '^GET repo1.maven.org' '{"code": 503}'
release v1.1.0-beta.1 "$BOTH"
unknown check "Maven Central does not say whether it has $COORDINATES:1.1.0-beta.1 (HTTP 503)."
skipped build verify release record packages
nothing_sent
