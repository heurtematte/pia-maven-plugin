#!/usr/bin/env bash
# Prepares what the cases share: the keys, a repository with some versions of a small plugin, and
# everything that the hosts know about it.
#
#   prepare.sh REPOSITORY    REPOSITORY is the folder of this project
#
# The versions in the prepared repository:
#
#   v1.0.0          pull request 1. Pull request 2 has another commit with the same POM and other files
#   v1.1.0-beta.1   pull request 3, a test version
#   v1.2.0          a commit on the branch `feature` that nobody has merged
#   v1.3.0          a commit that somebody has pushed to main without a pull request
#   v1.4.0          the result of pull request 4 into the branch `next`, which has come to main since
TEST_FOLDER=$TEST_SHARED/template
export TEST_FOLDER
mkdir -p "$TEST_FOLDER/origin" "$TEST_FOLDER"/{home,gnupg,gh,temp,runs}
chmod 700 "$TEST_FOLDER/gnupg"
source "$TEST_SCRIPTS/tests/lib/case.sh"
project=$1

bash "$LIB/keys.sh" "$TEST_SHARED/keys"
echo 0 >"$TEST_FOLDER/commits"
echo 0 >"$TEST_FOLDER/clock"
: >"$TEST_FOLDER/requests.log"
: >"$TEST_FOLDER/last-run"

jq --null-input --arg origin "$ORIGIN" '{
  origin: $origin,
  repository: "example-org/pia-maven-plugin",
  last_number: 100,
  tokens: {"token-of-a-script": {contents: "read", "pull-requests": "read", actions: "read", packages: "read"}},
  roles: {alice: "maintain", bob: "admin", carol: "write", dave: "write"},
  environment: {
    can_admins_bypass: false,
    deployment_branch_policy: {protected_branches: false, custom_branch_policies: true},
    protection_rules: [
      {type: "required_reviewers", prevent_self_review: true, reviewers: [{type: "User", reviewer: {login: "alice"}}, {type: "User", reviewer: {login: "bob"}}]},
      {type: "branch_policy"}]},
  environment_branches: [{type: "branch", name: "main"}],
  main_rules: [
    {type: "deletion", ruleset_id: 1}, {type: "non_fast_forward", ruleset_id: 1},
    {type: "pull_request", ruleset_id: 1, parameters: {
      required_approving_review_count: 1, dismiss_stale_reviews_on_push: true, require_last_push_approval: true}},
    {type: "required_status_checks", ruleset_id: 1, parameters: {
      required_status_checks: [{context: "All checks passed", integration_id: 15368}]}}],
  tag_rules: [
    {id: 2, enforcement: "active", target: "tag", conditions: {ref_name: {include: ["refs/tags/v*"], exclude: []}},
      rules: [{type: "update"}, {type: "deletion"}]},
    {id: 3, enforcement: "active", target: "tag", conditions: {ref_name: {include: ["refs/tags/v*"], exclude: []}},
      rules: [{type: "creation"}]}],
  pulls: [], reviews: [], checks: [], runs: [], releases: [], immutable_releases: true,
  central: {login: "throwaway-user-of-the-tests:throwaway+password/of=the-tests", namespaces: ["org.eclipse.csi"],
    uploads: [], refuses: {}, validates_after: 0, publishes_after: 1, lists_late: 0},
  packages: {}, downloads: {}, faults: []}' >"$STATE"

jq --null-input --rawfile key "$TEST_SHARED/keys/private.asc" --rawfile passphrase "$TEST_SHARED/keys/passphrase" \
  --argjson login "$(get '.central.login | split(":")')" '{
    GPG_PRIVATE_KEY: $key, GPG_PASSPHRASE: ($passphrase | rtrimstr("\n")),
    CENTRAL_SONATYPE_TOKEN_USERNAME: $login[0], CENTRAL_SONATYPE_TOKEN_PASSWORD: $login[1]
  }' >"$TEST_FOLDER/environment-secrets.json"
# Everything that no output and no summary may contain. The tokens of the jobs come later.
{
  sed '/^[[:space:]]*$/d' "$TEST_SHARED/keys/private.asc"
  cat "$TEST_SHARED/keys/passphrase"
  get '.central.login | split(":")[], @base64'
} >"$TEST_FOLDER/secrets"

repo init --quiet --initial-branch=main
# The runner of GitHub also makes files that everybody can read.
umask 022
cp -r "$LIB/sample/src" "$project/LICENSE" "$ORIGIN/"
python3 -I "$LIB/sample_pom.py" "$project/pom.xml" "$ORIGIN/pom.xml"
echo target/ >"$ORIGIN/.gitignore"
mkdir -p "$ORIGIN/.github/workflows" "$ORIGIN/.github/release"
cp "$project/.github/workflows/release.yml" "$ORIGIN/.github/workflows/"
find "$TEST_SCRIPTS" -maxdepth 1 -type f -exec cp {} "$ORIGIN/.github/release/" \;
cp "$TEST_SHARED/keys/good.asc" "$ORIGIN/KEYS"
commit "The time before the rules"

branch release-1.0.0
set_version 1.0.0
commit "Release 1.0.0"
merge 1 release-1.0.0
next_time
repo tag --annotate --message "Version 1.0.0" v1.0.0

branch text
sed --in-place 's/The name in the message\./The name in the message, for example my-product./' "$ORIGIN"/src/main/java/org/eclipse/csi/pia/maven/*.java
commit "Change a text"
merge 2 text

branch release-1.1.0-beta.1
set_version 1.1.0-beta.1
commit "Release 1.1.0-beta.1"
merge 3 release-1.1.0-beta.1
repo tag v1.1.0-beta.1

branch feature
set_version 1.2.0
commit "Not merged"
repo tag v1.2.0

repo checkout --quiet main
set_version 1.3.0
commit "Pushed without a pull request"
checks_of "$(commit_of main)" success
repo tag v1.3.0

branch next
branch release-1.4.0 next
set_version 1.4.0
commit "Release 1.4.0"
merge 4 release-1.4.0 next
repo tag v1.4.0
branch after-next next
set_version 2.0.0-SNAPSHOT
commit "The next version"
merge 5 after-next
repo tag v2.0.0-SNAPSHOT
repo tag nightly
