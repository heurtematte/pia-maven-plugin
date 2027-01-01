#!/usr/bin/env bash
# FC-28: a branch with a name such as release/9.x does not take the place of main.
source "$(dirname "$0")/../lib/case.sh"

branch release/9.x
set_version 9.0.0
commit "Nobody has reviewed this"
repo tag v9.0.0

say "A tag on an unreviewed branch"
release v9.0.0 "$BOTH"
stopped check "The commit $(commit_of v9.0.0) of the tag v9.0.0 has not been merged into main."
skipped build verify release record packages
nothing_sent

say "The same for the result of a pull request into this branch, with checks that have passed"
branch release-9.0.1 release/9.x
set_version 9.0.1
commit "Release 9.0.1"
merge 9 release-9.0.1 release/9.x
repo tag v9.0.1
checks_of "$(commit_of v9.0.1)" success
release v9.0.1 "$BOTH"
stopped check "The commit $(commit_of v9.0.1) of the tag v9.0.1 has not been merged into main."
skipped build verify release record packages
nothing_sent
