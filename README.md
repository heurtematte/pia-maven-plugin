# PIA Maven Plugin

This plugin publishes the CycloneDX SBOMs of a Maven project to an installation of
[PIA](https://github.com/eclipse-csi/pia). An SBOM is the list of the components that a product
contains. PIA checks which project is publishing, and passes the SBOM on to the service that
analyzes it.

A CI job authenticates with the identity token that it gets from its CI platform. The project needs
no password, no API key and no script.

There is no released version yet, and the plugin does not publish anything yet.

## Supported versions

| Java | Maven |
| --- | --- |
| 17, 21, 25 | 3.9 (from 3.9.0 on), 3.10 |

Every change is checked with these pairs: `Java 17, Maven 3.9.0`, `Java 21, Maven 3.9.16` and
`Java 25, Maven 3.10.3`.

## More about the project

- [CONTRIBUTING.md](CONTRIBUTING.md): how to build, test and change the plugin
- [SECURITY.md](SECURITY.md): how to report a weakness
- [CHANGELOG.md](CHANGELOG.md): what has changed in each version
- [docs/maintaining.md](docs/maintaining.md): the tasks of the maintainers

## License

[Eclipse Public License 2.0](LICENSE)
