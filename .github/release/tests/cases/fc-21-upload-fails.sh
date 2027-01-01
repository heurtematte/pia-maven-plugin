#!/usr/bin/env bash
# FC-21: if the upload fails, the job runs again with the same built files.
source "$(dirname "$0")/../lib/case.sh"

say "Maven Central refuses the upload"
fault "$UPLOAD" '{"code": 500}'
release v1.0.0 "$BOTH"
unknown release "The upload has failed, and Maven Central lists none of this attempt."
skipped record packages
uploads 1.0.0 ""
no_faults
built=$TEST_FOLDER/artifacts/$(jq --raw-output .jobs.build.outputs.files "$RUN/run.json")

say "The failed jobs run again"
repeat failed
succeeded check build verify release record packages
maven sign pack upload
is "The jobs that have called Maven" release "$(cut -d: -f1 "$TEST_FOLDER/maven.log" | sort -u)"
for file in "$built"/*; do
  cmp "$file" "$(files_of_run)/$(basename "$file")" || fail "$(basename "$file") is another file."
done
requests "$PUBLICATION" 1
same_everywhere 1.0.0 packages

say "The upload arrives, but its answer gets lost, and Maven Central lists it late"
change '.central.lists_late = 3'
fault "$UPLOAD" '{"do": "lose", "times": 1}'
release v1.1.0-beta.1 "$BOTH"
result release failure
requests "$PUBLICATION" 0
requests "$REMOVAL" 1
uploads 1.1.0-beta.1 ""
no_faults
change '.central.lists_late = 0'

say "The failed jobs run again"
repeat failed
succeeded check build verify release record packages
requests "$PUBLICATION" 1
uploads 1.1.0-beta.1 PUBLISHED
