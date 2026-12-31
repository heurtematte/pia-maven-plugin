#!/usr/bin/env bash
# SEC-008a: no release starts while the rules for the main branch are switched off or incomplete.
source "$(dirname "$0")/../lib/case.sh"

good=$(get '.main_rules | tojson')
cd "$ORIGIN"
script check-source.sh rules
accepts "All rules"

# without FILTER MISSING
without() {
  change "$1"
  script check-source.sh rules
  refuses "$1" "The rules for the branch main are not all active. Missing: $2. docs/maintaining.md contains the list."
  change '.main_rules = $good' --argjson good "$good"
}
APPROVAL="a pull request with an approval"
STALE="Dismiss stale pull request approvals when new commits are pushed"
LAST="Require approval of the most recent reviewable push"
CHECK="the check All checks passed from GitHub Actions"

say "Each rule and each setting"
without '.main_rules = []' "no deletion, no force push, $APPROVAL, $STALE, $LAST, $CHECK"
without 'del(.main_rules[] | select(.type == "deletion"))' "no deletion"
without 'del(.main_rules[] | select(.type == "non_fast_forward"))' "no force push"
without 'del(.main_rules[] | select(.type == "pull_request"))' "$APPROVAL, $STALE, $LAST"
without '.main_rules[2].parameters.required_approving_review_count = 0' "$APPROVAL"
without '.main_rules[2].parameters.dismiss_stale_reviews_on_push = false' "$STALE"
without '.main_rules[2].parameters.require_last_push_approval = false' "$LAST"
without 'del(.main_rules[] | select(.type == "required_status_checks"))' "$CHECK"
without '.main_rules[3].parameters.required_status_checks[0].context = "Something else"' "$CHECK"
without '.main_rules[3].parameters.required_status_checks[0].integration_id = 4711' "$CHECK"
without 'del(.main_rules[3].parameters.required_status_checks[0].integration_id)' "$CHECK"

say "The rules come from two rule sets"
change '.main_rules[2].parameters.dismiss_stale_reviews_on_push = false
  | .main_rules[2].parameters.require_last_push_approval = false
  | .main_rules += [{type: "pull_request", ruleset_id: 9, parameters: {required_approving_review_count: 0,
      dismiss_stale_reviews_on_push: true, require_last_push_approval: true}},
    {type: "required_status_checks", ruleset_id: 9, parameters: {required_status_checks: [{context: "Another check"}]}}]'
script check-source.sh rules
accepts "Two rule sets that are complete together"

say "The workflow, for a new version and for one that is only completed"
change '.main_rules = []'
release v1.0.0 "$BOTH"
stopped check "The rules for the branch main are not all active."
skipped build verify release record packages
nothing_sent
published 1.0.0
release v1.0.0 "$BOTH"
stopped check "The rules for the branch main are not all active."
nothing_sent

say "GitHub gives no answer"
change '.main_rules = $good' --argjson good "$good"
fault '^GET api.github.com/.*/rules/' '{"code": 500}'
release v1.0.0 "$BOTH"
stopped check "GitHub gave no usable answer for rules/branches/main"
