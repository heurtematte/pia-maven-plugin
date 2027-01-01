# Security of a publication

A CI job proves with an identity token for which project it publishes. PIA gives everyone who
presents this token the right to publish for the project. This page says which code can reach the
token, how to protect it, and what a publication does not prove. The page
[threat-model.md](threat-model.md) lists the threats, each with its protection and the test that
proves it.

## Who can reach the token

Any code in a job that can obtain a token can publish for the project. The plugin cannot prevent
this. It cannot protect the token either from somebody who can read the memory of the build.

| Where you publish | Who can reach the token |
| --- | --- |
| In a job of its own, with the [dedicated POM](#the-dedicated-pom) | Maven, this plugin, and the steps of the job |
| In a job of its own, with the POM of the project | The same, and also the Maven extensions and the libraries that your POM or a parent POM brings |
| In the main build | All the code that the build runs: every plugin, every test and every tool |

Publishing from the main build is possible, but exposes the token to all the code that the build
runs. We recommend a job of its own. There is a complete example for each platform:
[GitHub Actions](github-actions.md), [GitLab CI](gitlab-ci.md), [Jenkins](jenkins.md) and
[any other platform](other-platforms.md).

Such a job protects the token, not the content of the SBOM. The SBOM comes from the build, and code
of the build can change it.

### The dedicated POM

Two kinds of foreign code still run in the publication job if it uses the POM of your project:

- Maven extensions that your project declares, inherits from a parent POM or lists in
  `.mvn/extensions.xml`. A plugin that is marked as an extension belongs to them too, even if none
  of its goals is called.
- Libraries that your POM or a parent POM adds to this plugin as a `<dependency>`.

They can take the token. [examples/publish/pom.xml](examples/publish/pom.xml) is a small POM without
a parent, an extension or a library. It is good practice, but not a requirement. The page of each
platform shows what changes in the job.

## The three ways to get a token

The ways differ in how easily a token is disclosed by accident, from the least to the most exposed:

1. **Request**: the token exists only in the memory of the plugin. The credential for the request is
   in the environment of the job, however, and can obtain tokens for any audience.
2. **File**: only programs that know the path and may read the file see it.
3. **Variable**: every program that the job starts inherits it, and many tools print their
   environment.

None of them protects the token from other code in the same job. The page
[other-platforms.md](other-platforms.md#how-the-plugin-gets-the-token) says which way fits your
platform.

Use a token for PIA alone. If a token has several audiences, each service that receives it could use
it with the others. Every test server needs an audience of its own, see
[end-to-end-test.md](end-to-end-test.md).

PIA accepts a token any number of times until it expires. If a token was exposed, tell the
administrators of PIA, see [troubleshooting.md](troubleshooting.md#a-token-was-exposed).

## Where to set the environment variables

`PIA_ENDPOINT` and `PIA_AUDIENCE` decide to which server the token goes. Set them where no build job
can change them:

| Platform | Place |
| --- | --- |
| GitHub Actions | Variables of the protected environment of the publication job |
| GitLab CI | Variables in the settings of the project |
| Jenkins | `environment` of the publication stage |
| Any other platform | Configuration of the publication job |

A value in a POM is safe too, because the POM comes from the reviewed commit. The plugin shows the
address and the audience before it obtains a token.

The publication job takes over no variable from the build job. One variable such as `MAVEN_OPTS`,
`MAVEN_ARGS` or `JAVA_TOOL_OPTIONS` is enough to run other code next to the token.

## From where the job takes the plugin

A POM and its parent POMs can name repositories, and Maven asks them before Maven Central. One of
them could supply another plugin under the same name and version. The publication job therefore uses
its own settings,
[examples/publish/.mvn/publish-settings.xml](examples/publish/.mvn/publish-settings.xml). With them,
Maven downloads everything from Maven Central. If a file is not there, or if Maven Central does not
answer, the job stops.

The command names this file twice: in place of the settings of the user, and in place of those of
the Maven installation.

| The job needs | What to change in the file |
| --- | --- |
| A mirror of Maven Central, because it cannot reach Maven Central itself | The address in `<url>`, which begins with `https`. The mirror must contain only files of Maven Central. One that combines several sources could supply another plugin under the same name and version |
| A proxy | Add the [`<proxies>`](options.md#a-proxy) of your network, because the file replaces your other settings. Never write a password into it, but the name of a variable of the job, such as `${env.PROXY_PASSWORD}` |
| A parent POM or an extension from another repository | Use the [dedicated POM](#the-dedicated-pom), which needs only Maven Central. Otherwise [add this repository](#a-parent-pom-in-another-repository) |
| A version of this plugin that is only on GitHub Packages | [Add GitHub Packages](#a-version-of-the-plugin-from-github-packages) and a list of checksums |

The version of the plugin in the command wins over the one in a POM. A new parent POM does not
change it, and Dependabot does not see it. Somebody has to raise it, above all after a security fix.

### A parent POM in another repository

Every repository that the job asks could supply another plugin under the name and version of this
one. So limit the repository to the groups that the job needs from there. The two files in
[examples/company/](examples/company/) do this for a repository with the ID `company`:

1. Copy [publish-settings.xml](examples/company/publish-settings.xml) into the `.mvn` folder of your
   project, in place of the usual one, and set the address of the repository. It begins with
   `https`.
2. Copy [groupId-company.txt](examples/company/groupId-company.txt) into the same folder. It names
   one group in each line. Replace `org.example` with the group of your parent POM. Keep the last
   line, `!org.eclipse.csi`, because Maven 3.10 also allows the subgroups of each group.
3. Let the job print this file directly before it calls Maven:

   ```sh
   cat .mvn/groupId-company.txt
   ```

   Maven gives no warning if the file is missing, and would then ask the repository for everything.
   With this line, the job stops instead.
4. Test it once. Delete the content of `groupId-company.txt` in a branch, and run the commands of
   the job with it. **The job has to fail**, because Maven no longer finds the parent POM. If it
   does not fail, the filter has no effect.

If you choose another ID, change it everywhere: in the mirror, in both parts of the profile, in the
name of the file and in the command. The profile has to stand in `<activeProfiles>`. With an
`<activation>` alone, Maven would ask the repository, but ignore the filter.

### A version of the plugin from GitHub Packages

Maven Central is the recommended source. Nobody can change or remove a version there, and it needs
no login. A test version, such as `1.1.0-beta.1`, is only on GitHub Packages. An administrator can
delete a version there, and other files can then come under the same number. So the job compares
every file that Maven loads with a list of checksums, and stops if one differs or has no line.

Copy these three files from [examples/github-packages/](examples/github-packages/) into the `.mvn`
folder of your project:

- [publish-settings.xml](examples/github-packages/publish-settings.xml), in place of the usual one.
  Maven asks Maven Central first, and GitHub Packages only for this plugin.
- [groupId-github.txt](examples/github-packages/groupId-github.txt), which limits GitHub Packages to
  the group of this plugin.
- [checksums.sha1](examples/github-packages/checksums.sha1), the beginning of the list.

Then change the job:

1. Name the version in the command.
2. GitHub Packages asks for a login even for a public package. On GitHub Actions, add the right
   `packages: read` to the job, and `GITHUB_TOKEN: ${{ github.token }}` to the variables of the step
   that calls Maven, and of no other step. On another platform, set `GITHUB_ACTOR` to the name of an
   account and `GITHUB_TOKEN` to a token that can only read packages.
3. Let the job print the filter file directly before it calls Maven, so that it stops if the file is
   missing:

   ```sh
   cat .mvn/groupId-github.txt
   ```

#### Write the list of checksums

Write a new list for each version of the plugin, before this version runs for the first time. You
need Maven 3.9.0 or newer and the two variables of the login. Call the commands in the folder of
your project.

1. Open the GitHub Release of exactly this version. It has the label "Immutable". Download the file
   that is attached to it, such as `pia-maven-plugin-1.0.0.txt`. Do not take the checksums from the
   text of the page, which can still change. Replace the first two lines of `.mvn/checksums.sha1` with the two lines
   for the JAR and the POM of the plugin. Keep the third line, and delete all others. Its checksum
   is wrong on purpose.
2. Check that Maven uses the list:

   ```sh
   cat .mvn/groupId-github.txt
   mvn --batch-mode \
     --settings .mvn/publish-settings.xml --global-settings .mvn/publish-settings.xml \
     "-Dmaven.repo.local=$(mktemp -d)" \
     -Daether.artifactResolver.postProcessor.trustedChecksums.failIfMissing=false \
     org.apache.maven.plugins:maven-help-plugin:3.6.0:help
   ```

   **Maven has to stop, and its message has to name the 40 zeros.** Otherwise it does not use the
   list, and would run a replaced plugin without a warning. Then Maven is older than 3.9.0,
   `<activeProfiles>` does not name the profile, or the list has another name or lies in another
   folder. Correct this before you go on.
3. Let Maven compare the two files of the plugin, before any code of the plugin runs:

   ```sh
   repository=$(mktemp -d)
   mvn --batch-mode \
     --settings .mvn/publish-settings.xml --global-settings .mvn/publish-settings.xml \
     "-Dmaven.repo.local=$repository" -Dpia.skip=true \
     -Daether.artifactResolver.postProcessor.trustedChecksums.failIfMissing=false \
     org.eclipse.csi:pia-maven-plugin:1.0.0:publish-sbom
   ```

   The command and the first two lines of the list have to name the same version. With this option,
   Maven says nothing about a file without a line. **If Maven stops, do not go on.** Somebody may
   have replaced the plugin.
4. Only if this call has succeeded, let Maven add the other lines. Use the same folder
   `$repository`, because it contains the files that Maven has just compared:

   ```sh
   mvn --batch-mode \
     --settings .mvn/publish-settings.xml --global-settings .mvn/publish-settings.xml \
     "-Dmaven.repo.local=$repository" -Dpia.skip=true \
     -Daether.artifactResolver.postProcessor.trustedChecksums.record=true \
     org.eclipse.csi:pia-maven-plugin:1.0.0:publish-sbom
   ```
5. Check that the two lines of the plugin are still the same, and that the list has no other line
   for the plugin. A line for a second version shows that step 3 has compared nothing. Then commit
   the list together with the new version in the command.

Test the job once after the first setup: delete the list in a branch, and run the commands of the
job. **The job has to fail.** Repeat step 2 after each change of the settings file.

## A SNAPSHOT version for a trial

Each change of the plugin is stored on GitHub Packages as a SNAPSHOT version, such as
`1.0.0-SNAPSHOT`, as soon as its tests have passed. Use it to try out the newest state. **Do not use
it in a job that can get a real identity token.** It has no signature, and other files come under
the same number with the next change, so a list of checksums is not possible.

1. Add the repository to the POM of the project for the trial:

   ```xml
   <pluginRepositories>
     <pluginRepository>
       <id>pia-snapshots</id>
       <url>https://maven.pkg.github.com/heurtematte/pia-maven-plugin</url>
       <releases>
         <enabled>false</enabled>
       </releases>
       <snapshots>
         <enabled>true</enabled>
       </snapshots>
     </pluginRepository>
   </pluginRepositories>
   ```

2. GitHub Packages asks for a login even for a public package. Add it to your `settings.xml`, with
   the names of two variables in place of the values:

   ```xml
   <server>
     <id>pia-snapshots</id>
     <username>${env.GITHUB_ACTOR}</username>
     <password>${env.GITHUB_TOKEN}</password>
   </server>
   ```

   `GITHUB_ACTOR` is the name of your account, and `GITHUB_TOKEN` a token that can only read
   packages.
3. Try it without a token of PIA and without a connection to PIA. `-U` lets Maven look for a newer
   SNAPSHOT version:

   ```sh
   mvn -U org.eclipse.csi:pia-maven-plugin:1.0.0-SNAPSHOT:publish-sbom -Dpia.dryRun=true
   ```

## The signature of the plugin

The signature shows that a version comes from the release workflow of this project. Maven does not
check it. To check it yourself:

1. Download the JAR of the plugin and the file with the ending `.asc` next to it from the
   repository that you use.
2. Download the newest [KEYS](https://github.com/heurtematte/pia-maven-plugin/blob/main/KEYS) from
   the branch `main`, also for an older version. Only the newest one shows that a key was revoked.
3. Import it into a new, empty folder, and compare the fingerprint that the first command prints
   with the one on this page. Then check the signature:

   ```sh
   keys=$(mktemp -d)
   gpg --homedir "$keys" --show-keys --with-fingerprint KEYS
   gpg --homedir "$keys" --import KEYS
   gpg --homedir "$keys" --status-fd 1 --verify \
     pia-maven-plugin-1.0.0.jar.asc pia-maven-plugin-1.0.0.jar
   ```

   The signature is good only if a line begins with `[GNUPG:] GOODSIG`. The exit code is not enough:
   `gpg --verify` ends with 0 for a revoked or expired key too. Its line is then `REVKEYSIG` or
   `EXPKEYSIG`.

The fingerprint of the key: no version has been released yet, so there is no key. The file `KEYS`
and the fingerprint come with the first one.

The signature does not cover the libraries that the plugin needs. They come from other projects,
which sign them with keys of their own. It does not show either whether a version contains a
mistake.

## What "accepted" does not mean

- **Not processed yet.** PIA has passed the SBOM on to the service behind it, which processes it
  later.
- **Not attested.** PIA has checked who publishes. It has not checked whether the SBOM describes the
  product correctly.
- **Not final.** Another file under the same name and version may replace the SBOM. Publish only the
  file of the release again, never a new one.

A merge to the protected main branch is enough to publish. PIA checks neither the branch nor the
workflow, so everyone with write access to the repository can publish.

## Logs and dumps

The plugin never prints the token or the credential for a request, at any level of detail. It stops
before it obtains a token if a network trace of Java would print it. Other code does not do this:

- Do not use `-X` in a complete build that has a token. Other plugins then print every environment
  variable, also one with a token. In a publication job of its own, these plugins do not run, so
  `-X` is safe there.
- Do not write the token into the configuration. The option `tokenSource` takes the name of a
  variable, such as `env:MY_ID_TOKEN`, never `${env.MY_ID_TOKEN}`. Maven would print the token with
  `-X`.
- Do not call Maven with `-q`. This hides the address, the audience and every warning.
- Set no option that writes the memory of Maven into a file, such as
  `-XX:+HeapDumpOnOutOfMemoryError`. This file would contain the token.
