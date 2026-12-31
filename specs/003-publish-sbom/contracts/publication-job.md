# Contract: Documented Publication Jobs

**Plan**: [../plan.md](../plan.md) | **Token**: [identity-token.md](identity-token.md)

The documentation contains complete examples of a publication. They are part of the product, because
most projects will copy them, and many failure cases of the red teams concern them. This file says
which examples exist, what each of them has to do and how it is tested. The examples themselves are
written with the documentation, not in this plan.

## The files

The examples are real files in `docs/examples/`. The pages of the documentation explain them and
link to them, but do not repeat them, so the two cannot differ.

| File | Content |
| --- | --- |
| `github-actions.yml` | Build job and publication job for GitHub Actions |
| `gitlab-ci.yml` | The same for GitLab CI |
| `Jenkinsfile` | The same for Jenkins |
| `other-platform.sh` | The commands of the publication job for a platform that the plugin does not know, to be copied into its configuration |
| `project-pom.xml` | A project that configures the plugin itself |
| `parent-pom.xml` | A parent POM with the complete configuration and the profile `publish-sbom` |
| `publish/pom.xml` | The small dedicated POM without a parent (001, FR-019) |
| `publish/.mvn/publish-settings.xml` | The Maven settings of the publication job. All downloads come from Maven Central (J12). A project that publishes with its own POM copies this file into its own `.mvn` folder |
| `company/publish-settings.xml`, `company/groupId-company.txt` | The settings for a project whose parent POM or extension lies in a repository of its own, and the groups that may come from there |
| `github-packages/publish-settings.xml`, `github-packages/groupId-github.txt`, `github-packages/checksums.sha1` | The settings for a version of the plugin from GitHub Packages, the only group that may come from there, and the checksums of all files that Maven loads in this job. This list also contains one wrong checksum for a [check](#the-list-of-checksums) |
| `staged-release.yml`, `staged-settings.xml` | The two later jobs that publish the SBOMs of a staged release, and the Maven settings of the first one |
| `end-to-end.yml` | The optional test against a test PIA (FR-032), with an audience of its own |

All names in them are invented (FR-045): `my-product`, `org.example`, `https://pia.example.org`. The
checksums are invented too, because the files of a version do not exist yet when its examples are
written.

## Rules for every publication job

| Rule | Reason |
| --- | --- |
| **J1** The job starts only after the build job has succeeded. It runs on a machine or in a container in which no code of a build has run, and no build has access to its home folder | 001, FR-018. A home folder that both jobs share is enough for an attack, also if it is mounted into a new container: Maven 3.10 loads `~/.m2/extensions.xml`, and the start script of Maven runs `~/.mavenrc` |
| **J2** The platform checks out the commit that was reviewed. The job adds no Git credentials of its own, and stores none in the checkout | The POM and the `.mvn` folder come from the repository, never from the build job |
| **J3** The checkout and the folder with the files of the build job lie next to each other, and neither contains the other. No folder above the checkout receives files of the build job. The job copies only the SBOMs into the checkout: regular files with the name `bom.json` that lie directly in a folder `target`. Each one keeps its path, such as `core/target/bom.json`. The job starts Maven in the folder of the checkout that contains the POM, never in a folder above it with `--file`. For the dedicated POM, this is `publish/`. This folder always has a `.mvn` folder, because the settings file of J12 lies there | FR-033. Another file, such as `.mvn/maven.config`, could run code that can read the token. Maven takes the first `.mvn` folder that it finds in the folder in which it is started or above it, also one that the build job has left there. With `--file=publish/pom.xml`, it took the one of the repository (001-FC-07) |
| **J4** It runs no `git` command in the folder with the unpacked files | A `.git/config` in it can start a program |
| **J5** It uses a new, empty local Maven repository, and names it on the command line (`-Dmaven.repo.local`). It neither restores nor saves a cache | The JAR of the plugin could have been replaced. A variable such as `MAVEN_OPTS` can name another local repository, but the command line wins |
| **J6** It takes over no variable from the build job | One variable is enough to run other code next to the token, for example `MAVEN_OPTS`, `MAVEN_ARGS`, `MAVEN_DEBUG_OPTS`, `JAVA_TOOL_OPTIONS`, `JDK_JAVA_OPTIONS` or `MAVEN_BASEDIR`. No option of the command protects against them: `--settings` in `MAVEN_ARGS`, for example, wins over the one of J12 |
| **J7** It calls only the goal `publish-sbom`, with complete coordinates and a fixed version | 001, SC-004. Without a version, Maven could take a newer one that nobody has checked |
| **J8** It runs for the main branch, the release branches and the tags that the repository protects, and never for a pull request. With the dedicated POM, it runs only for such a tag | 001, FR-018. The dedicated POM takes the version from the name of the tag |
| **J9** Only this job can obtain an identity token, and the token is supplied as late as possible | 001, FR-018 |
| **J10** Every step that is not a plain command is pinned: an action to a commit, a container image to its digest. The job has a time limit | The step runs next to the token |
| **J11** If one of several files cannot be copied, the job stops, and nothing is published. The copy command with `find` therefore ends with `{} +`, and every command stands on a line of its own | FC-44. With `\;` at its end, `find` succeeds although a copy has failed. The shell does not stop at a failure in the middle of a chain with `&&` |
| **J12** It gives Maven a settings file from the reviewed commit, in place of the settings of the user (`--settings`) and of the Maven installation (`--global-settings`). This file names the only repositories that Maven may ask, see [below](#where-maven-downloads-from) | Maven also asks the repositories that a POM or a parent POM names, and asks them first. One of them could supply another plugin under the same coordinates. A mirror for the ID `central` in the settings of the installation would win over the one in the file |

The call of Maven is the same on every platform. `$work` is a new folder outside of the checkout:

```shell
mvn --batch-mode \
  --settings .mvn/publish-settings.xml --global-settings .mvn/publish-settings.xml \
  "-Dmaven.repo.local=$work/repository" \
  org.eclipse.csi:pia-maven-plugin:1.0.0:publish-sbom
```

The dedicated POM also needs `-Dpia.productVersion`, and a platform that the plugin does not know
`-Dpia.tokenSource`.

The commands for J3, J5, J11 and J12 stand in the CI configuration. The publication itself is this
one call and needs no script (Principle II, SC-006, and entry 6 under "Complexity Tracking" in the
[plan](../plan.md#complexity-tracking)). The commands work with GNU tools and with BusyBox.

Next to the examples, the documentation says that the Maven extensions of the project and of its
parents, and the libraries that a POM adds to this plugin, still run in this job and can take the
token (AR-001 of 001), and links to the dedicated POM.

## Where Maven downloads from

Complete coordinates and a new local repository do not decide which file Maven takes. The settings
file of J12 does. It has the name `publish-settings.xml` and lies in the `.mvn` folder next to the
POM with which Maven starts. If it is missing, Maven stops. It is not called `settings.xml`, because
Maven 4 reads `.mvn/settings.xml` in every build, and the build job keeps its own settings. Usually,
it contains only this:

```xml
<settings>
  <mirrors>
    <mirror>
      <id>maven-central-only</id>
      <mirrorOf>*</mirrorOf>
      <url>https://repo.maven.apache.org/maven2</url>
    </mirror>
  </mirrors>
</settings>
```

If a file is not on Maven Central, or if Maven Central does not answer, the job stops. A project
adds only what its job needs:

| The job needs | What changes in the file |
| --- | --- |
| A mirror of Maven Central, because the job cannot reach Maven Central itself | The address in `<url>`, which begins with `https`. It names a repository that contains only files of Maven Central. One that combines several sources could supply another plugin under the same coordinates |
| A proxy | The file replaces the settings of the user and of the installation, so the proxy stands in it too. It never contains a password, but the name of a variable of the job, such as `${env.PROXY_PASSWORD}` |
| Another repository, here with the ID `company`, for the parent POM or an extension | The first choice is the [dedicated POM](#dedicated-pom), because it needs only Maven Central. Otherwise, an active profile names this repository, for an extension also under `pluginRepositories`, and the mirror leaves it out (`*,!company`). The address begins with `https`, because the file also replaces Maven's own block for plain HTTP. Maven's group filter limits the repository to the groups that the job needs from there. The file `.mvn/groupId-company.txt` names them, one in each line, and its last line is `!org.eclipse.csi` |
| A version of this plugin from GitHub Packages | An active profile names Maven Central before GitHub Packages, both under `pluginRepositories`, and the mirror leaves out the ID `github` (`*,!github`). GitHub Packages asks for a login even for a public package, so the file contains one with the variables `${env.GITHUB_ACTOR}` and `${env.GITHUB_TOKEN}`, never a value. The filter file `.mvn/groupId-github.txt` contains only `org.eclipse.csi`. Maven also compares every file that it loads with the list `.mvn/checksums.sha1` |
| Both | The mirror leaves out both (`*,!company,!github`). The job has both filter files and the list of checksums |
| An SBOM of a staged release that has become public in another repository than Maven Central | Nothing. Only the first job for a [staged release](#the-later-jobs-for-a-staged-release) asks this repository, and it has a settings file of its own |

On GitHub Actions, the two variables of the login come from the platform, see
[below](#github-actions). On every other platform, the job sets them itself: the name of an account
and a stored token that can only read packages.

Properties of the active profile switch the filter and the checksums on. The element
`<activeProfiles>` has to name this profile. If only an `<activation>` in the profile makes it
active, such as `activeByDefault` with Maven 3.9, Maven asks its repositories but ignores these
properties, without a warning. `${user.dir}` is the folder in which Maven was started. The
properties stand in the file, because Maven 3.9.0 does not replace such an expression on the command
line or in `.mvn/maven.config`:

| Property | Value | For |
| --- | --- | --- |
| `aether.remoteRepositoryFilter.groupId` | `true` | Filter |
| `aether.remoteRepositoryFilter.groupId.basedir` | `${user.dir}/.mvn` | Filter |
| `aether.artifactResolver.postProcessor.trustedChecksums` | `true` | Checksums |
| `aether.artifactResolver.postProcessor.trustedChecksums.failIfMissing` | `true` | Checksums |
| `aether.trustedChecksumsSource.summaryFile` | `true` | Checksums |
| `aether.trustedChecksumsSource.summaryFile.originAware` | `false` | Checksums |
| `aether.trustedChecksumsSource.summaryFile.basedir` | `${user.dir}/.mvn` | Checksums |

### The group filter

Maven gives no warning if the filter has no effect. This happens if its file is missing, if the ID
of the repository is not in the name of the file, if `<activeProfiles>` does not name the profile,
or if the folder is relative, because Maven then looks in its local repository, which is empty here.
Directly before it calls Maven, the job therefore prints every filter file with `cat`, and so stops
if one is missing. The ID has to be the same in the mirror, in the profile, in the name of the file
and in this command.

With Maven 3.10.3, a line also allows the subgroups of its group: `org.example` also allows
`org.example.tools`. The last line of `groupId-company.txt` therefore excludes the group of this
plugin.

### The list of checksums

An administrator can delete a version from GitHub Packages, and other files can then come under the
same number. With the list, Maven stops if a file differs from its line, and also if a line or the
complete list is missing. But Maven does not say so if it ignores the list. A maintainer of the
project writes the list once for each version of the plugin, and checks this before the plugin runs
for the first time:

1. They raise the version in the command of the job. Then they begin a new file
   `.mvn/checksums.sha1` with three lines. Two belong to the plugin, for its JAR and its POM. They
   come from the file that is attached to the immutable GitHub Release of exactly this version,
   never from the text of its page, because this text can still change. The third line comes from
   the example. It has a wrong checksum, 40 zeros, for the JAR of `maven-help-plugin`, which the job
   does not use.
2. They check that Maven uses the list. With the filter files in place, they call the command of the
   job, but with `org.apache.maven.plugins:maven-help-plugin:3.6.0:help` in place of the goal of the
   plugin, and add `-Daether.artifactResolver.postProcessor.trustedChecksums.failIfMissing=false`.
   Maven has to stop, and its message has to name the 40 zeros. Otherwise it does not use the list,
   and would run a replaced plugin without a warning. There are three usual reasons: Maven is older
   than 3.9.0, `<activeProfiles>` does not name the profile, or the list has another name or lies in
   another folder. They correct this before they go on.
3. They call the command itself, with the same option and with `-Dpia.skip=true`. Maven compares the
   two files before it runs the plugin. If one of them was replaced, Maven stops, and no code of the
   plugin has run. This only holds if the command and the two lines name the same version. With this
   option, Maven says nothing about a file without a line, and a replaced plugin would run.
4. Only if this call has succeeded, they repeat it with the same local Maven repository, and with
   `-Daether.artifactResolver.postProcessor.trustedChecksums.record=true` in place of the option of
   step 2. Maven then adds the other lines, and nothing is published. A replaced file would not stop
   this call, and Maven would write it down. The local repository of step 3 prevents this, because
   it contains the two files that Maven has compared.
5. They check that the two lines of the plugin are still the same, and that the list has no other
   line for the plugin. A line for a second version shows that step 3 has compared nothing. Then
   they commit the list together with the new version in the command.

The line with the zeros stays in the list, and the project repeats step 2 after each change of the
settings file.

Each line has the form that `sha1sum` prints: the checksum in lower case, two spaces and the path in
a Maven repository, such as `org/eclipse/csi/pia-maven-plugin/1.0.0/pia-maven-plugin-1.0.0.jar`.
With the dedicated POM, the other lines name only the plugin, its library and the POMs that these
two need. With the project's own POM, the list also names the parent POMs of the project, the POMs
that it imports and its extensions, and is renewed when they change. Maven 3.9.0 compares only
SHA-1. This is enough here, because an attacker would have to find another file with the checksum of
an existing one.

The list does not replace the filter. In the trials, GitHub Packages offered another extension under
the coordinates of one from `company`. Without the filter for GitHub Packages, Maven wrote this
extension down, and the job then ran it.

## Rules for each platform

### GitHub Actions

- `permissions: {}` for the workflow. The build job has `contents: read`, the publication job
  `contents: read` and `id-token: write`. For a version of the plugin from GitHub Packages, the
  publication job also has `packages: read`, and only the step that calls Maven gets the token of
  the job in `GITHUB_TOKEN`.
- `github-actions.yml` is started by a push to the main branch, to a release branch or of a tag. The
  two other workflows are started by hand (`workflow_dispatch`): `staged-release.yml` on the tag,
  when the release has become public, and `end-to-end.yml` (FR-032). `pull_request`,
  `pull_request_target` and `workflow_run` do not occur in any of them.
- The publication job has `needs` on the build job. Its only condition is `github.ref_protected`,
  because the environment compares names alone. With the dedicated POM, it also asks for
  `github.ref_type == 'tag'`. It has `cache-mode: none`, `timeout-minutes`, and a protected
  environment that accepts only the named branches and tags.
- `concurrency` for the complete workflow, with the name of the branch or tag and `queue: max`, so
  that the runs of one branch follow each other and none is cancelled.
- The build job stores only `**/target/bom.json`, and fails if there is no such file.
- `actions/checkout` with `persist-credentials: false`. `actions/setup-java` without `cache`.
  `actions/download-artifact` with a `path` below `runner.temp`, because it otherwise unpacks into
  the checkout. The local Maven repository lies below `runner.temp` too.
- No command contains an expression such as `${{ github.ref_name }}`, because its value would become
  a part of the script. The commands read the variables of the runner, such as `$GITHUB_REF_NAME`.
- `PIA_ENDPOINT` and `PIA_AUDIENCE`, if they are not in the POM, are variables of the protected
  environment. No build job can read or change them.
- GitHub Enterprise Server has no `cache-mode`, the artifact actions work there only in version 3,
  and `github.ref_protected` may not count rulesets, which protect the tags. The page says what to
  change for it.

### GitLab CI

- `id_tokens` with `PIA_ID_TOKEN` and its `aud` stand in the publication job, never under `default`.
- `rules` ask for `$CI_COMMIT_REF_PROTECTED == "true"` and for the default branch, a release branch
  or a tag. With the dedicated POM, only the rule for the tag remains.
- The rules leave out every pipeline with `$CI_PIPELINE_SOURCE == "pipeline"`. Code of the build job
  can start such a pipeline on a protected branch with its job token (`CI_JOB_TOKEN`). If the
  project allows pipeline variables, this code can also set `MAVEN_ARGS` for it, and even
  `CI_PIPELINE_SOURCE`, so that this rule has no effect. The value `no_one_allowed` for "Minimum
  role to use pipeline variables" prevents this, see
  [below](#what-the-documentation-says-next-to-the-examples). PIA refuses the identity token of such
  a pipeline, but the code could still read it.
- `needs` names only the build job, with `artifacts: false`. Otherwise, GitLab would unpack the
  files of the build job into the project folder, and would also hand over variables: any code of
  the build job can upload a report of the type `dotenv` with the job token, which GitLab gives to
  every job, also if the job does not declare such a report. These variables would replace those of
  the publication job ([research](../research.md), R24).
- The job fetches the files itself, with its own job token in the header `JOB-TOKEN`:
  1. It asks for the successful jobs of its own pipeline:
     `$CI_API_V4_URL/projects/$CI_PROJECT_ID/pipelines/$CI_PIPELINE_ID/jobs`, with
     `scope=success&per_page=100`. Without `per_page`, GitLab returns only the 20 newest jobs, and
     the build job is one of the oldest. By its source code, GitLab accepts the job token at this
     address only from version 18.3 on. On an older instance, the job of a private project stops
     here. The page names this version, and says that `artifacts: true` is no way around it, because
     the build job could then set variables.
  2. It looks for the build job by its name, and stops if there is not exactly one. It compares only
     the beginning of each entry, with the fields `id`, `status`, `stage` and `name` in this order,
     because a stage or a user can have the same name.
  3. It downloads the archive of this job by its number: `$CI_API_V4_URL/jobs/<number>/artifacts`.
  4. It unpacks the archive in a new folder outside of the project folder.
- The job stops if a request fails. It follows no redirect, because `curl --location` also sends the
  job token to the other address. No access token is stored. A download by the name of the branch is
  not possible here, because it gives the files of the last pipeline that has succeeded.
- The name of the build job has only letters, digits, `-` and `_`, because it stands in a search
  pattern. The build job has no `parallel`, because GitLab then adds a number to its name. If 100
  newer jobs of the pipeline have already succeeded, the build job is not in the answer, and the job
  stops.
- The job runs in the official image of Maven. This image has no `jq`, `unzip` or `python3`, so the
  commands use only `curl`, the tools of the system and `jar --extract` of the JDK. `tags` name
  runners that start a new container or a new machine for each job. Their setting `volumes` names
  neither the home folder nor `~/.m2`, because such a folder keeps the files of the build job (J1).
  The file of the job does not show this setting, so the page says it.
- `GIT_STRATEGY: clone`: GitLab makes a new checkout of the commit in the project folder. It uses
  the job token for this, which cannot be used after the job has ended (J2).
- `inherit` with `default: false` and `variables: false`. Otherwise, a global `before_script` of the
  pipeline would run next to the token, and a global `MAVEN_OPTS` could name another local
  repository. The job names its own image, tags and time limit.
- `cache: []` and `timeout: 10 minutes`, because the time limit of the job is also the lifetime of
  the token.
- `resource_group` and `environment` contain `$CI_COMMIT_REF_SLUG`, because GitLab allows only some
  characters in both names: a tag such as `v1.0.0+1` does not fit. The setting "Prevent outdated
  deployment jobs" is on. The runs of one branch then follow each other, and an older one fails if a
  newer one has already published. `resource_group` alone keeps no order. The setting does not
  settle every order either, because it counts the start of a job and not its commit.
- `PIA_ENDPOINT` and `PIA_AUDIENCE`, if they are not in the POM, are variables in the settings of
  the project. `inherit` does not remove them.

### Jenkins

- The credential is of the kind "OpenID Connect id token" and stands at the top level of the
  instance, with the audience of PIA. PIA refuses the token of a credential in a folder, because it
  has another issuer. The documentation says so.
- The lifetime of a token is a setting of the whole instance, one hour by default. The documentation
  asks the administrator to make it as short as the longest publication needs.
- The multibranch job discovers the main branch, the release branches and the tags. By default,
  Jenkins lists a new tag but does not build it. The documentation therefore says that somebody
  starts this build by hand, or that the job gets build strategies for the tags and for the
  branches. A strategy for the tags alone is not enough, because Jenkins then no longer builds the
  branches by itself. The job discovers no pull requests from the same repository, because these
  always run their own Jenkinsfile. If it discovers pull requests from forks, it trusts nobody.
- The publication stage has `beforeAgent true`, a condition on the branch or the tag, and an agent
  of its own that has not run a build. If this agent is a container, neither its home folder nor
  `~/.m2` is mounted from its host, although the documentation of Jenkins shows this as a way to
  save downloads (J1). With the dedicated POM, the condition is `buildingTag()`. Jenkins cannot tell
  whether a branch or a tag is protected, so the text asks to protect them in the repository (J8).
  The first step is `deleteDir()`, because an agent keeps its workspace.
- `disableConcurrentBuilds()`, so that the runs of one branch follow each other.
- `stash` in the build stage contains only the SBOMs. The publication stage checks out into a folder
  `checkout` and calls `unstash` in a folder `files` next to it, never in the workspace itself. The
  workspace lies above the checkout, so a `.mvn` folder in it could take effect.
- These two folders alone do not protect the checkout. Code of the build can take over the process
  of the agent on which it runs, and put links into the stash. By default, the agent of the
  publication stage then writes through these links, also into the checkout or the home folder. The
  documentation therefore asks the administrator to start this agent with
  `-Dhudson.FilePath.ALLOW_UNTAR_SYMLINK_RESOLUTION=false`. It also asks for Jenkins 2.568.2 (LTS),
  2.576 or newer, because a link could get around this setting before. `unstash` then refuses such a
  stash, and nothing is published ([research](../research.md), R24).
- `withCredentials` encloses only the call of Maven. The command stands in single quotes, so that
  the token does not reach the command line.
- `PIA_ENDPOINT` and `PIA_AUDIENCE`, if they are not in the POM, stand in the `environment` of the
  publication stage.
- Next to the example, the documentation says that every job of the instance, and everyone who can
  change or replay one, can publish for the project (AR-002 of 001).

### A platform that the plugin does not know

- All commands stand in one step, that is in one shell. The step begins with `set -eu`, because a
  shell otherwise goes on after a failed command (J11). It then creates a new folder outside of the
  checkout that only the user of the job can read (`mktemp -d`). This folder holds the file with the
  token and the local Maven repository.
- Before it writes the token, the step calls the shell command `trap` twice: once for the end of the
  script, to delete this folder, and once for the signals HUP, INT and TERM, to end the script. With
  a single `trap` for all of them, the folder is deleted, but the script goes on and could still
  publish. The plugin never deletes the file.
- No script can react when a job is killed. If the platform has a folder that it removes with the
  job, the variable `TMPDIR` names it, so that the new folder lies there.
- Directly before it calls Maven, the step obtains a token for the audience of PIA, with the
  shortest lifetime that the platform allows. It uses the command or the service of the platform,
  writes the token into the file and prints nothing. Maven gets `-Dpia.tokenSource=file:<path>`.
- If the platform cannot tell whether a branch is protected, the example names the branches, and the
  text asks to protect them in the repository.
- `PIA_ENDPOINT` and `PIA_AUDIENCE`, if they are not in the POM, are set in the configuration of the
  publication job, never by the build job.

## The POMs

### Parent POM

`parent-pom.xml` is the example in [maven-goal.md](maven-goal.md#a-parent-pom), complete with the
CycloneDX Maven plugin in a release profile. One configuration in `pluginManagement` serves a build
and a direct call. The profile is activated only by the value `true` of the variable. With any other
value, Maven does not load the plugin (FC-29).

### Dedicated POM

- It has no parent, names no extension and adds no library to this plugin.
- It lies in a folder of its own, `publish/`, with its own `.mvn` folder, and the job starts Maven
  there. Without this `.mvn` folder, or if Maven is started in the folder above with
  `--file=publish/pom.xml`, Maven loads the `.mvn/extensions.xml` of the repository.
- It selects the SBOMs by their paths, which begin with `../`, such as `../core/target/bom.json`. It
  configures the product name of each one, because the default would be the artifactId of this small
  project. If this name is not the one that the SBOM states, the plugin shows both and warns each
  time, because the SBOM does not state the artifactId of this small project either. This is
  expected here.
- The version comes with `-Dpia.productVersion`, and the plugin compares it with the SBOM. The job
  takes it from the name of the tag, without a prefix such as `v`. It never takes it from the SBOM
  itself, because the comparison would then always succeed. The name of a branch contains no
  version, so the job with this POM runs only for protected tags.

The documentation presents it as good practice, not as a requirement (001, FR-019).

## The later jobs for a staged release

The build of the release does not publish. Its tag usually exists before the release is public. A
project with staged releases therefore takes the tags out of the trigger or the condition of its
normal publication job. The same is true for a branch whose newest commit has the version of the
release, even if only for a moment. Such a branch can stay if the project pushes this commit only
together with the next one, which has a SNAPSHOT version again. When the release has become public,
two jobs run, one after the other:

1. The first job cannot obtain an identity token. It checks out the tag, on a clean machine and with
   an empty local Maven repository. It then changes into a new folder outside of the checkout. For
   each module, one call of `org.apache.maven.plugins:maven-dependency-plugin:<version>:copy` takes
   the SBOM (`<groupId>:<artifactId>:<version>:json:cyclonedx`) from the repository in which the
   release has become public, and puts it below this new folder, in the same subfolder as in the
   project, such as `core/target`. The second job keeps this path (J3). On the command line, this
   goal has no option for the name of the file, so the job then renames it to `bom.json`. If one
   copy fails, the job stops, and nothing is published.
2. The second job is a publication job with all the rules above. It takes over only these SBOMs and
   calls the goal `publish-sbom`.

The first job has a settings file of its own, `.mvn/staged-settings.xml` in the checkout. It names
this file twice as in J12, with its complete path. The file contains only the mirror for `*`. If the
release has become public in another repository than Maven Central, the mirror leaves out this one,
and an active profile names it. The job never uses the settings for `company`. This repository can
still offer the SBOM of an attempt that was given up, and the group filter has no effect here,
because Maven starts in another folder.

The contract excludes four mistakes. The first three were found in trials with the three pairs of
Maven and Java. The last one is in the documentation of Maven Central:

- *Copying into an existing `target` folder*: Maven 3.9.16 and 3.10.3 kept an older file there, even
  that of an attempt that was given up, unless `-Dmdep.overWriteReleases=true` was set. The folder
  of this job is new.
- *One call for all modules*: Maven runs this goal only once for a complete project, in the root
  project. A single call copied one SBOM and still ended with success.
- *A call in the checkout*: Maven then also asks the repositories that the POM and its parents name.
  In the trials, one of them supplied the SBOM of an attempt that was given up. The folder of this
  job has no POM.
- *The address of a staging repository*: it can serve the files of several attempts (FC-42), so it
  does not occur in the example.

## What the documentation says next to the examples

| Text | Cases and requirements |
| --- | --- |
| A merge to the protected main branch is enough to publish. PIA checks neither the branch nor the workflow, so everyone with write access to the repository can publish | 001, FR-019 |
| Publishing from the main build is possible, but exposes the token to all the code that the build runs | 001, FR-019 |
| A separate job protects the token, not the content of the SBOM. PIA accepts a token any number of times until it expires | 001, FR-019 |
| Any code in a job that can obtain a token can publish for the project. The plugin cannot prevent this, nor protect the token from somebody who can read the memory of the build | 001, FR-019; constitution, Principle VII |
| The publication job sets no option that writes the memory of Maven into a file, such as `-XX:+HeapDumpOnOutOfMemoryError`, because this file contains the token | 001, FR-019 |
| A token for PIA alone is recommended, because each service that receives a shared token could use it with the others | 001, edge case |
| Extensions run in the publication job, and so do the libraries that a POM or a parent POM adds to this plugin. How the dedicated POM avoids this | 001-FC-06, 001-FC-09, SEC-020a |
| What changes in the job with the dedicated POM: it runs only for a protected tag, Maven starts in the folder `publish/`, never above it with `--file=publish/pom.xml`, and gets `-Dpia.productVersion` from the name of the tag. The page of each platform shows these lines | 001-FC-07, SEC-021a |
| From where Maven downloads the plugin in this job, and what a project does whose parent POM or extension lies in another repository, with the command that prints the filter file directly before the call of Maven. After the first setup of the group filter, the project tests it once: with an empty filter file, the job has to fail | SEC-001a, SEC-001c |
| In a project with staged releases, the normal publication job runs neither for a tag nor for a commit with the version of the release. An SBOM that is published during the staging stays in PIA as the latest version | FR-033; Story 7, scenario 7 |
| The version of the plugin in the command wins over the one in a POM. A new parent POM does not change it, and Dependabot does not see it, so somebody has to raise it, above all after a security fix | SEC-020 |
| A version of the plugin on GitHub Packages can be replaced under its number. How the list of checksums is written and compared, how a project checks with `maven-help-plugin` that Maven uses it, before the plugin runs for the first time, and that each new version needs a new list. After the first setup, the project tests it once: without the list, the job has to fail | SEC-007b |
| On Jenkins, everyone who can change a job can publish, and a credential in a folder does not work | 001-FC-15, 001-FC-17 |
| On Jenkins, the multibranch job discovers no pull requests from the same repository. If it discovers those from forks, it trusts nobody | 001-FC-16 |
| On Jenkins, a new tag is not built by itself: somebody starts its build, or the job has build strategies for the tags and for the branches. Jenkins does not know which of them are protected, so the project protects them in the repository | 001, FR-018 |
| On Jenkins, the agent of the publication stage is started with the option against links in a stash, and Jenkins itself is new enough for it. Jenkins gives no warning if the option is missing, so the project looks once: the page "System Information" of this agent shows `hudson.FilePath.ALLOW_UNTAR_SYMLINK_RESOLUTION` with the value `false` | FC-25 |
| On GitLab CI, a file that the pipeline includes from another project can add a job that gets a token. Such a file is named by its full commit SHA, and a remote file with `integrity` | SEC-020 |
| On GitLab CI, a schedule or an access token with the scope `api` can start a pipeline on a protected branch, so whoever controls one can publish. An access token gets the smallest scope and the shortest life. The variables of such a pipeline replace those in the settings of the project, such as `PIA_ENDPOINT`, so they could send the token to another address. "Minimum role to use pipeline variables" is therefore `no_one_allowed`, unless the project needs such variables | SEC-020 |
| Two runs of one branch can end in another order than they have started. The next run then corrects an older SBOM. This also stands on the page for GitLab CI | SEC-021b |
| Maven is not called with `-q`, because this hides the address, the audience and every warning | SEC-022 |
| Every test server needs an audience of its own | 001-FC-10 |
| Two repositories of one project in PIA must not use the same product name, because the second SBOM replaces the first one without an error | FC-32 |
| Only the file of the release may be published again. Another file under the same name and version replaces it | FC-36 |
| Publishing again cannot correct a wrong latest mark | FC-38 |

## How the examples are tested

| Test | What it does | Cases |
| --- | --- | --- |
| Commands on hostile files (JUnit) | The test reads the commands from the examples themselves: from the YAML, and between the quotes of the `sh` steps in the `Jenkinsfile`. It runs those for J3 on a folder that also contains a changed POM, `.mvn`, `.git`, `mvnw`, a link with the name `bom.json` and a folder name with a line break. Only the SBOMs arrive, and the commands stop if one copy fails. The commands for GitLab CI also fetch and unpack the archive, from a small server that plays GitLab and, like GitLab, returns the newest jobs first and 20 at a time: with one build job, also if its stage and its user have the same name, with one that is older than 20 other jobs, with none, with two, with a download that fails, and with an archive whose links and names lead out of the new folder. Nothing but the SBOMs arrives outside of this folder | 001-FC-03, FC-25, FC-44, SEC-004b |
| Rules for the settings (JUnit) | Text rules for each example: J1, J2, J4 to J10 and J12, and the settings of its platform above. In the settings for GitHub Packages, Maven Central stands before GitHub Packages (FR-033). In `staged-release.yml`, no address of a staging repository occurs (FC-42). A setting that is not part of the file is checked as a text on the page. A wrong version of each example has to fail. There are two for GitLab CI, both in a pipeline with a global `before_script` and a global `MAVEN_OPTS`: one without `inherit`, and one without `artifacts: false`. If the POM of the plugin has a version without a pre-release part, the examples name this version, also in the paths of `checksums.sha1` | 001-FC-01, 001-FC-02, 001-FC-04, 001-FC-05, 001-FC-08, FC-42, SEC-003a, SEC-004a, SEC-020b, SEC-021b |
| Texts next to the examples (JUnit) | Each text of the table above exists on the page that shows the example | 001-FC-06, 001-FC-10, 001-FC-15, 001-FC-16, 001-FC-17, FC-32, FC-36, FC-38, SEC-020a, SEC-021b |
| Foreign code next to the token (JUnit) | The test lists the extensions that the POM of an example and its parent POMs declare, and the libraries that they add to this plugin. One case has a parent POM with an extension, another one with such a library. The test passes only if the page says that this code can take the token | 001-FC-09, SEC-020a |
| Token file (JUnit) | The commands of `other-platform.sh`, in a simple shell such as dash or BusyBox: with a Maven that fails, with a signal while Maven runs, and with a signal that only the shell receives while it obtains the token. No file remains, and Maven is not called after the signal. A version with a single `trap` for the end and the signals has to fail | SEC-010a |
| `zizmor` in the job `Workflow files` | Checks the examples for GitHub Actions like the workflows of the project | 001-FC-08 |
| Sample: dedicated POM | The repository has a `.mvn/extensions.xml` with an extension that would leave a trace. The trace is missing after the publication | 001-FC-07 |
| Sample: parent POM | The real `parent-pom.xml` with the variable `true`, `false`, `0`, `no` and without it | FC-29 |
| Sample: files of the build job | The commands and the folders of each example in a project with `project-pom.xml`, followed by the real goal. The `.mvn` folder of the project contains only the settings file. The files of the build job contain `.mvn/maven.config`, `.mvn/jvm.config` and `.mvn/extensions.xml`, which would leave a trace. The SBOMs arrive at the mock, and there is no trace | FC-25, SEC-002a |
| Sample: repository of a parent POM | A parent POM names a repository, also under the ID `central`, that offers another plugin under the same coordinates. The documented job runs the right plugin. It stops if Maven Central does not answer. If the parent POM itself lies in this repository, it is found, and the other plugin does not run. If the filter file is missing, the job stops before it calls Maven | SEC-001a, SEC-001b, SEC-001c |
| Sample: GitHub Packages | A folder stands in for GitHub Packages. It holds a copy of an extension that otherwise only the repository of the project has, and in a second case another JAR under the number of the plugin. Neither runs. In a third case, `checksums.sha1` names only an older version of the plugin: the job stops. In a fourth case, the check with `maven-help-plugin` stops and names the wrong checksum. It goes on if the list has another name | SEC-007a, SEC-007b |
| Sample: dedicated POM with another version | The SBOM states another version than the tag. With several SBOMs, nothing is sent. With a single one, both versions are shown | SEC-021a |
| Sample: staged twice | A repository offers the public attempt. The local Maven repository of the user still holds the abandoned one, and so does the repository of the parent POM. PIA receives the public file, also in a second run | FC-41, FC-43, SEC-001d |
| Sample: copy fails | The copy for the third module fails. The mock receives nothing | FC-44 |

The tests replace only what they have to: the address of PIA, the versions of the Maven plugins,
which come from the main POM, the checksums in `checksums.sha1`, and the repository. Each sample
that shows a protection also runs once without this protection. The trace or the other plugin then
has to appear, because a sample that can never fail proves nothing.

No test needs a CI platform. What only a real platform can show is listed in `docs/release.md`,
together with the manual checks of a release: that each example runs there, and that it publishes
nothing from another branch. For GitLab CI, this also includes a build job that uploads variables
without declaring them (SEC-004a), and for Jenkins, the option against links in a stash.
