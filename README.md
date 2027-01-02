# PIA Maven Plugin

This plugin publishes the CycloneDX SBOMs of a Maven project to an installation of
[PIA](https://github.com/eclipse-csi/pia). An SBOM is the list of the components that a product
contains. PIA checks which project is publishing, and passes the SBOM on to the service that
analyzes it.

A CI job authenticates with the identity token that it gets from its CI platform. The project needs
no password, no API key and no script.

There is no released version yet.

## Before the first publication

Somebody has to register your project in PIA. The administrators of the installation do this. They
need:

- the name of the project,
- the repositories that publish for it, or the Jenkins instance if the project publishes from
  Jenkins,
- its products. The name of a product is the artifactId of your project, unless you set another one.

They tell you the address of the installation and its audience. You need to set the audience only if
it is another text than the host of the address.

## A first publication

The plugin needs Java 17 or later and Maven 3.9 or 3.10. From the first release on, Maven downloads
it like any other plugin. Add it to the POM of your project:

```xml
<plugin>
  <groupId>org.eclipse.csi</groupId>
  <artifactId>pia-maven-plugin</artifactId>
  <version>1.0.0</version>
  <configuration>
    <endpoint>https://pia.example.org</endpoint>
    <audience>pia.example.org</audience>
  </configuration>
</plugin>
```

The plugin does not create SBOMs. The CycloneDX Maven plugin does this in your build and writes
`target/bom.json`, see [docs/create-sbom.md](docs/create-sbom.md). See what would be published,
without a token and without a connection:

```console
mvn verify pia:publish-sbom -Dpia.dryRun=true
```

The only goal is `publish-sbom`. In a CI job that can get an identity token, call it without
`-Dpia.dryRun=true`. Better still, publish in a job of its own, see
[docs/publishing.md](docs/publishing.md). If you add an `<execution>`, the goal runs in the phase
`deploy` by default, and only after you have enabled the publication.

## Documentation

- [docs/how-it-works.md](docs/how-it-works.md): what PIA, an SBOM and an identity token are, and
  what happens in a publication
- [docs/create-sbom.md](docs/create-sbom.md): how a build creates its SBOMs
- [docs/publishing.md](docs/publishing.md): how a project publishes its SBOMs
- [docs/multi-module.md](docs/multi-module.md): which SBOMs a project with several modules publishes
- [docs/parent-pom.md](docs/parent-pom.md): how a parent POM offers the publication to its projects
- [docs/options.md](docs/options.md): every option and environment variable
- A publication job for [GitHub Actions](docs/github-actions.md),
  [GitLab CI](docs/gitlab-ci.md), [Jenkins](docs/jenkins.md) and
  [any other platform](docs/other-platforms.md)
- [docs/troubleshooting.md](docs/troubleshooting.md): what a message means and what to do
- [docs/security.md](docs/security.md): who can reach the identity token, and how to protect it
- [docs/architecture.md](docs/architecture.md): how a publication works, in diagrams, and how the
  plugin is divided

## Supported versions

| Java | Maven |
| --- | --- |
| 17, 21, 25 | 3.9 (from 3.9.0 on), 3.10 |

Every change is checked with these pairs: `Java 17, Maven 3.9.0`, `Java 21, Maven 3.9.16` and
`Java 25, Maven 3.10.3`.

## Questions

Ask questions and report mistakes in the [issues](../../issues) of this repository. Everybody can
read them, so never write a token there. Report a weakness in private, see
[SECURITY.md](SECURITY.md).

## More about the project

- [CONTRIBUTING.md](CONTRIBUTING.md): how to build, test and change the plugin
- [docs/end-to-end-test.md](docs/end-to-end-test.md): the optional test against a test installation
  of PIA
- [SECURITY.md](SECURITY.md): how to report a weakness
- [CHANGELOG.md](CHANGELOG.md): what has changed in each version
- [docs/maintaining.md](docs/maintaining.md): the tasks of the maintainers
- [docs/release.md](docs/release.md): how the maintainers release a version

## License

[Eclipse Public License 2.0](LICENSE)
