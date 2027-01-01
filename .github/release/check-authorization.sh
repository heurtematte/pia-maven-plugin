#!/usr/bin/env bash
# Checks in the protected environment that this run may go on. "Re-run failed jobs" does not repeat
# the job `check`, so this script asks again for everything that can have changed.
#
#   check-authorization.sh TAG COMMIT
#
# GitHub's own setting against self-review looks only at the person who started the first attempt.
# Environment: that of check-source.sh, and GITHUB_RUN_ID.
HERE=$(dirname "${BASH_SOURCE[0]}")
source "$HERE/common.sh"
[ $# = 2 ] || wrong_arguments "check-authorization.sh TAG COMMIT"

bash "$HERE/check-source.sh" environment
bash "$HERE/check-source.sh" starter
bash "$HERE/check-source.sh" unmoved "$1" "$2" "Nothing is released."

approvals=$(ask_all "actions/runs/$GITHUB_RUN_ID/approvals?per_page=100")
people=$(jq --raw-output '
  [.[] | select(.state == "approved" and any(.environments[]; .name == "release")) | .user.login]
  | unique[]' <<<"$approvals")
[ -n "$people" ] || stop "Nobody has authorized this run."
for person in $people; do
  if [ "$person" = "$GITHUB_ACTOR" ] || [ "$person" = "$GITHUB_TRIGGERING_ACTOR" ]; then
    stop "$person has started or repeated this run and cannot authorize it." \
      "Start a new run, and let another maintainer authorize it."
  fi
  is_maintainer "$person" || stop "$person has authorized this run, but is not a maintainer."
done
say "Authorized by: ${people//$'\n'/, }"
