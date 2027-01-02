# Creating the SBOM

This plugin publishes SBOMs, but it does not create them. This page shows how a Maven build creates
them with the [CycloneDX Maven plugin](https://github.com/CycloneDX/cyclonedx-maven-plugin).

Your build may create an SBOM already, for example because a parent POM does it. Call `mvn verify`
and look for the file `target/bom.json`. If it is there, go on with
[publishing.md](publishing.md).

Another tool works too, if it writes CycloneDX JSON. Publishing needs only the file, see
[Choose the files](publishing.md#choose-the-files).

## A project without modules

Add the CycloneDX Maven plugin to the POM of your project:

```xml
<plugin>
  <groupId>org.cyclonedx</groupId>
  <artifactId>cyclonedx-maven-plugin</artifactId>
  <version>2.9.3</version>
  <executions>
    <execution>
      <phase>package</phase>
      <goals>
        <goal>makeBom</goal>
      </goals>
    </execution>
  </executions>
</plugin>
```

Then build the project:

```console
mvn verify
```

The build writes `target/bom.json`. This is the file that the publication takes by default. The same
SBOM in `target/bom.xml` is not needed.

The SBOM names the artifactId and the version of your project. PIA stores it under these two values,
unless you [set others](publishing.md#names-and-versions). The file
[examples/project-pom.xml](examples/project-pom.xml) is a complete POM with both plugins.

## A project with several modules

Add the same configuration to the POM of the root project, with the goal that fits:

| You want | Goal | Files |
| --- | --- | --- |
| One SBOM of the whole product | `makeAggregateBom` | `target/bom.json` in the root project, and one more in each module |
| One SBOM for each module | `makeBom` | `target/bom.json` in each module and in the root project |

Then select the SBOMs that you want to publish. A project with several modules has no default, see
[multi-module.md](multi-module.md#which-sbom-to-publish). The file
[examples/multi-module-pom.xml](examples/multi-module-pom.xml) is a complete POM of a root project
that creates and selects one SBOM of the whole product.

## Many projects with the same parent POM

The parent POM can create the SBOMs of all its projects. The file
[examples/parent-pom.xml](examples/parent-pom.xml) does this in a profile for releases, and
[parent-pom.md](parent-pom.md) explains it.

## What the SBOM contains

The SBOM lists the dependencies of your project, also the indirect ones. Those with the scope `test`
are left out, because they are not part of the product. The
[CycloneDX Maven plugin](https://github.com/CycloneDX/cyclonedx-maven-plugin) has options to change
this.

## Check the file

If the POM also [configures this plugin](../README.md#a-first-publication), a dry run shows what
would be published. It needs no token and sends nothing:

```console
mvn verify pia:publish-sbom -Dpia.dryRun=true
```

## If the file is missing

| Reason | What to do |
| --- | --- |
| The build has ended before the phase `package`, for example with `mvn test` | Call `mvn verify` |
| The module sets `maven.deploy.skip`. The CycloneDX Maven plugin then writes no SBOM | See [`skip`](options.md#skip) |
| Another name or another folder is configured for the SBOM | List the file in the option [`sboms`](options.md#sboms) |
| The publication runs in another job, which has not received the file | Hand it over as in the guide for your CI platform, for example [GitHub Actions](github-actions.md) |

Create the SBOM in the build job only, not once more in the publication job. A new build creates
another file, even from the same commit, see [Publish again](publishing.md#publish-again).
