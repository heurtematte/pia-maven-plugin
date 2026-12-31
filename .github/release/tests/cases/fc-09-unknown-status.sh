#!/usr/bin/env bash
# FC-09: after an unknown result, the next run first finds out what became of the publication.
source "$(dirname "$0")/../lib/case.sh"

commit=$(commit_of v1.0.0)
other=$(commit_of 'main^{/Merge pull request #2}')
LOST=(--before "release/Maven Central, wait until the version is published=fault '^POST central.*/status' '{\"code\": 500}'")

say "Nobody can read the status of the publication"
release v1.0.0 "$BOTH" "${LOST[@]}"
unknown release "It is not known whether $COORDINATES:1.0.0 is published"
skipped record packages
requests "$PUBLICATION" 1
no_faults
uploads 1.0.0 PUBLISHING

say "Started again while the publication goes on"
release v1.0.0 "$BOTH"
stopped release "$COORDINATES:1.0.0 is being published on Maven Central."
skipped record packages
requests "$UPLOAD|$PUBLICATION|$REMOVAL" 0
uploads 1.0.0 PUBLISHING

say "Maven Central does not answer the question about earlier attempts"
fault '^GET central.*/deployments' '{"code": 500}'
release v1.0.0 "$BOTH"
unknown release "No usable answer from Maven Central (HTTP 500)."
requests "$UPLOAD|$PUBLICATION|$REMOVAL" 0
no_faults

say "The version is published, but the public repository does not show it yet"
change '.central.uploads[0].state = "PUBLISHED"'
fault '^GET repo1.maven.org' '{"code": 404}'
release v1.0.0 "$BOTH"
stopped release "$COORDINATES:1.0.0 is already published on Maven Central."
requests "$UPLOAD|$PUBLICATION|$REMOVAL" 0
no_faults

say "It is published, and somebody has moved the tag to another commit with the same POM"
move_tag v1.0.0 "$other"
release v1.0.0 "$BOTH"
skipped build verify record packages
stopped release "was published from the commit $commit, but the tag points to $other."
maven
nothing_sent
github_release 1.0.0 none

say "The name of the upload contains no commit"
move_tag v1.0.0 "$commit"
name=$(get '.central.uploads[0].name')
change '.central.uploads[0].name = "By hand"'
release v1.0.0 "$BOTH"
stopped release "The name of the upload is: By hand."
nothing_sent

say "Maven Central does not list the upload any more"
change '.central.uploads[0] += {name: $name, hidden: 999}' --arg name "$name"
release v1.0.0 "$BOTH"
stopped release "The name of the upload is: not listed any more."
nothing_sent
github_release 1.0.0 none

say "The tag points to the right commit, and the upload is in the list: the version is completed"
change '.central.uploads[0].hidden = 0'
release v1.0.0 "$BOTH"
succeeded check release record packages
skipped build verify
maven
requests "$UPLOAD|$PUBLICATION|$REMOVAL" 0
github_release 1.0.0 immutable
same_everywhere 1.0.0 packages

# A run that stores a test version only on GitHub Packages, after an unknown result on Maven Central.
say "A test version with an unknown result on Maven Central"
release v1.1.0-beta.1 maven-central "${LOST[@]}"
unknown release "It is not known whether $COORDINATES:1.1.0-beta.1 is published"
first=$(basename "$RUN")
no_faults
credentials=$(cat "$TEST_FOLDER/environment-secrets.json")

say "The next run is for GitHub Packages, and the environment has no token of Maven Central"
no_token_of_central
release v1.1.0-beta.1 github-packages
stopped release "The run $first has begun to upload $COORDINATES:1.1.0-beta.1 to Maven Central."
skipped record packages
nothing_sent

say "GitHub does not list the other runs"
fault '^GET api.github.com.*/release.yml/runs' '{"code": 500}'
release v1.1.0-beta.1 github-packages
stopped release "GitHub does not list the other runs."
no_faults

say "GitHub does not show the steps of the other run"
fault "^GET api.github.com.*/actions/runs/$first/attempts" '{"code": 500}'
release v1.1.0-beta.1 github-packages
stopped release "GitHub does not show the steps of the run $first."
no_faults

say "The account has lost its access to the namespace"
echo "$credentials" >"$TEST_FOLDER/environment-secrets.json"
change '.central.namespaces = []'
release v1.1.0-beta.1 github-packages
stopped release "The run $first has begun to upload $COORDINATES:1.1.0-beta.1 to Maven Central."
nothing_sent

say "With the token, Maven Central itself answers"
change '.central.namespaces = ["org.eclipse.csi"]'
release v1.1.0-beta.1 github-packages
stopped release "$COORDINATES:1.1.0-beta.1 is being published on Maven Central."
nothing_sent
stored 1.1.0-beta.1 0
