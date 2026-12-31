#!/usr/bin/env bash
# Decides what a run has to do for a version. It asks Maven Central, GitHub Packages and the GitHub
# Release of the version, and stops if one of them gives no answer.
#
#   plan.sh decide TARGET          prints one of these results, or stops:
#                                    new                  build, sign and publish the version
#                                    complete             it is on Maven Central: take its files from there
#                                                         and complete GitHub Packages
#                                    complete-and-record  the same, but it has no GitHub Release yet
#   plan.sh still-new TARGET       stops if the result is not `new` any more
#   plan.sh explain TARGET RESULT  prints the target and the result as a part of the summary
#
# Environment: that of common.sh, GITHUB_ACTOR, GITHUB_TOKEN and GITHUB_SERVER_URL.
HERE=$(dirname "${BASH_SOURCE[0]}")
source "$HERE/common.sh"

NAME="$NAMESPACE:$ARTIFACT:$VERSION"

decide() {
  local target=$1 central packages release
  case $target in
    maven-central | maven-central-and-github-packages | rehearsal) ;;
    github-packages)
      [[ "$VERSION" == *-* ]] || stop "$VERSION is no test version. GitHub Packages gets such a version only" \
        "together with Maven Central. A test version has a name such as 1.0.0-beta.1."
      ;;
    *) stop "The target '$target' is unknown." ;;
  esac
  central=$(bash "$HERE/central.sh" shown)
  packages=$(bash "$HERE/github-packages.sh" state)
  release=$(state_of_release)
  say "Maven Central: $central. Files on GitHub Packages: $packages. GitHub Release: $release."

  [ "$release" != changeable ] || changeable_release "Nothing was published by this run."
  case "$central $target $release" in
    "yes maven-central-and-github-packages immutable") echo complete ;;
    "yes maven-central-and-github-packages none" | "yes maven-central none") echo complete-and-record ;;
    yes*) stop "$NAME is already published on Maven Central. This run changes nothing." ;;
    *)
      [ "$packages $release" = "none none" ] || number_is_used "$packages" "$release"
      echo new
      ;;
  esac
}

# number_is_used PACKAGES RELEASE: Maven Central does not show the version, but it was used.
number_is_used() {
  local packages=$1 release=$2 run
  if [ "$release" = immutable ]; then
    record_of_release "$WORK/record"
    if grep --quiet --line-regexp 'Published on Maven Central: yes' "$WORK/record"; then
      stop "Maven Central has published $NAME, but does not show it yet. Start the run again later."
    fi
  fi
  [ "$packages" != all ] || stop "$NAME is already published on GitHub Packages. This run changes nothing."
  if [ "$release" = immutable ]; then
    run=$(sed --quiet --regexp-extended 's|^Run: (https://[A-Za-z0-9./_-]+)$|\1|p' "$WORK/record")
    stop "The number $VERSION is used. Only \"Re-run failed jobs\" of the run ${run:-that created the GitHub Release}" \
      "can complete this version. If this is no longer possible, take a new number."
  fi
  stop "The number $VERSION is used: GitHub Packages has some of its files, and no GitHub Release names the" \
    "run that stored them. This version cannot be completed. Take a new number."
}

still_new() {
  local result
  result=$(decide "$1")
  [ "$result" = new ] || stop "Another run has used the number $VERSION in the meantime. Start a new run."
}

explain() {
  local meaning
  case "$2 $1" in
    "new rehearsal")
      meaning="**A rehearsal.** The version is uploaded to Maven Central, validated and removed. Nothing is published." ;;
    "new github-packages") meaning="**A test version**, which is stored only on GitHub Packages." ;;
    "new maven-central")
      meaning="**A new version on Maven Central.** Nobody can ever change or remove it." ;;
    "new maven-central-and-github-packages")
      meaning="**A new version on Maven Central**, and then on GitHub Packages. Nobody can ever change it or remove it from Maven Central." ;;
    "complete maven-central-and-github-packages")
      meaning="**No new version.** It is on Maven Central, and only GitHub Packages is completed." ;;
    "complete-and-record maven-central")
      meaning="**No new version.** It is on Maven Central, and only its GitHub Release is created." ;;
    "complete-and-record maven-central-and-github-packages")
      meaning="**No new version.** It is on Maven Central. Its GitHub Release is created, and GitHub Packages is completed." ;;
    *) stop "The result '$2' is unknown for the target '$1'." ;;
  esac
  echo "### What this run does"
  echo
  echo "| Version | Target | Result |"
  echo "| --- | --- | --- |"
  echo "| \`$VERSION\` | \`$1\` | \`$2\` |"
  echo
  echo "$meaning"
  echo
}

case "${1:-} $#" in
  "decide 2" | "explain 3") "$@" ;;
  "still-new 2") still_new "$2" ;;
  *) wrong_arguments "plan.sh decide TARGET|still-new TARGET|explain TARGET RESULT" ;;
esac
