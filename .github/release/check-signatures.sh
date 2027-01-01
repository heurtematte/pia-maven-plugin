#!/usr/bin/env bash
# Checks the four signatures of a version with the newest `KEYS` of the main branch.
#
#   check-signatures.sh FOLDER
#
# The commit with which a run has started can contain an older `KEYS`. It does not show that a key has
# been revoked since, or that its end date has been extended.
#
# The exit code of GnuPG alone proves nothing: it is 0 for a revoked or expired key too, and so does
# the line VALIDSIG appear. Only one line of the list below may stand there, and it has to be GOODSIG.
# Environment: that of common.sh.
HERE=$(dirname "${BASH_SOURCE[0]}")
source "$HERE/common.sh"
[ $# = 1 ] || wrong_arguments "check-signatures.sh FOLDER"
folder=$1
RESULTS='GOODSIG|EXPSIG|EXPKEYSIG|REVKEYSIG|BADSIG|ERRSIG'

gh api "repos/$GITHUB_REPOSITORY/contents/KEYS?ref=main" --header 'Accept: application/vnd.github.raw' \
  >"$WORK/KEYS" 2>/dev/null ||
  stop "The file KEYS with the public key is missing on the branch main, or GitHub gave no answer." \
    "docs/release.md says how to add it."

# A new home folder: no other key counts, and no other program starts.
mkdir --mode=700 "$WORK/gnupg"
gpg=(gpg --homedir "$WORK/gnupg" --batch --quiet --no-autostart --trust-model always)
"${gpg[@]}" --import "$WORK/KEYS" 2>/dev/null || stop "The file KEYS on the branch main cannot be read."

for file in "${MAIN_FILES[@]}"; do
  ended=0
  "${gpg[@]}" --status-fd 1 --verify "$folder/$file.asc" "$folder/$file" >"$WORK/status" 2>/dev/null || ended=$?
  result=$(sed --quiet --regexp-extended "s/^\[GNUPG:\] ($RESULTS) .*/\1/p" "$WORK/status" | paste --serial --delimiters=' ')
  case "$ended $result" in
    "0 GOODSIG") ;;
    *REVKEYSIG*)
      stop "The key that signed $file is revoked. Nobody can release or complete a version with it." \
        "docs/release.md says what to do."
      ;;
    *EXPKEYSIG*)
      stop "The key that signed $file has expired. Extend it and renew KEYS on the branch main, as" \
        "docs/release.md says. Then start a new run."
      ;;
    *ERRSIG*) stop "$file is signed with a key that KEYS on the branch main does not contain." ;;
    *) stop "$file does not have exactly one good signature. GnuPG says: ${result:-nothing}, exit code $ended." ;;
  esac
done
say "Each of the four files has one good signature."
