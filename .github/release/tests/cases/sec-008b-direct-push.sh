#!/usr/bin/env bash
# SEC-008b: the summary names every commit that nobody has approved, before somebody authorizes.
source "$(dirname "$0")/../lib/case.sh"

short() { local commit; commit=$(commit_of "$1"); echo "[${commit:0:10}](https://github.com/example-org/pia-maven-plugin/commit/$commit)"; }
listed() { in_summary check "- $(short "$1"): $2"; }
not_listed() { not_in_summary check "- $(short "$1")"; }
# look [OPTION...]
look() {
  release v1.0.0 "$BOTH" --only check "$@"
  succeeded check
  not_in_summary check "MESSAGE"
}
number_of_lines() { is "The number of commits in the list" "$1" "$(summary check | grep --count '^- \[')"; }

first=$(repo rev-list --max-parents=0 main)
direct=$(commit_of v1.3.0)

say "A commit after the tag, and the first commit of the repository"
look
in_summary check "The list of commits begins with the first commit of main."
listed "$first" "pushed without a pull request into main"
listed "$direct" "pushed without a pull request into main"
not_listed v1.0.0
number_of_lines 2

say "A merge that somebody has changed, and one that nobody has approved"
branch changed
echo "one" >"$ORIGIN/one.txt"
commit "MESSAGE of a branch"
repo checkout --quiet main
repo merge --quiet --no-ff --no-commit changed
echo "two" >"$ORIGIN/two.txt"
commit "MESSAGE of a changed merge"
pull_request 6 changed main
branch unread
commit "MESSAGE that nobody has read"
merge 7 unread
change '.reviews |= map(select(.pull != 7))'
branch squashed
echo "three" >"$ORIGIN/three.txt"
commit "MESSAGE in a branch"
repo checkout --quiet main
repo merge --quiet --squash squashed
commit "MESSAGE of a squashed pull request"
pull_request 8 squashed main
look
listed 'main^{/MESSAGE of a changed merge}' "contains something else than #6"
not_listed changed
listed 'main^{/#7}' "no maintainer other than the author has approved the last commit of #7"
not_listed main
number_of_lines 4

say "A commit below the tag, and below a test version that is only on GitHub Packages"
branch release-5.0.0
set_version 5.0.0
commit "MESSAGE of a release"
merge 10 release-5.0.0
repo tag v5.0.0
recorded 1.1.0-beta.1 no
stored_before 1.1.0-beta.1 24
release v5.0.0 "$BOTH" --only check
succeeded check
in_summary check "The list of commits begins with the first commit of main."
listed "$direct" "pushed without a pull request into main"
listed "$first" "pushed without a pull request into main"
number_of_lines 4

say "The list begins after a version that is on Maven Central and recorded"
published 1.1.0-beta.1
release v5.0.0 "$BOTH" --only check
in_summary check "The list of commits begins after the tag v1.1.0-beta.1."
listed "$direct" "pushed without a pull request into main"
not_listed "$first"
number_of_lines 3

say "A version that is on Maven Central without a GitHub Release does not count"
change '.releases = []'
release v5.0.0 "$BOTH" --only check
in_summary check "The list of commits begins with the first commit of main."
change '.central.uploads = [] | .packages = {}'

say "The commit directly after the one in HISTORY_BEGINS"
begin=$(commit_of "$direct~1")
release v5.0.0 "$BOTH" --only check --env "HISTORY_BEGINS=$begin"
in_summary check "The list of commits begins after $(short "$begin"), which HISTORY_BEGINS in release.yml names."
listed "$direct" "pushed without a pull request into main"
not_listed "$first"
number_of_lines 3

say "HISTORY_BEGINS names something else"
release v5.0.0 "$BOTH" --only check --env "HISTORY_BEGINS=$(commit_of v1.2.0)"
stopped check "which is not a commit of main."

say "GitHub does not name the pull requests of a commit"
fault "^GET api.github.com/.*/commits/$direct/pulls" '{"code": 500}'
release v5.0.0 "$BOTH" --only check
stopped check "GitHub gave no usable answer for commits/$direct/pulls"
no_faults

say "The commit lies behind more than 300 newer ones"
tree=$(repo rev-parse 'main^{tree}')
newest=$(commit_of main)
for _ in $(seq 301); do newest=$(repo commit-tree "$tree" -p "$newest" -m "MESSAGE of many"); done
repo checkout --quiet --detach
repo update-ref refs/heads/main "$newest"
repo checkout --quiet main
release v5.0.0 "$BOTH" --only check
succeeded check
in_summary check "**Only the newest 300 commits were looked at. There are older ones that this list does not cover.**"
not_listed "$direct"
number_of_lines 300
