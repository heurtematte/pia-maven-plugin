# The commands of the publication job on a platform that the plugin does not know. Copy them into
# one step of its configuration. The page docs/other-platforms.md explains them.
#
# The platform has checked out the reviewed commit into the folder "$checkout". It has unpacked the
# files of the build job into the folder "$files" next to it. No code of a build has run on this
# machine.
set -eu

# A new folder that only the user of this job can read, for the token and the local Maven
# repository. It is deleted at the end, also after a failure. A signal ends the script.
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
trap 'exit 1' HUP INT TERM

# 1. Take over only the SBOMs.
cd "$files"
find . -type f -path '*/target/bom.json' -exec cp --parents -t "$checkout" {} +

# 2. Publish them. Replace get-id-token by the command of your platform. It writes a token for the
#    audience of PIA to its standard output, with the shortest lifetime that is possible.
cd "$checkout"
get-id-token --audience pia.example.org > "$work/token"
mvn --batch-mode \
  --settings .mvn/publish-settings.xml --global-settings .mvn/publish-settings.xml \
  "-Dmaven.repo.local=$work/repository" "-Dpia.tokenSource=file:$work/token" \
  org.eclipse.csi:pia-maven-plugin:1.0.0:publish-sbom
