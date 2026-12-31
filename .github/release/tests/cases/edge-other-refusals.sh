#!/usr/bin/env bash
# Refusals that belong to no failure case of their own.
source "$(dirname "$0")/../lib/case.sh"

say "A Maven with another checksum"
mkdir -p "$TEST_FOLDER/maven/apache-maven-3.9.16/bin"
echo "echo This is Maven" >"$TEST_FOLDER/maven/apache-maven-3.9.16/bin/mvn"
tar --create --gzip --file "$TEST_FOLDER/maven.tar.gz" --directory "$TEST_FOLDER/maven" apache-maven-3.9.16
blob=$(sha256sum <"$TEST_FOLDER/maven.tar.gz" | cut -d' ' -f1)
mkdir -p "$TEST_FOLDER/blobs" "$TEST_FOLDER/runner"
cp "$TEST_FOLDER/maven.tar.gz" "$TEST_FOLDER/blobs/$blob"
change '.downloads["/maven2/org/apache/maven/apache-maven/3.9.16/apache-maven-3.9.16-bin.tar.gz"] = $blob' --arg blob "$blob"
right=$(sha512sum <"$TEST_FOLDER/maven.tar.gz" | cut -d' ' -f1)
SETTINGS=(MAVEN_VERSION=3.9.16 "MAVEN_SHA512=${right%?}x" "RUNNER_TEMP=$TEST_FOLDER/runner" "GITHUB_PATH=$TEST_FOLDER/path")
script install-maven.sh
refuses "Another checksum" "The downloaded Maven 3.9.16 has the SHA-512 $right, not ${right%?}x. It was not used."
[ ! -e "$TEST_FOLDER/path" ] && [ -z "$(ls "$TEST_FOLDER/runner")" ] || fail "The wrong Maven was unpacked."
SETTINGS[1]="MAVEN_SHA512=$right"
script install-maven.sh
accepts "The right checksum"
is "The folder for the next steps" "$TEST_FOLDER/runner/apache-maven-3.9.16/bin" "$(cat "$TEST_FOLDER/path")"
SETTINGS[0]=MAVEN_VERSION=3.9.17
script install-maven.sh
refuses "A Maven that does not exist" "Maven 3.9.17 could not be downloaded."
SETTINGS=(NOTHING=)

say "The uploaded package differs from the one that was checked"
release v1.0.0 "$BOTH" --before 'release/Maven Central, upload and validate=cd "$TEST_FOLDER/job/temp"; rm files/*.jar.asc; cp release/target/*.jar.asc files/; echo >>files/pia-maven-plugin-1.0.0.jar.asc'
stopped release "pia-maven-plugin-1.0.0.jar.asc in the package for Maven Central is another file."
skipped record packages
requests "$PUBLICATION" 0
requests "$REMOVAL" 1
uploads 1.0.0 ""

say "The upload contains another version too"
fault '^POST central.*/status' '{"code": 200, "body": "{\"deploymentState\": \"VALIDATED\", \"purls\": [\"pkg:maven/org.eclipse.csi/pia-maven-plugin@1.0.0\", \"pkg:maven/org.eclipse.csi/pia-maven-plugin@1.0.1\"]}"}'
release v1.0.0 "$BOTH" --before 'release/Maven Central, remove an upload that was not published=no_faults'
stopped release "contains something else than $COORDINATES:1.0.0. Nothing was published."
skipped record packages
requests "$PUBLICATION" 0
requests "$REMOVAL" 1

say "A package with a file too many or too few"
release v1.0.0 "$BOTH"
succeeded check build verify release record packages
cd "$TEST_FOLDER"
mkdir -p "package/$PLUGIN_PATH/1.0.0"
cp "$(files_of_run)"/* "package/$PLUGIN_PATH/1.0.0/"
check_package() {
  rm -f package.zip
  jar --create --file package.zip --no-manifest -C package .
  script check-files.sh package package.zip "$(files_of_run)"
}
check_package
accepts "The right package"
echo x >"package/$PLUGIN_PATH/1.0.0/pia-maven-plugin-1.0.0-tests.jar"
check_package
refuses "One more file" "Not expected: $PLUGIN_PATH/1.0.0/pia-maven-plugin-1.0.0-tests.jar."
rm "package/$PLUGIN_PATH/1.0.0/pia-maven-plugin-1.0.0-tests.jar" "package/$PLUGIN_PATH/1.0.0/pia-maven-plugin-1.0.0.pom.md5"
check_package
refuses "One file less" "Missing: $PLUGIN_PATH/1.0.0/pia-maven-plugin-1.0.0.pom.md5."
echo 0123 >"package/$PLUGIN_PATH/1.0.0/pia-maven-plugin-1.0.0.pom.md5"
check_package
refuses "A wrong checksum" "pia-maven-plugin-1.0.0.pom.md5 in the package for Maven Central is wrong."

say "Maven Central delivers a file with a wrong checksum"
change '.releases = [] | .packages = {}
  | (.central.uploads[] | select(.state == "PUBLISHED") | .files | .[keys[] | select(endswith("1.0.0.jar.sha256"))]) = $blob' --arg blob "$(blob 0123)"
release v1.0.0 "$BOTH"
stopped release "pia-maven-plugin-1.0.0.jar.sha256 is wrong."
skipped record packages
nothing_sent

say "The setting for immutable releases is off"
change '.immutable_releases = false'
release v1.1.0-beta.1 "$BOTH"
result release success
stopped record "The GitHub Release v1.1.0-beta.1 can still be changed. Turn on 'Enable release immutability'"
stopped record "Maven Central has published the version. No new number is needed."
skipped packages
stored 1.1.0-beta.1 0
release v1.1.0-beta.1 "$BOTH"
stopped check "The GitHub Release v1.1.0-beta.1 can still be changed."

say "A maintainer turns it on and deletes the GitHub Release: the next run completes the version"
change '.immutable_releases = true | .releases = []'
release v1.1.0-beta.1 "$BOTH"
succeeded check release record packages
skipped build verify
github_release 1.1.0-beta.1 immutable
same_everywhere 1.1.0-beta.1 packages
