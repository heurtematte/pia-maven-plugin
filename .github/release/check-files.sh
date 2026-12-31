#!/usr/bin/env bash
# Checks the files of a release. It never creates or repairs one: a missing, changed or additional
# file ends the job.
#
#   check-files.sh finished FOLDER             exactly the three JARs of the job `build`, unchanged
#   check-files.sh content FOLDER POM LICENSE  the JARs contain the right descriptor, POM and license
#   check-files.sh signed FOLDER POM           exactly the four files with a signature each: the POM of
#                                              the commit and the three JARs, unchanged
#   check-files.sh package ZIP FOLDER          the package for Maven Central contains these files and
#                                              their checksums, and nothing else
#   check-files.sh complete FOLDER POM         exactly the 24 files of a version, with the POM of the commit
#                                              and right checksums
#
# Environment: that of common.sh, GOAL, COMMIT, and SHA256_JAR, SHA256_SOURCES and SHA256_JAVADOC, which the
# job `build` has handed over.
HERE=$(dirname "${BASH_SOURCE[0]}")
source "$HERE/common.sh"

# exactly EXPECTED FOUND TEXT: both files contain the same names.
exactly() {
  local missing additional
  LC_ALL=C sort -o "$1" "$1"
  LC_ALL=C sort -o "$2" "$2"
  missing=$(LC_ALL=C comm -23 "$1" "$2" | paste --serial --delimiters=' ')
  additional=$(LC_ALL=C comm -13 "$1" "$2" | paste --serial --delimiters=' ')
  [ -z "$missing$additional" ] ||
    stop "$3 Missing: ${missing:-nothing}. Not expected: ${additional:-nothing}."
}

# only FOLDER NAME...: the folder contains these ordinary files and nothing else, not even a folder.
only() {
  local folder=$1
  shift
  [ -d "$folder" ] || stop "The files of the release are missing."
  printf '%s\n' "$@" >"$WORK/expected"
  find "$folder" -mindepth 1 \( -type f -printf '%P\n' -o -printf '%P (no file)\n' \) >"$WORK/found"
  exactly "$WORK/expected" "$WORK/found" "The files of the release are not complete, or there are others."
}

unchanged() { # FILE SHA256
  [[ "$2" =~ ^[0-9a-f]{64}$ ]] || stop "The job that has built $(basename "$1") gave no checksum for it."
  [ "$(checksum sha256 "$1")" = "$2" ] ||
    stop "$(basename "$1") has changed since the job that has built it. Nothing was signed or published."
}

three_jars_unchanged() {
  unchanged "$1/$BASE.jar" "${SHA256_JAR:-}"
  unchanged "$1/$BASE-sources.jar" "${SHA256_SOURCES:-}"
  unchanged "$1/$BASE-javadoc.jar" "${SHA256_JAVADOC:-}"
}

finished() {
  only "$1" "$BASE.jar" "$BASE-sources.jar" "$BASE-javadoc.jar"
  three_jars_unchanged "$1"
  say "The three JARs are complete and unchanged."
}

# extract JAR ENTRY FILE: the entry has to exist exactly once.
extract() {
  local count
  count=$(unzip -Z1 "$1" 2>/dev/null | grep --count --line-regexp --fixed-strings "$2") || true
  [ "$count" = 1 ] || stop "$(basename "$1") has no $2, or more than one."
  unzip -p "$1" "$2" >"$3"
}

content() {
  local folder=$1 pom=$2 license=$3 file found count
  finished "$folder"
  for file in "$BASE.jar" "$BASE-sources.jar"; do
    extract "$folder/$file" META-INF/LICENSE "$WORK/license"
    cmp --silent "$WORK/license" "$license" || stop "$file does not contain the text of the license in the repository."
  done
  extract "$folder/$BASE.jar" META-INF/maven/plugin.xml "$WORK/plugin.xml"
  found=$(python3 -I -c '
import sys
from xml.etree import ElementTree

plugin = ElementTree.parse(sys.argv[1]).getroot()
print(":".join(plugin.findtext(name) or "" for name in ("groupId", "artifactId", "version")))
print(*(mojo.findtext("goal") for mojo in plugin.iter("mojo")))
' "$WORK/plugin.xml" 2>/dev/null) || stop "The descriptor in $BASE.jar cannot be read."
  [ "$(sed -n 1p <<<"$found")" = "$NAMESPACE:$ARTIFACT:$VERSION" ] ||
    stop "The descriptor in $BASE.jar belongs to $(sed -n 1p <<<"$found"), not to $NAMESPACE:$ARTIFACT:$VERSION."
  [[ " $(sed -n 2p <<<"$found") " == *" $GOAL "* ]] || stop "The descriptor in $BASE.jar does not contain the goal $GOAL."
  extract "$folder/$BASE.jar" "META-INF/maven/$NAMESPACE/$ARTIFACT/pom.xml" "$WORK/pom.xml"
  cmp --silent "$WORK/pom.xml" "$pom" || stop "The POM in $BASE.jar is not the POM of the commit."
  # Not `grep --quiet`: it stops reading at the first source, and `unzip` would fail while it still writes.
  count=$(unzip -Z1 "$folder/$BASE-sources.jar" | grep --count '\.java$') || true
  [ "${count:-0}" -gt 0 ] || stop "$BASE-sources.jar contains no source."
  extract "$folder/$BASE-javadoc.jar" index.html "$WORK/index.html"
  say "The JARs contain the right descriptor, POM and license."
}

signed() {
  local folder=$1 pom=$2
  only "$folder" "${MAIN_FILES[@]}" "${MAIN_FILES[@]/%/.asc}"
  three_jars_unchanged "$folder"
  cmp --silent "$folder/$BASE.pom" "$pom" || stop "The signed POM is not the POM of the commit. Nothing was published."
  say "There are exactly the four files and their signatures."
}

package() {
  local zip=$1 folder=$2 files file kind
  files=$(all_files)
  sed "s|^|$VERSION_PATH/|" <<<"$files" >"$WORK/expected"
  unzip -Z1 "$zip" 2>/dev/null | sed '/\/$/d' >"$WORK/found" || stop "The package for Maven Central cannot be read."
  exactly "$WORK/expected" "$WORK/found" "The package for Maven Central is not complete, or it contains others."
  for file in "${MAIN_FILES[@]}"; do
    unzip -p "$zip" "$VERSION_PATH/$file" | cmp --silent - "$folder/$file" ||
      stop "$file in the package for Maven Central is another file. This version is not published."
    unzip -p "$zip" "$VERSION_PATH/$file.asc" | cmp --silent - "$folder/$file.asc" ||
      stop "$file.asc in the package for Maven Central is another file. This version is not published."
    for kind in "${CHECKSUMS[@]}"; do
      [ "$(unzip -p "$zip" "$VERSION_PATH/$file.$kind")" = "$(checksum "$kind" "$folder/$file")" ] ||
        stop "$file.$kind in the package for Maven Central is wrong. This version is not published."
    done
  done
  say "The package for Maven Central contains exactly the 24 files."
}

complete() {
  local folder=$1 pom=$2 files file kind
  files=$(all_files)
  # shellcheck disable=SC2086 # one argument for each name
  only "$folder" $files
  for file in "${MAIN_FILES[@]}"; do
    for kind in "${CHECKSUMS[@]}"; do
      [ "$(cat "$folder/$file.$kind")" = "$(checksum "$kind" "$folder/$file")" ] || stop "$file.$kind is wrong."
    done
  done
  cmp --silent "$folder/$BASE.pom" "$pom" || stop "The POM of the version is not the POM of the commit $COMMIT."
  say "All 24 files are there, and their checksums are right."
}

case "${1:-} $#" in
  "finished 2" | "content 4" | "signed 3" | "package 3" | "complete 3") "$@" ;;
  *) wrong_arguments "check-files.sh finished FOLDER|content FOLDER POM LICENSE|signed FOLDER POM|package ZIP FOLDER|complete FOLDER POM" ;;
esac
