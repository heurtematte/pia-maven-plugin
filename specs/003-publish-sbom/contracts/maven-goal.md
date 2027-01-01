# Contract: Goal `pia:publish-sbom`

**Plan**: [../plan.md](../plan.md) | **Data model**: [../data-model.md](../data-model.md)

Everything in this file is public API (constitution, Principle V): the names, the defaults, the
default phase and the environment variables. An incompatible change needs a new major version.

## Coordinates

| Item | Value |
| --- | --- |
| Plugin | `org.eclipse.csi:pia-maven-plugin` |
| Prefix | `pia` |
| Goals | `publish-sbom`, and the generated `help` |
| Default phase | `deploy` |
| Needs a project | Yes |
| Parallel builds | Supported |
| Works offline | A dry run does. A publication fails before it obtains a token |
| Java, Maven | 17, 21 and 25; 3.9 (from 3.9.0) and 3.10 |

A later PIA service gets a goal of its own, such as `pia:publish-...`. It shares the options for the
connection with this one.

## Options

"Command line" is the name after `-D`. An option without one can only be set in a POM.

| Option | Command line | Environment variable | Default |
| --- | --- | --- | --- |
| `endpoint` | none | `PIA_ENDPOINT` | none, required |
| `audience` | none | `PIA_AUDIENCE` | none. Without the variable, the host of `endpoint` is used |
| `enabled` | none | none | `false` |
| `skip` | `pia.skip` | none | `false` |
| `skipSnapshots` | `pia.skipSnapshots` | none | `false` |
| `dryRun` | `pia.dryRun` | none | `false` |
| `sboms` | none | none | Single-module project: `bom.json` in the build folder. Otherwise none |
| `latest` | `pia.latest` | none | `true` |
| `productName` | `pia.productName` | none | artifactId of the project to which the SBOM belongs, see [`sboms`](#sboms) |
| `productVersion` | `pia.productVersion` | none | Version of this project |
| `tokenSource` | `pia.tokenSource` | none | See [identity-token.md](identity-token.md) |
| `connectTimeoutSeconds` | `pia.connectTimeoutSeconds` | none | `10` |
| `answerTimeoutSeconds` | `pia.answerTimeoutSeconds` | none | `120` |
| `allowHttpOnLoopback` | `pia.allowHttpOnLoopback` | none | `false` |

Each `<sbom>` in `<sboms>` has these elements:

| Element | Meaning | Default |
| --- | --- | --- |
| `file` | Path of one file, or a pattern for several | Single-module project: as above. Otherwise required |
| `productName` | Product name of this SBOM | The option `productName`, then the artifactId |
| `productVersion` | Product version of this SBOM | The option `productVersion`, then the version |
| `latest` | Latest flag of this SBOM | The option `latest` |

### Rules for all options

1. The plugin configuration comes before the environment variable. The command line cannot set
   `endpoint`, `audience`, `enabled` or `sboms`.
2. "Command line" means a `-D` property that is given to Maven or to its Java process, for example
   in `MAVEN_OPTS`. A property in a POM or in `settings.xml` is a value from there. A second Maven
   that another plugin starts has a command line of its own: `mvn release:perform -Dpia.skip=true`
   publishes. The Maven Release Plugin hands on only the properties in its option `arguments`, as
   in `-Darguments=-Dpia.skip=true`, and this has no effect if an element in a POM sets
   `arguments`. The environment variable `MAVEN_ARGS` reaches both.
3. An option that is present in the POM or on the command line but empty, or that uses a property
   without a value, is refused. The plugin does not fall back to the environment variable or to the
   default. If a parent POM also sets the option, however, Maven fills an empty element with the
   inherited value, as if the element were not there. An inherited product name or version is not
   refused, because the plugin ignores it, whatever it contains (FR-010).
4. An on/off option is `true` or `false`, in this spelling. Every other value is refused, and so is
   an incomplete one, unless the build would neither publish nor make a dry run, whichever of the
   two values was meant.
5. If an element in a POM sets an option, Maven ignores the command line for it. A property in a
   POM, such as `pia.latest`, gives way to the command line. Two groups are different. `skip`,
   `skipSnapshots` and `dryRun` are on if the POM or the command line says `true`. Another value
   than `true` or `false` on the command line is refused, unless the POM turns the option on anyway.
   So is a `false` in `settings.xml` for a property that a POM sets too, because Maven then no
   longer tells the value of the POM. `productName` and `productVersion` on the command line come
   before the POM, see [`sboms`](#sboms). Maven prefers a parent POM to the project's own POM in two
   cases: only the parent POM sets the option inside an `<execution>`, or the parent POM sets it as
   an element and the project as a property. The plugin then takes the value of the project's own
   POM. For `enabled`, `skip`, `skipSnapshots` and `dryRun`, it does so only if this value prevents
   a publication. A project that wants the opposite sets the option in an `<execution>` of its own
   with the same ID (FR-010).
6. A name that the plugin does not know is refused, as an element of its configuration, also inside
   `<sboms>`, or as a property on the command line that starts with `pia.`. This prefix is reserved
   for the plugin, in POMs and in `settings.xml` too. There, however, the plugin only warns, because
   a POM can already contain a property such as `pia.version` that has nothing to do with the
   plugin. The same warning names a property such as `pia.enabled`, which looks like an option but
   sets none. On the command line, such a property is refused. The plugin also only warns about an
   unknown element in a project in which the goal does not run. Maven alone would only warn, or say
   nothing. An option of another goal of this plugin counts as known. Inside `<sboms>`, however,
   only `<sbom>` and the four elements of the table above are known. An option such as `skip` has no
   effect there, so the plugin treats its name like an unknown one.
7. All SBOMs of a build go to one installation. Projects that select an SBOM but have different
   connection settings (`endpoint`, `audience`, `tokenSource`, the two time limits and
   `allowHttpOnLoopback`) make the publication fail.
8. A mistake in one project in which the goal runs stops the publication of the complete build, even
   if this project is not enabled. So does a wrong value of `skip` or `skipSnapshots` in any other
   project that Maven knows. Skipped projects are not checked, and nothing is checked if no project
   would publish or make a dry run. If one would, however, all projects in which the goal runs need
   the same version of the plugin, also the skipped ones.

### `endpoint` and `audience`

`endpoint` is the base address of the installation, such as `https://pia.example.org`. It may have a
path, if the installation is served below one. A slash at the end is ignored. The plugin adds the
path of the service. It refuses:

- an address without `https://`, except `http://` with a loopback address and `allowHttpOnLoopback`;
- a user name, a password, a query or a fragment in the address. A user name or a password is not
  repeated in the message;
- an address without a usable host name, such as `https:/pia.example.org` or a name with an
  underscore, and a port outside of 1 to 65535. An international name has to be written in its ASCII
  form;
- an address that already contains `/v1/upload/sbom`. The message shows the address to use.

`audience` is the exact text that the installation expects. If neither a POM nor `PIA_AUDIENCE` sets
it, the audience is the host of `endpoint`, in lower case, without the port, the path and a dot at
the end. The overview then names "host of the endpoint" as its origin. An address that cannot be
used supplies no audience, and its problem is the only one that is reported. An `audience` in a POM
that is empty or uses an undefined property is a problem, and the host does not replace it. The
plugin warns if the audience names another host than `endpoint`, see
[identity-token.md](identity-token.md).

A project needs an address only if it selects an SBOM. If no project of the build selects one, the
publication fails anyway. Its message then also names an address that is missing in a project that
would publish or make a dry run.

### `enabled`

In a build, the SBOMs that a project selects are published only if this option is `true` for this
project. In a module, `false` does not hold back an SBOM that the root project selects. `skip` does.
The option has no property for the command line, because a build must not publish without a decision
in a POM. A POM can use a profile, or a property of its own with another prefix than `pia.`. If the
command line names the goal, also next to a build as in `mvn verify pia:publish-sbom`, this is a
direct call. It needs no activation, but a POM has to configure the plugin: the project's own POM, a
parent POM or an active profile, in `plugins` or in `pluginManagement`. In a build with several
projects, one of them is enough. A module whose POMs do not name the plugin selects no SBOM itself.

### `skip` and `skipSnapshots`

`skip` comes before everything else. For a skipped project, the plugin does not look at its other
options and leaves out the SBOMs that belong to it, even if the root project selects them.
`maven.deploy.skip` and the skip options of other plugins have no effect on the publication. The
CycloneDX Maven plugin, however, writes no SBOM for a module with `maven.deploy.skip`, from its
version 2.7.11 on. A path to this SBOM then makes the publication fail, and a pattern does not find
it.

`skipSnapshots` leaves out every SBOM whose product version is a SNAPSHOT version. It counts if the
project that selects the SBOM or the one to which it belongs turns it on. The plugin checks these
SBOMs like the others.

For both options, a file that belongs to no project of the build counts for the project whose folder
contains it (FR-004).

### `dryRun`

A dry run makes every check of a publication and shows the same overview. It does not obtain a token
and does not contact PIA or a token service. It works without `enabled`, without a network and on
the computer of a developer. If one project in which the goal runs and which is not skipped turns it
on, nothing is sent in this build. In a build that enables only some of its projects, it shows only
the SBOMs that these select. After a direct call, `enabled` does not count, as in a publication.

### `sboms`

- `file` is relative to the folder of the project that selects the SBOM, also if a parent POM
  contains the entry. A value with `*` or `?` is a pattern in Maven's notation. `**` stands for any
  number of folders, also none. In every `file`, a backslash counts as a slash.
- A path or a pattern stands only in `<file>`, and each `<sbom>` has at most one. Text directly
  inside `<sboms>` or `<sbom>` is refused. If it stands next to another element, however, Maven
  drops it, and the plugin cannot notice the mistake.
- A pattern finds only files in the folder of the project and below. It does not follow links to
  folders. It leaves out the folders of version control systems and the backup files of editors.
- In a build with several modules, the list of the root project applies only if the build contains
  the root project. It can come from a parent POM. If this parent POM is itself a module of the
  build, its list also counts for this module, so an entry can select a file twice or find none.
  Such a project writes the list into the POM of its root project.
- A module selects only what is written in its own POM. Inside `<sboms>`, it ignores every `file`,
  name, version and flag that Maven hands down to it. The option `latest` itself is inherited, so
  that one setting is enough for a maintenance release (FR-008).
- `productName` and `productVersion` count only if the project's own POM or the command line sets
  them. An inherited value is ignored, and the plugin says so. If the project's own POM then sets
  the property `pia.productName` or `pia.productVersion`, this value counts, although Maven would
  prefer the inherited element. A value in `settings.xml` counts as inherited. If it hides such a
  property of the project's own POM, the publication fails, because Maven no longer tells the
  project's own value. The command line, or an element in the project's own POM, avoids this.
- The options `productName`, `productVersion` and `latest` of a project count only for the SBOMs
  that this project selects itself. If the root project selects the SBOM of a module, the values in
  the entry and the options of the root project count, not those of the module.
- An SBOM belongs to the module that selects it in its own POM, and otherwise to the project of the
  build whose build folder contains it. In a single-module project, a file that is given by its path
  always belongs to the project. The project to which an SBOM belongs supplies the default name and
  version, and its `skip` holds the SBOM back. If an SBOM belongs to no project, its name and its
  version have to be configured (FR-008).
- `pia.productName` and `pia.productVersion` on the command line apply to every SBOM of the build
  and come before the POM. If several SBOMs are selected, the plugin refuses each one that states
  another name or another version. For a single one, it shows both values (FR-016).

### `latest`

`false` asks PIA not to mark the SBOM as the latest version of the product, for example for a
maintenance release. PIA passes it on as a request. The service behind PIA reads it only when it
creates the version.

### `connectTimeoutSeconds` and `answerTimeoutSeconds`

Both are whole numbers greater than 0. They apply to each attempt to reach PIA and to each attempt
to reach the token service.

- The first limit covers everything until the connection is ready: the lookup of the name, the proxy
  and TLS.
- The second one covers the sending and the complete answer. PIA allows itself about one minute.

### `allowHttpOnLoopback`

Only for tests with a server on the same machine. The addresses `127.0.0.0/8`, `::1` and `localhost`
may then be used without encryption. It also applies to the token service of the CI platform. A
loopback address never uses a proxy.

## Environment variables

| Variable | Read when |
| --- | --- |
| `PIA_ENDPOINT` | No POM sets `endpoint` |
| `PIA_AUDIENCE` | No POM sets `audience` |
| `PIA_ID_TOKEN` | No `tokenSource` is set, and the CI platform offers no token request to the job |
| `ACTIONS_ID_TOKEN_REQUEST_URL`, `ACTIONS_ID_TOKEN_REQUEST_TOKEN` | Set by the platform for a token request, see [identity-token.md](identity-token.md) |

A variable that is set but empty counts as missing. The proxy comes from Maven's settings, not from
a variable.

## When something happens

| Situation | Behavior |
| --- | --- |
| Goal runs, project is skipped, not enabled or selects nothing | One line with the reason. The build goes on |
| Goal runs, project selects SBOMs | One line: they are published when the whole build has succeeded or, if the project asks for a dry run, only checked and shown |
| End of the build, at least one project would publish, and a project has failed or was not built | One line: nothing is published. The result of Maven does not change |
| End of the build, all projects have succeeded | Checks, overview, uploads, report |
| A check, a token or an upload fails, or an error occurs that nobody has foreseen | The build fails with one message |
| Dry run | Checks and overview only |

- The upload comes after all goals of a Maven run, whatever phase the goal is bound to. Only what
  another plugin or a Maven extension does by itself at the end of the session, such as a
  deployment, can still come after it and fail. A separate publication job avoids this.
- A build in which at least one project publishes, but nothing is selected, fails (FR-013, FR-014).
  A build in which every project is skipped or not enabled succeeds, and so does one in which every
  selected SBOM is left out.
- The local checks also stop a publication if a network trace of Java would print the token, or if
  Maven works offline and at least one SBOM is left to send. A dry run makes the first of these two
  checks as well.

## Examples

### A project that publishes in a separate job

The recommended setup. The build does not publish, because no execution is configured.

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

The job calls the goal with its complete coordinates, so that Maven does not have to choose a
version:

```console
mvn org.eclipse.csi:pia-maven-plugin:1.0.0:publish-sbom
```

The complete command also names the settings file of the job and a new local Maven repository, see
[publication-job.md](publication-job.md#rules-for-every-publication-job).

A dry run on the computer of a developer:

```console
mvn pia:publish-sbom -Dpia.dryRun=true
```

### A parent POM

One configuration serves the build and the direct call. The profile adds the plugin to a build only
if the variable `PUBLISH_SBOM` is `true`. All other builds do not even load it.

```xml
<build>
  <pluginManagement>
    <plugins>
      <plugin>
        <groupId>org.eclipse.csi</groupId>
        <artifactId>pia-maven-plugin</artifactId>
        <version>1.0.0</version>
        <configuration>
          <endpoint>https://pia.example.org</endpoint>
          <audience>pia.example.org</audience>
          <sboms>
            <sbom>
              <file>**/target/bom.json</file>
            </sbom>
          </sboms>
        </configuration>
      </plugin>
    </plugins>
  </pluginManagement>
</build>
<profiles>
  <profile>
    <id>publish-sbom</id>
    <activation>
      <property>
        <name>env.PUBLISH_SBOM</name>
        <value>true</value>
      </property>
    </activation>
    <build>
      <plugins>
        <plugin>
          <groupId>org.eclipse.csi</groupId>
          <artifactId>pia-maven-plugin</artifactId>
          <configuration>
            <enabled>true</enabled>
          </configuration>
          <executions>
            <execution>
              <goals>
                <goal>publish-sbom</goal>
              </goals>
            </execution>
          </executions>
        </plugin>
      </plugins>
    </build>
  </profile>
</profiles>
```

### Other names in a project with several modules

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
