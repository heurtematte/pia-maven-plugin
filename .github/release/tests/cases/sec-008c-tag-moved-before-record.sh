#!/usr/bin/env bash
# SEC-008c: the tag moves after Maven Central has published the version, and before it is recorded.
source "$(dirname "$0")/../lib/case.sh"

released=$(commit_of v1.0.0)
other=$(commit_of 'main^{/Merge pull request #2}')

say "The tag moves before the job that records the version"
release v1.0.0 "$BOTH" --before "record=move_tag v1.0.0 $other"
result release success
stopped record "The tag v1.0.0 points to $other, but this run releases $released."
stopped record "Maven Central has published the version. No new number is needed. No GitHub Release was created. When the tag points to $released again, start a new run."
skipped packages
uploads 1.0.0 PUBLISHED
github_release 1.0.0 none
stored 1.0.0 0

say "A new run while the tag still points to the other commit"
release v1.0.0 "$BOTH"
stopped release "was published from the commit $released, but the tag points to $other."
nothing_sent
github_release 1.0.0 none

say "The tag points to the right commit again"
move_tag v1.0.0 "$released"
release v1.0.0 "$BOTH"
succeeded check release record packages
skipped build verify
in_summary check "\`complete-and-record\`"
in_summary record "names the commit \`$released\`"
same_everywhere 1.0.0 packages

say "A test version that is only for GitHub Packages"
released=$(commit_of v1.1.0-beta.1)
release v1.1.0-beta.1 github-packages --before "record=move_tag v1.1.0-beta.1 $other"
stopped record "Nothing is stored on GitHub Packages yet. No GitHub Release was created. When the tag points to $released again, start a new run."
skipped packages
stored 1.1.0-beta.1 0
github_release 1.1.0-beta.1 none
