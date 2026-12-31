#!/usr/bin/env bash
# FC-24: nothing that comes with the finished files is executed, and no Maven starts next to it.
source "$(dirname "$0")/../lib/case.sh"

# with NAME: the finished files also contain this file.
with() {
  say "The finished files also contain $1"
  release v1.0.0 "$BOTH" \
    --before "release=folder=\$(dirname \"\$ARTIFACTS\"/*/pia-maven-plugin-1.0.0.jar); mkdir -p \"\$(dirname \"\$folder/$1\")\"; echo x >\"\$folder/$1\""
  stopped release "Not expected: "
  stopped release "$1"
  skipped record packages
  maven
  nothing_sent
  rm -r "$TEST_FOLDER/artifacts"
}
with pom.xml
with .mvn/maven.config
with .mvn/extensions.xml
with pia-maven-plugin-1.0.0.jar.asc
