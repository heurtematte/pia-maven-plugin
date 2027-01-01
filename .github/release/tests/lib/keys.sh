#!/usr/bin/env bash
# Makes the throwaway keys of the tests.
#
#   keys.sh FOLDER
#
# The key of the release has a main key that only certifies, and a subkey that signs. FOLDER gets the
# exported subkey, its passphrase, and these versions of the public key:
#
#   good.asc            valid
#   revoked-subkey.asc  the subkey is revoked, because it was stolen
#   revoked.asc         the main key is revoked
#   expired.asc         the main key and the subkey have expired
#   extended.asc        the same after somebody has extended both
#   other.asc           a key that signs nothing here
set -euo pipefail

folder=$1
mkdir -p "$folder"
passphrase='throwaway passphrase/of+the=tests'
echo "$passphrase" >"$folder/passphrase"

# in_home HOME [OPTION OF gpg...]
in_home() {
  mkdir -p -m 700 "$folder/$1"
  gpg --homedir "$folder/$1" --batch --quiet --no-tty --pinentry-mode loopback --passphrase "$passphrase" "${@:2}" \
    2>>"$folder/messages"
}
publish() { in_home "$1" --armor --export >"$folder/$2.asc"; }
# A copy without the sockets of the agent.
copy() {
  mkdir -m 700 "$folder/$2"
  cp -r "$folder/$1/private-keys-v1.d" "$folder/$1/pubring.kbx" "$folder/$1/trustdb.gpg" "$folder/$2/"
}
at() { echo "--faked-system-time=$1T000000"; }

in_home main "$(at 20250101)" --quick-generate-key 'Release of the tests <release@example.org>' ed25519 cert never
key=$(in_home main --list-keys --with-colons | awk -F: '/^fpr/ {print $10; exit}')
in_home main "$(at 20250101)" --quick-add-key "$key" ed25519 sign never
subkey=$(in_home main --list-keys --with-colons | awk -F: '/^fpr/ {last = $10} END {print last}')
in_home main --armor --export-secret-subkeys >"$folder/private.asc"
publish main good

copy main revoked-subkey
printf '%s\n' 'key 1' revkey y 1 'It was stolen.' '' y save |
  gpg --homedir "$folder/revoked-subkey" --quiet --no-tty --command-fd 0 --pinentry-mode loopback \
    --passphrase "$passphrase" --edit-key "$key" >>"$folder/messages" 2>&1
publish revoked-subkey revoked-subkey

copy main revoked
printf '%s\n' y 1 'It was stolen.' '' y |
  gpg --homedir "$folder/revoked" --quiet --no-tty --command-fd 0 --pinentry-mode loopback \
    --passphrase "$passphrase" --armor --output "$folder/certificate" --gen-revoke "$key" >>"$folder/messages" 2>&1
in_home revoked --import "$folder/certificate"
publish revoked revoked

copy main expired
in_home expired "$(at 20250201)" --quick-set-expire "$key" 20250301T000000
in_home expired "$(at 20250201)" --quick-set-expire "$key" 20250301T000000 "$subkey"
publish expired expired
in_home expired "$(at 20250215)" --quick-set-expire "$key" 10y
in_home expired "$(at 20250215)" --quick-set-expire "$key" 10y "$subkey"
publish expired extended

in_home other "$(at 20250101)" --quick-generate-key 'Somebody else <somebody@example.org>' ed25519 sign never
publish other other

for home in main revoked-subkey revoked expired other; do
  gpgconf --homedir "$folder/$home" --kill all
done
