#!/usr/bin/env python3
"""check-pom.py POM: is this POM ready for a release?

ci.yml asks for every pull request, and release.yml before it signs. The job that signs calls three
goals of Maven, and Maven reads the POM of the commit for them. An option in the POM can win over the
command line, and a plugin with <extensions> runs without being called. Either could reach the
signing key or the token of Maven Central. This script therefore accepts only what the lists below
allow, and never searches for forbidden names: a name can be written in another way, and a new
version of a plugin can bring new options.

Prints every broken rule and ends with 1 if there is one."""

import re
import sys
from xml.etree import ElementTree

NAMESPACE = "{http://maven.apache.org/POM/4.0.0}"

# Every element directly below <project> and <build>, and every property.
PROJECT = set(
    "modelVersion groupId artifactId version packaging name description url inceptionYear organization"
    " licenses developers contributors prerequisites scm properties dependencies dependencyManagement"
    " build".split()
)
BUILD = {"resources", "testResources", "pluginManagement", "plugins"}
PROPERTIES = re.compile(
    r"maven\.compiler\.release|project\.build\.(sourceEncoding|outputTimestamp)"
    r"|(version|it|mock|invoker)\..+"
)

# The project information that Maven Central asks for.
NEEDED = [
    "name",
    "description",
    "url",
    "licenses/license/url",
    "developers/developer/name",
    "scm/connection",
    "scm/developerConnection",
    "scm/url",
]

GPG = "org.apache.maven.plugins:maven-gpg-plugin"
CENTRAL = "org.sonatype.central:central-publishing-maven-plugin"
HELPER = "org.codehaus.mojo:build-helper-maven-plugin"


def attach(name, files):
    """An execution that tells Maven which finished files belong to the project."""
    artifacts = ""
    for ending, kind, classifier in files:
        artifacts += "<artifact><file>${project.build.directory}/${project.build.finalName}%s</file>" % ending
        artifacts += "<type>%s</type>" % kind
        artifacts += "<classifier>%s</classifier>" % classifier if classifier else ""
        artifacts += "</artifact>"
    return (
        "<execution><id>%s</id><phase>none</phase><goals><goal>attach-artifact</goal></goals>"
        "<configuration><artifacts>%s</artifacts></configuration></execution>" % (name, artifacts)
    )


# The two executions that the release calls, word for word.
ATTACH = {
    "attach-finished": attach(
        "attach-finished",
        [
            (".jar", "jar", ""),
            ("-sources.jar", "jar", "sources"),
            ("-javadoc.jar", "jar", "javadoc"),
        ],
    ),
    "attach-signatures": attach(
        "attach-signatures",
        [
            (".pom.asc", "pom.asc", ""),
            (".jar.asc", "jar.asc", ""),
            ("-sources.jar.asc", "jar.asc", "sources"),
            ("-javadoc.jar.asc", "jar.asc", "javadoc"),
        ],
    ),
}


def text(element, path):
    return (element.findtext(path) or "").strip()


def name_of(plugin):
    """Maven adds this groupId if a plugin has none."""
    return (text(plugin, "groupId") or "org.apache.maven.plugins") + ":" + text(plugin, "artifactId")


def same(one, other):
    return ElementTree.canonicalize(one, strip_text=True) == ElementTree.canonicalize(other, strip_text=True)


def problems_of_form(data):
    """Maven and this script have to read the same text."""
    if not re.match(rb'(<\?xml version="1\.0" encoding="UTF-8"\?>)?\s*<[!p]', data):
        return ['The file is no POM in UTF-8. Its first line is <?xml version="1.0" encoding="UTF-8"?>.']
    if b"<!DOCTYPE" in data:
        return ["The file has a DOCTYPE."]
    try:
        root = ElementTree.fromstring(data)
    except (ElementTree.ParseError, ValueError) as error:
        return ["The file is no XML: %s." % error]
    if root.tag != NAMESPACE + "project":
        return ["The file is no POM."]
    foreign = sorted({each.tag for each in root.iter() if not each.tag.startswith(NAMESPACE)})
    return ["The element %s has another namespace." % each for each in foreign]


def problems_of_project(root):
    problems = []
    for path in NEEDED:
        if not text(root, path):
            problems.append("<%s> is missing or empty. Maven Central asks for it." % path)
    if [(each.text or "").strip() for each in root.iterfind("licenses/license/name")] != ["EPL-2.0"]:
        problems.append("The only license has to be EPL-2.0.")
    if text(root, "packaging") != "maven-plugin":
        problems.append("The packaging has to be maven-plugin.")
    for each in root:
        if each.tag not in PROJECT:
            problems.append("<%s> is not allowed." % each.tag)
    for each in root.iterfind("build/*"):
        if each.tag not in BUILD:
            problems.append("<%s> in <build> is not allowed." % each.tag)
    for each in root.iterfind("properties/*"):
        if not PROPERTIES.fullmatch(each.tag):
            problems.append("The property %s is not in the list of allowed properties." % each.tag)
    # Maven prints the name of the project, for example, and the signing key would then be in the log.
    for each in root.iter():
        if re.search(r"\$\{[^}]*env\.", each.text or ""):
            problems.append("<%s> takes a variable of the environment." % each.tag)
    return problems


def problems_of_plugins(root):
    problems = []
    plugins = list(root.iter("plugin"))
    for each in plugins:
        if "$" in name_of(each):
            problems.append("The plugin %s takes its name from a property." % name_of(each))
        if each.find("extensions") is not None:
            problems.append("The plugin %s has the element <extensions>." % name_of(each))
    for name in (GPG, CENTRAL, HELPER):
        artifact = name.split(":")[1]
        entries = [each for each in plugins if text(each, "artifactId") == artifact]
        if [name_of(each) for each in entries] != [name]:
            problems.append("The POM needs exactly one entry for %s." % name)
            continue
        problems += problems_of_release_plugin(name, entries[0])
    return problems


def problems_of_release_plugin(name, plugin):
    problems = []
    if not re.fullmatch(r"\d+(\.\d+)+", text(plugin, "version")):
        problems.append("The entry of %s has no fixed version." % name)
    allowed = {"groupId", "artifactId", "version"} | ({"executions"} if name == HELPER else set())
    found = [each.tag for each in plugin]
    for each in sorted(set(found)):
        if each not in allowed:
            problems.append("The entry of %s has the element <%s>." % (name, each))
        elif found.count(each) > 1:
            problems.append("The entry of %s has the element <%s> twice." % (name, each))
    for each in ("groupId", "artifactId", "version"):
        if len(plugin.findall(each + "/*")) > 0:
            problems.append("<%s> in the entry of %s is no simple text." % (each, name))
    if name == HELPER:
        problems += problems_of_executions(plugin)
    return problems


def problems_of_executions(helper):
    problems = []
    executions = list(helper.iterfind("executions/*"))
    names = [text(each, "id") for each in executions]
    for name in sorted({each for each in names if names.count(each) > 1}):
        problems.append("%s has two executions %s." % (HELPER, name or "without a name"))
    for name in ATTACH:
        if name not in names:
            problems.append("%s has no execution %s." % (HELPER, name))
    for name, execution in zip(names, executions):
        if name in ATTACH:
            if not same(ElementTree.tostring(execution, encoding="unicode"), ATTACH[name]):
                problems.append("The execution %s of %s is not the one that the release expects." % (name, HELPER))
            continue
        goals = [(each.text or "").strip() for each in execution.iterfind("goals/*")]
        # `default-cli` would also count for a goal that the release calls by its name.
        if goals != ["reserve-network-port"] or text(execution, "goals") or name in ("", "default-cli"):
            problems.append(
                "The execution %s of %s does something else than reserve ports." % (name or "without a name", HELPER)
            )
    return problems


def problems_of(data):
    problems = problems_of_form(data)
    if problems:
        return problems
    root = ElementTree.fromstring(data)
    for each in root.iter():
        each.tag = each.tag[len(NAMESPACE) :]
    return problems_of_project(root) + problems_of_plugins(root)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("usage: check-pom.py POM")
    with open(sys.argv[1], "rb") as file:
        found = problems_of(file.read())
    for problem in found:
        print("::error title=The POM is not ready for a release::" + re.sub(r"[\r\n]+", " ", problem))
    sys.exit(1 if found else 0)
