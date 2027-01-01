#!/usr/bin/env bash
# FC-49: nobody can use the number of a test version again, even if GitHub Packages has lost it.
source "$(dirname "$0")/../lib/case.sh"

say "Two runs stop early: the first before it signs, the second before it records the version"
release v1.1.0-beta.1 github-packages --before 'release=change ".environment.can_admins_bypass = true"'
stopped release "Administrators can bypass"
before_signing=$(basename "$RUN")
change '.environment.can_admins_bypass = false'
fault '^POST api.github.com/.*/releases' '{"code": 500}'
release v1.1.0-beta.1 github-packages
stopped record "GitHub has not created the GitHub Release v1.1.0-beta.1."
before_recording=$(basename "$RUN")
no_faults
stored 1.1.0-beta.1 0

say "The failed job alone does not record a test version later"
repeat failed
stopped record "This job was repeated without the job that signs"
github_release 1.1.0-beta.1 none

say "A third run publishes it"
release v1.1.0-beta.1 github-packages
succeeded check build verify release record packages
stored 1.1.0-beta.1 24

say "The failed jobs of the two runs are repeated"
repeat failed --run "$before_signing"
stopped release "is already published on GitHub Packages."
skipped record packages
maven
nothing_sent
repeat failed --run "$before_recording"
stopped record "names another checksum for"
skipped packages
nothing_sent

say "An administrator deletes the version, and somebody uses the number for other files"
change '.packages = {}'
released=$(commit_of v1.1.0-beta.1)
branch again
echo "// Another content" >>"$(echo "$ORIGIN"/src/main/java/org/eclipse/csi/pia/maven/*.java)"
set_version 1.1.0-beta.1
commit "The same number again"
merge 6 again
move_tag v1.1.0-beta.1 "$(commit_of main)"
release v1.1.0-beta.1 github-packages
stopped check "The number 1.1.0-beta.1 is used."
skipped build verify release record packages
nothing_sent
stored 1.1.0-beta.1 0

say "The same for a repeated run, after somebody has moved the tag back"
move_tag v1.1.0-beta.1 "$released"
repeat failed --run "$before_signing"
stopped release "The number 1.1.0-beta.1 is used."
nothing_sent
