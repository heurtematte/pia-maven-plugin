#!/usr/bin/env bash
# FC-05 and scenario 7 of Story 8: only the result of a pull request into main is released.
source "$(dirname "$0")/../lib/case.sh"

nothing_released() {
  skipped build verify release record packages
  nothing_sent
}

say "A tag on a commit that nobody has merged"
release v1.2.0 "$BOTH"
stopped check "The commit $(commit_of v1.2.0) of the tag v1.2.0 has not been merged into main."
nothing_released

say "The same after its checks have passed"
checks_of "$(commit_of v1.2.0)" success
release v1.2.0 "$BOTH"
stopped check "has not been merged into main."
nothing_released

say "The result of a pull request into another branch that has come to main since, without checks on main"
release v1.4.0 "$BOTH"
stopped check "Pull request #4 was merged into the branch next, not into main."
nothing_released

say "The same after the checks of a push to main have passed for it"
checks_of "$(commit_of v1.4.0)" success
release v1.4.0 "$BOTH"
stopped check "Pull request #4 was merged into the branch next, not into main."
nothing_released

say "The same if GitHub names it as an upper part of a stack on main"
change '(.pulls[] | select(.number == 4)).stack = {base: {ref: "main"}}'
release v1.4.0 "$BOTH" --only check
succeeded check

say "A stack on another branch does not count"
change '(.pulls[] | select(.number == 4)).stack = {base: {ref: "next"}}'
release v1.4.0 "$BOTH"
stopped check "Pull request #4 was merged into the branch next, not into main."
nothing_released

say "A pull request of another repository does not count"
change '(.pulls[] | select(.number == 1)).base.repo.full_name = "somebody/pia-maven-plugin"'
release v1.0.0 "$BOTH"
stopped check "is not the result of a pull request into main."
nothing_released
change '(.pulls[] | select(.number == 1)).base.repo.full_name = .repository'

say "Checks that have passed only in the pull request"
change '(.checks[] | select(.head_sha == $commit)).event = "pull_request"' --arg commit "$(commit_of v1.0.0)"
release v1.0.0 "$BOTH"
stopped check "The checks of ci.yml have not passed for the commit $(commit_of v1.0.0) on main (no run found)."
nothing_released
