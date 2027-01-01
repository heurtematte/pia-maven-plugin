# Options

This page is the reference of all options of the goal `pia:publish-sbom`. How to publish with them
is explained in [publishing.md](publishing.md). The command `mvn pia:help -Ddetail=true` shows the
same options in the terminal.

## Overview

An option is an element in the `<configuration>` of the plugin. Some options can also be set on the
command line.

| Option | On the command line | Default |
| --- | --- | --- |
| [`endpoint`](#endpoint-and-audience) | only in a POM | none, required |
| [`audience`](#endpoint-and-audience) | only in a POM | none. Without it, the host of `endpoint` is used |
| [`enabled`](#enabled) | only in a POM | `false` |
| [`skip`](#skip) | `-Dpia.skip` | `false` |
| [`skipSnapshots`](#skipsnapshots) | `-Dpia.skipSnapshots` | `false` |
| [`dryRun`](#dryrun) | `-Dpia.dryRun` | `false` |
| [`sboms`](#sboms) | only in a POM | none. In a project without modules: `bom.json` in the build folder |
| [`latest`](#latest) | `-Dpia.latest` | `true` |
| [`productName`](#productname-and-productversion) | `-Dpia.productName` | none. The artifactId is used |
| [`productVersion`](#productname-and-productversion) | `-Dpia.productVersion` | none. The version of the project is used |
| [`tokenSource`](#tokensource) | `-Dpia.tokenSource` | none. The plugin looks for the token itself |
| [`connectTimeoutSeconds`](#connecttimeoutseconds-and-answertimeoutseconds) | `-Dpia.connectTimeoutSeconds` | `10` |
| [`answerTimeoutSeconds`](#connecttimeoutseconds-and-answertimeoutseconds) | `-Dpia.answerTimeoutSeconds` | `120` |
| [`allowHttpOnLoopback`](#allowhttponloopback) | `-Dpia.allowHttpOnLoopback` | `false` |

These environment variables also have an effect. One that is set but empty counts as missing.

| Variable | Meaning |
| --- | --- |
| `PIA_ENDPOINT` | The address, if no POM sets `endpoint` |
| `PIA_AUDIENCE` | The audience, if no POM sets `audience`. An empty variable counts as not set |
| `PIA_ID_TOKEN` | The identity token, if `tokenSource` is not set and the CI platform offers no token request |
| `ACTIONS_ID_TOKEN_REQUEST_URL` | Set by the CI platform for a token request. Do not set it yourself |
| `ACTIONS_ID_TOKEN_REQUEST_TOKEN` | Set by the CI platform for a token request. Do not set it yourself |

A proxy comes from Maven's settings, not from an environment variable, see [A proxy](#a-proxy).

## Rules for all options

- **A mistake stops the publication.** The plugin checks everything before it obtains a token. It
  shows all problems in one message, each with its place and a correction.
- **An on/off option is `true` or `false`**, in exactly this spelling. Values such as `yes`, `1` or
  `TRUE` are refused.
- **An option that is present needs a value.** An empty element is refused, and so is a property
  that is not defined. The plugin does not fall back to an environment variable or to the default.
  If a parent POM sets the same option, however, Maven replaces an empty element by the inherited
  value.
- **An element in a POM comes before the command line.** To let the command line decide, set the
  option as a property, such as `<pia.latest>false</pia.latest>`, or not at all. Two groups are
  different:
  - `skip`, `skipSnapshots` and `dryRun` are on if the POM or the command line says `true`. If a
    profile in `settings.xml` sets one of these properties to `false` although a POM sets it too,
    the publication fails, because Maven then hides the value of the POM.
  - `productName` and `productVersion` on the command line come before the POM.
- **The project's own POM comes before its parent POM**, also if the parent POM sets the option
  inside an `<execution>`. For `enabled`, `skip`, `skipSnapshots` and `dryRun`, this is only so if
  the project's own value prevents a publication. A project that wants the opposite sets the option
  in an `<execution>` with the same ID.
- **An unknown name is refused**, so that a typing error such as `<skipp>` cannot publish anything.
  This applies to the elements of the configuration and to properties on the command line that begin
  with `pia.`.
- **The prefix `pia.` is reserved for the plugin.** Choose another one for a property of your own.
  `pia.enabled`, `pia.endpoint`, `pia.audience` and `pia.sboms` set nothing. On the command line,
  they are refused.
- **A mistake in one project stops the publication of the whole build**, even if this project is not
  enabled. Only skipped projects are not checked.

"Command line" means a `-D` property that Maven or its Java process gets. It can also stand in
`.mvn/maven.config` or in the environment variables `MAVEN_ARGS` and `MAVEN_OPTS`. If another plugin
starts a second Maven, as the Maven Release Plugin does, this one has a command line of its own:

```console
mvn release:perform -Darguments=-Dpia.skip=true
```

## The connection

### `endpoint` and `audience`

The address of the PIA installation, and the text that this installation expects as the audience of
an identity token. The administrators of the installation tell you both.

```xml
<endpoint>https://pia.example.org</endpoint>
<audience>pia.example.org</audience>
```

If neither a POM nor `PIA_AUDIENCE` sets the audience, the plugin uses the host of the address in
lower case, here `pia.example.org`. Leave it out if the installation expects exactly this text. The
plugin shows the audience and its origin before it obtains a token. If the CI platform or another
step creates the token, such as on GitLab CI and Jenkins, the audience also has to be set there.

The address begins with `https://` and can contain a path. It contains no user name, no password, no
query, and not the path of a service such as `/v1/upload/sbom`, because the plugin adds this path.

### `tokenSource`

Says where the identity token comes from. Most jobs do not need this option. Without it, the plugin
asks the CI platform for a token. If the platform offers none, it reads the environment variable
`PIA_ID_TOKEN`.

| Value | Meaning |
| --- | --- |
| `request` | The plugin asks the CI platform for a token |
| `env:NAME` | The token is in the environment variable `NAME` |
| `file:PATH` | The token is in this file. A relative path starts at the folder of the POM with which Maven was started |

```xml
<tokenSource>env:MY_ID_TOKEN</tokenSource>
```

Never write the token itself into a POM or on the command line. Maven could print it.

### `connectTimeoutSeconds` and `answerTimeoutSeconds`

Two limits in seconds, as whole numbers greater than 0. The first one applies until the connection
is ready. The second one applies to the sending and to the complete answer. Both apply to each
attempt to reach PIA or the token service of the CI platform.

```console
mvn deploy -Dpia.connectTimeoutSeconds=30 -Dpia.answerTimeoutSeconds=300
```

### `allowHttpOnLoopback`

Only for tests with a server on the same machine. The plugin then accepts an address such as
`http://localhost:8080` without encryption. For every other host, `https://` stays necessary.

```xml
<endpoint>http://localhost:8080</endpoint>
<allowHttpOnLoopback>true</allowHttpOnLoopback>
```

### A proxy

The plugin has no option for a proxy. Like Maven itself, it uses the one in Maven's `settings.xml`,
for PIA and for the token service of the CI platform:

```xml
<proxies>
  <proxy>
    <id>company</id>
    <protocol>https</protocol>
    <host>proxy.example.org</host>
    <port>3128</port>
    <username>ci</username>
    <password>${env.PROXY_PASSWORD}</password>
    <nonProxyHosts>localhost|*.internal.example.org</nonProxyHosts>
  </proxy>
</proxies>
```

- In a [publication job of its own](publishing.md#direct-call), the proxy stands in the settings
  file of this job, `.mvn/publish-settings.xml`, which replaces the settings of the user. A proxy in
  another file has no effect there.
- Never write the password itself into a file of the repository. The example takes it from a
  variable of the job.
- Leave out `<username>` and `<password>` if the proxy needs no login.
- Variables such as `HTTPS_PROXY` and Java properties such as `https.proxyHost` have no effect.
- An address on the same machine, such as `localhost`, never uses the proxy.
- The proxy sees the name of the server, but neither the token nor the SBOM, because the connection
  through it is encrypted. A proxy that opens encrypted connections is different: it sees both.
- SOCKS and a proxy that is itself reached with HTTPS are not supported.

If the proxy asks for a login, the plugin supports only the method Basic. It sends the password only
after the proxy has asked for it, and only if the proxy offers no safer method such as Digest or
NTLM next to it. Otherwise it stops and sends nothing.

#### Allow the method Basic

If the proxy offers a safer method too, you can allow Basic all the same. Set this Java property to
nothing, with no text behind the equals sign:

```console
mvn deploy -Djdk.http.auth.tunneling.disabledSchemes=
```

The password then travels to the proxy in readable form. Everyone who can listen between the job and
the proxy can read it, and with NTLM it is often the password of an account in the directory of the
company. Use a proxy that needs no login instead, or an account that can do nothing else.

The same property helps if the proxy refuses a login that is right. Another plugin of the same build
may have used the HTTP client of Java before, and Java then leaves out the login.

## Whether something is published

### `enabled`

A build publishes the SBOMs that a project selects only if this option is `true` for this project.
The command line cannot set it, because a build never publishes without a decision in a POM. A
direct call of the goal does not need the option.

```xml
<enabled>true</enabled>
```

### `skip`

Leaves out a project and every SBOM that belongs to it, even if the root project selects this SBOM.
The option comes before all others. The plugin does not look at the other options of a skipped
project.

```console
mvn deploy -Dpia.skip=true
```

The skip options of other plugins, such as `maven.deploy.skip`, have no effect on the publication. A
module that is not deployed can therefore still publish its SBOM. The CycloneDX Maven plugin,
however, writes no SBOM for a module with `maven.deploy.skip`, from its version 2.7.11 on. If the
configuration names this SBOM by its path, the publication then fails, because the file is missing.
A pattern does not find it.

### `skipSnapshots`

Leaves out every SBOM whose product version is a SNAPSHOT version. The plugin still checks it.

```xml
<skipSnapshots>true</skipSnapshots>
```

### `dryRun`

Makes all local checks and shows what a publication would send. It obtains no token and sends
nothing. It works without `enabled` and without a network.

```console
mvn pia:publish-sbom -Dpia.dryRun=true
```

- `true` on the command line always counts, also if the POM says `false`. If the POM says `true`,
  the command line cannot turn the dry run off.
- If one project of the build asks for a dry run and is not skipped, the whole build publishes
  nothing.
- If the goal is bound to a phase and only some projects are enabled, the dry run shows only what
  these projects select. If none is enabled, all projects take part, except the skipped ones.
- After a direct call, `enabled` does not count. All projects take part, except the skipped ones.
- A project with `skip` takes no part in a dry run either, and its SBOMs are left out.

The page [publishing.md](publishing.md#try-it-without-publishing) explains when a dry run helps and
what it cannot find.

## What is published

### `sboms`

The list of the SBOMs. Each `<sbom>` has one `<file>` and can have a `<productName>`, a
`<productVersion>` and a `<latest>` of its own. These come before the options of the same name.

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

- A path begins in the folder of the project that selects the SBOM.
- A value with `*` or `?` is a pattern. `**` stands for any number of folders, also none. The second
  entry above finds the SBOMs of all modules, but not that of the root project.
- A path or a pattern stands only in `<file>`. Text directly inside `<sboms>` or `<sbom>` is
  refused, and so are two `<file>` in one `<sbom>`.
- An option such as `<skip>` has no effect inside the list and is refused there.
- A module selects only what stands in its own POM. It ignores a list from its parent POM.
- A project with modules has no default. The page [multi-module.md](multi-module.md) explains how it
  selects its SBOMs.

A project without modules that does not set the option publishes the file `bom.json` in its build
folder. The CycloneDX Maven plugin writes its SBOM there.

### `productName` and `productVersion`

The name and the version under which PIA gets the SBOMs that this project selects. The defaults are
the artifactId and the version of the project to which an SBOM belongs. The name has to be
registered in PIA for your project.

```xml
<productName>my-product</productName>
<productVersion>1.1.0</productVersion>
```

The plugin ignores a name or a version from a parent POM and says so. Otherwise, all projects with
this parent would publish under the same name. A value in Maven's `settings.xml` counts as inherited
too.

### `latest`

Asks PIA to mark the SBOM as the latest version of the product. Use `false` for a maintenance
release of an older version.

```console
mvn deploy -Dpia.latest=false
```
