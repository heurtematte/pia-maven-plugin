"""Writes the POM of the sample plugin that the tests release.

    sample_pom.py POM NEW_POM

It is the POM of this project without the plugins and libraries that make a build long. The entries
of the release plugins are therefore the real ones, and a new version of a plugin is tried here too.
"""

import sys
from xml.etree import ElementTree

NAMESPACE = "http://maven.apache.org/POM/4.0.0"
LEFT_OUT = {
    "plugin": {"maven-enforcer-plugin", "spotless-maven-plugin", "spotbugs-maven-plugin", "maven-invoker-plugin"},
    "dependency": {"jackson-core", "maven-core", "cyclonedx-core-java"},
}


def main():
    ElementTree.register_namespace("", NAMESPACE)
    tree = ElementTree.parse(sys.argv[1])
    for parent in tree.getroot().iter():
        for child in list(parent):
            names = LEFT_OUT.get(child.tag.removeprefix(f"{{{NAMESPACE}}}"), ())
            if child.findtext(f"{{{NAMESPACE}}}artifactId") in names:
                parent.remove(child)
    with open(sys.argv[2], "w", encoding="utf-8") as file:
        file.write('<?xml version="1.0" encoding="UTF-8"?>\n')
        file.write(ElementTree.tostring(tree.getroot(), encoding="unicode") + "\n")


if __name__ == "__main__":
    main()
