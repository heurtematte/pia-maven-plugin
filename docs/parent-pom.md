# The publication in a parent POM

This page is for the maintainers of a parent POM that many projects share. They configure the
publication once. A project then only has to use the new version of its parent, and sets only the
values that differ.

The complete example is [examples/parent-pom.xml](examples/parent-pom.xml). It has three parts:

| Part | What it does |
| --- | --- |
| `pluginManagement` | Sets the address, the audience and the SBOMs, for a build and for a direct call. This alone never publishes anything in a build |
| Profile `release` | Creates the SBOMs with the CycloneDX Maven plugin. If your parent POM already does this, keep what you have |
| Profile `publish-sbom` | Publishes from the build itself, if a CI job asks for it |

A project that does not publish builds as before. Maven does not even load the plugin.

## Two ways for the projects

### In a job of its own

This is the recommended way. The [publication job](publishing.md#direct-call) of a project calls the
goal directly and takes the configuration from the parent POM. It needs neither the profile nor the
variable, and no other goal runs in it.

The job loads the parent POM too. If this POM is not on Maven Central, the job needs another
settings file, see [security.md](security.md#from-where-the-job-takes-the-plugin).

### From the main build

A project that has only one job sets the environment variable `PUBLISH_SBOM` to `true` in the job
that releases it. The profile then adds the goal to the phase `deploy`.

**This publishes from the main build, which exposes the token to all the code that the build runs**:
every plugin, every test and every tool. A [job of its own](security.md#who-can-reach-the-token)
avoids this.

The profile asks for the value `true`. With `<name>env.PUBLISH_SBOM</name>` alone, Maven would
activate it as soon as the variable exists, so `PUBLISH_SBOM=false` would publish too. With any
other value, such as `false`, `0` or `no`, nothing is published. Maven compares the text exactly, so
`TRUE` does not publish either.

Do not set the variable in the job that releases the parent POM itself, unless this POM is
registered as a product in PIA.

## Which SBOMs are published

The pattern `**/target/bom.json` fits a project with and without modules. It finds the SBOM of the
project and those of its modules at every level. Only the root project of a build uses the list of
its parent POM. A module ignores it, so no SBOM is published twice.

Each SBOM is published under the artifactId and the version of its module, and each of these names
has to be registered in PIA. If a project publishes only one SBOM of the whole product, it needs its
own list, see [multi-module.md](multi-module.md#which-sbom-to-publish).

A pattern cannot tell that an SBOM is missing. The log shows which files it has found.

If your parent POM is also a module of a build, for example in a folder `parent`, its list counts
twice there. The page [multi-module.md](multi-module.md#a-parent-pom-that-is-itself-a-module) says
what to do.

## What a project can change

A project sets only what differs, in its own POM. It repeats neither the version nor the other
options:

```xml
<plugin>
  <groupId>org.eclipse.csi</groupId>
  <artifactId>pia-maven-plugin</artifactId>
  <configuration>
    <productName>my-product</productName>
  </configuration>
</plugin>
```

Its own value comes before the inherited one. This is also true for the address, the audience and
the list of SBOMs. A project that never wants to publish sets `<skip>true</skip>`.

**A product name or a product version in a parent POM applies to nobody.** Otherwise, all projects
with this parent would publish under the same name. The plugin ignores such a value and names its
place in the log. Only the project's own POM or the command line can set the two.

## A new version of the plugin

The version in the parent POM counts for the profile `publish-sbom`. A direct call names its own
version on the command line, and this one wins. Tell the projects when you raise the version, above
all after a security fix.
