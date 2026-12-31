#!/usr/bin/env bash
# FC-27 and scenario 12 of Story 8: the environment has to refuse a run on a tag. GitHub itself decides
# about such a run, so this case only shows that no release starts while the settings would let it in.
source "$(dirname "$0")/../lib/case.sh"

say "A run on the tag"
release v1.0.0 "$BOTH" --ref refs/tags/v1.0.0
stopped check "Start the workflow on the branch main, not on refs/tags/v1.0.0."
skipped build verify release record packages
nothing_sent

say "Settings that let a tag in"
cd "$ORIGIN"
for policies in \
  '[{type: "branch", name: "main"}, {type: "tag", name: "v*"}]' \
  '[{type: "tag", name: "v*"}]' \
  '[{type: "tag", name: "main"}]' \
  '[{type: "branch", name: "main"}, {type: "tag", name: "main"}]'; do
  change ".environment_branches = $policies"
  script check-source.sh environment
  refuses "$policies" "has to accept the branch main and nothing else."
done

say "The workflow stops too"
release v1.0.0 "$BOTH"
stopped check "has to accept the branch main and nothing else."
skipped build verify release record packages
nothing_sent
