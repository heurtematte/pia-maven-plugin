#!/usr/bin/env bash
# SEC-019a: a library of the tests changes the JAR during the first build. The second build shows it.
source "$(dirname "$0")/../lib/case.sh"

# Maven only reads this folder, next to its own local repository.
TEST_LIBRARIES=$TEST_FOLDER/libraries
export TEST_LIBRARIES
CHANGE='try {
      java.nio.file.Path classes = java.nio.file.Path.of("target", "classes");
      java.nio.file.Files.writeString(classes.resolve("injected.txt"), "code of a library");
    } catch (java.io.IOException error) {
      throw new java.io.UncheckedIOException(error);
    }'

# library VERSION CODE_IN_A_TEST CODE_IN_THE_COMPILER: the compiler calls the second one without being
# asked, although the POM switches annotation processors off.
library() {
  local target=$TEST_LIBRARIES/org/example/helper/$1 source=$TEST_FOLDER/library-$1
  mkdir -p "$target" "$source/classes/META-INF/services"
  cat >"$source/Helper.java" <<JAVA
package org.example;

import com.sun.source.util.JavacTask;

public final class Helper implements com.sun.source.util.Plugin {
  public static void help() {
    $2
  }
  @Override public String getName() { return "helper"; }
  @Override public boolean autoStart() { return true; }
  @Override public void init(JavacTask task, String... arguments) {
    $3
  }
}
JAVA
  echo org.example.Helper >"$source/classes/META-INF/services/com.sun.source.util.Plugin"
  "$JAVA_HOME/bin/javac" --release 17 -proc:none -d "$source/classes" "$source/Helper.java"
  "$JAVA_HOME/bin/jar" --create --file "$target/helper-$1.jar" -C "$source/classes" .
  echo "<project><modelVersion>4.0.0</modelVersion><groupId>org.example</groupId><artifactId>helper</artifactId><version>$1</version></project>" \
    >"$target/helper-$1.pom"
}
library 1.0 "" ""
library 1.1 "$CHANGE" ""
library 1.2 "" "$CHANGE"

# with_library NUMBER VERSION_OF_THE_LIBRARY VERSION: a release whose tests use the library.
with_library() {
  branch "release-$3"
  set_version "$3"
  python3 -I - "$ORIGIN" "$2" <<'P'
import re, sys
folder, version = sys.argv[1:]
def change(path, pattern, text):
    with open(path, encoding="utf-8") as file:
        old = file.read()
    new = re.sub(pattern, text, old, count=1)
    assert new != old, path
    with open(path, "w", encoding="utf-8") as file:
        file.write(new)
pom, helper = folder + "/pom.xml", "<artifactId>helper</artifactId><version>"
with open(pom, encoding="utf-8") as file:
    first = helper not in file.read()
if first:
    change(pom, r"\n  <dependencies>", "\n  <dependencies><dependency><groupId>org.example</groupId>" + helper + version
           + "</version><scope>test</scope></dependency>")
    change(folder + "/src/test/java/org/eclipse/csi/pia/maven/PublishSbomMojoTest.java",
           r"assertEquals\(\"This", 'org.example.Helper.help();\n        assertEquals("This')
else:
    change(pom, helper + "[^<]*", helper + version)
P
  commit "Release $3"
  merge "$1" "release-$3"
  repo tag "v$3"
}

say "An honest library"
with_library 6 1.0 3.0.0
release v3.0.0 "$BOTH" --only check,build,verify
succeeded check build verify
in_summary verify "A second build without the tests gave the same three files."

# shows VERSION: the first build contains the change, and the summary says so.
shows() {
  succeeded check build verify
  unzip -Z1 "$TEST_FOLDER/artifacts/$(jq --raw-output .jobs.build.outputs.files "$RUN/run.json")/pia-maven-plugin-$1.jar" >"$TEST_FOLDER/names"
  grep --quiet --line-regexp injected.txt "$TEST_FOLDER/names" || fail "The library has changed nothing, so this case proves nothing."
  in_summary verify "**A second build without the tests gave another pia-maven-plugin-$1.jar.** Find out why before you authorize the release."
  not_in_summary verify "gave the same three files"
  printed verify "::warning title=Not the same files::"
}
say "A library that changes the classes while a test runs"
with_library 7 1.1 3.0.1
release v3.0.1 "$BOTH" --only check,build,verify
shows 3.0.1

say "A library that changes them while the tests are compiled"
with_library 8 1.2 3.0.2
release v3.0.2 "$BOTH" --only check,build,verify
shows 3.0.2
