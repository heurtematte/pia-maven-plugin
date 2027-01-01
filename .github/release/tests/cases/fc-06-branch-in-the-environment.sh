#!/usr/bin/env bash
# FC-06: the environment has to refuse a run from another branch. GitHub itself decides about such a
# run, so this case only shows that no release starts while the settings would let it in.
source "$(dirname "$0")/../lib/case.sh"

say "A run from another branch"
release v1.0.0 "$BOTH" --ref refs/heads/feature
stopped check "Start the workflow on the branch main, not on refs/heads/feature."
skipped build verify release record packages
nothing_sent

good=$(get '{environment, environment_branches} | tojson')
cd "$ORIGIN"
script check-source.sh environment
accepts "The settings that docs/release.md describes"

# refused_with FILTER MESSAGE
refused_with() {
  change "$1"
  script check-source.sh environment
  refuses "$1" "$2"
  change '. + $good' --argjson good "$good"
}
say "Settings that let another branch in"
only="has to accept the branch main and nothing else."
refused_with '.environment_branches += [{type: "branch", name: "release/*"}]' "$only"
refused_with '.environment_branches += [{type: "branch", name: "*"}]' "$only"
refused_with '.environment_branches = [{type: "branch", name: "*"}]' "$only"
refused_with '.environment_branches = [{type: "branch", name: "main*"}]' "$only"
refused_with '.environment_branches = []' "It accepts: nothing."
refused_with '.environment.deployment_branch_policy = {protected_branches: true, custom_branch_policies: false}' "'Selected branches and tags'"
refused_with '.environment.deployment_branch_policy = null' "'Selected branches and tags'"

say "Settings with which one person can release alone"
refused_with '.environment.protection_rules = []' "needs required reviewers"
refused_with '.environment.protection_rules[0].prevent_self_review = false' "'Prevent self-review'"
refused_with '.environment.protection_rules[0].reviewers = []' "needs required reviewers"
refused_with '.environment.can_admins_bypass = true' "Administrators can bypass the rules"
refused_with 'del(.environment.can_admins_bypass)' "Administrators can bypass the rules"

say "The setting is changed after the checks: the job with the secrets looks again"
release v1.0.0 "$BOTH" --before 'release=change ".environment_branches += [{type: \"branch\", name: \"*\"}]"'
succeeded_before() { result check success && result build success && result verify success; }
succeeded_before
stopped release "$only"
skipped record packages
maven
nothing_sent
