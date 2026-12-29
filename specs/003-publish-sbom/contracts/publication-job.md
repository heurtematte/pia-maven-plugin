# Contract: Documented Publication Jobs

**Plan**: [../plan.md](../plan.md) | **Token**: [identity-token.md](identity-token.md)

The documentation contains complete examples of a publication. They are part of the product, because
most projects will copy them, and most failure cases of the red teams concern them. This file says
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
| `other-platform.sh` | The commands of both jobs for a platform that the plugin does not know, to be copied into its configuration |
| `project-pom.xml` | A project that configures the plugin itself |
| `parent-pom.xml` | A parent POM with the complete configuration and the profile `publish-sbom` |
| `publish/pom.xml`, `publish/.mvn/README.md` | The small dedicated POM without a parent (001, FR-019) |
| `staged-release.yml` | The two later jobs that publish the SBOMs of a staged release |
| `settings-github-packages.xml` | Maven settings for a version of the plugin from GitHub Packages. They ask Maven Central first, so that GitHub Packages supplies only this plugin |
| `end-to-end.yml` | The optional test against a test PIA (FR-032), with an audience of its own |

All names in them are invented (FR-045): `my-product`, `org.example`, `https://pia.example.org`.

## Rules for every publication job

| Rule | Reason |
| --- | --- |
| **J1** The job starts only after the build job has succeeded. It runs on a machine or in a container in which no code of a build has run | 001, FR-018. A home folder that both jobs share is enough for an attack: Maven 3.10 loads `~/.m2/extensions.xml` |
| **J2** It checks out the commit that was reviewed, and keeps no Git credentials | The POM and the `.mvn` folder come from the repository, never from the build job |
| **J3** The files of the build job are unpacked in a folder outside of the checkout. From there, the job copies only regular files with the name `bom.json` that lie directly in a folder `target`, and keeps their folders | FR-033. Another file, such as `.mvn/maven.config`, could run code that can read the token |
| **J4** It runs no `git` command in the folder with the unpacked files | A `.git/config` in it can start a program |
| **J5** It uses a new, empty local Maven repository. It neither restores nor saves a cache | The JAR of the plugin could have been replaced |
| **J6** It takes over no variable from the build job | `MAVEN_ARGS`, `MAVEN_OPTS`, `JAVA_TOOL_OPTIONS` and, from Maven 3.10 on, `MAVEN_REPO_CENTRAL` change what Maven runs or where it downloads the plugin |
| **J7** It calls only the goal `publish-sbom`, with complete coordinates and a fixed version | 001, SC-004. Without a version, Maven could take a newer one that nobody has checked |
| **J8** It runs for the main branch, the release branches and the tags that the repository protects, and never for a pull request | 001, FR-018 |
| **J9** Only this job can obtain a token, and the token is supplied as late as possible | 001, FR-018 |
| **J10** Every step that is not a plain command is pinned: an action to a commit, a container image to its digest. The job has a time limit | The step runs next to the token |
| **J11** If one of several files cannot be copied, the job stops, and nothing is published | FC-44 |

J3 and J7 are a few commands in the CI configuration. The publication itself needs no script
(Principle II, SC-006). The commands work with GNU tools and with BusyBox.

Next to the examples, the documentation says that the Maven extensions of the project and of its
parents still run in this job and can take the token (AR-001 of 001), and links to the dedicated
POM.

## Rules for each platform

### GitHub Actions

- `permissions: {}` for the workflow. The build job has `contents: read`, the publication job
  `contents: read` and `id-token: write`.
- `github-actions.yml` is started by a push to the main branch, to a release branch or of a tag. The
  two other workflows are started by hand (`workflow_dispatch`): `staged-release.yml` on the tag,
  when the release has become public, and `end-to-end.yml` (FR-032). `pull_request`,
  `pull_request_target` and `workflow_run` do not occur in any of them.
- The publication job has `needs` on the build job. Its only condition is `github.ref_protected`,
  because the environment compares names alone. It has `cache-mode: none`, `timeout-minutes`, and a
  protected environment that accepts only the named branches and tags.
- `actions/checkout` with `persist-credentials: false`. `actions/setup-java` without `cache`.
  `actions/download-artifact` with a `path` below `runner.temp`, because it otherwise unpacks into
  the checkout.
- `PIA_ENDPOINT` and `PIA_AUDIENCE`, if they are not in the POM, are variables of the protected
  environment. No build job can read or change them.
- GitHub Enterprise Server has no `cache-mode`, the artifact actions work there only in version 3,
  and `github.ref_protected` may not count rulesets, which protect the tags. The page says what to
  change for it.

### GitLab CI

- `id_tokens` with `PIA_ID_TOKEN` and its `aud` stand in the publication job, never under `default`.
- `rules` ask for `$CI_COMMIT_REF_PROTECTED == "true"` and for the default branch, a release branch
  or a tag.
- `needs` names only the build job. This job has no report of the type `dotenv`, because its
  variables would replace those of the publication job.
- `GIT_STRATEGY: empty`: GitLab unpacks the files of the build job into the project folder, so this
  folder stays empty, and the job makes a checkout of its own in another folder.
- `cache: []`, a container for each job, and `timeout: 10 minutes`, because the time limit of the
  job is also the lifetime of the token.
- `PIA_ENDPOINT` and `PIA_AUDIENCE`, if they are not in the POM, are variables in the settings of
  the project. A variable in `.gitlab-ci.yml` would be weaker than one from a `dotenv` report.

### Jenkins

- The credential is of the kind "OpenID Connect id token" and stands at the top level of the
  instance, with the audience of PIA. PIA refuses the token of a credential in a folder, because it
  has another issuer. The documentation says so.
- The lifetime of a token is a setting of the whole instance, one hour by default. The documentation
  asks the administrator to make it as short as the longest publication needs.
- The multibranch job discovers the main branch, the release branches and the tags. It discovers no
  pull requests from the same repository, because these always run their own Jenkinsfile. If it
  discovers pull requests from forks, it trusts nobody.
- The publication stage has `beforeAgent true`, a condition on the branch or the tag, and an agent
  of its own that has not run a build.
- `stash` in the build stage contains only the SBOMs. `unstash` runs in a folder outside of the
  checkout.
- `withCredentials` encloses only the call of Maven. The command stands in single quotes, so that
  the token does not reach the command line.
- `PIA_ENDPOINT` and `PIA_AUDIENCE`, if they are not in the POM, stand in the `environment` of the
  publication stage.
- Next to the example, the documentation says that every job of the instance, and everyone who can
  change or replay one, can publish for the project (AR-002 of 001).

### A platform that the plugin does not know

- A step of the job obtains a token for the audience of PIA, with the shortest lifetime that the
  platform allows, directly before Maven is called. It uses the command or the service of the
  platform.
- It writes the token to a new file outside of the checkout that only the user of the job can read,
  and prints nothing.
- Maven gets `-Dpia.tokenSource=file:<path>`. Afterwards, the step deletes the file, because the
  plugin never does.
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

- It has no parent and names no extension.
- It lies in a folder of its own with its own `.mvn` folder. Without this folder, Maven would load
  the `.mvn/extensions.xml` of the repository. Git stores no empty folder, so it contains a file.
- It selects the SBOMs by their paths and configures the product name of each one, because the
  default would be the artifactId of this small project. The version comes with
  `-Dpia.productVersion`, and the plugin compares it with the SBOM.

The documentation presents it as good practice, not as a requirement (001, FR-019).

## The later jobs for a staged release

The build of the release does not publish. When the release has become public, two jobs run, one
after the other:

1. The first job cannot obtain a token. It checks out the tag, on a clean machine and with an empty
   local Maven repository. For each module, one call of
   `org.apache.maven.plugins:maven-dependency-plugin:<version>:copy` takes the SBOM
   (`<groupId>:<artifactId>:<version>:json:cyclonedx`) from the repository in which the release has
   become public, and puts it into the `target` folder of the module. On the command line, this goal
   has no option for the name of the file, so the job then renames it to `bom.json`. If one copy
   fails, the job stops, and nothing is published.
2. The second job is a publication job with all the rules above. It takes over only these SBOMs and
   calls the goal `publish-sbom`.

Three traps are part of the contract. The first two were found in trials with the three pairs of
Maven and Java. The third one is in the documentation of Maven Central:

- `-Dmdep.overWriteReleases=true` is set. Without it, Maven 3.9.16 and 3.10.3 kept an older file in
  the target folder, even that of an attempt that was given up.
- There is one call for each module. Maven runs this goal only once for a complete project, in the
  root project. A single call for all modules copied one SBOM and still ended with success.
- The address of a staging repository does not occur in the example, because it can serve the files
  of several attempts (FC-42).

## What the documentation says next to the examples

| Text | Cases and requirements |
| --- | --- |
| A merge to the protected main branch is enough to publish. PIA checks neither the branch nor the workflow, so everyone with write access to the repository can publish | 001, FR-019 |
| Publishing from the main build is possible, but exposes the token to all the code that the build runs | 001, FR-019 |
| A separate job protects the token, not the content of the SBOM. PIA accepts a token any number of times until it expires | 001, FR-019 |
| Any code in a job that can obtain a token can publish for the project. The plugin cannot prevent this, nor protect the token from somebody who can read the memory of the build | 001, FR-019; constitution, Principle VII |
| A token for PIA alone is recommended, because each service that receives a shared token could use it with the others | 001, edge case |
| Extensions run in the publication job, and how the dedicated POM avoids this | 001-FC-06, 001-FC-09 |
| On Jenkins, everyone who can change a job can publish, and a credential in a folder does not work | 001-FC-15, 001-FC-17 |
| On Jenkins, the multibranch job discovers no pull requests from the same repository. If it discovers those from forks, it trusts nobody | 001-FC-16 |
| Every test server needs an audience of its own | 001-FC-10 |
| Two repositories of one project in PIA must not use the same product name, because the second SBOM replaces the first one without an error | FC-32 |
| Only the file of the release may be published again. Another file under the same name and version replaces it | FC-36 |
| Publishing again cannot correct a wrong latest mark | FC-38 |

## How the examples are tested

| Test | What it does | Cases |
| --- | --- | --- |
| Commands on hostile files (JUnit) | Marked sections of the CI examples contain the commands for J3. The test runs each of them on a folder that also contains a changed POM, `.mvn`, `.git`, `mvnw`, a link with the name `bom.json` and a folder name with a line break. Only the SBOMs arrive | 001-FC-03, FC-25 |
| Rules for the settings (JUnit) | Text rules for each example: J1, J2 and J4 to J10, and the settings of its platform above. In `settings-github-packages.xml`, Maven Central stands before GitHub Packages (FR-033). In `staged-release.yml`, no address of a staging repository occurs (FC-42). A setting that is not part of the file is checked as a text on the page. A wrong version of each example has to fail | 001-FC-01, 001-FC-02, 001-FC-04, 001-FC-05, 001-FC-08, FC-42 |
| Texts next to the examples (JUnit) | Each text of the table above exists on the page that shows the example | 001-FC-06, 001-FC-10, 001-FC-15, 001-FC-16, 001-FC-17, FC-32, FC-36, FC-38 |
| Extensions next to the token (JUnit) | The test lists the extensions that the POM of an example and its parent POMs declare. One case has a parent POM with an extension. The test passes only if the page says that this extension can take the token | 001-FC-09 |
| `zizmor` in the job `Workflow files` | Checks the examples for GitHub Actions like the workflows of the project | 001-FC-08 |
| Sample: dedicated POM | The repository has a `.mvn/extensions.xml` with an extension that would leave a trace. The trace is missing after the publication | 001-FC-07 |
| Sample: parent POM | The real `parent-pom.xml` with the variable `true`, `false`, `0`, `no` and without it | FC-29 |
| Sample: files of the build job | The commands of the example in a project with `project-pom.xml`, followed by the real goal. The SBOMs arrive at the mock, `.mvn/maven.config` has no effect | FC-25 |
| Sample: staged twice | A repository with the public attempt, a local repository and a target folder with the abandoned one. PIA receives the public file, also in a second run | FC-41, FC-43 |
| Sample: copy fails | The copy for the third module fails. The mock receives nothing | FC-44 |

The tests replace only what they have to: the address of PIA, the versions of the Maven plugins,
which come from the main POM, and the repository. No test needs a CI platform. What only a real
platform can show is listed in `docs/release.md`, together with the manual checks of a release: that
each example runs there, and that it publishes nothing from another branch.
