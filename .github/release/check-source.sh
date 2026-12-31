#!/usr/bin/env bash
# Checks who starts a release and what is released, before any credential is available.
#
#   check-source.sh starter              the persons who started and repeated the run are maintainers
#   check-source.sh environment          the environment `release` protects its secrets
#   check-source.sh rules                the rules for the main branch are active
#   check-source.sh tag TAG              TAG is a protected version of a merged commit.
#                                        Prints commit=... and version=...
#   check-source.sh pom COMMIT           the POM of COMMIT has this version and a fixed build time
#   check-source.sh merged COMMIT PLAN   a pull request has brought COMMIT to the main branch. For the
#                                        plan `new`, it is also approved and its checks have passed
#   check-source.sh lists                prints the commits that nobody has approved, and the versions
#                                        that nobody has recorded, as a part of the summary
#   check-source.sh unmoved TAG COMMIT TEXT
#                                        TAG still points to COMMIT. TEXT says what is done if not
#
# Runs in a complete clone, at the commit of the main branch with which the run has started.
# Environment: that of common.sh, and GITHUB_ACTOR, GITHUB_TRIGGERING_ACTOR, GITHUB_SERVER_URL and
# HISTORY_BEGINS.
HERE=$(dirname "${BASH_SOURCE[0]}")
source "$HERE/common.sh"

MAIN=main
ENVIRONMENT=release
CHECKS=ci.yml
REQUIRED_CHECK='All checks passed'
GITHUB_ACTIONS_APP=15368
# GitHub can limit the token of a run to 1,000 requests in an hour.
MOST_COMMITS=300

# Semantic Versioning without build metadata, which Maven and the address of a file do not like.
NUMBER='(0|[1-9][0-9]*)'
IDENTIFIER='(0|[1-9][0-9]*|[0-9]*[A-Za-z-][0-9A-Za-z-]*)'
VERSION_PATTERN="^$NUMBER\.$NUMBER\.$NUMBER(-$IDENTIFIER(\.$IDENTIFIER)*)?\$"

starter() {
  local person
  for person in "$GITHUB_ACTOR" "$GITHUB_TRIGGERING_ACTOR"; do
    is_maintainer "$person" ||
      stop "$person is not a maintainer of this repository. A maintainer has to start the release."
  done
}

environment() {
  local settings branches
  settings=$(ask "environments/$ENVIRONMENT")
  jq --exit-status '
    [.protection_rules[]? | select(.type == "required_reviewers")]
    | length == 1 and .[0].prevent_self_review == true and (.[0].reviewers | length) > 0
    ' <<<"$settings" >"$WORK/ignored" ||
    stop "The environment $ENVIRONMENT needs required reviewers and the setting 'Prevent self-review'."
  jq --exit-status '.can_admins_bypass == false' <<<"$settings" >"$WORK/ignored" ||
    stop "Administrators can bypass the rules of the environment $ENVIRONMENT."
  jq --exit-status '.deployment_branch_policy.custom_branch_policies == true' <<<"$settings" >"$WORK/ignored" ||
    stop "The environment $ENVIRONMENT does not use 'Selected branches and tags'."
  branches=$(ask "environments/$ENVIRONMENT/deployment-branch-policies?per_page=100" \
    --jq '[.branch_policies[] | "\(.type) \(.name)"] | join(", ")')
  [ "$branches" = "branch $MAIN" ] ||
    stop "The environment $ENVIRONMENT has to accept the branch $MAIN and nothing else. It accepts: ${branches:-nothing}."
}

# GitHub lists the active rules of the repository and of the organization, but not who can bypass
# them. A setting counts if one of the rules has it, because GitHub then applies it.
rules() {
  local active missing
  active=$(ask_all "rules/branches/$MAIN?per_page=100")
  missing=$(jq --raw-output --arg check "$REQUIRED_CHECK" --argjson app "$GITHUB_ACTIONS_APP" '
    def rule(kind; setting): any(.[]; .type == kind and (.parameters | setting));
    [ if rule("deletion"; true) then empty else "no deletion" end,
      if rule("non_fast_forward"; true) then empty else "no force push" end,
      if rule("pull_request"; .required_approving_review_count >= 1) then empty
        else "a pull request with an approval" end,
      if rule("pull_request"; .dismiss_stale_reviews_on_push == true) then empty
        else "Dismiss stale pull request approvals when new commits are pushed" end,
      if rule("pull_request"; .require_last_push_approval == true) then empty
        else "Require approval of the most recent reviewable push" end,
      if rule("required_status_checks";
          any(.required_status_checks[]?; .context == $check and .integration_id == $app)) then empty
        else "the check \($check) from GitHub Actions" end
    ] | join(", ")' <<<"$active")
  [ -z "$missing" ] ||
    stop "The rules for the branch $MAIN are not all active. Missing: $missing. docs/maintaining.md contains the list."
}

tag() {
  local tag=$1 version=${1#v} commit
  [[ "$tag" == v* && "$version" =~ $VERSION_PATTERN ]] ||
    stop "The tag '$tag' is not v and a version such as 1.0.0 or 1.0.0-beta.1."
  [[ "$version" != *SNAPSHOT* ]] || stop "$version is a SNAPSHOT version. It cannot be released."
  commit=$(commit_of_tag "$tag" "Nothing is released.")
  is_protected || stop "No active rule protects the tags v* against changes and deletion."
  git merge-base --is-ancestor "$commit" HEAD 2>/dev/null ||
    stop "The commit $commit of the tag $tag has not been merged into $MAIN."
  echo "commit=$commit"
  echo "version=$version"
}

# is_protected: an active rule for the tags v* has no exception for a name, and forbids both.
is_protected() {
  local rule ids content
  ids=$(ask_all 'rulesets?targets=tag&includes_parents=true&per_page=100') || exit
  ids=$(jq '.[] | select(.enforcement == "active" and .target == "tag") | .id' <<<"$ids") || exit
  for rule in $ids; do
    content=$(ask "rulesets/$rule?includes_parents=true") || exit
    if jq --exit-status '
        (.conditions.ref_name | (.exclude | length) == 0
          and any(.include[]; . == "~ALL" or . == "refs/tags/v*" or . == "refs/tags/*"))
        and ([.rules[].type] | contains(["update", "deletion"]))
        ' <<<"$content" >"$WORK/ignored"; then
      return 0
    fi
  done
  return 1
}

pom() {
  local commit=$1 found
  git show "$commit:pom.xml" >"$WORK/pom.xml" 2>/dev/null || stop "The commit $commit has no pom.xml."
  found=$(python3 -I -c '
import sys
from xml.etree import ElementTree

NAMESPACE = "{http://maven.apache.org/POM/4.0.0}"
project = ElementTree.parse(sys.argv[1]).getroot()
time = "properties/{0}project.build.outputTimestamp".format(NAMESPACE)
for path in ("version", time):
    print((project.findtext(NAMESPACE + path) or "none").strip())
' "$WORK/pom.xml" 2>/dev/null) || stop "The POM of $commit cannot be read."
  [ "$(sed -n 1p <<<"$found")" = "$VERSION" ] ||
    stop "The POM of $commit has the version $(sed -n 1p <<<"$found"), not $VERSION."
  [[ "$(sed -n 2p <<<"$found")" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9:]{8}Z$ ]] ||
    stop "The POM of $commit has no fixed project.build.outputTimestamp, so nobody can repeat the build."
}

# ---- Pull requests -------------------------------------------------------------------------------

# pull_requests_of COMMIT: prints one line for each merged pull request that GitHub names for COMMIT:
# number, author, last commit, result and branch. The branch is "main" also for an upper part of a
# stack on the main branch, where GitHub names the branch below as the base.
pull_requests_of() {
  local all
  all=$(ask_all "commits/$1/pulls?per_page=100") || exit
  jq --raw-output --arg main "$MAIN" --arg here "$GITHUB_REPOSITORY" '
    .[]
    | select(.merged_at != null and (.base.repo.full_name | ascii_downcase) == ($here | ascii_downcase))
    | (if .stack.base.ref == $main then $main else .base.ref end) as $branch
    | "\(.number) \(.user.login // "ghost") \(.head.sha) \(.merge_commit_sha) \($branch)"' <<<"$all"
}

# APPROVED_BY[number]: the maintainer who has approved the last commit of a pull request, or "-".
declare -A APPROVED_BY=()

find_approval() { # NUMBER AUTHOR LAST_COMMIT
  local number=$1 reviews people person
  [ -z "${APPROVED_BY[$number]:-}" ] || return 0
  reviews=$(ask_all "pulls/$number/reviews?per_page=100") || exit
  # The last word of each person counts, except a mere comment.
  people=$(jq --raw-output --arg author "$2" --arg last "$3" '
    [.[] | select(.user.type == "User" and .user.login != $author and .state != "COMMENTED")]
    | group_by(.user.login)[] | max_by(.submitted_at)
    | select(.state == "APPROVED" and .commit_id == $last) | .user.login' <<<"$reviews") || exit
  APPROVED_BY[$number]=-
  for person in $people; do
    if is_maintainer "$person"; then
      APPROVED_BY[$number]=$person
      return 0
    fi
  done
}

merged() {
  local commit=$1 plan=$2 found number author last result branch into_main= other=
  found=$(pull_requests_of "$commit")
  while read -r number author last result branch; do
    [ "$result" = "$commit" ] || continue
    if [ "$branch" = "$MAIN" ]; then
      into_main=yes
      break
    fi
    other="Pull request #$number was merged into the branch $branch, not into $MAIN."
  done <<<"$found"
  [ -n "$into_main" ] ||
    stop "The commit $commit is not the result of a pull request into $MAIN. $other" \
      "Tag the commit that GitHub has created when it merged the pull request of the release."

  # The signature of a version that is only completed takes the place of the approval and of the
  # checks. GitHub deletes old results, and a person can have left the project since.
  [ "$plan" = new ] || return 0
  find_approval "$number" "$author" "$last"
  [ "${APPROVED_BY[$number]}" != - ] ||
    stop "No maintainer other than the author has approved the last commit of pull request #$number."
  checks_passed "$commit"
}

checks_passed() {
  local runs result
  runs=$(ask_all "actions/workflows/$CHECKS/runs?head_sha=$1&event=push&branch=$MAIN&per_page=100" '.workflow_runs[]')
  result=$(jq --raw-output 'max_by(.run_number) | if . == null then "no run found" else .conclusion // .status end' <<<"$runs")
  [ "$result" = success ] ||
    stop "The checks of $CHECKS have not passed for the commit $1 on $MAIN ($result)."
}

# ---- The two lists for the person who authorizes -------------------------------------------------

lists() {
  local central releases recorded foreign begin=
  central=$(bash "$HERE/central.sh" versions)
  releases=$(ask_all 'releases?per_page=100')
  recorded=$(jq --raw-output '.[] | select(.immutable == true) | .tag_name | ltrimstr("v")' <<<"$releases")
  sort -u <<<"$central" | sed '/^$/d' >"$WORK/central"
  sort -u <<<"$recorded" | sed '/^$/d' >"$WORK/recorded"

  echo "### What nobody has approved or recorded"
  echo
  find_begin
  list_commits "$begin"
  echo
  foreign=$(comm -23 "$WORK/central" "$WORK/recorded" | paste --serial --delimiters=' ' | sed 's/ /, /g')
  if [ -n "$foreign" ]; then
    echo "Maven Central has these versions, but no immutable GitHub Release records them: $foreign." \
      "Either a run of this workflow has not finished: complete the version. Or somebody has published" \
      "it in another way: docs/release.md says what to do."
  else
    echo "Every version on Maven Central has an immutable GitHub Release."
  fi
  echo
}

# find_begin: sets `begin` to the commit after which the list begins, and says where this is. A test
# version that is only on GitHub Packages does not count.
find_begin() {
  local version commit distance nearest= name=
  while read -r version; do
    commit=$(git rev-parse --quiet --verify "refs/tags/v$version^{commit}") || continue
    git merge-base --is-ancestor "$commit" HEAD || continue
    distance=$(git rev-list --count "$commit..HEAD")
    if [ -z "$nearest" ] || [ "$distance" -lt "$nearest" ]; then
      nearest=$distance begin=$commit name=v$version
    fi
  done < <(comm -12 "$WORK/central" "$WORK/recorded")

  if [ -n "$name" ]; then
    echo "The list of commits begins after the tag $name."
  elif [ -n "${HISTORY_BEGINS:-}" ]; then
    begin=$HISTORY_BEGINS
    git merge-base --is-ancestor "$begin" HEAD 2>/dev/null ||
      stop "HISTORY_BEGINS in release.yml names $begin, which is not a commit of $MAIN."
    echo "The list of commits begins after $(link "$begin"), which HISTORY_BEGINS in release.yml names."
  else
    echo "The list of commits begins with the first commit of $MAIN."
  fi
}

link() { echo "[${1:0:10}]($GITHUB_SERVER_URL/$GITHUB_REPOSITORY/commit/$1)"; }

# list_commits BEGIN: a commit stands before its parents, so each one knows whether it needs a look.
list_commits() {
  local commits commit parents parent count=0 older= found=0
  local -A look=()
  commits=$(git rev-list --topo-order --parents HEAD ${1:+"^$1"})
  look[$(git rev-parse HEAD)]=yes
  while read -r commit parents; do
    [ -n "${look[$commit]:-}" ] || continue
    if [ "$count" -ge "$MOST_COMMITS" ]; then
      older=yes
      break
    fi
    count=$((count + 1))
    # shellcheck disable=SC2086 # the parents are separate arguments
    explain "$commit" $parents
    for parent in $NEXT; do look[$parent]=yes; done
    [ -n "$REASON" ] || continue
    if [ "$found" = 0 ]; then
      echo "These commits did not come through a pull request whose last commit a maintainer has" \
        "approved. Look at each of them before you authorize the release:"
      echo
    fi
    found=$((found + 1))
    echo "- $(link "$commit"): $REASON"
  done <<<"$commits"
  if [ "$found" = 0 ]; then
    echo "Every commit in it came through a pull request whose last commit a maintainer has approved."
  fi
  if [ -n "$older" ]; then
    echo
    echo "**Only the newest $MOST_COMMITS commits were looked at. There are older ones that this list does not cover.**"
  fi
}

# explain COMMIT PARENT...: sets REASON, which is empty for a commit from an approved pull request,
# and NEXT, the parents that need a look. What a merge has brought in needs none if the merge is
# exactly the pull request.
explain() {
  local commit=$1 found number author last _ branch
  REASON="pushed without a pull request into $MAIN"
  NEXT=${*:2}
  found=$(pull_requests_of "$commit") || exit
  while read -r number author last _ branch; do
    [ "$branch" = "$MAIN" ] || continue
    if ! is_exactly "$last" "$@"; then
      REASON="contains something else than #$number"
      continue
    fi
    NEXT=${2:-}
    find_approval "$number" "$author" "$last"
    if [ "${APPROVED_BY[$number]}" != - ]; then
      REASON=
      return
    fi
    REASON="no maintainer other than the author has approved the last commit of #$number"
  done <<<"$found"
}

# is_exactly LAST COMMIT PARENT...: COMMIT is no more than the pull request with the last commit LAST.
# GitHub can also name a pull request for what somebody has pushed by hand: a merge that contains
# more, or a commit on top of the pull request.
is_exactly() {
  local last=$1 commit=$2 first=${3:-} second=${4:-} content
  if [ -n "$second" ]; then
    [ "$second" = "$last" ] || return 1
    content=$(git merge-tree --write-tree --no-messages "$first" "$second" 2>/dev/null) || return 1
    [ "$content" = "$(git rev-parse "$commit^{tree}")" ]
  else
    [ "$commit" = "$last" ] || ! git merge-base --is-ancestor "$last" "$commit" 2>/dev/null
  fi
}

case "${1:-} $#" in
  "starter 1" | "environment 1" | "rules 1" | "tag 2" | "pom 2" | "merged 3" | "lists 1" | "unmoved 4") "$@" ;;
  *) wrong_arguments "check-source.sh starter|environment|rules|tag TAG|pom COMMIT|merged COMMIT PLAN|lists|unmoved TAG COMMIT TEXT" ;;
esac
