"""Gives good and wrong POMs to check-pom.py. Maven never reads one of the wrong ones.

    wrong_poms.py CHECK_POM POM options|versions

POM is good. Each wrong one differs in one place. The check has to refuse it, and its message has to
contain the text next to it, so that a maintainer finds the entry.
"""

import subprocess
import sys
import tempfile

GPG = "<artifactId>maven-gpg-plugin</artifactId>"
CENTRAL = "<artifactId>central-publishing-maven-plugin</artifactId>"
HELPER = "<artifactId>build-helper-maven-plugin</artifactId>"
CENTRAL_NAME = "org.sonatype.central:central-publishing-maven-plugin"
GPG_NAME = "org.apache.maven.plugins:maven-gpg-plugin"
HELPER_NAME = "org.codehaus.mojo:build-helper-maven-plugin"
ADDRESS = "<centralBaseUrl>https://example.org</centralBaseUrl>"
CONFIGURATION = f"<configuration>{ADDRESS}</configuration>"
FOREIGN = "<plugin><groupId>org.example</groupId><artifactId>foreign-maven-plugin</artifactId><version>1.0</version>%s</plugin>"
LIBRARY = "<dependency><groupId>org.example</groupId><artifactId>foreign</artifactId><version>1.0</version></dependency>"


class Pom:
    def __init__(self, text):
        self.text = text

    def replace(self, *pairs):
        """Replaces the first place of each text. Every text has to be there."""
        text = self.text
        for old, new in zip(pairs[::2], pairs[1::2]):
            if old not in text:
                sys.exit(f"The POM does not contain {old}")
            text = text.replace(old, new, 1)
        return text

    def entry(self, plugin, new):
        """Replaces the part of an entry from its name to the end of its version."""
        start = self.text.index(plugin)
        end = self.text.index("</version>", start) + len("</version>")
        return self.text[:start] + new(self.text[start:end]) + self.text[end:]

    def add(self, plugin, element):
        """Adds an element after the version of a plugin."""
        return self.entry(plugin, lambda entry: entry + element)

    def without(self, begin, end):
        start = self.text.index(begin)
        return self.text[:start] + self.text[self.text.index(end, start) + len(end) :]

    def project(self, element):
        return self.text.replace("</project>", element + "</project>")

    def property(self, element):
        return self.replace("<properties>", "<properties>" + element)

    def plugin(self, entry):
        """Adds a plugin below <build><plugins>, after <pluginManagement>."""
        start = self.text.index("<plugins>", self.text.index("</pluginManagement>"))
        return self.text[:start] + "<plugins>" + entry + self.text[start + len("<plugins>") :]


def good(pom):
    return {
        "the POM of the project": pom.text,
        "one more version": pom.property("<version.library>1.0</version.library>"),
        "one more setting of the sample builds": pom.property("<invoker.threads>2</invoker.threads>"),
        "a comment in an entry": pom.entry(CENTRAL, lambda entry: "<!-- uploads --> " + entry),
        "another plugin with a configuration": pom.plugin(FOREIGN % CONFIGURATION),
    }


def options(pom):
    central = f"The entry of {CENTRAL_NAME} has the element <configuration>."
    gpg = f"The entry of {GPG_NAME} has the element <configuration>."
    unknown = "The property %s is not in the list of allowed properties."
    execution = f"The execution %s of {HELPER_NAME} "
    foreign = "org.example:foreign-maven-plugin has the element <extensions>."
    central_entry = f"<plugin><groupId>org.sonatype.central</groupId>{CENTRAL}<version>0.12.0</version>{CONFIGURATION}</plugin>"
    return {
        # The options of the release plugins.
        "another address": (pom.add(CENTRAL, CONFIGURATION), central),
        "another address as a property": (pom.property(ADDRESS), unknown % "centralBaseUrl"),
        "autoPublish": (pom.add(CENTRAL, "<configuration><autoPublish>true</autoPublish></configuration>"), central),
        "autoPublish as a property": (pom.property("<autoPublish>true</autoPublish>"), unknown % "autoPublish"),
        "the old name of an option": (
            pom.property("<waitForPublishCompletion>true</waitForPublishCompletion>"),
            unknown % "waitForPublishCompletion",
        ),
        "an option that no version has yet": (pom.property("<centralNewUrl>x</centralNewUrl>"), unknown % "centralNewUrl"),
        "another program that signs": (pom.add(GPG, "<configuration><executable>x</executable></configuration>"), gpg),
        "another program as a property": (pom.property("<gpg.executable>x</gpg.executable>"), unknown % "gpg.executable"),
        "a library of a release plugin": (
            pom.add(GPG, f"<dependencies>{LIBRARY}</dependencies>"),
            f"The entry of {GPG_NAME} has the element <dependencies>.",
        ),
        "a configuration in an execution": (
            pom.add(CENTRAL, f"<executions><execution><id>default-cli</id>{CONFIGURATION}</execution></executions>"),
            f"The entry of {CENTRAL_NAME} has the element <executions>.",
        ),
        "a second entry": (pom.plugin(central_entry), f"The POM needs exactly one entry for {CENTRAL_NAME}."),
        "a configuration for all executions": (
            pom.add(HELPER, "<configuration><skip>true</skip></configuration>"),
            f"The entry of {HELPER_NAME} has the element <configuration>.",
        ),
        # The two lists of files.
        "another finished file": (
            pom.replace("${project.build.finalName}-sources.jar</file>", "${project.build.finalName}.jar</file>"),
            execution % "attach-finished" + "is not the one that the release expects.",
        ),
        "one more finished file": (
            pom.replace("<artifacts>", "<artifacts><artifact><file>/etc/hostname</file><type>txt</type></artifact>"),
            execution % "attach-finished" + "is not the one that the release expects.",
        ),
        "a phase for the signatures": (
            pom.replace(
                "<id>attach-signatures</id>", "<id>attach-signatures</id><!-- -->",
                "<id>attach-signatures</id><!-- -->\n            <phase>none</phase>",
                "<id>attach-signatures</id>\n            <phase>package</phase>",
            ),
            execution % "attach-signatures" + "is not the one that the release expects.",
        ),
        "no list of signatures": (
            pom.replace("<id>attach-signatures</id>", "<id>others</id>"),
            f"{HELPER_NAME} has no execution attach-signatures.",
        ),
        "an execution for every call": (
            pom.replace("<goal>reserve-network-port</goal>", "<goal>reserve-network-port</goal><goal>attach-artifact</goal>"),
            "does something else than reserve ports.",
        ),
        # What could bring foreign code next to the key.
        "a parent": (
            pom.replace("<modelVersion>", "<parent><groupId>org.example</groupId><artifactId>p</artifactId><version>1</version></parent><modelVersion>"),
            "<parent> is not allowed.",
        ),
        "a module": (pom.project("<modules><module>a</module></modules>"), "<modules> is not allowed."),
        "a profile": (pom.project(f"<profiles><profile><id>p</id><build><plugins>{central_entry}</plugins></build></profile></profiles>"), "<profiles> is not allowed."),
        "a repository for libraries": (
            pom.project("<repositories><repository><id>r</id><url>https://example.org</url></repository></repositories>"),
            "<repositories> is not allowed.",
        ),
        "a repository for plugins": (
            pom.project("<pluginRepositories><pluginRepository><id>r</id><url>https://example.org</url></pluginRepository></pluginRepositories>"),
            "<pluginRepositories> is not allowed.",
        ),
        "a build extension": (
            pom.replace("<build>", "<build><extensions><extension><groupId>a</groupId><artifactId>b</artifactId><version>1</version></extension></extensions>"),
            "<extensions> in <build> is not allowed.",
        ),
        "reporting": (pom.project(f"<reporting><plugins>{central_entry}</plugins></reporting>"), "<reporting> is not allowed."),
        "distributionManagement": (
            pom.project("<distributionManagement><downloadUrl>https://example.org</downloadUrl></distributionManagement>"),
            "<distributionManagement> is not allowed.",
        ),
        "another plugin with extensions": (pom.plugin(FOREIGN % "<extensions>true</extensions>"), foreign),
        "extensions from a property": (pom.plugin(FOREIGN % "<extensions>${version.x}</extensions>"), foreign),
        "the signing key in the name of the project": (
            pom.replace("<name>", "<name>${env.MAVEN_GPG_KEY} "),
            "<name> takes a variable of the environment.",
        ),
        # A forbidden name that is written in another way.
        "a name from a property": (
            pom.entry(CENTRAL, lambda entry: "<artifactId>${version.x}</artifactId><version>0.12.0</version>" + CONFIGURATION),
            "takes its name from a property.",
        ),
        "a comment in the name": (
            pom.entry(CENTRAL, lambda entry: entry.replace("central-", "central-<!-- x -->") + CONFIGURATION),
            central,
        ),
        "a character reference in the name": (
            pom.entry(CENTRAL, lambda entry: entry.replace("central-", "central&#45;") + CONFIGURATION),
            central,
        ),
        "an entity in the name": (
            pom.replace("<project ", '<!DOCTYPE project [<!ENTITY p "publishing">]>\n<project ', CENTRAL, CENTRAL.replace("publishing", "&p;")),
            "The file has a DOCTYPE.",
        ),
        "another namespace": (
            pom.property('<centralBaseUrl xmlns="urn:x">https://example.org</centralBaseUrl>'),
            "The element {urn:x}centralBaseUrl has another namespace.",
        ),
        "another encoding": (pom.replace("UTF-8", "UTF-16").encode("utf-16"), "The file is no POM in UTF-8."),
        # The project information and the license.
        "no address of the project": (pom.without("<url>", "</url>"), "<url> is missing or empty."),
        "no developer": (pom.without("<developers>", "</developers>"), "<developers/developer/name> is missing or empty."),
        "another license": (pom.replace("<name>EPL-2.0</name>", "<name>MIT</name>"), "The only license has to be EPL-2.0."),
        "a second license": (
            pom.replace("</licenses>", "<license><name>MIT</name><url>https://example.org</url></license></licenses>"),
            "The only license has to be EPL-2.0.",
        ),
        "another packaging": (
            pom.replace("<packaging>maven-plugin</packaging>", "<packaging>jar</packaging>"),
            "The packaging has to be maven-plugin.",
        ),
    }


def versions(pom):
    wrong = {}
    for plugin, name in ((GPG, GPG_NAME), (CENTRAL, CENTRAL_NAME), (HELPER, HELPER_NAME)):
        message = f"The entry of {name} has no fixed version."
        wrong[f"{name} without a version"] = pom.entry(plugin, lambda entry, plugin=plugin: plugin), message
        for version in ("", "[3.0,)", "LATEST", "RELEASE", "${version.x}", "3.0-SNAPSHOT", "3"):
            wrong[f"{name} with the version '{version}'"] = (
                pom.entry(plugin, lambda entry, plugin=plugin, version=version: f"{plugin}<version>{version}</version>"),
                message,
            )
    start = pom.text.rindex("<plugin>", 0, pom.text.index(GPG))
    end = pom.text.index("</plugin>", start) + len("</plugin>")
    wrong["no entry for a release plugin"] = (
        pom.text[:start] + pom.text[end:],
        f"The POM needs exactly one entry for {GPG_NAME}.",
    )
    return wrong


def main():
    check, path, kind = sys.argv[1:]
    with open(path, encoding="utf-8") as file:
        pom = Pom(file.read())
    wrong = {"options": options, "versions": versions}[kind](pom)
    mistakes = 0
    for name, (text, message) in [*((name, (text, None)) for name, text in good(pom).items()), *wrong.items()]:
        with tempfile.NamedTemporaryFile() as file:
            file.write(text if isinstance(text, bytes) else text.encode())
            file.flush()
            result = subprocess.run([sys.executable, "-I", check, file.name], capture_output=True, text=True, check=False)
        right = result.returncode == 0 if message is None else result.returncode == 1 and message in result.stdout
        if not right:
            mistakes += 1
            print(f"  FAILED: {name}: expected {message or 'no message'}, found {result.stdout}{result.stderr}")
    print(f"  {len(wrong)} wrong POMs, {mistakes} mistakes")
    sys.exit(1 if mistakes else 0)


if __name__ == "__main__":
    main()
