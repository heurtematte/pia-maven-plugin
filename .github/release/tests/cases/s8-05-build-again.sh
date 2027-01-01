#!/usr/bin/env bash
# Story 8, scenario 5: a second build of the commit gives the same three JARs.
source "$(dirname "$0")/../lib/case.sh"

say "The build and the second build of the workflow, in two folders"
release v1.0.0 "$BOTH" --only check,build,verify --fresh
succeeded check build verify
in_summary verify "A second build without the tests gave the same three files."
built=$TEST_FOLDER/artifacts/$(jq --raw-output .jobs.build.outputs.files "$RUN/run.json")

say "Somebody else builds the tag later, on a computer with other settings"
later="$TEST_FOLDER/a folder with another name"
git clone --quiet --branch v1.0.0 "file://$ORIGIN" "$later" 2>/dev/null
find "$later" -name '*.java' -exec touch --date=2001-02-03 {} +
(
  umask 002
  cd "$later"
  TEST_JOB=later TZ=Pacific/Auckland LC_ALL=C USER=somebody-else MAVEN_OPTS="-Duser.home=$TEST_FOLDER/home -Duser.name=somebody-else" \
    "$LIB/bin/mvn" --batch-mode --no-transfer-progress verify
) >"$TEST_FOLDER/later.log" 2>&1 || fail "The build has failed: $(tail --lines=20 "$TEST_FOLDER/later.log")"
for file in "$built"/*; do
  cmp "$file" "$later/target/$(basename "$file")" || fail "$(basename "$file") is another file."
done
is "The number of files" 3 "$(find "$built" -type f | wc -l)"
