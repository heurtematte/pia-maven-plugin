#!/usr/bin/env bash
# Every row of the table with the decisions, for every target. Nothing is built or published here.
source "$(dirname "$0")/../lib/case.sh"

VERSION=1.1.0-beta.1
prepared=$(cat "$STATE")
CENTRAL=maven-central
PACKAGES=github-packages
REHEARSAL=rehearsal

# hosts CENTRAL PACKAGES RELEASE: what Maven Central, GitHub Packages and GitHub have.
hosts() {
  local published=no
  echo "$prepared" >"$STATE"
  [ "$1" = no ] || { published "$VERSION"; published=yes; }
  stored_before "$VERSION" "$2"
  case $3 in
    none) ;;
    draft) recorded "$VERSION" "$published"; change '.releases[0].draft = true' ;;
    "says yes") recorded "$VERSION" yes ;;
    "says no") recorded "$VERSION" no ;;
    changeable) recorded "$VERSION" "$published" changeable ;;
  esac
}
# decides TARGET RESULT TEXT
decides() {
  release "v$VERSION" "$1" --only check
  succeeded check
  in_summary check "| \`$VERSION\` | \`$1\` | \`$2\` |"
  in_summary check "$3"
}
# stops TARGET MESSAGE
stops() {
  release "v$VERSION" "$1"
  stopped check "$2"
  skipped build verify release record packages
  nothing_sent
}

say "The version is on Maven Central"
for files in 0 5 24; do
  hosts yes $files none
  decides "$BOTH" complete-and-record "Its GitHub Release is created, and GitHub Packages is completed."
  decides "$CENTRAL" complete-and-record "only its GitHub Release is created."
  stops "$PACKAGES" "is already published on Maven Central."
  stops "$REHEARSAL" "is already published on Maven Central."
  hosts yes $files "says yes"
  decides "$BOTH" complete "only GitHub Packages is completed."
  stops "$CENTRAL" "is already published on Maven Central."
  stops "$PACKAGES" "is already published on Maven Central."
  stops "$REHEARSAL" "is already published on Maven Central."
done

say "It is not there, but GitHub Packages has some or all files"
for target in "$BOTH" "$CENTRAL" "$PACKAGES" "$REHEARSAL"; do
  hosts no 5 "says yes"
  stops "$target" "Maven Central has published $COORDINATES:$VERSION, but does not show it yet. Start the run again later."
  hosts no 24 "says yes"
  stops "$target" "Maven Central has published $COORDINATES:$VERSION, but does not show it yet. Start the run again later."
  hosts no 24 "says no"
  stops "$target" "is already published on GitHub Packages. This run changes nothing."
  hosts no 24 none
  stops "$target" "is already published on GitHub Packages. This run changes nothing."
  hosts no 5 "says no"
  stops "$target" "Only \"Re-run failed jobs\" of the run https://github.com/example-org/pia-maven-plugin/actions/runs/77 can complete this version. If this is no longer possible, take a new number."
  hosts no 5 none
  stops "$target" "This version cannot be completed. Take a new number."
done

say "Only a GitHub Release exists"
for target in "$BOTH" "$CENTRAL" "$PACKAGES" "$REHEARSAL"; do
  hosts no 0 "says yes"
  stops "$target" "does not show it yet. Start the run again later."
  hosts no 0 "says no"
  stops "$target" "Only \"Re-run failed jobs\" of the run https://github.com/example-org/pia-maven-plugin/actions/runs/77 can"
  change '.releases[0].assets = []'
  stops "$target" "The GitHub Release v$VERSION has no file pia-maven-plugin-$VERSION.txt"
  hosts no 0 changeable
  stops "$target" "The GitHub Release v$VERSION can still be changed."
done

say "Nobody has the version. A draft does not count"
for release in none draft; do
  hosts no 0 $release
  decides "$BOTH" new "**A new version on Maven Central**, and then on GitHub Packages."
  decides "$CENTRAL" new "**A new version on Maven Central.**"
  decides "$PACKAGES" new "**A test version**, which is stored only on GitHub Packages."
  decides "$REHEARSAL" new "**A rehearsal.**"
done

say "One of the three gives no answer"
hosts no 0 none
fault '^GET repo1.maven.org' '{"code": 500}'
release "v$VERSION" "$BOTH"
unknown check "Maven Central does not say whether it has"
hosts no 0 none
fault '^GET maven.pkg.github.com' '{"code": 500}'
release "v$VERSION" "$BOTH"
unknown check "GitHub Packages does not say whether it has"
hosts no 0 none
fault '^GET maven.pkg.github.com' '{"code": 401}'
stops "$BOTH" "GitHub Packages refuses the token of this run (HTTP 401)."
hosts no 0 none
fault '^GET api.github.com/.*/releases/tags' '{"code": 500}'
stops "$BOTH" "GitHub does not say whether v$VERSION has a GitHub Release."

say "A target that release.yml does not offer"
hosts no 0 none
stops everywhere "The target 'everywhere' is unknown."

# After an error, curl repeats the same request. No server keeps such an answer.
say "Every request to Maven Central has another address, because its servers keep an old answer"
addresses=$(sed --quiet --regexp-extended 's/^(GET repo1\.maven\.org.*) -> (200|404)$/\1/p' "$TEST_FOLDER/requests.log")
is "The number of different addresses" "$(wc -l <<<"$addresses")" "$(sort -u <<<"$addresses" | wc -l)"
