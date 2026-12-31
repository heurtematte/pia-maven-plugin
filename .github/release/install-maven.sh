#!/usr/bin/env bash
# Installs the Maven of the release for the next steps, and stops if it is not the expected file.
#
# Environment: MAVEN_VERSION, MAVEN_SHA512 (the checksum that the Maven project publishes), and
# RUNNER_TEMP and GITHUB_PATH of the runner.
HERE=$(dirname "${BASH_SOURCE[0]}")
source "$HERE/common.sh"

archive=$WORK/maven.tar.gz
curl --fail --silent --show-error --location --retry 3 --output "$archive" \
  "https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/$MAVEN_VERSION/apache-maven-$MAVEN_VERSION-bin.tar.gz" ||
  stop "Maven $MAVEN_VERSION could not be downloaded."
found=$(checksum sha512 "$archive")
[ "$found" = "$MAVEN_SHA512" ] ||
  stop "The downloaded Maven $MAVEN_VERSION has the SHA-512 $found, not $MAVEN_SHA512. It was not used."
tar --extract --gzip --file "$archive" --directory "$RUNNER_TEMP"
echo "$RUNNER_TEMP/apache-maven-$MAVEN_VERSION/bin" >>"$GITHUB_PATH"
