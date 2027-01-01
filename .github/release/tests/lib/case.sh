# Functions for the cases. `run.sh` starts a case with a folder of its own, a copy of the prepared
# repository, and a running server that plays GitHub, Maven Central and GitHub Packages.
#
# In the prepared repository, alice has started everything, and bob has approved and authorizes it.
# Both are maintainers. carol and dave can only push.
set -euo pipefail

: "${TEST_FOLDER:?Start the cases with .github/release/tests/run.sh}"
LIB=$TEST_SCRIPTS/tests/lib
ORIGIN=$TEST_FOLDER/origin
STATE=$TEST_FOLDER/state.json
COORDINATES=org.eclipse.csi:pia-maven-plugin
COMPONENT=pkg:maven/org.eclipse.csi/pia-maven-plugin
PLUGIN_PATH=org/eclipse/csi/pia-maven-plugin
BOTH=maven-central-and-github-packages

# ---- What a case prints --------------------------------------------------------------------------

say() { echo "- $*"; }

fail() {
  echo "  FAILED: $*"
  if [ -n "${RUN:-}" ]; then
    echo "  The run:"
    sed 's/^/    /' "$TEST_FOLDER/last-run"
    (cd "$RUN" && tail --lines=12 $(ls -t ./*.log | head -1) | cut -c1-400 | sed '/^::add-mask::/d; s/^/    | /') || true
  fi
  exit 1
}

# is TEXT EXPECTED FOUND
is() { [ "$2" = "$3" ] || fail "$1: expected '$2', found '$3'"; }

# ---- What the hosts know -------------------------------------------------------------------------

# change FILTER [OPTION OF jq...]: changes the state of the hosts.
change() {
  jq "${@:2}" "$1" "$STATE" >"$STATE.changed"
  mv "$STATE.changed" "$STATE"
}

get() { jq --raw-output "${@:2}" "$1" "$STATE"; }

# fault REQUEST JSON: the requests that fit the pattern get another answer. server.py explains JSON.
fault() { change '.faults += [{request: $request} + $fault]' --arg request "$1" --argjson fault "$2"; }

no_faults() { change '.faults = []'; }

# blob TEXT: keeps a content for one of the hosts, and prints its name.
blob() {
  local name
  name=$(printf '%s' "$1" | sha256sum | cut -d' ' -f1)
  mkdir -p "$TEST_FOLDER/blobs"
  printf '%s' "$1" >"$TEST_FOLDER/blobs/$name"
  echo "$name"
}

# has_upload NAME VERSION STATE [ARTIFACT]: somebody has uploaded this to Maven Central.
has_upload() {
  change '.last_number += 1 | .central.uploads += [{
      id: "earlier-\(.last_number)", name: $name, state: $state, component: "pkg:maven/org.eclipse.csi/\($artifact)@\($version)",
      errors: {}, files: {}, steps: 0 }]' \
    --arg name "$1" --arg version "$2" --arg state "$3" --arg artifact "${4:-pia-maven-plugin}"
}

# published VERSION: Maven Central delivers this version. Its files are only stand-ins.
published() {
  has_upload "$COORDINATES:$1 by hand" "$1" PUBLISHED
  change '.central.uploads[-1].files = {"\($path)/\($version)/pia-maven-plugin-\($version).pom": $blob}' \
    --arg path "$PLUGIN_PATH" --arg version "$1" --arg blob "$(blob "A file of $1")"
}

# recorded VERSION yes|no [changeable]: there is a GitHub Release. Its file says whether Maven Central has it.
recorded() {
  local text="Version: $COORDINATES:$1
Run: https://github.com/example-org/pia-maven-plugin/actions/runs/77
Published on Maven Central: $2
"
  change '.last_number += 2 | .releases = [{id: .last_number, tag_name: "v\($version)", draft: false, prerelease: false,
      immutable: ($kind == "immutable"), assets: [{id: (.last_number - 1), name: "pia-maven-plugin-\($version).txt", blob: $blob}]
    }] + .releases' --arg version "$1" --arg kind "${3:-immutable}" --arg blob "$(blob "$text")"
}

# stored_before VERSION COUNT: GitHub Packages has this number of files, in no special order.
stored_before() {
  local VERSION=$1 names
  names=$(NAMESPACE=org.eclipse.csi ARTIFACT=pia-maven-plugin VERSION=$1 bash -c '
    source "$1/common.sh"; all_files' - "$TEST_SCRIPTS" | jq --raw-input . | jq --slurp --compact-output ".[:$2]")
  change '.repository as $repository
    | .packages += ($names | map({key: "\($repository)/\($path)/\($version)/\(.)", value: $blob}) | from_entries)' \
    --argjson names "$names" --arg path "$PLUGIN_PATH" --arg version "$1" --arg blob "$(blob "A stored file")"
}

# ---- The repository ------------------------------------------------------------------------------

export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_NOSYSTEM=1
export GIT_AUTHOR_NAME=somebody GIT_AUTHOR_EMAIL=somebody@example.org
export GIT_COMMITTER_NAME=somebody GIT_COMMITTER_EMAIL=somebody@example.org

repo() { git -C "$ORIGIN" "$@"; }

commit_of() { repo rev-parse --verify --quiet "$1^{commit}"; }

# next_time: every commit has a fixed time, so that each run of the tests has the same commits.
next_time() {
  local number
  number=$(($(cat "$TEST_FOLDER/commits") + 1))
  echo "$number" >"$TEST_FOLDER/commits"
  export GIT_AUTHOR_DATE="$((1796083200 + number * 60)) +0000"
  export GIT_COMMITTER_DATE=$GIT_AUTHOR_DATE
}

# commit MESSAGE: commits everything in the folder of the repository, on the current branch.
commit() {
  next_time
  repo add --all
  repo commit --quiet --allow-empty --message "$1"
}

# set_version VERSION: only in the POM, without a commit.
set_version() {
  sed --in-place "0,/<version>[^<]*</s//<version>$1</" "$ORIGIN/pom.xml"
}

branch() { repo checkout --quiet -b "$1" "${2:-main}"; }

# merge NUMBER BRANCH [BASE]: merges the branch as a pull request does. alice has opened it, bob has
# approved it, and the checks have passed on main.
merge() {
  local number=$1 branch=$2 base=${3:-main}
  repo checkout --quiet "$base"
  next_time
  repo merge --quiet --no-ff --message "Merge pull request #$number" "$branch"
  pull_request "$number" "$branch" "$base"
  if [ "$base" = main ]; then checks_of "$(commit_of main)" success; fi
}

# pull_request NUMBER BRANCH BASE: GitHub knows the newest commit of BASE as the result of this pull request.
pull_request() {
  local result head commits
  result=$(commit_of "$3")
  head=$(commit_of "$2")
  commits=$(repo rev-list "$result^1..$result" | jq --raw-input . | jq --slurp --compact-output .)
  change '.pulls += [{number: $number, user: {login: "alice"}, head: {sha: $head}, merge_commit_sha: $result,
        merged_at: "2026-12-01T00:00:00Z", base: {ref: $base, repo: {full_name: .repository}}, commits: $commits}]
      | .reviews += [{pull: $number, state: "APPROVED", user: {login: "bob", type: "User"}, commit_id: $head,
        submitted_at: "2026-12-01T00:00:00Z"}]' \
    --argjson number "$1" --arg head "$head" --arg result "$result" --arg base "$3" --argjson commits "$commits"
}

# checks_of COMMIT RESULT [EVENT]: ci.yml has run for this commit.
checks_of() {
  change '.checks += [{id: (.checks | length), run_number: (.checks | length), head_sha: $commit, event: $event,
      head_branch: "main", status: "completed", conclusion: $result}]' \
    --arg commit "$1" --arg result "$2" --arg event "${3:-push}"
}

# move_tag TAG COMMIT: the rule that forbids this is off.
move_tag() { repo tag --force "$1" "$2" >/dev/null; }

# publish_keys NAME: KEYS on the main branch gets another content. `run.sh` has prepared the files.
publish_keys() {
  repo checkout --quiet main
  cp "$TEST_SHARED/keys/$1.asc" "$ORIGIN/KEYS"
  commit "Renew KEYS"
}

# secrets_of_environment FILTER: changes the secrets of the environment `release`.
secrets_of_environment() {
  jq "$1" "$TEST_FOLDER/environment-secrets.json" >"$TEST_FOLDER/changed.json"
  mv "$TEST_FOLDER/changed.json" "$TEST_FOLDER/environment-secrets.json"
}

no_token_of_central() {
  secrets_of_environment 'del(.CENTRAL_SONATYPE_TOKEN_USERNAME, .CENTRAL_SONATYPE_TOKEN_PASSWORD)'
}

# ---- Runs of the release workflow ----------------------------------------------------------------

RUN=
LINES_BEFORE=0

start_workflow() {
  LINES_BEFORE=$(wc -l <"$TEST_FOLDER/requests.log")
  : >"$TEST_FOLDER/maven.log"
  python3 "$LIB/run_workflow.py" "$@" >"$TEST_FOLDER/last-run" 2>&1 ||
    fail "The workflow could not run: $(tail --lines=5 "$TEST_FOLDER/last-run")"
  RUN=$TEST_FOLDER/runs/$(cat "$TEST_FOLDER/last-number")
  ATTEMPT=$(jq .attempt "$RUN/run.json")
}

# release TAG TARGET [OPTION...]: starts a new run. run_workflow.py lists the options.
release() { start_workflow start "$TEST_FOLDER" --tag "$1" --target "$2" "${@:3}"; }

# repeat failed|all [OPTION...]: repeats the last run, or the one that --run names.
repeat() { start_workflow repeat "$TEST_FOLDER" "$@"; }

# result JOB RESULT
result() { is "The result of the job $1" "$2" "$(sed --quiet "s/^$1 //p" "$RUN/jobs")"; }

succeeded() {
  local job
  ! grep --quiet ' failure$' "$RUN/jobs" || fail "A job has failed."
  for job in "$@"; do result "$job" success; done
}

skipped() {
  local job
  for job in "$@"; do result "$job" skipped; done
}

# ended TITLE JOB TEXT: the job has failed with a message that begins with this title and contains the text.
ended() {
  result "$2" failure
  [[ "$(grep --no-filename "^::error title=$1::" "$RUN/$ATTEMPT-$2-"*.log)" == *"$3"* ]] ||
    fail "The job $2 has no message '$1' with: $3"
}
stopped() { ended "Release stopped" "$@"; }
unknown() { ended "Result unknown" "$@"; }

# printed JOB TEXT
printed() {
  grep --quiet --no-filename --fixed-strings -- "$2" "$RUN/$ATTEMPT-$1-"*.log || fail "The job $1 has not printed: $2"
}

# summary JOB: prints the summary of the job.
summary() { cat "$RUN/$ATTEMPT-$1.summary" 2>/dev/null || true; }
in_summary() { [[ "$(summary "$1")" == *"$2"* ]] || fail "The summary of $1 does not say: $2"; }
not_in_summary() { [[ "$(summary "$1")" != *"$2"* ]] || fail "The summary of $1 says: $2"; }

# maven [CALL...]: exactly these calls of Maven in the job `release` of the last run, among sign, pack and upload.
# Any other call stays in the list as it is.
maven() {
  local found
  found=$(sed --quiet 's/^release: //p' "$TEST_FOLDER/maven.log" | sed --regexp-extended '
    s/.*maven-gpg-plugin:[^ ]*sign.*/sign/; s/.*skipUpload=true.*/pack/; s/.*deploymentName=.*/upload/
    ' | paste --serial --delimiters=' ')
  is "The calls of Maven" "$*" "$found"
}

# requests PATTERN COUNT: the last run has sent this number of requests that fit the pattern.
requests() {
  is "The number of requests $1" "$2" \
    "$(tail --lines="+$((LINES_BEFORE + 1))" "$TEST_FOLDER/requests.log" | grep --count --extended-regexp "$1" || true)"
}
UPLOAD='^POST central.sonatype.com/api/v1/publisher/upload'
PUBLICATION='^POST central.sonatype.com/api/v1/publisher/deployment/'
REMOVAL='^DELETE central.sonatype.com/api/v1/publisher/deployment/'
STORED='^PUT maven.pkg.github.com/.* -> 201'

# nothing_sent: the last run has stored, published and removed nothing on any host.
nothing_sent() { requests "$UPLOAD|$PUBLICATION|^(PUT|PATCH|DELETE) |^POST [^ ]*/releases" 0; }

# uploads VERSION STATES: the uploads of the plugin with this version that Maven Central has now.
uploads() {
  is "The uploads of $1 at Maven Central" "$2" \
    "$(get '[.central.uploads[] | select(.component == $component) | .state] | join(" ")' --arg component "$COMPONENT@$1")"
}

# stored VERSION COUNT: the number of files on GitHub Packages.
stored() {
  is "The files of $1 on GitHub Packages" "$2" \
    "$(get '[.packages | keys[] | select(contains($path))] | length' --arg path "/$PLUGIN_PATH/$1/")"
}

# github_release VERSION none|draft|immutable|changeable
github_release() {
  is "The GitHub Release of $1" "$2" "$(get '
    [.releases[] | select(.tag_name == "v" + $version)
      | if .draft then "draft" elif .immutable then "immutable" else "changeable" end] | first // "none"' --arg version "$1")"
}

# record_of VERSION: prints the file that is attached to the GitHub Release.
record_of() {
  cat "$TEST_FOLDER/blobs/$(get '.releases[] | select(.tag_name == "v" + $version) | .assets[0].blob' --arg version "$1")"
}

# files_of_run: prints the folder with the 24 files that the job `release` has handed over.
files_of_run() { echo "$TEST_FOLDER/artifacts/$(jq --raw-output .jobs.release.outputs.files "$RUN/run.json")"; }

# same_everywhere VERSION [packages]: Maven Central, and if wanted GitHub Packages, has the 24 files of the run.
same_everywhere() {
  local folder expected
  folder=$(files_of_run)
  expected=$(cd "$folder" && sha256sum -- * | sort --key=2)
  is "The number of files of the run" 24 "$(wc -l <<<"$expected")"
  is "The files on Maven Central" "$expected" "$(get '
    .central.uploads[] | select(.state == "PUBLISHED" and .component == $component) | .files | to_entries[]
    | "\(.value)  \(.key | split("/") | last)"' --arg component "$COMPONENT@$1" | sort --key=2)"
  [ $# = 1 ] || same_on_packages "$1"
}
same_on_packages() {
  is "The files on GitHub Packages" "$(cd "$(files_of_run)" && sha256sum -- * | sort --key=2)" "$(get '
    .packages | to_entries[] | select(.key | contains($path)) | "\(.value)  \(.key | split("/") | last)"' \
    --arg path "/$PLUGIN_PATH/$1/" | sort --key=2)"
}

# ---- One script alone ----------------------------------------------------------------------------

# script NAME [ARGUMENT...]: runs a script of .github/release in the current folder, with the settings of the
# workflow and the token of a job that can read everything. Sets ENDED, OUTPUT and MESSAGES.
script() {
  ENDED=0
  env --ignore-environment \
    PATH="$LIB/bin:$PATH" LANG=C.UTF-8 HOME="$TEST_FOLDER/home" GNUPGHOME="$TEST_FOLDER/gnupg" \
    GH_CONFIG_DIR="$TEST_FOLDER/gh" TMPDIR="$TEST_FOLDER/temp" GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_NOSYSTEM=1 \
    GH_HOST=github.localhost HTTP_PROXY="http://$TEST_SERVER" HTTPS_PROXY="http://$TEST_SERVER" JAVA_HOME="${JAVA_HOME:-}" \
    GH_TELEMETRY=false MAVEN_OPTS="-Duser.home=$TEST_FOLDER/home" \
    TEST_FOLDER="$TEST_FOLDER" TEST_SERVER="$TEST_SERVER" TEST_CURL="$TEST_CURL" TEST_DATE="$TEST_DATE" \
    TEST_MAVEN="$TEST_MAVEN" TEST_REPOSITORY="$TEST_REPOSITORY" TEST_JOB=script \
    GITHUB_REPOSITORY="$(get .repository)" GITHUB_SERVER_URL=https://github.com GITHUB_ACTOR=alice \
    GITHUB_TRIGGERING_ACTOR=alice GITHUB_RUN_ID=900 GH_TOKEN=token-of-a-script GITHUB_TOKEN=token-of-a-script \
    MAINTAINER_ROLES='admin maintain' NAMESPACE=org.eclipse.csi ARTIFACT=pia-maven-plugin GOAL=publish-sbom \
    CENTRAL_NAMESPACE=org.eclipse.csi VERSION="${VERSION:-1.0.0}" "${SETTINGS[@]}" \
    bash "$TEST_SCRIPTS/$1" "${@:2}" >"$TEST_FOLDER/script.out" 2>"$TEST_FOLDER/script.err" || ENDED=$?
  OUTPUT=$(cat "$TEST_FOLDER/script.out")
  MESSAGES=$(cat "$TEST_FOLDER/script.err")
}
SETTINGS=(NOTHING=)

# accepts TEXT / refuses TEXT MESSAGE: what the last script has done.
accepts() { [ "$ENDED" = 0 ] || fail "$1: refused with $ENDED: $MESSAGES"; }
refuses() {
  [ "$ENDED" = 10 ] || fail "$1: ended with $ENDED, and not with 10: $OUTPUT $MESSAGES"
  [[ "$MESSAGES" == *"$2"* ]] || fail "$1: the message does not contain '$2': $MESSAGES"
}
