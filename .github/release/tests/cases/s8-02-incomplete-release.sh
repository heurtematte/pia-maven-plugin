#!/usr/bin/env bash
# Story 8, scenario 2: a release that is not complete stops before anything is published.
source "$(dirname "$0")/../lib/case.sh"

say "A signature is missing"
release v1.0.0 "$BOTH" --before 'release/Check the signatures=rm "$TEST_FOLDER/job/temp/release/target/pia-maven-plugin-1.0.0-sources.jar.asc"'
stopped release "Missing: pia-maven-plugin-1.0.0-sources.jar.asc."
skipped record packages
nothing_sent

say "A signature belongs to another file"
release v1.0.0 "$BOTH" --before 'release/Check the signatures=cd "$TEST_FOLDER/job/temp/release/target"; cp pia-maven-plugin-1.0.0.jar.asc pia-maven-plugin-1.0.0-sources.jar.asc'
stopped release "pia-maven-plugin-1.0.0-sources.jar does not have exactly one good signature. GnuPG says: BADSIG"
nothing_sent

say "Maven Central finds a mistake"
change '.central.refuses = {"pia-maven-plugin": ["The developers are missing"]}'
release v1.0.0 "$BOTH"
result release failure
skipped record packages
printed release "The developers are missing"
requests "$PUBLICATION" 0
requests "$REMOVAL" 1
uploads 1.0.0 ""
change '.central.refuses = {}'

say "The POM has no description"
branch release-3.0.0
set_version 3.0.0
python3 -I - "$ORIGIN/pom.xml" <<'P'
import re, sys
with open(sys.argv[1], encoding="utf-8") as file:
    pom = file.read()
changed = re.sub(r"\s*<description>.*?</description>", "", pom, count=1, flags=re.DOTALL)
assert changed != pom
with open(sys.argv[1], "w", encoding="utf-8") as file:
    file.write(changed)
P
commit "Release 3.0.0"
merge 6 release-3.0.0
repo tag v3.0.0
release v3.0.0 "$BOTH"
ended "The POM is not ready for a release" verify "<description> is missing or empty."
skipped release record packages
nothing_sent

# The content of the JARs, with files that are made by hand.
mkdir "$TEST_FOLDER/content"
cd "$TEST_FOLDER/content"
show() { repo show "v1.0.0:$1"; }
show pom.xml >pom.xml
show LICENSE >LICENSE
BASE=pia-maven-plugin-1.0.0

# jars: packs the three JARs from the folders, and takes their checksums.
jars() {
  local name
  rm -rf jars
  mkdir jars
  for name in "" -sources -javadoc; do jar --create --file "jars/$BASE$name.jar" --no-manifest -C "content$name" .; done
  SETTINGS=(GOAL=publish-sbom "SHA256_JAR=$(sha256sum <"jars/$BASE.jar" | cut -d' ' -f1)"
    "SHA256_SOURCES=$(sha256sum <"jars/$BASE-sources.jar" | cut -d' ' -f1)"
    "SHA256_JAVADOC=$(sha256sum <"jars/$BASE-javadoc.jar" | cut -d' ' -f1)")
}
good() {
  rm -rf content content-sources content-javadoc
  mkdir -p content/META-INF/maven/org.eclipse.csi/pia-maven-plugin content-sources/{META-INF,org} content-javadoc
  cp LICENSE content/META-INF/
  cp LICENSE content-sources/META-INF/
  cp pom.xml content/META-INF/maven/org.eclipse.csi/pia-maven-plugin/
  descriptor org.eclipse.csi pia-maven-plugin 1.0.0 publish-sbom
  echo "class A {}" >content-sources/org/A.java
  echo "<html></html>" >content-javadoc/index.html
}
descriptor() {
  echo "<plugin><groupId>$1</groupId><artifactId>$2</artifactId><version>$3</version><mojos><mojo><goal>help</goal></mojo><mojo><goal>$4</goal></mojo></mojos></plugin>" \
    >content/META-INF/maven/plugin.xml
}
# wrong TEXT MESSAGE COMMAND...: changes one thing.
wrong() {
  good
  "${@:3}"
  jars
  script check-files.sh content jars pom.xml LICENSE
  refuses "$1" "$2"
}
say "The content of the JARs"
good
jars
script check-files.sh content jars pom.xml LICENSE
accepts "The right content"
# So many names that a check that stops reading at the first source would break the listing.
good
(cd content-sources/org && seq --format='ASourceFileWithALongName%05g.java' 5000 | xargs touch)
jars
script check-files.sh content jars pom.xml LICENSE
accepts "Many sources"
wrong "No license" "$BASE.jar has no META-INF/LICENSE" rm content/META-INF/LICENSE
wrong "No license in the sources" "$BASE-sources.jar has no META-INF/LICENSE" rm content-sources/META-INF/LICENSE
wrong "Another license" "$BASE.jar does not contain the text of the license" cp pom.xml content/META-INF/LICENSE
wrong "No descriptor" "$BASE.jar has no META-INF/maven/plugin.xml" rm content/META-INF/maven/plugin.xml
wrong "A broken descriptor" "The descriptor in $BASE.jar cannot be read." cp LICENSE content/META-INF/maven/plugin.xml
wrong "The descriptor of another version" "belongs to org.eclipse.csi:pia-maven-plugin:1.0.1" descriptor org.eclipse.csi pia-maven-plugin 1.0.1 publish-sbom
wrong "The descriptor of another plugin" "belongs to org.example:pia-maven-plugin:1.0.0" descriptor org.example pia-maven-plugin 1.0.0 publish-sbom
wrong "No goal" "does not contain the goal publish-sbom" descriptor org.eclipse.csi pia-maven-plugin 1.0.0 publish-sboms
wrong "Another POM" "The POM in $BASE.jar is not the POM of the commit." cp LICENSE content/META-INF/maven/org.eclipse.csi/pia-maven-plugin/pom.xml
wrong "No source" "$BASE-sources.jar contains no source." rm content-sources/org/A.java
wrong "No documentation" "$BASE-javadoc.jar has no index.html" mv content-javadoc/index.html content-javadoc/other.html
