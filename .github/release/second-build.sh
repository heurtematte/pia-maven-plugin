#!/usr/bin/env bash
# Builds a commit a second time, compares the JARs with those of the job `build`, and prints the
# summary for the person who authorizes the release.
#
#   second-build.sh COMMIT FOLDER    FOLDER contains the three JARs of the job `build`
#
# This build neither compiles nor runs the unit tests, and leaves out the sample builds. It therefore
# shows a library of the tests that has changed a JAR in the first build. -DskipTests is not enough,
# because Maven then still compiles the tests, and the compiler can run code of their libraries.
# Environment: that of common.sh, RUNNER_TEMP, GITHUB_SERVER_URL and TAG.
HERE=$(dirname "${BASH_SOURCE[0]}")
source "$HERE/common.sh"
[ $# = 2 ] || wrong_arguments "second-build.sh COMMIT FOLDER"
commit=$1
built=$2

git worktree add --quiet --detach "$RUNNER_TEMP/again" "$commit"
(cd "$RUNNER_TEMP/again" && mvn -Dmaven.test.skip=true -Dinvoker.skip=true verify) >&2 ||
  stop "The second build of $commit has failed."

different=()
for file in "$BASE.jar" "$BASE-sources.jar" "$BASE-javadoc.jar"; do
  cmp --silent "$RUNNER_TEMP/again/target/$file" "$built/$file" || different+=("$file")
done

echo "### $NAMESPACE:$ARTIFACT:$VERSION"
echo
echo "Tag \`$TAG\`, commit [\`$commit\`]($GITHUB_SERVER_URL/$GITHUB_REPOSITORY/commit/$commit)"
echo
if [ ${#different[@]} = 0 ]; then
  echo "A second build without the tests gave the same three files."
else
  say "::warning title=Not the same files::A second build gave another ${different[*]}."
  echo "**A second build without the tests gave another ${different[*]}.** Find out why before you" \
    "authorize the release. A library of the tests can have changed the file."
fi
echo
echo "| File | SHA-256 |"
echo "| --- | --- |"
for file in "$BASE.jar" "$BASE-sources.jar" "$BASE-javadoc.jar"; do
  echo "| \`$file\` | \`$(checksum sha256 "$built/$file")\` |"
done
echo
echo "**Has somebody compared the contract baseline with the current PIA?** Authorize the release only" \
  "if the answer is yes. docs/release.md says how."
echo
