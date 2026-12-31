#!/usr/bin/env bash
# Talks to Maven Central. The official Maven plugin only packs, uploads and validates. It has no goal
# that finds, publishes, follows or removes an upload, so this script uses the documented Publisher
# API of the Portal.
#
# Without a credential, from the public repository:
#
#   central.sh shown            prints yes or no: Maven Central delivers the version
#   central.sh versions         prints every version of the plugin that Maven Central lists
#   central.sh fetch FOLDER     takes the 24 files of the version
#
# With the token of the Portal:
#
#   central.sh earlier TARGET TAG
#                               finds out what became of earlier attempts for this version, and removes
#                               every upload that is not published. For the target `github-packages`,
#                               GitHub answers instead if the token or its access is missing
#   central.sh commit COMMIT    the published version was uploaded by this workflow from COMMIT
#   central.sh validated        the upload of this attempt is validated and contains only this version.
#                               Prints its number
#   central.sh publish NUMBER   asks once for the publication, and never repeats this request
#   central.sh wait NUMBER      waits until Maven Central states that the version is published
#   central.sh cleanup OUTCOME  removes the upload of this attempt, unless it is published or being
#                               published. OUTCOME is the result of the step that uploads
#
# Environment: that of common.sh, CENTRAL_USERNAME, CENTRAL_PASSWORD, CENTRAL_NAMESPACE,
# DEPLOYMENT_NAME, GITHUB_RUN_ID.
HERE=$(dirname "${BASH_SOURCE[0]}")
source "$HERE/common.sh"

API=https://central.sonatype.com/api/v1/publisher
REPOSITORY=https://repo1.maven.org/maven2
UPLOADS=https://central.sonatype.com/publishing/deployments

PAUSE=15              # seconds between two questions about a state
PUBLICATION=3600      # the longest wait for a publication
REMOVAL=900           # the longest wait for the end of a validation, before an upload is removed
LATE=300              # the longest wait for an upload that is not in the list yet

# The name of the step in release.yml that uploads. `other_runs` looks for it.
UPLOAD_STEP='Maven Central, upload and validate'

NAME="$NAMESPACE:$ARTIFACT:$VERSION"
COMPONENT="pkg:maven/$NAMESPACE/$ARTIFACT@$VERSION"
ANSWER=$WORK/answer
CODE=000
STATE=

# ---- The public repository -----------------------------------------------------------------------

# take PATH FILE: sets CODE. The servers in front of Maven Central keep the answer "not there" for
# more than 12 minutes, so each request gets a parameter that changes.
take() {
  CODE=$(curl --silent --location --output "$2" --write-out '%{http_code}' \
    --connect-timeout 20 --max-time 300 --retry 3 "$REPOSITORY/$1?at=$(date +%s%N)") || CODE=000
}

shown() {
  take "$VERSION_PATH/$BASE.pom" "$ANSWER"
  case $CODE in
    200) echo yes ;;
    404) echo no ;;
    *) unknown "Maven Central does not say whether it has $NAME (HTTP $CODE). Nothing was sent. Start the run again later." ;;
  esac
}

versions() {
  take "$(dirname "$VERSION_PATH")/maven-metadata.xml" "$ANSWER"
  case $CODE in
    200) ;;
    404) return ;; # Maven Central does not know the plugin yet
    *) unknown "Maven Central does not say which versions of $NAMESPACE:$ARTIFACT it has (HTTP $CODE). Nothing was sent. Start the run again later." ;;
  esac
  # Somebody else can have chosen the name of a version, and it goes into the summary of the run.
  python3 -I -c '
import re, sys
from xml.etree import ElementTree

root = ElementTree.parse(sys.argv[1]).getroot()
if root.tag != "metadata":
    sys.exit(1)
for version in root.iterfind("versioning/versions/version"):
    print(re.sub("[^0-9A-Za-z.+_-]", "_", version.text.strip()))
' "$ANSWER" 2>/dev/null || unknown "The list of versions of $NAMESPACE:$ARTIFACT on Maven Central cannot be read. Nothing was sent."
}

fetch() {
  local file files
  files=$(all_files)
  mkdir -p "$1"
  for file in $files; do
    take "$VERSION_PATH/$file" "$1/$file"
    case $CODE in
      200) ;;
      404) stop "Maven Central has no $file. If the version was published a short time ago, start the run again later." ;;
      *) unknown "Maven Central did not deliver $file (HTTP $CODE). Start the run again later." ;;
    esac
  done
  say "Took the 24 files of $NAME from Maven Central."
}

# ---- The Portal ----------------------------------------------------------------------------------

has_token() { [ -n "${CENTRAL_USERNAME:-}" ] && [ -n "${CENTRAL_PASSWORD:-}" ]; }

need_token() {
  has_token || stop "The environment 'release' has no CENTRAL_SONATYPE_TOKEN_USERNAME or no" \
    "CENTRAL_SONATYPE_TOKEN_PASSWORD. Nothing was sent to Maven Central. docs/release.md says how to get them."
  LOGIN=$(login "$CENTRAL_USERNAME" "$CENTRAL_PASSWORD")
}

# portal METHOD PATH: sets CODE, and 000 means that there was no answer. The login goes to curl
# through standard input, so it stands neither in the list of processes nor in a message.
portal() {
  : >"$ANSWER"
  CODE=$(printf 'Authorization: Bearer %s' "$LOGIN" |
    curl --silent --output "$ANSWER" --write-out '%{http_code}' --connect-timeout 20 --max-time 60 \
      --request "$1" --header @- "$API/$2") || CODE=000
}

read_answer() { jq --raw-output --exit-status "$@" "$ANSWER" 2>/dev/null; }

# status NUMBER: sets CODE and STATE, which is empty if the answer cannot be used.
status() {
  portal POST "status?id=$1"
  STATE=
  [ "$CODE" != 200 ] || STATE=$(read_answer '.deploymentState | strings') || STATE=
}

# has_access: fails if the account has no access to the namespace. Every other problem ends the script.
has_access() {
  portal GET "deployments?namespace=$CENTRAL_NAMESPACE&page=0&size=1"
  case $CODE in
    200) read_answer '.deployments | arrays | "list"' >"$WORK/ignored" ||
      unknown "The answer of Maven Central cannot be read. Nothing was sent." ;;
    404) return 1 ;;
    401 | 403) stop "Maven Central refuses the credentials (HTTP $CODE). They may have expired. Nothing was sent." ;;
    *) unknown "No usable answer from Maven Central (HTTP $CODE). Nothing was sent. Start the run again later." ;;
  esac
}

need_access() {
  has_access || stop "The account has no access to the namespace $CENTRAL_NAMESPACE at Maven Central. Nothing was" \
    "sent. docs/release.md says how the project gets this access."
}

# find_uploads FILTER: writes the lines "number state name" of all uploads in the namespace that
# match the filter for jq into the file `uploads`. It reads every page of the list.
find_uploads() {
  local page=0 pages=1
  : >"$WORK/uploads"
  while [ "$page" -lt "$pages" ]; do
    portal GET "deployments?namespace=$CENTRAL_NAMESPACE&page=$page&size=100"
    [ "$CODE" = 200 ] || unknown "Maven Central did not list its uploads (HTTP $CODE). Start the run again later."
    pages=$(read_answer '.pageCount | numbers') || unknown "The list of the uploads at Maven Central cannot be read."
    jq --raw-output --arg component "$COMPONENT" --arg name "$NAME" --arg own "${DEPLOYMENT_NAME:-}" "
      def component: any(.deploymentComponents[]?; (.purl | split(\"?\")[0]) == \$component);
      .deployments[] | select($1)
      | \"\(.deploymentId) \(.deploymentState) \(.deploymentName // \"\" | gsub(\"[^ -~]\"; \"?\"))\"
      " "$ANSWER" >>"$WORK/uploads" 2>/dev/null ||
      unknown "The list of the uploads at Maven Central cannot be read."
    page=$((page + 1))
  done
}

# remove NUMBER: waits for the end of a validation, removes the upload and makes sure that it is gone.
remove() {
  local number=$1 end
  end=$(($(now) + REMOVAL))
  while :; do
    status "$number"
    case $STATE in
      VALIDATED | FAILED)
        portal DELETE "deployment/$number"
        [ "$CODE" = 204 ] || status "$number"
        if [ "$CODE" = 204 ] || [ "$CODE" = 404 ]; then
          say "Removed the upload $number from Maven Central. It was not published."
          return
        fi
        ;;
      PUBLISHING | PUBLISHED) stop "The upload $number at Maven Central is $STATE. This run publishes nothing more." ;;
      *)
        if [ "$CODE" = 404 ]; then
          say "The upload $number does not exist any more at Maven Central."
          return
        fi
        ;;
    esac
    [ "$(now)" -lt "$end" ] ||
      unknown "The upload $number could not be removed from Maven Central (state: ${STATE:-not readable}, HTTP $CODE). Look at $UPLOADS."
    sleep "$PAUSE"
  done
}

earlier() {
  local target=$1 tag=$2 number state _
  if [ "$target" = github-packages ] && ! has_token; then
    other_runs "$tag" "The environment 'release' has no token of Maven Central."
    return
  fi
  need_token
  if ! has_access; then
    [ "$target" = github-packages ] || need_access
    other_runs "$tag" "The account has no access to the namespace $CENTRAL_NAMESPACE."
    return
  fi

  # An upload by hand can have any name, and one that is still being validated has no component yet.
  find_uploads 'component or ((.deploymentName // "") | . == $name or startswith($name + " "))'
  while read -r number state _; do
    case $state in
      PUBLISHED) stop "$NAME is already published on Maven Central. Nothing was sent." ;;
      PUBLISHING) stop "$NAME is being published on Maven Central. Start a new run when this has ended. Nothing was sent." ;;
    esac
  done <"$WORK/uploads"
  not_published
  while read -r number _ <&3; do remove "$number"; done 3<"$WORK/uploads"
  say "Maven Central has no earlier upload of $NAME."
}

not_published() {
  portal GET "published?namespace=$NAMESPACE&name=$ARTIFACT&version=$VERSION"
  [ "$CODE" = 200 ] || unknown "Maven Central does not say whether $NAME is published (HTTP $CODE). Nothing was sent."
  case $(jq --raw-output '.published | booleans' "$ANSWER" 2>/dev/null) in
    false) ;;
    true) stop "$NAME is already published on Maven Central. Nothing was sent." ;;
    *) unknown "Maven Central does not say whether $NAME is published. Nothing was sent." ;;
  esac
}

# other_runs TAG REASON: stops if another run for this tag has reached the upload to Maven Central in
# any attempt, because its result cannot be found out here.
other_runs() {
  local tag=$1 runs run attempts attempt jobs reached
  local advice="$2 Without it, this run cannot find out whether Maven Central has $NAME. Enter a token with access to the namespace, or take a new number if there is none any more. Nothing was published."
  runs=$(gh api --paginate "repos/$GITHUB_REPOSITORY/actions/workflows/release.yml/runs?per_page=100" --jq '.workflow_runs[]' 2>/dev/null) ||
    stop "GitHub does not list the other runs. $advice"
  runs=$(jq --raw-output --arg begin "Release $tag (" --arg own "$GITHUB_RUN_ID" '
    select((.display_title | startswith($begin)) and (.id | tostring) != $own) | "\(.id) \(.run_attempt)"' <<<"$runs") ||
    stop "The list of the other runs cannot be read. $advice"
  while read -r run attempts <&3; do
    [ -n "$run" ] || continue
    for ((attempt = 1; attempt <= attempts; attempt++)); do
      jobs=$(gh api --paginate "repos/$GITHUB_REPOSITORY/actions/runs/$run/attempts/$attempt/jobs?per_page=100" --jq '.jobs[]' 2>/dev/null) ||
        stop "GitHub does not show the steps of the run $run. $advice"
      reached=$(jq --raw-output --arg step "$UPLOAD_STEP" '
        .steps[]? | select(.name == $step and .status != "queued" and .conclusion != "skipped") | "yes"' <<<"$jobs") ||
        stop "The steps of the run $run cannot be read. $advice"
      [ -z "$reached" ] || stop "The run $run has begun to upload $NAME to Maven Central. $advice"
    done
  done 3<<<"$runs"
  say "No other run has begun to upload $NAME to Maven Central."
}

# commit COMMIT: this workflow writes the commit into the name of each upload.
commit() {
  local tagged=$1 name
  need_token
  need_access
  find_uploads '.deploymentState == "PUBLISHED" and component'
  name=$(cut -d' ' -f3- "$WORK/uploads" | paste --serial --delimiters=' ')
  [[ "$name" =~ ^"$NAME run "[0-9]+\.[0-9]+" commit "([0-9a-f]{40})$ ]] ||
    stop "Maven Central does not say from which commit $NAME was published. The tag points to $tagged." \
      "The name of the upload is: ${name:-not listed any more}. Nothing is recorded. docs/release.md says what to do."
  [ "${BASH_REMATCH[1]}" = "$tagged" ] ||
    stop "$NAME was published from the commit ${BASH_REMATCH[1]}, but the tag points to $tagged. Somebody has moved" \
      "the tag. Nothing is recorded. When the tag points to ${BASH_REMATCH[1]} again, start a new run."
  say "$NAME was published from the commit of the tag."
}

# own_upload: sets OWN to the number of the upload of this attempt. It is empty if there is none.
own_upload() {
  find_uploads '.deploymentName == $own'
  [ "$(wc -l <"$WORK/uploads")" -le 1 ] || unknown "Maven Central has several uploads with the name of this attempt. Look at $UPLOADS."
  OWN=$(cut -d' ' -f1 "$WORK/uploads")
}

validated() {
  need_token
  own_upload
  [ -n "$OWN" ] || unknown "Maven Central does not list the upload of this attempt. Nothing was published."
  status "$OWN"
  [ "$STATE" = VALIDATED ] ||
    stop "Maven Central has not validated the upload (${STATE:-state not readable}): $(problems). Nothing was published."
  [ "$(jq --compact-output '[.purls[] | split("?")[0]]' "$ANSWER")" = "[\"$COMPONENT\"]" ] ||
    stop "The upload $OWN contains something else than $NAME. Nothing was published."
  echo "$OWN"
}

problems() { jq --compact-output '.errors // {}' "$ANSWER" 2>/dev/null || echo "no reason given"; }

publish() {
  need_token
  portal POST "deployment/$1"
  if [ "$CODE" = 204 ]; then
    say "Maven Central has accepted the request to publish $NAME."
  else
    say "Maven Central has not confirmed the request to publish $NAME (HTTP $CODE). It is not repeated. The next step finds out what became of it."
  fi
}

wait_for_publication() {
  local number=$1 end
  need_token
  end=$(($(now) + PUBLICATION))
  while :; do
    status "$number"
    case $STATE in
      PUBLISHED)
        say "Maven Central states that $NAME is published."
        return
        ;;
      FAILED) stop "Maven Central has not published $NAME: $(problems)" ;;
    esac
    [ "$(now)" -lt "$end" ] ||
      unknown "It is not known whether $NAME is published (last state: ${STATE:-not readable}, HTTP $CODE)." \
        "Take no new number. Start the workflow again later with the same tag: it first finds out."
    sleep "$PAUSE"
  done
}

cleanup() {
  local outcome=$1 end
  need_token
  own_upload
  # The answer to an upload can be lost although Maven Central has stored it, and the list can be late.
  if [ -z "$OWN" ] && [ "$outcome" != success ]; then
    end=$(($(now) + LATE))
    while [ -z "$OWN" ] && [ "$(now)" -lt "$end" ]; do
      sleep "$PAUSE"
      own_upload
    done
    [ -n "$OWN" ] ||
      unknown "The upload has failed, and Maven Central lists none of this attempt. It can still appear at $UPLOADS." \
        "This workflow never publishes it. The next run for this version removes it."
  fi
  if [ -z "$OWN" ]; then
    say "Maven Central has no upload of this attempt."
    return
  fi
  status "$OWN"
  case $STATE in
    PUBLISHING | PUBLISHED) say "The upload $OWN at Maven Central is $STATE. It stays." ;;
    *) remove "$OWN" ;;
  esac
}

case "${1:-} $#" in
  "shown 1" | "versions 1" | "fetch 2" | "earlier 3" | "commit 2" | "validated 1" | "publish 2" | "cleanup 2") "$@" ;;
  "wait 2") wait_for_publication "$2" ;;
  *) wrong_arguments "central.sh shown|versions|fetch FOLDER|earlier TARGET TAG|commit COMMIT|validated|publish NUMBER|wait NUMBER|cleanup OUTCOME" ;;
esac
