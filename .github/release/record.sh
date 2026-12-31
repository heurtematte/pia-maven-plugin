#!/usr/bin/env bash
# Creates the GitHub Release of a version. It names the commit, and nobody can use the number again:
# GitHub accepts no other release for the tag of an immutable one.
#
#   record.sh FOLDER    FOLDER contains the 24 files
#
# Prints a part of the summary. Environment: that of common.sh, TAG, COMMIT, TARGET, RUN_URL,
# GITHUB_RUN_ATTEMPT, and RELEASE_ATTEMPT, the attempt of the job `release` that made the files.
HERE=$(dirname "${BASH_SOURCE[0]}")
source "$HERE/common.sh"
[ $# = 1 ] || wrong_arguments "record.sh FOLDER"
folder=$1

if [ "$TARGET" = github-packages ]; then
  published=no
  situation="Nothing is stored on GitHub Packages yet."
else
  published=yes
  situation="Maven Central has published the version. No new number is needed."
fi

# checksums_of_files: the lines that show whether two runs have the same files.
checksums_of_files() {
  local file
  for file in "${MAIN_FILES[@]}"; do
    echo "$(checksum sha256 "$folder/$file")  $file"
    echo "$(checksum sha256 "$folder/$file.asc")  $file.asc"
  done
}

write_record() {
  echo "Version: $NAMESPACE:$ARTIFACT:$VERSION"
  echo "Commit: $COMMIT"
  echo "Run: $RUN_URL"
  echo "Published on Maven Central: $published"
  echo
  echo "SHA-256:"
  checksums_of_files
  echo
  echo "SHA-1, the two lines for the list of checksums of a project:"
  echo "$(checksum sha1 "$folder/$BASE.jar")  $VERSION_PATH/$BASE.jar"
  echo "$(checksum sha1 "$folder/$BASE.pom")  $VERSION_PATH/$BASE.pom"
}

compare_with_record() {
  local line
  record_of_release "$WORK/found"
  checksums_of_files >"$WORK/own"
  while read -r line; do
    grep --quiet --line-regexp --fixed-strings "$line" "$WORK/found" ||
      stop "The GitHub Release $TAG names another checksum for ${line##* }. Another run has used the number" \
        "$VERSION. Nothing was changed. Take a new number."
  done <"$WORK/own"
}

create() {
  local kind=()
  if [ "$TARGET" = github-packages ] && [ "$RELEASE_ATTEMPT" != "$GITHUB_RUN_ATTEMPT" ]; then
    stop "This job was repeated without the job that signs, and another run can have published $VERSION since." \
      "$situation Start a new run."
  fi
  # GitHub ties the tag to the GitHub Release for ever, and up to an hour can have passed since the last look.
  unmoved "$TAG" "$COMMIT" "$situation No GitHub Release was created. When the tag points to $COMMIT again, start a new run."
  [[ "$VERSION" != *-* ]] || kind=(--prerelease)
  write_record >"$WORK/$RECORD"
  echo "Built from the commit $COMMIT. The file \`$RECORD\` contains the checksums." >"$WORK/notes"
  # With a file, gh creates a draft, attaches the file and only then publishes it. Nobody can change
  # the files of an immutable release. No target commit: the tag exists.
  gh release create "$TAG" "$WORK/$RECORD" --repo "$GITHUB_REPOSITORY" --verify-tag --title "$VERSION" \
    --notes-file "$WORK/notes" ${kind[@]+"${kind[@]}"} >&2 ||
    stop "GitHub has not created the GitHub Release $TAG. $situation Start a new run."
}

state=$(state_of_release)
if [ "$state" = none ]; then
  create
  state=$(state_of_release)
fi
[ "$state" != none ] || stop "GitHub does not show the GitHub Release $TAG. $situation Start a new run."
[ "$state" = immutable ] || changeable_release "$situation"
compare_with_record
echo "**GitHub Release:** [$TAG]($GITHUB_SERVER_URL/$GITHUB_REPOSITORY/releases/tag/$TAG) names the commit \`$COMMIT\`."
echo
