#!/usr/bin/env bash
# Tests the release without GitHub, Maven Central and GitHub Packages.
#
#   run.sh [NAME...]    runs every case in the folder `cases`, or those whose names begin with NAME
#
# Each case runs the real steps of release.yml, or one of the scripts, with a throwaway key against a
# server on this computer. Nothing here can use a login or a key of the person who starts it: every
# case has three new, empty folders as HOME, GNUPGHOME and GH_CONFIG_DIR. Maven downloads its plugins
# from Maven Central as in every build.
#
# Environment:
#
#   MAVEN_REPOSITORY   the local repository of Maven. The default is that of the caller
#   CASES_AT_ONCE      how many cases run at the same time. The default is one for each processor
#   KEEP               if it is not empty, the folder with everything that the cases have done stays
set -euo pipefail
shopt -s nullglob
unset GH_TOKEN GITHUB_TOKEN GH_HOST MAVEN_ARGS MAVEN_OPTS

TESTS=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)

# leaks TEXT SECRETS: prints how many lines of the file TEXT contain one of the lines of the file SECRETS.
# GitHub reads a line that begins with ::add-mask:: as a command and does not print its value.
leaks() { sed '/^::add-mask::/d' "$1" | grep --count --fixed-strings --file="$2" || true; }

# run_case FILE: also called for each case in a process of its own.
run_case() {
  local file=$1 name result=ok server started=$SECONDS
  name=$(basename "$file" .sh)
  export TEST_FOLDER=$TEST_SHARED/cases/$name
  mkdir -p "$TEST_SHARED/cases"
  cp -r "$TEST_SHARED/template" "$TEST_FOLDER"
  sed --in-place "s|\"origin\": \".*\"|\"origin\": \"$TEST_FOLDER/origin\"|" "$TEST_FOLDER/state.json"
  python3 -I "$TESTS/lib/server.py" "$TEST_FOLDER" &
  server=$!
  while [ ! -e "$TEST_FOLDER/address" ]; do "$TEST_SLEEP" 0.05; done
  TEST_SERVER=$(cat "$TEST_FOLDER/address")
  export TEST_SERVER

  bash "$file" >"$TEST_FOLDER/output" 2>&1 || result=FAILED
  kill "$server"
  wait "$server" 2>/dev/null || true

  if grep --extended-regexp '^CONNECT|THE SERVER OF THE TESTS HAS FAILED|GOT A CREDENTIAL' \
    "$TEST_FOLDER/requests.log" >>"$TEST_FOLDER/output"; then
    echo "  FAILED: a program wanted to reach a real host, a credential went to a wrong one, or the server failed." >>"$TEST_FOLDER/output"
    result=FAILED
  fi
  cat "$TEST_FOLDER/output" "$TEST_FOLDER"/runs/*/*.log "$TEST_FOLDER"/runs/*/*.summary "$TEST_FOLDER"/script.* >"$TEST_FOLDER/everything"
  if [ "$(leaks "$TEST_FOLDER/everything" "$TEST_FOLDER/secrets")" != 0 ]; then
    echo "  FAILED: the output or a summary contains a secret." >>"$TEST_FOLDER/output"
    result=FAILED
  fi
  # One text for each case, because several of them end at the same time.
  if [ "$result" = ok ]; then
    echo "ok      $name ($((SECONDS - started)) s)"
  else
    echo "$result  $name ($((SECONDS - started)) s)"$'\n'"$(cat "$TEST_FOLDER/output")"
    return 1
  fi
}

if [ "${1:-}" = --case ]; then
  run_case "$2"
  exit
fi

# ---- What the cases need -------------------------------------------------------------------------

for program in curl date gh git gpg java jq mvn python3 sleep unzip; do
  command -v "$program" >/dev/null || { echo "The tests of the release need the program $program."; exit 2; }
done
TEST_SCRIPTS=$(dirname "$TESTS")
TEST_CURL=$(command -v curl)
TEST_DATE=$(command -v date)
TEST_SLEEP=$(command -v sleep)
TEST_MAVEN=$(command -v mvn)
TEST_REPOSITORY=${MAVEN_REPOSITORY:-$HOME/.m2/repository}
TEST_SHARED=$(mktemp -d)
export TEST_SCRIPTS TEST_CURL TEST_DATE TEST_SLEEP TEST_MAVEN TEST_REPOSITORY TEST_SHARED
export JAVA_HOME=${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")}
export PYTHONDONTWRITEBYTECODE=1

at_the_end() {
  if [ -n "${KEEP:-}" ]; then echo "Everything is kept in $TEST_SHARED"; else rm -rf "$TEST_SHARED"; fi
}
trap at_the_end EXIT

cases=()
for file in "$TESTS"/cases/*.sh; do
  [ $# -gt 0 ] || cases+=("$file")
  for name in "$@"; do
    [[ "$(basename "$file")" != "$name"* ]] || { cases+=("$file"); break; }
  done
done
[ ${#cases[@]} -gt 0 ] || { echo "FAILED  There is no case to run."; exit 1; }

echo "Preparing the keys and the repository"
bash "$TESTS/lib/prepare.sh" "$(cd "$TEST_SCRIPTS/../.." && pwd)" >"$TEST_SHARED/prepare.log" 2>&1 || {
  cat "$TEST_SHARED/prepare.log"
  exit 1
}

# The search for secrets has to find each of them, also in the middle of a line.
number=0
while IFS= read -r secret; do
  number=$((number + 1))
  printf 'text%stext\n' "$secret" >"$TEST_SHARED/prepared"
  [ "$(leaks "$TEST_SHARED/prepared" "$TEST_SHARED/template/secrets")" = 1 ] ||
    { echo "FAILED  The search for secrets does not find secret $number."; exit 1; }
done <"$TEST_SHARED/template/secrets"
[ "$number" -gt 10 ] || { echo "FAILED  The list of secrets is not complete."; exit 1; }

# ---- The cases -----------------------------------------------------------------------------------

# The first case runs alone, so that Maven downloads each plugin only once.
failed=0
bash "$TESTS/run.sh" --case "${cases[0]}" || failed=1
if [ ${#cases[@]} -gt 1 ]; then
  printf '%s\0' "${cases[@]:1}" |
    xargs --null --max-args=1 --max-procs="${CASES_AT_ONCE:-$(nproc)}" bash "$TESTS/run.sh" --case || failed=1
fi
if [ "$failed" = 0 ]; then echo "All ${#cases[@]} cases passed."; else echo "FAILED  At least one case has failed."; fi
exit "$failed"
