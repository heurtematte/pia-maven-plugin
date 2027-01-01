#!/usr/bin/env bash
# Every other refusal of the checks before the credentials, and of the authorization.
source "$(dirname "$0")/../lib/case.sh"

prepared=$(cat "$STATE")
# refused MESSAGE [TAG [OPTION...]]: the workflow stops in `check`. Then the hosts are as before.
refused() {
  release "${2:-v1.0.0}" "$BOTH" "${@:3}"
  stopped check "$1"
  skipped build verify release record packages
  nothing_sent
  echo "$prepared" >"$STATE"
}
# with FILTER MESSAGE [TAG]
with() {
  change "$1"
  refused "${@:2}"
}

say "Who starts the run"
refused "carol is not a maintainer of this repository." v1.0.0 --by carol
with '.roles.alice = "triage"' "alice is not a maintainer of this repository."
with 'del(.roles.alice)' "GitHub gave no usable answer for collaborators/alice/permission."
release v1.0.0 "$BOTH" --only check --by carol --env "MAINTAINER_ROLES=admin maintain write"
succeeded check
release v1.0.0 "$BOTH" --only check --by bob
succeeded check
repeat all --by dave --only check
stopped check "dave is not a maintainer of this repository."

say "A secret outside of the environment"
for name in GPG_PRIVATE_KEY GPG_PASSPHRASE CENTRAL_SONATYPE_TOKEN_USERNAME CENTRAL_SONATYPE_TOKEN_PASSWORD; do
  jq --null-input --arg name "$name" '{($name): "a value"}' >"$TEST_FOLDER/repository-secrets.json"
  refused "A secret of the release is visible outside of the environment release."
done
rm "$TEST_FOLDER/repository-secrets.json"

say "The tag"
refused "The tag v7.0.0 does not exist, or GitHub gave no answer." v7.0.0
refused "The tag 'nightly' is not v and a version" nightly
refused "2.0.0-SNAPSHOT is a SNAPSHOT version." v2.0.0-SNAPSHOT
for tag in 1.0.0 v1.0 v1.0.0.0 v01.0.0 v1.0.0- v1.0.0-01 v1.0.0+5 'v1.0.0 ' 'v1.0.0;id' 'v1.0.0/../v1.3.0' "v1.0.0"$'\n'"x"; do
  refused "is not v and a version" "$tag"
done
repo tag v1.0.1 "v1.0.0^{tree}"
refused "The tag v1.0.1 does not point to a commit." v1.0.1

say "The rule for the tags"
unprotected="No active rule protects the tags v* against changes and deletion."
with '.tag_rules = []' "$unprotected"
with '.tag_rules[0].enforcement = "evaluate"' "$unprotected"
with '.tag_rules[0].enforcement = "disabled"' "$unprotected"
with '.tag_rules[0].rules = [{type: "deletion"}]' "$unprotected"
with '.tag_rules[0].rules = [{type: "update"}]' "$unprotected"
with '.tag_rules[0].conditions.ref_name.include = ["refs/tags/v2*"]' "$unprotected"
with '.tag_rules[0].conditions.ref_name.exclude = ["refs/tags/v1.0.0"]' "$unprotected"

say "The POM"
branch release-6.0.0
sed --in-place '/<project.build.outputTimestamp>/d' "$ORIGIN/pom.xml"
set_version 6.0.0
commit "Release 6.0.0"
merge 6 release-6.0.0
repo tag v6.0.0
repo tag v6.0.1
branch release-6.0.2
echo "no POM" >"$ORIGIN/pom.xml"
commit "Release 6.0.2"
merge 7 release-6.0.2
repo tag v6.0.2
prepared=$(cat "$STATE")
refused "The POM of $(commit_of v6.0.1) has the version 6.0.0, not 6.0.1." v6.0.1
refused "has no fixed project.build.outputTimestamp, so nobody can repeat the build." v6.0.0
refused "The POM of $(commit_of v6.0.2) cannot be read." v6.0.2

say "The approval"
nobody="No maintainer other than the author has approved the last commit of pull request #1."
review='.reviews |= map(if .pull == 1 then . + '
with '.reviews = []' "$nobody"
with "$review{user: {login: \"alice\", type: \"User\"}} else . end)" "$nobody"
with "$review{user: {login: \"carol\", type: \"User\"}} else . end)" "$nobody"
with "$review{user: {login: \"bob\", type: \"Bot\"}} else . end)" "$nobody"
with "$review{state: \"CHANGES_REQUESTED\"} else . end)" "$nobody"
with "$review{state: \"DISMISSED\"} else . end)" "$nobody"
with "$review{commit_id: \"$(commit_of v1.3.0)\"} else . end)" "$nobody"
with '.reviews += [.reviews[0] + {state: "CHANGES_REQUESTED", submitted_at: "2026-12-02T00:00:00Z"}]' "$nobody"
change '.reviews += [.reviews[0] + {state: "COMMENTED", submitted_at: "2026-12-02T00:00:00Z"}]'
release v1.0.0 "$BOTH" --only check
succeeded check

say "The checks of the commit"
checks="The checks of ci.yml have not passed for the commit $(commit_of v1.0.0) on main"
mine="(.checks[] | select(.head_sha == \"$(commit_of v1.0.0)\"))"
with "$mine.conclusion = \"failure\"" "$checks (failure)."
with "$mine.conclusion = \"cancelled\"" "$checks (cancelled)."
with "$mine |= (.status = \"in_progress\" | .conclusion = null)" "$checks (in_progress)."
with "del($mine)" "$checks (no run found)."
with "$mine.head_branch = \"another\"" "$checks (no run found)."
with ".checks += [$mine + {run_number: 99, conclusion: \"failure\"}]" "$checks (failure)."

say "GitHub gives no usable answer"
for path in environments/release collaborators/alice/permission rules/branches/main rulesets rulesets/2 \
  "commits/$(commit_of v1.0.0)/pulls" pulls/1/reviews actions/workflows/ci.yml/runs 'releases[?]per_page'; do
  fault "^GET api.github.com/repos/example-org/pia-maven-plugin/$path" '{"code": 502, "body": "<html>"}'
  refused "GitHub gave no usable answer for"
done
fault '^GET api.github.com/.*/releases/tags/' '{"code": 502}'
refused "GitHub does not say whether v1.0.0 has a GitHub Release."

# ---- The authorization ---------------------------------------------------------------------------

# not_authorized MESSAGE [OPTION...]
not_authorized() {
  stopped release "$1"
  skipped record packages
  maven
  nothing_sent
}
say "Who authorizes the run"
release v1.0.0 "$BOTH" --authorized-by alice
not_authorized "alice has started or repeated this run and cannot authorize it."
release v1.0.0 "$BOTH" --authorized-by carol
not_authorized "carol has authorized this run, but is not a maintainer."
release v1.0.0 "$BOTH" --before 'release/Check the authorization, the settings and the tag again=change ".runs[0].approvals = []"'
not_authorized "Nobody has authorized this run."
release v1.0.0 "$BOTH" --before 'release/Check the authorization, the settings and the tag again=change ".runs[0].approvals[0].state = \"rejected\""'
not_authorized "Nobody has authorized this run."
fault '^GET api.github.com/.*/approvals' '{"code": 500}'
release v1.0.0 "$BOTH"
not_authorized "GitHub gave no usable answer for actions/runs/"
echo "$prepared" >"$STATE"

say "Somebody repeats the failed jobs of a run"
stop_first() {
  release v1.0.0 "$BOTH" --before 'release=change ".environment.can_admins_bypass = true"'
  stopped release "Administrators can bypass"
  change '.environment.can_admins_bypass = false'
}
stop_first
repeat failed --by carol
not_authorized "carol is not a maintainer of this repository."
stop_first
repeat failed --by bob --authorized-by bob
not_authorized "bob has started or repeated this run and cannot authorize it."
stop_first
change '.roles.erin = "maintain"'
repeat failed --by erin --authorized-by alice
not_authorized "alice has started or repeated this run and cannot authorize it."
