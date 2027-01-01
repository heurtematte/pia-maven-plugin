#!/usr/bin/env bash
# FC-48: a test version cannot be completed after its signed files are gone.
source "$(dirname "$0")/../lib/case.sh"

say "The upload of a test version stops halfway"
fault '^PUT maven.pkg.github.com' '{"code": 500, "after": 10}'
release v1.1.0-beta.1 github-packages
result record success
unknown packages "GitHub Packages has not stored"
first=$(basename "$RUN")
no_faults

say "The files are still there: the failed job completes the version"
kept=$(get '.packages | tojson')
repeat failed
succeeded check build verify release record packages
stored 1.1.0-beta.1 24
change '.packages = $kept' --argjson kept "$kept"

say "GitHub has deleted the files of the run"
rm -r "$TEST_FOLDER"/artifacts/*
change '.packages = $kept' --argjson kept "$kept"
jq '.jobs.packages.result = "failure"' "$RUN/run.json" >"$RUN/run.json.new"
mv "$RUN/run.json.new" "$RUN/run.json"
repeat failed
result packages failure
requests '^PUT' 0
stored 1.1.0-beta.1 10

say "A new run"
release v1.1.0-beta.1 github-packages
stopped check "Only \"Re-run failed jobs\" of the run https://github.com/example-org/pia-maven-plugin/actions/runs/$first can"
stopped check "take a new number"
skipped build verify release record packages
nothing_sent

say "Nobody has recorded the version"
change '.releases = []'
release v1.1.0-beta.1 github-packages
stopped check "This version cannot be completed. Take a new number."
nothing_sent
stored 1.1.0-beta.1 10
