# Projects with several modules

This page explains how a project with several modules selects its SBOMs. The basics are in
[publishing.md](publishing.md), and every option is described in [options.md](options.md).

A project with several modules has no default. The plugin publishes only the SBOMs that you select,
each one once, and only if every module has been built successfully. If nothing is selected, the
publication fails.

## Which SBOM to publish

| You want | Select |
| --- | --- |
| One SBOM of the whole product | [The path of this file](#one-sbom-of-the-whole-product) in the POM of the root project |
| One SBOM for each module | [A pattern](#one-sbom-for-each-module) in the POM of the root project |
| The SBOM of a few modules | A list of paths in the root project, or [the POM of each module](#in-the-pom-of-a-module) |

The name under which PIA stores an SBOM has to be registered there. If you publish one SBOM for each
module, each module needs a product of its own in PIA.

### One SBOM of the whole product

The goal `makeAggregateBom` of the CycloneDX Maven plugin writes an SBOM of all modules into the
build folder of the root project. Select this file in the root project:

```xml
<sboms>
  <sbom>
    <file>target/bom.json</file>
  </sbom>
</sboms>
```

The same goal also writes an SBOM for each module. The plugin does not publish these, because
nothing selects them. The complete POM of such a root project is
[examples/multi-module-pom.xml](examples/multi-module-pom.xml).

### One SBOM for each module

```xml
<sboms>
  <sbom>
    <file>**/target/bom.json</file>
  </sbom>
</sboms>
```

`**` stands for any number of folders, also none. This pattern finds the SBOM of the root project
and those of modules at every level. `*/target/bom.json` finds only those of the modules directly
below the root project. The plugin shows all files that it has found before it sends the first one.

**A pattern cannot tell that an SBOM is missing.** If a module has not created its SBOM, the pattern
finds the others, and the plugin publishes them without a word about the missing one. If each SBOM
matters, list the paths. The plugin then refuses to publish as long as one of the files is missing.

A pattern finds only files below the folder of the project that contains it. If the root project
lies in a folder next to its modules, list the paths, such as `../server/target/bom.json`.

### In the POM of a module

A module can select its own SBOM. The path begins in the folder of the module:

```xml
<plugin>
  <groupId>org.eclipse.csi</groupId>
  <artifactId>pia-maven-plugin</artifactId>
  <configuration>
    <sboms>
      <sbom>
        <file>target/bom.json</file>
      </sbom>
    </sboms>
  </configuration>
</plugin>
```

A module inherits the address, the audience and the other settings, but no selection. The list of
the root project belongs to the root project alone. Inside `<sboms>`, a module ignores every file,
name, version and flag that comes from a parent POM.

Both ways can be combined, as long as each file is selected only once. If the root project uses a
pattern that already finds the SBOM of a module, the module must not select it again.

### Other names

If the root project has another name in PIA than its artifactId, give its SBOM an entry of its own:

```xml
<sboms>
  <sbom>
    <file>target/bom.json</file>
    <productName>my-product</productName>
  </sbom>
  <sbom>
    <file>*/**/target/bom.json</file>
  </sbom>
</sboms>
```

The second pattern finds the SBOMs of the modules at any depth, but not that of the root project,
which the first entry already selects.

A name in an entry with a pattern applies to every file that the pattern finds. Two SBOMs with the
same name and version are refused, so such a name is only useful if the pattern finds a single file.

## To which module an SBOM belongs

An SBOM belongs

- to the module that selects it in its own POM,
- otherwise to the project of the build whose build folder contains the file.

This project supplies the default name and version: its artifactId and its version. The plugin
compares them with what the SBOM says about itself, see
[Names and versions](publishing.md#names-and-versions).

An SBOM can belong to no project. The file then lies in no build folder, in one that two projects
share, or in the folder of a module that this build leaves out. The publication fails and names the
file. You have three choices:

- include the module in the build, for example with the profile that adds it. This is usually the
  right one if the publication runs in a job of its own,
- set `<productName>` and `<productVersion>` in an entry for this file,
- select fewer files.

## Which options count

If the root project selects the SBOM of a module, the options of the root project count:

| Option | If the root project selects the SBOM | If the module selects it itself |
| --- | --- | --- |
| `enabled` | That of the root project | That of the module, also an inherited one |
| `productName`, `productVersion` | The entry, then the options of the root project. Those of the module are ignored | The entry, then the options, only from the POM of the module |
| `latest` | The entry, then the option of the root project | The entry in the POM of the module, then the option, also an inherited one |
| `skip` | That of the module to which the SBOM belongs | That of the module |
| `skipSnapshots` | That of either of the two | That of the module |

A name in the options of the root project applies to every SBOM that it selects. With several SBOMs,
write the name into the entry instead.

The modules that select an SBOM need the same address, the same audience and the same other settings
for the connection. Set them once in the root project or in a parent POM.

### Leave out a module

Set `skip` in the POM of the module. The plugin then leaves out its SBOM, also if a pattern or a
path of the root project selects it, and publishes the others. The log names each file that is left
out.

This also works if the goal does not run in this module, or if the build leaves the module out. A
path to an SBOM that a skipped module has not created is no mistake either.

## Build only some modules

The plugin always looks at the projects of the current build.

| Command | What is published |
| --- | --- |
| `-pl` or `-rf` without the root project | Only what the modules in this build select in their own POM |
| Maven started in the folder of a module | Only what this module selects in its own POM |
| `-pl` with the root project, or `-N` | What the root project selects, and what the modules in this build select |

If the list of the root project does not count, the log says so and gives the reason. If no module
in the build selects an SBOM itself, the publication fails.

An SBOM of the whole product may be incomplete if the build has left out modules. The plugin does
not look into the file. It only warns and names the modules that are missing. After a
[direct call](publishing.md#direct-call) there is no such warning, because the SBOMs then come from
another build.

### How the plugin recognizes a module

Maven itself treats a module that is started in its own folder as the root of the build. So the
plugin looks for a POM that names the project as a module: in the parent POMs of the same checkout,
and in the `pom.xml` files in the folders above. A profile that names the module counts too, also if
it is not active.

In a POM above that is not a parent, the plugin does not know the value of a property. A name such
as `<module>${name}</module>` there can stand for every folder below.

The plugin cannot find this POM if it lies in a folder next to the modules and is not their parent.
A module that is started in its own folder then counts as a root project. A list that it inherits
applies to it, and without a list, so does the default file. In such a project, always start the
publication from the root project.

## A parent POM that is itself a module

The list of the root project can come from its parent POM. In some projects, this parent POM is also
a module of the build, for example in a folder `parent`. The list then counts twice: for the root
project, which inherits it, and for the module `parent`, because it stands in the own POM of this
module. A path begins in another folder each time, so an entry can select a file twice or find none.

Write the list into the POM of the root project instead.
