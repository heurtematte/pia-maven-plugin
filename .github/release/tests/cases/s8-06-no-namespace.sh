#!/usr/bin/env bash
# Story 8, scenario 6: without the key, the token or the access to the namespace, a run still checks
# everything, sends nothing to Maven Central and says what is missing.
source "$(dirname "$0")/../lib/case.sh"

good=$(cat "$TEST_FOLDER/environment-secrets.json")

# missing TARGET MESSAGE CALL...: the calls of Maven before the stop.
missing() {
  release v1.1.0-beta.1 "$1"
  result verify success
  stopped release "$2"
  skipped record packages
  maven "${@:3}"
  nothing_sent
  uploads 1.1.0-beta.1 ""
  github_release 1.1.0-beta.1 none
}

say "The signing key is missing"
for name in GPG_PRIVATE_KEY GPG_PASSPHRASE; do
  secrets_of_environment "del(.$name)"
  missing "$BOTH" "The environment release has no GPG_PRIVATE_KEY or no GPG_PASSPHRASE. Nothing was signed or published."
  echo "$good" >"$TEST_FOLDER/environment-secrets.json"
done

say "The token of Maven Central is missing"
no_token_of_central
missing rehearsal "has no CENTRAL_SONATYPE_TOKEN_USERNAME or no CENTRAL_SONATYPE_TOKEN_PASSWORD. Nothing was sent to Maven Central." sign pack
echo "$good" >"$TEST_FOLDER/environment-secrets.json"

say "The token is not valid"
change '.central.login = "another:login"'
missing maven-central "Maven Central refuses the credentials (HTTP 401)." sign pack
missing github-packages "Maven Central refuses the credentials (HTTP 401)." sign pack
change '.central.login = ($good | "\(.CENTRAL_SONATYPE_TOKEN_USERNAME):\(.CENTRAL_SONATYPE_TOKEN_PASSWORD)")' --argjson good "$good"

say "The account has no access to the namespace"
change '.central.namespaces = ["org.example"]'
missing "$BOTH" "The account has no access to the namespace org.eclipse.csi at Maven Central. Nothing was sent. docs/release.md says how the project gets this access." sign pack
missing rehearsal "The account has no access to the namespace org.eclipse.csi at Maven Central." sign pack

say "The name of the namespace is a setting of its own"
release v1.1.0-beta.1 rehearsal --env CENTRAL_NAMESPACE=org.example
succeeded check build verify release
