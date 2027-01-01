# Functions that the scripts of a release share. Each script reads this file with `source`.
#
# Every script ends with one of these numbers:
#
#   0   done
#   2   wrong arguments
#   3   the result is unknown
#   10  stopped, and the message names the reason
#
# Environment: GITHUB_REPOSITORY, MAINTAINER_ROLES, NAMESPACE, ARTIFACT, VERSION, and GH_TOKEN for
# the program `gh`. A script that does not use one of them does not need it.
set -euo pipefail
shopt -s inherit_errexit

UNKNOWN=3
STOPPED=10

# A folder for this script, which disappears at the end.
WORK=$(mktemp -d)

finish() {
  local status=$?
  rm -rf "${WORK:?}"
  case $status in
    0 | 2 | "$UNKNOWN" | "$STOPPED") exit "$status" ;;
  esac
  echo "::error title=Result unknown::The step ended unexpectedly (status $status)." >&2
  exit "$UNKNOWN"
}
trap finish EXIT

# Messages go to standard error, because another script can read the standard output. A line break
# in a foreign text would begin a new command for GitHub.
say() { echo "${*//[$'\r\n']/ }" >&2; }

stop() {
  say "::error title=Release stopped::$*"
  exit "$STOPPED"
}

unknown() {
  say "::error title=Result unknown::$*"
  exit "$UNKNOWN"
}

wrong_arguments() {
  say "usage: $*"
  exit 2
}

# login USER PASSWORD: prints the Base64 form of a login, on one line. GitHub hides only the forms
# of a secret that it knows, so this one is registered first.
login() {
  local form
  form=$(printf '%s:%s' "$1" "$2" | base64 --wrap=0)
  echo "::add-mask::$form" >&2
  echo "$form"
}

now() { date +%s; }

# ---- The files of a version ----------------------------------------------------------------------

BASE="${ARTIFACT:-}-${VERSION:-}"
MAIN_FILES=("$BASE.pom" "$BASE.jar" "$BASE-sources.jar" "$BASE-javadoc.jar")
CHECKSUMS=(md5 sha1 sha256 sha512)
# Where the version stands in every Maven repository.
VERSION_PATH="${NAMESPACE:-}"
VERSION_PATH="${VERSION_PATH//.//}/${ARTIFACT:-}/${VERSION:-}"

# all_files: the names of the 24 files, four with a signature and four checksums each.
all_files() {
  local file kind
  for file in "${MAIN_FILES[@]}"; do
    echo "$file"
    echo "$file.asc"
    for kind in "${CHECKSUMS[@]}"; do echo "$file.$kind"; done
  done
}

# checksum KIND FILE
checksum() { "${1}sum" <"$2" | cut -d' ' -f1; }

# ---- Questions to GitHub -------------------------------------------------------------------------

# ask PATH [OPTION OF gh...]: prints the answer of GitHub, and stops if there is none.
ask() {
  gh api "repos/$GITHUB_REPOSITORY/$1" "${@:2}" 2>/dev/null ||
    stop "GitHub gave no usable answer for $1. Without it, the release cannot be checked. Try again later."
}

# ask_all PATH [FILTER]: prints all pages of a list as one array. FILTER finds the entries of a page.
# The `exit` is needed: Bash ignores a failed command in a function that is called on the left of `||`,
# and a missing answer would then look like an empty list.
ask_all() {
  local entries
  entries=$(ask "$1" --paginate --jq "${2:-.[]}") || exit
  jq --slurp . <<<"$entries" 2>/dev/null || stop "The answer of GitHub for $1 cannot be read."
}

# is_maintainer LOGIN
is_maintainer() {
  local role
  role=$(ask "collaborators/$1/permission" --jq .role_name) || exit
  [[ " $MAINTAINER_ROLES " == *" $role "* ]]
}

# commit_of_tag TAG TEXT: prints the commit to which the tag points on GitHub now. An annotated tag
# is an object of its own. TEXT ends the message if there is no answer.
commit_of_tag() {
  local path="git/ref/tags/$1" target kind=tag
  while [ "$kind" = tag ]; do
    target=$(gh api "repos/$GITHUB_REPOSITORY/$path" --jq '"\(.object.type) \(.object.sha)"' 2>/dev/null) ||
      stop "The tag $1 does not exist, or GitHub gave no answer. $2"
    kind=${target%% *}
    path="git/tags/${target#* }"
  done
  [ "$kind" = commit ] || stop "The tag $1 does not point to a commit. $2"
  echo "${target#* }"
}

# state_of_release: prints `none`, `immutable` or `changeable` for the GitHub Release of the version.
# GitHub does not name a draft here.
state_of_release() {
  local answer
  if answer=$(gh api "repos/$GITHUB_REPOSITORY/releases/tags/v$VERSION" --jq .immutable 2>&1); then
    if [ "$answer" = true ]; then echo immutable; else echo changeable; fi
  elif [[ "$answer" == *"HTTP 404"* ]]; then
    echo none
  else
    stop "GitHub does not say whether v$VERSION has a GitHub Release. Try again later."
  fi
}

# record_of_release FILE: takes the file that this workflow has attached to the GitHub Release.
RECORD="$BASE.txt"
record_of_release() {
  gh release download "v$VERSION" --repo "$GITHUB_REPOSITORY" --pattern "$RECORD" --output "$1" 2>/dev/null ||
    stop "The GitHub Release v$VERSION has no file $RECORD, or GitHub does not deliver it. If it is missing," \
      "this workflow has not created the GitHub Release. Take a new number."
}

changeable_release() {
  stop "The GitHub Release v$VERSION can still be changed. Turn on 'Enable release immutability' in the" \
    "settings of the repository, delete this GitHub Release and start a new run. $*"
}

# unmoved TAG COMMIT TEXT: the tag still points to the commit. TEXT says what this means if it does not.
unmoved() {
  local found
  found=$(commit_of_tag "$1" "$3")
  [ "$found" = "$2" ] ||
    stop "The tag $1 points to $found, but this run releases $2. Somebody has moved the tag. $3"
}
