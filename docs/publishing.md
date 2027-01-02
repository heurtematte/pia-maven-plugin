# Publishing SBOMs

This page explains how a project publishes its SBOMs. Every option is described in
[options.md](options.md).

The plugin publishes SBOMs that already exist. Another plugin has to create them before, for example
the CycloneDX Maven plugin, see [create-sbom.md](create-sbom.md).

## Two ways to publish

| Way | When to use it |
| --- | --- |
| [Direct call](#direct-call) in a job of its own | Recommended. No other code of the build runs in the job that can get an identity token |
| [Part of a build](#part-of-a-build) | If the project has only one job |

Both need the address of the PIA installation in a POM, and its audience if it is another text than
the host of the address. This can be the POM of the project or a parent POM, also in
`<pluginManagement>`.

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

The audience can be left out if it is the host of the address, see
[options.md](options.md#endpoint-and-audience).

This configuration alone never publishes anything in a build.

### Direct call

There is a complete publication job for [GitHub Actions](github-actions.md),
[GitLab CI](gitlab-ci.md), [Jenkins](jenkins.md) and [any other platform](other-platforms.md). The
page [security.md](security.md) says who can reach the identity token in each case.

The job names the goal on the command line, with the version of the plugin:

```console
mvn org.eclipse.csi:pia-maven-plugin:1.0.0:publish-sbom
```

The SBOMs have to be in the build folders already. A direct call needs no `<enabled>`. It fails if
no POM of the build configures the plugin. The complete POM of such a project is
[examples/project-pom.xml](examples/project-pom.xml).

### Part of a build

Two things are necessary: an `<execution>` that adds the goal to the build, and the option
`enabled`.

```xml
<configuration>
  <endpoint>https://pia.example.org</endpoint>
  <audience>pia.example.org</audience>
  <enabled>true</enabled>
</configuration>
<executions>
  <execution>
    <goals>
      <goal>publish-sbom</goal>
    </goals>
  </execution>
</executions>
```

The goal belongs to the phase `deploy`. The option `maven.deploy.skip` of the Maven Deploy Plugin
does not concern it, but the CycloneDX Maven plugin may then write no SBOM.

A local build with `mvn verify` or `mvn install` does not reach the phase `deploy` and publishes
nothing.

If your CI job ends in an earlier phase such as `verify`, there are two ways. The first one is to
call the goal next to the build. This needs no `<execution>` and no `enabled`:

```console
mvn verify pia:publish-sbom
```

The second one is to bind the goal to this phase with `<phase>verify</phase>`. The local builds of
all developers then reach the goal too. Without an identity token, each of these builds would fail.
Enable the publication only in a profile that the CI job activates:

```xml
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
            <phase>verify</phase>
            <goals>
              <goal>publish-sbom</goal>
            </goals>
          </execution>
        </executions>
      </plugin>
    </plugins>
  </build>
</profile>
```

The job then sets the environment variable `PUBLISH_SBOM` to `true`. With every other value, Maven
does not even load the plugin.

## Try it without publishing

A dry run makes every check that a publication makes before it obtains a token, and shows what a
publication would send. It sends nothing, needs no token and no network, and works on your own
computer. The project does not need `enabled` for it:

```console
mvn org.eclipse.csi:pia-maven-plugin:1.0.0:publish-sbom -Dpia.dryRun=true
```

The SBOMs have to exist, so build the project first. A dry run helps

- before you change the CI job, because each mistake would otherwise cost a run of the job,
- after a change of the selected SBOMs, of a name or of a parent POM,
- before you [publish again](#publish-again), to compare the SHA-256 of the file.

For each SBOM, the log shows the file with its SHA-256, the product name, the product version, and
whether PIA is asked to mark it as the latest version. Compare each product name with the products
that are registered for your project in PIA. PIA accepts only names that match exactly. If you
cannot see the list, send the names to the administrators of PIA.

An SBOM that a publication would leave out, for example because its version is a SNAPSHOT version,
is checked and shown too, together with the reason. For a skipped project, the log shows only the
path.

A dry run cannot find out

- whether PIA accepts the identity of the CI job,
- whether the products are registered,
- whether PIA can be reached,
- whether the CI job gets a token at all.

## When the plugin publishes

The goal itself sends nothing. It only says what will happen at the end of the build. The plugin
publishes once for the whole build, after the last goal of the last project.

It publishes only if every project of the build has succeeded. If a module fails or is not built,
the plugin sends nothing, also with `--fail-at-end` or `--fail-never`. One line in the log says so.

Before it sends the first SBOM, the plugin checks the complete configuration and all SBOMs. If it
finds a problem in one of them, it sends none.

### If something fails after the publication

An SBOM that PIA has accepted stays there, even if the build fails afterwards. In a build, the
publication comes after all goals of the Maven run. Only what another plugin or a Maven extension
does by itself at the end of the session can still come later and fail, for example a deployment. A
[direct call](#direct-call) in a job of its own avoids this. The CI platform starts this job only
after the build job has succeeded.

### If the publication fails

The build fails, although the artifacts of the project may have been deployed already. The page
[troubleshooting.md](troubleshooting.md) explains the messages. Correct the reason and then
[publish the same file again](#publish-again).

## Publish again

Publish only the file of the release again, never a new one. Another file under the same name and
version may replace the SBOM of the release, and PIA gives no warning. A new build creates another
file even from the same commit, because an SBOM usually contains the time of its creation or a
number of its own.

1. **Take the file that the build of the release has created.** The build job of the documented
   examples hands it over, so it is enough to start only the publication job again. If the platform
   does not keep the file any more, take it from the deployed artifacts, if the project deploys it.
2. **Make sure that it is the same file.** Compare its SHA-256 with the one in the log of the first
   publication. The plugin shows it for each file, and a dry run shows it without sending anything:

   ```console
   mvn org.eclipse.csi:pia-maven-plugin:1.0.0:publish-sbom -Dpia.dryRun=true
   ```

3. **Publish it** with a [direct call](#direct-call).

### If the result is unknown

The result `unknown` means that PIA may have stored the SBOM, and may not. The plugin has sent it,
but has received no answer that says which of the two is true. It never sends it again by itself.

Ask the administrators of PIA whether the SBOM has been stored. Give them the request ID if the log
shows one. If it has not been stored, or if nobody can tell, publish the same file again. In the
worst case, PIA has it twice.

### If only some SBOMs were accepted

The plugin stops at the first SBOM that PIA does not accept. The end of the log shows the result of
each one. A new run sends all of them again, also the accepted ones. With the same files, this
changes nothing in the content, but PIA may store them twice.

## Choose the files

Without the option [`sboms`](options.md#sboms), the plugin publishes `bom.json` from the build
folder of the project. This default exists only in a project without modules. A project with several
modules has to select its SBOMs, see [multi-module.md](multi-module.md). For other files, list their
paths:

```xml
<sboms>
  <sbom>
    <file>target/server-bom.json</file>
    <productName>my-server</productName>
  </sbom>
  <sbom>
    <file>target/client-bom.json</file>
    <productName>my-client</productName>
  </sbom>
</sboms>
```

The plugin sends the files in this order, one after the other. If PIA does not accept one of them,
the plugin stops and does not send the next ones. The log shows the result of each SBOM.

A path begins in the folder of the project and can lead out of it. Backslashes work too. Each file
and each combination of name and version can occur only once.

The plugin supports CycloneDX JSON in the versions 1.4, 1.5, 1.6 and 1.7. It also sends a file with
another version and shows this version in the log. The service behind PIA decides which versions it
accepts. The plugin never changes a file.

## Names and versions

PIA stores an SBOM under a product name and a version. The name has to be the one that is registered
in PIA for your project. By default, the plugin uses the artifactId and the version of the project.

The plugin compares both with what the SBOM says about itself:

| In the SBOM | You have configured the value | You rely on the default |
| --- | --- | --- |
| The same value | It is published | It is published |
| Another value | It is published, and the log shows both values | The publication fails |
| No value | It is published | The publication fails |

If the names differ, set the registered one:

```xml
<productName>my-product</productName>
```

If the versions differ, the SBOM is probably not the one of this build. The usual reason in a
separate job is a version that only the build job got, for example with `-Drevision=2.1.0`. Give
the publication job the same option.

On the command line, `-Dpia.productName` and `-Dpia.productVersion` apply to every selected SBOM. If
the plugin has selected several, each of them has to state this value itself.

### Each name only once in your project

Each product name has to be unique among all repositories that publish for your project in PIA. PIA
stores an SBOM under the project, the name and the version. It knows neither the repository nor the
groupId.

If two repositories publish a module `api` in the version 1.0.0, PIA accepts both, and the second
SBOM replaces the first one. Nobody gets a warning. The plugin cannot notice it, because each build
sees only its own repository. To help you find such a case, the log shows the groupId behind each
name that comes from an artifactId.

Choose another name in one of the repositories, and have it registered in PIA. Then set it where the
SBOM is selected:

```xml
<sboms>
  <sbom>
    <file>api/target/bom.json</file>
    <productName>my-tools-api</productName>
  </sbom>
</sboms>
```

## Maintenance releases

PIA treats every upload as the latest version of the product. If you release 1.0.1 after 2.0.0, turn
this off for the release:

```console
mvn deploy -Dpia.latest=false
```

Do not forget it. Publishing again cannot correct a wrong latest mark, because the service behind
PIA may look at the option only when it creates the version. For the same reason, the plugin shows
the option as a request. It cannot know what the service has done with it.

If you have published 1.0.1 with a wrong mark, ask the administrators of PIA to correct it.

## Staged releases

Some projects first upload a release to a staging repository, check it there, and make it public
later. If you give up such an attempt, its SBOM must not stay in PIA. So publish the SBOM only when
the release has become public.

**The normal publication job must not run for the release.** It would publish the SBOM during the
staging, and this SBOM would stay in PIA as the latest version.

- Remove the tags from its trigger, on GitHub Actions the line `tags: ["v*"]`.
- It must not run for a commit with the version of the release either. A branch that contains this
  commit can keep the job if you push the commit only together with the next one, which has a
  SNAPSHOT version again.

When the release has become public, start another workflow for its tag:
[examples/staged-release.yml](examples/staged-release.yml) for GitHub Actions. It has two jobs:

1. The first one cannot get an identity token. It copies the SBOM of each module from the repository
   in which the release is public. If one is missing, the workflow stops.
2. The second one publishes these files, like the normal publication job.

To set it up:

1. Let your release upload the SBOMs together with the artifacts. The CycloneDX Maven plugin adds
   them by default, as files with the ending `-cyclonedx.json`.
2. Copy the workflow into `.github/workflows/`. Replace `org.example` with your groupId, and list
   the artifactId and the folder of each module that publishes an SBOM.
3. Copy [examples/staged-settings.xml](examples/staged-settings.xml) into the `.mvn` folder of your
   project, next to `publish-settings.xml`.
4. Commit all of this before the release, because the workflow uses the files of the tag.

The first job is made this way for four reasons. Keep them in mind if you write it for another
platform:

- **It copies into a new folder.** In an existing `target` folder, Maven can keep an older file,
  even that of an attempt that was given up.
- **It calls Maven once for each module.** One call for all modules copies only one SBOM and still
  ends with success.
- **It does not call Maven in the checkout.** Maven would also ask the repositories that your POM
  and its parent POMs name. One of them can still offer the SBOM of an attempt that was given up.
- **It never names the address of a staging repository**, because one address can serve the files of
  several attempts.

If the release becomes public in another repository than Maven Central, change only
`staged-settings.xml`: leave this repository out of the mirror, such as `*,!releases`, and name it
in a profile that stands in `<activeProfiles>`. Do not use the settings from
[examples/company/](examples/company/) here. Their filter has no effect in this job, because Maven
starts in another folder.

## Leave something out

| Option | What is left out |
| --- | --- |
| [`skip`](options.md#skip) | A project with its SBOMs |
| [`skipSnapshots`](options.md#skipsnapshots) | Every SBOM with a SNAPSHOT version |

With `skipSnapshots`, a job that builds every commit publishes only the releases:

```xml
<skipSnapshots>true</skipSnapshots>
```

The version under which the SBOM would be published counts. The plugin still checks an SBOM that it
leaves out. If it states another version than the project, the publication fails, so the SBOM of a
release does not get lost because the project of the job still has a SNAPSHOT version.

`-Dpia.skip=true` on the command line leaves out the whole build, whatever the POMs say. To leave
out one module, set the option in the POM of this module:

```xml
<configuration>
  <skip>true</skip>
</configuration>
```

`<enabled>false</enabled>` in a module is not enough if the root project selects the SBOM of this
module. The option `enabled` only says whether the project's own selection is published.
