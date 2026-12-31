#!/usr/bin/env bash
# FC-20: a file that has changed since the job that has built it is neither signed nor published.
source "$(dirname "$0")/../lib/case.sh"

for file in .jar -sources.jar -javadoc.jar; do
  say "Another content of pia-maven-plugin-1.0.0$file"
  release v1.0.0 "$BOTH" --before "release=echo changed >>\"\$(echo \$ARTIFACTS/*/pia-maven-plugin-1.0.0$file)\""
  stopped release "pia-maven-plugin-1.0.0$file has changed since the job that has built it."
  skipped record packages
  maven
  nothing_sent
  rm -r "$TEST_FOLDER/artifacts"
done

say "The job that checks the files sees it too"
release v1.0.0 "$BOTH" --fresh --before 'verify=echo changed >>"$(echo $ARTIFACTS/*/pia-maven-plugin-1.0.0.jar)"'
stopped verify "pia-maven-plugin-1.0.0.jar has changed since the job that has built it."
skipped release record packages
nothing_sent

say "A file that changes after it was signed"
release v1.0.0 "$BOTH" --before 'release/Check the signatures=echo changed >>"$TEST_FOLDER/job/temp/release/target/pia-maven-plugin-1.0.0.jar"'
stopped release "pia-maven-plugin-1.0.0.jar has changed since the job that has built it."
nothing_sent

say "Another POM that is signed"
release v1.0.0 "$BOTH" --before 'release/Sign the files=echo "<!-- changed -->" >>"$TEST_FOLDER/job/temp/release/pom.xml"; git -C "$TEST_FOLDER/job/workspace" show v1.0.0:pom.xml >"$TEST_FOLDER/pom.xml"' \
  --before 'release/Check the signatures=cp "$TEST_FOLDER/pom.xml" "$TEST_FOLDER/job/temp/release/pom.xml"'
stopped release "The signed POM is not the POM of the commit."
nothing_sent
