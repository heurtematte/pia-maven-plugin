#!/usr/bin/env bash
# Stores the files of a version on GitHub Packages, each one unchanged and with a request of its own.
#
#   github-packages.sh state           prints none, some or all: how many of the 24 files are stored
#   github-packages.sh publish FOLDER  compares what is stored, adds what is missing, reads all files back
#
# Every answer that the script does not know counts as "unknown", and it stops.
# Environment: that of common.sh, GITHUB_ACTOR and GITHUB_TOKEN.
HERE=$(dirname "${BASH_SOURCE[0]}")
source "$HERE/common.sh"

NAME="$NAMESPACE:$ARTIFACT:$VERSION"
FOLDER="https://maven.pkg.github.com/$GITHUB_REPOSITORY/$VERSION_PATH"
AGAIN='Then use "Re-run failed jobs": this job adds only what is missing.'
PAUSE=10
ANSWER=$WORK/answer
CODE=000
LOGIN=$(login "$GITHUB_ACTOR" "$GITHUB_TOKEN")

# files_in_order: a file stands before its signature and checksums, and the POM comes last. Without
# the POM, nobody can use an incomplete version by accident.
files_in_order() {
  local file kind
  for file in "$BASE.jar" "$BASE-sources.jar" "$BASE-javadoc.jar" "$BASE.pom"; do
    [ "$file" = "$BASE.pom" ] || echo "$file"
    echo "$file.asc"
    for kind in "${CHECKSUMS[@]}"; do echo "$file.$kind"; done
  done
  echo "$BASE.pom"
}
FILES=$(files_in_order)

# request OPTION...: sets CODE, and 000 means that there was no answer. The login goes to curl
# through standard input. If GitHub names the address of a storage, curl does not send it there.
request() {
  CODE=$(printf 'Authorization: Basic %s' "$LOGIN" |
    curl --silent --output "$ANSWER" --write-out '%{http_code}' --connect-timeout 20 --max-time 300 \
      --header @- "$@") || CODE=000
}

refused() { stop "GitHub Packages refuses the token of this run (HTTP $CODE). $*"; }

# is_stored FILE: its content is then in ANSWER.
is_stored() {
  local try
  for try in 1 2 3; do
    : >"$ANSWER"
    request --location "$FOLDER/$1"
    case $CODE in
      200) return 0 ;;
      404) return 1 ;;
      401 | 403) refused "Nothing was changed." ;;
    esac
    [ "$try" = 3 ] || sleep "$PAUSE"
  done
  unknown "GitHub Packages does not say whether it has $1 (HTTP $CODE). Wait a while. $AGAIN"
}

state() {
  local file stored=0 missing=0
  for file in $FILES; do
    if is_stored "$file"; then stored=$((stored + 1)); else missing=$((missing + 1)); fi
  done
  if [ "$stored" = 0 ]; then echo none; elif [ "$missing" = 0 ]; then echo all; else echo some; fi
}

# compare FOLDER: sets MISSING, and stops if a stored file has another content.
compare() {
  local file
  MISSING=()
  for file in $FILES; do
    if ! is_stored "$file"; then
      MISSING+=("$file")
    elif ! cmp --silent "$ANSWER" "$1/$file"; then
      stop "$file on GitHub Packages is another file than that of this release. Another run can have used" \
        "the number $VERSION. Nothing more was stored."
    fi
  done
}

store() { # FILE NAME
  request --request PUT --header 'Content-Type: application/octet-stream' --upload-file "$1" "$FOLDER/$2"
  case $CODE in
    200 | 201 | 202 | 204) return ;;
    401 | 403) refused "$2 was not stored." ;;
  esac
  # The answer can be lost although the file was stored.
  say "GitHub Packages has not confirmed $2 (HTTP $CODE). This job reads it back."
  is_stored "$2" ||
    unknown "GitHub Packages has not stored $2. $NAME is not complete there. Wait a while. $AGAIN"
}

publish() {
  local folder=$1 file try
  compare "$folder"
  say "GitHub Packages has $((24 - ${#MISSING[@]})) of the 24 files, and all of them are identical."
  for file in ${MISSING[@]+"${MISSING[@]}"}; do store "$folder/$file" "$file"; done
  for try in 1 2 3; do
    compare "$folder"
    [ ${#MISSING[@]} -gt 0 ] || break
    [ "$try" = 3 ] || sleep "$PAUSE"
  done
  [ ${#MISSING[@]} = 0 ] || unknown "GitHub Packages does not show ${MISSING[*]}. Wait a while. $AGAIN"
  say "All 24 files of $NAME are on GitHub Packages, and all of them are identical."
}

case "${1:-} $#" in
  "state 1" | "publish 2") "$@" ;;
  *) wrong_arguments "github-packages.sh state|publish FOLDER" ;;
esac
