# Implementation Plan: Publish SBOMs to PIA

**Branch**: `main` (feature folder `003-publish-sbom`) | **Date**: 2026-12-29 | **Spec**:
[spec.md](spec.md)

**Input**: Feature specification from `/specs/003-publish-sbom/spec.md`

One plugin implements three specifications. This plan therefore also covers [001, secure token
handling](../001-secure-token-handling/spec.md) and [002, checks and
Dependabot](../002-ci-pipeline-dependabot/spec.md). Requirement numbers without a prefix belong
to 003.

## Summary

`pia-maven-plugin` is a standard Maven plugin with one goal, `pia:publish-sbom`. It takes CycloneDX
JSON files that already exist, obtains the identity token of the CI job, and sends each file once to
a PIA installation. The goal works inside a build and as a direct call in a separate job.

The approach in short:

- **The upload comes after all goals of a Maven run.** Each execution of the goal only registers
  what its project has configured. When Maven reports the end of the session and every project has
  succeeded, the plugin checks everything, shows it and publishes. This needs a small listener, but
  no Maven extension.
- **Nothing is assumed about what a server has received.** The plugin notices whether the HTTP
  client has begun to send an SBOM. Only if it has not, the plugin may try the upload again.
- **The token is obtained last and forgotten first.** All local checks come before it. Each SBOM
  gets a token of its own.
- **One runtime dependency**, the streaming part of Jackson. Everything else comes from the JDK and
  from Maven.
- **Each responsibility has a package of its own**, and a test checks which package may use which. A
  later SBOM format or token interface is one more class, and a later PIA service is one more class
  and one more goal.

The [research](research.md) contains the reasons, the alternatives and the results of the trials.

## Technical Context

**Language/Version**: Java 17. The checks also run with Java 21 and 25.

**Primary Dependencies**:

- At run time: `tools.jackson.core:jackson-core` 3.3.1, and nothing else (R6).
- Supplied by Maven: `maven-plugin-api` and `maven-core` 3.9.0, scope `provided`. The annotations of
  the Maven Plugin Tools 3.16.0 are needed only by the compiler.

**Storage**: None. The plugin writes no file.

**Testing**: JUnit 5.14.5 for classes, Maven Invoker Plugin 3.10.1 for real Maven builds, one mock
server for PIA and the token service, based on the HTTP server of the JDK (R25).

**Target Platform**: Every system with a supported Java and Maven: Maven 3.9, from 3.9.0 on, and
3.10. The checks run on Linux.

**Project Type**: Maven plugin, one module.

**Performance Goals**: The complete checks of a pull request take less than 15 minutes (002,
SC-002).

**Constraints**:

- The plugin sends an SBOM at most once and never shows a token, also with `-X`.
- A dry run works without a network.
- The checks need no secret and no real PIA.
- A build that does not publish does not load the plugin if the parent POM uses the documented
  profile.

**Scale/Scope**: One goal with 14 options. Projects with one module up to several hundred. SBOMs
from some kilobytes to about 2 GB. Several hundred sample builds, 66 failure cases from the red
teams and 46 from the security review of this plan.

No point is left as NEEDS CLARIFICATION. The owner decided the last points on 2026-12-30, see [Open
points](#open-points).

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

Checked against version 1.3.0.

| Principle | Before research | After design | How the design meets it |
| --- | --- | --- | --- |
| I. Security and Trusted Publishing | Pass | Pass, with entry 8 below | OIDC is the only way to authenticate. The option `tokenSource` names a way and never contains a token. The plugin checks form and audience, sends the token only to the configured address over HTTPS, follows no redirect, and stops if a network trace would print it. It shows address and audience with their origin first. Maven hides these lines if somebody runs it with `-q` ([where a specification is not exact](research.md#points-where-a-specification-is-not-exact)). [Contract](contracts/identity-token.md) |
| II. Maven Lifecycle Integration | Pass | Pass, with entry 6 below | One goal, default phase `deploy`, off by default, own skip option. All SBOMs are checked before the first upload, and nothing is sent if a module has failed. Works with the files of the CycloneDX Maven plugin without a change to it. The publication needs no script. The commands in the documented jobs fetch and copy the SBOMs, keep the other files of the build job away, and check that the files of the group filter exist. On a platform that the plugin does not know, they also obtain the token, as Principle IX allows. [Contract](contracts/maven-goal.md) |
| III. PIA API Contract | Pass | Pass | Address, fields and answers come from PIA's code at `bf859c0`. No built-in address or audience. Nine kinds of answers with their category. Every possible cause of a 401 is named. No decision depends on a text of PIA. [Contract](contracts/pia-sbom-upload.md) |
| IV. Reliability and Predictable Behavior | Pass | Pass | Two time limits that also hold when a server answers slowly. At most 3 attempts, for an upload only if nothing was sent. "Unknown" whenever the plugin cannot be certain. Cleaned and shortened texts. A dry run. [Contract](contracts/messages.md) |
| V. Maintainability and Compatibility | Pass | Pass, with entries 3 and 4 below | Units with fixed borders, one justified runtime dependency, public API in one contract and in one file that a test compares. Supported versions are documented and tested |
| VI. Testability and Security Verification | Pass | Pass | Every requirement of this principle has its kind of test (R25). All tests use a mock that follows the contract baseline. The outputs of all samples are searched for the tokens, for the credential of the token request and for the password of a proxy. The optional test against a test PIA is documented |
| VII. Documentation and Transparency | Pass | Pass, with entry 5 below | Pages for each task and each CI platform, examples as real files that the tests use, C4 diagrams, troubleshooting for each kind of answer. [Contract](contracts/publication-job.md) |
| VIII. Continuous Integration and Maven Central Publishing | Pass, with entry 1 below | Pass, with entries 1 and 2 below | Three workflows with the least rights. Pinned actions. Release only after the authorization of a second maintainer, with keys that no build code can reach. A version that goes only to GitHub Packages is a pre-release, not a release in the sense of this principle (FR-043). [Contract](contracts/ci-and-release.md) |
| IX. CI Platform Independence | Pass | Pass | The plugin contains no list of platforms, instances or issuers. It asks only how the token is delivered. Platforms with the same request interface share one implementation. `env:` and `file:` work on every platform |

Quality gates of the constitution:

- **Red team**: the reports for [001](../001-secure-token-handling/red-team-findings-2026-12-28.md)
  and [003](red-team-findings-2026-12-29.md) are on record. 002 matches the trigger category
  `multi_party` and has no report. This is an accepted risk, `[red-team-skipped]`, with the reason
  that the owner gave: "not needed". The security review of this plan has covered the workflows
  of 002. Responsible: the maintainers of the plugin, who review it with every pull request
  (decision of the owner, 2026-12-30). The risk ends when a red team report for 002 is on record.
- **Security review of this plan**: done on 2026-12-29, with 23 findings, none of them critical or
  high. Their corrections are part of this plan. A number such as SEC-001 names a finding. The
  report is the file `2026-12-29-publish-sbom-plan.md` in the folder
  `.specify/extensions/security-review/docs/security-reviews/`.
- **Security review of a change**: a pull request needs one before it is merged if it touches
  - `identity`, `transport`, `service`, `json`, `text` or the options for the connection,
  - `EndOfBuild`, `MavenProxy`, `Publication` or `PublicationFailure`, which handle the token, the
    environment variables, the login of a proxy and the error that Maven prints,
  - the documented jobs and their settings files,
  - `release.yml`, `dependency-graph.yml`, `.github/release/` or `KEYS`,
  - in `pom.xml`, the runtime dependency or the entries of the three release plugins.

  This is also true for the weekly pull request of Dependabot if it contains one of these changes.
- **Tests and documentation** arrive with the behavior in the same pull request.
- **Changes of PIA**: a pull request that relies on the behavior of PIA is checked against its
  current code, as `docs/maintaining.md` says. The contract baseline is reviewed before each
  release, and whenever a release of PIA changes its API or its threat model.
- **Approval of a pull request**: the rule for `main` asks for it, and for the passed checks, as
  soon as an administrator has made the
  [settings of the repository](contracts/ci-and-release.md#settings-of-the-repository). The changes
  before that come without an approval, see entry 7 below.

Result: the gate is passed. The eight entries are justified under [Complexity
Tracking](#complexity-tracking). None of them exposes a credential or bypasses PIA.

## Architecture

### Units

All packages are below `org.eclipse.csi.pia`.

| Package | Task | May use |
| --- | --- | --- |
| `maven` | The goal, its options and the place of each value. The end of the build, the root project, Maven's proxy and log | All others. Only this package uses `org.apache.maven` |
| `publish` | Selects the SBOMs, finds the project of each one, collects the problems, sends in the fixed order, reports | `sbom`, `identity`, `service`, `text` |
| `sbom` | File patterns. Reads and checks a file, and returns its bytes with the values that it states | `json` |
| `identity` | Obtains the token by request, from a file or from a variable, checks it and protects it | `transport`, `json`, `text` |
| `service` | What all PIA services have in common: address, header, answer, outcome. Next to it, the upload of SBOMs with its path, its body and its answer | `transport`, `identity` (only the type of the token), `json`, `text` |
| `transport` | HTTPS calls: rules for the address, certificates, time limits, the proxy and the login there, a body that is sent at most once, limited answers, network traces | The JDK |
| `json` | Reads and writes JSON. The only user of Jackson | Jackson |
| `text` | Cleans text from outside | The JDK |

A unit test reads the class files of the plugin with `jdeps` and fails if a package uses another one
that this table does not allow. Only `transport` opens a connection. In every other package, the
test also refuses `java.net.http.HttpClient`, `javax.net` and the classes of `java.net` and
`java.nio.channels` that open one. It compares classes for this, because `service` describes the
body of an upload with `HttpRequest.BodyPublisher`, which opens none (R8).
The first six packages are the responsibilities of the plugin. The other two are small helpers.
`publish` reaches the rules for the address and for the network traces through `service`.

`maven` creates the source of the token and the client for PIA, both with Maven's proxy and the two
time limits, and hands them to `publish`. It also tells `publish` whether Maven works offline and
whether a version is a SNAPSHOT version. The repeated attempts belong to `transport`. `identity` and
`service` say which results allow another one.

### What happens in a Maven run

1. Each execution of the goal reads its options with their places and leaves them in the plugin
   context of its project. It logs one line.
2. The plugin makes sure that its listener stands in front of Maven's own.
3. Maven reports the end of the session. If a project has failed or was not built, one line says
   that nothing is published, and nothing more happens.
4. The plugin finds the root project, selects the SBOMs, reads and checks each file, and checks the
   options and the network traces. All problems are reported together.
5. It shows the overview. A dry run ends here.
6. For each SBOM in the fixed order: obtain a token, check it, send the SBOM, read the answer,
   forget the token, report the outcome.
7. The first SBOM that is not accepted ends the publication. A summary names the result of each one.
   A failure is added to the result of the session, so the build fails.

Before step 6, nothing has left the computer. The goal and the listener also catch every error that
nobody has foreseen, including a lack of memory. The build then fails with a message that names the
step and never contains the text of the error, and an SBOM that was being sent counts as unknown.
[data-model.md](data-model.md) describes the data and the states.

### Adding a PIA service

Only when PIA offers the service and a specification has approved it:

1. Add a class to `service`, next to the upload of SBOMs. It contains the path, the body, the
   reading of the answer, and a link to the code of PIA that defines them.
2. Add a goal of its own to `maven`. The options for the connection move into a common base class of
   both goals. Their names and rules stay the same.
3. Add the service to the mock, and a contract to the specification.

`identity`, `transport` and the upload of SBOMs do not change. The address, the token and the
protection are the same for every service. A test proves this from the beginning: the test code
contains a second, invented service that uses the same client, and the rule for the packages forbids
`identity` to use `service`.

### Adding an SBOM format

Only when PIA and the service behind it accept the format:

1. Add a reader to `sbom` that returns the same type as the one for CycloneDX JSON: the unchanged
   bytes, the format with its version, the stated name and version.
2. Add the choice of the reader in one place of `sbom`, by the content of the file.
3. If PIA wants another field for the format, change the upload of SBOMs.

`publish`, `identity` and `transport` do not change. There is no interface for readers now, because
with a single format nobody could say what it has to contain.

### Adding a token interface

A platform with another request interface needs one class in `identity` and one more entry in the
ordered list there. The class sends its request with `transport`. See
[contracts/identity-token.md](contracts/identity-token.md#adding-another-way-to-request-a-token).

## Project Structure

### Documentation (this feature)

```text
specs/003-publish-sbom/
├── spec.md
├── red-team-findings-2026-12-28.md
├── red-team-findings-2026-12-29.md
├── checklists/
├── plan.md                  # This file
├── research.md              # Phase 0: decisions, reasons, trials
├── data-model.md            # Phase 1: data and states
├── quickstart.md            # Phase 1: how to validate the plugin
├── contracts/               # Phase 1
│   ├── maven-goal.md        # Goal, options, environment variables, examples
│   ├── identity-token.md    # How a token is obtained, checked and protected
│   ├── pia-sbom-upload.md   # Request to PIA, answers, repeats, mock
│   ├── messages.md          # Facts and forbidden contents of every message
│   ├── publication-job.md   # Documented jobs and POMs, and their tests
│   └── ci-and-release.md    # Checks, Dependabot, settings, release workflow
└── tasks.md                 # Phase 2, written by /speckit-tasks
```

### Source Code (repository root)

```text
pom.xml                      # One module, no parent, no profile
LICENSE                      # EPL-2.0, also copied into both JARs
KEYS                         # Public keys of the releases
README.md                    # Installation, supported versions of Java and Maven, goal, default
                             # phase, who registers what in PIA
CONTRIBUTING.md
SECURITY.md                  # How to report a weakness, and which versions get a correction
CHANGELOG.md

docs/
├── options.md               # Every option, environment variable and default. The proxy. That skip
│                            # options of other plugins, such as `maven.deploy.skip`, have no effect
├── publishing.md            # Selection, names as registered in PIA, versions, SNAPSHOT versions,
│                            # latest flag, last step, jobs without `deploy`, earlier phases,
│                            # staged releases, supported versions of CycloneDX
├── multi-module.md          # List, pattern, modules, limited builds, a module started alone, a
│                            # parent POM that is itself a module. A pattern cannot tell that an
│                            # SBOM is missing
├── parent-pom.md
├── github-actions.md
├── gitlab-ci.md
├── jenkins.md
├── other-platforms.md       # Also: platforms that the plugin supports, and those that PIA accepts
├── security.md              # Trust boundary, the three ways to get a token ranked by exposure,
│                            # where a job takes the plugin from, accepted is neither processed nor
│                            # attested, source and signature of the plugin, GitHub Packages, debug
│                            # logs
├── troubleshooting.md       # Every kind of answer, CI events that PIA refuses, safe debug logs,
│                            # what to do after a token was exposed or sent to a wrong server
├── end-to-end-test.md
├── architecture.md          # C4 diagrams, packages, how to extend the plugin
├── maintaining.md           # Checks, updates, settings of the repository, how to answer a report
│                            # of a weakness
├── release.md
└── examples/                # See contracts/publication-job.md

.github/
├── dependabot.yml
├── workflows/
│   ├── ci.yml
│   ├── dependency-graph.yml
│   └── release.yml
└── release/                 # Scripts and settings of release.yml
    └── tests/               # Their tests, with local servers

src/main/java/org/eclipse/csi/pia/
├── maven/                   # PublishSbomMojo, EndOfBuild, options, root project
├── publish/                 # Publication, selection, problems, report
├── sbom/                    # CycloneDxReader, CheckedSbom, FilePattern
├── identity/                # TokenSource and its three ways, IdentityToken
├── service/                 # PiaClient, SbomUpload, Outcome
├── transport/
├── json/
└── text/

src/test/java/org/eclipse/csi/pia/
├── maven/ publish/ sbom/ identity/ service/ transport/ json/ text/
├── mock/                    # MockPia, counter of connections, throwaway tokens
├── samples/                 # What the hooks of the sample builds call
└── project/                 # Rules for packages, descriptor, options, samples, examples, workflows

src/test/resources/
├── public-api.txt           # Approved goals, options, defaults and environment variables
└── sbom/                    # Valid files in 1.4 to 1.7, and wrong files

src/it/
├── invoker.properties
├── settings.xml
├── setup-parent/                   # Parent POMs for other samples
├── setup-repositories/             # Repositories for the samples of the documented jobs
├── s<story>-<scenario>-<name>/      # For example s5-14-any-depth
├── fc-<number>-<name>/              # For example fc-10-undefined-skip
├── sec-<number>-<name>/             # For example sec-011a-flatten
├── edge-<name>/                     # Other edge cases, for example edge-offline
└── 001-*/                           # The same for 001, for example 001-fc-07-dedicated-pom
```

**Structure Decision**: One Maven module without a parent. The packages separate the
responsibilities, and a test enforces the borders. Several modules would give each package its own
artifact to release and to sign, without a user for any of them. The release also needs a single
module: the job with the signing key accepts no parent, no profile and no foreign repository in the
POM.

### Quality rules and tools

All of them run in `mvn verify` (R25, R28):

| Tool | Version | Use |
| --- | --- | --- |
| `maven-plugin-plugin` | 3.16.0 | Descriptor and the goal `help`, with `helpPackageName` set to `org.eclipse.csi.pia.maven` |
| `maven-compiler-plugin` | 3.16.0 | `-Xlint:all -Werror -proc:none` |
| `spotless-maven-plugin` with palantir-java-format | 3.12.0 | Format |
| `spotbugs-maven-plugin` | 4.10.5.0 | Known kinds of mistakes |
| `maven-enforcer-plugin` | 3.8.0 | Fixed versions, approved runtime dependencies |
| `maven-surefire-plugin` | 3.7.0 | Unit tests |
| `maven-invoker-plugin` | 3.10.1 | Sample builds |
| `maven-source-plugin`, `maven-javadoc-plugin` | 3.5.0, 3.12.0 | The two other JARs of a release |

Only for tests: `cyclonedx-maven-plugin` 2.9.3, `maven-dependency-plugin` 3.11.0,
`maven-help-plugin` 3.6.0, `flatten-maven-plugin` 1.10.2 and `maven-bundle-plugin` 6.2.0 in the
samples, `cyclonedx-core-java` 13.5.0 to check the sample SBOMs, and `build-helper-maven-plugin`
3.9.0 to reserve the ports of the mock before the sample builds. In a release, the last one also
tells Maven which finished files belong to it. The test of the file patterns uses the scanner that
comes with `maven-core`, and needs no library of its own (R9). Only for releases, and never in an
ordinary build: `maven-gpg-plugin` 3.2.8, `central-publishing-maven-plugin` 0.12.0. The POM names
the version of these three release plugins and the finished files of a release, and nothing else
that decides about a release ([contract](contracts/ci-and-release.md)).

## Order of the Implementation

`/speckit-tasks` turns this order into tasks. In each step, the tests come first, and the
documentation comes in the same pull request.

| Step | Content | Specification |
| --- | --- | --- |
| 1. Foundation | POM, license, the goal without a function but with its descriptor, quality rules, `ci.yml`, `dependabot.yml`, `dependency-graph.yml`, first sample build, mock | 002, Stories 1 to 3 |
| 2. Shared parts | `text`, `json`, `transport` with the once-only body, `sbom`, `identity`, `service` with the second service in the test code | 001, Stories 2 to 4. 003, FR-011, FR-016, FR-019 to FR-029 |
| 3. Never by accident | Options with their places, activation, skip options, end of the build | 003, Story 3 |
| 4. Publishing one SBOM | Selection in a single-module project, by the default file or by a list of paths, overview, upload, outcome, the documented jobs for the four platforms, the first run of the example for GitLab CI on a GitLab project that exists only for this trial, the optional end-to-end test (FR-032) | 003, Stories 1, 2 and 4. 001, Story 1 |
| | *The plugin is usable from here on* | |
| 5. Several modules | Root project and its list, patterns, owners, limited builds, order | 003, Story 5 |
| 6. Dry run | Dry run in every situation | 003, Story 6 |
| 7. Parent POM | Inheritance, the documented parent POM, staged releases | 003, Story 7 |
| 8. Architecture | The C4 diagrams, as soon as the units exist | 003, FR-044 |
| 9. Release | `release.yml`, its scripts and tests, the settings, `docs/release.md`, how to use a version from GitHub Packages and how to check its signature (FR-033) | 003, Story 8 |

Steps 1 to 7 and 9 contain changes that need a security review. `dependabot.yml` and the job
`Workflow files` get the examples in step 4, and the job gets the release scripts in step 9. A
scenario that needs a later step is tested there: the sample builds of 001, Stories 2 to 4, and of
003, Story 3, scenarios 7 and 8, in step 4, and the dry run of Story 3, scenario 9, in step 6. From
step 4 on, `dryRun` already ends a publication after the overview, and nothing is sent. Step 6 adds
the rest of Story 6.

## Failure Cases (tests requested)

The user requests tests for this feature, written first (TDD). Each
case below needs its own test task, placed before the code it tests
and naming its case ID.

| Case | When | Must |
| --- | --- | --- |
| FC-01 | The build job runs with `-Drevision=2.1.0`. The publication job calls the goal without it, and its POM gives `0-SNAPSHOT`. | The publication fails before it obtains a token and shows both versions. |
| FC-02 | Two SBOMs without a configured version are selected, and only the second one states another version than the POM. | Neither SBOM is sent. |
| FC-03 | The SBOM of an earlier build is published again, for example because PIA's answer was lost, after the branch has moved to the next version. | It fails because the versions differ, so the SBOM is not stored under a second version. |
| FC-04 | The project configures the product version for this SBOM, and the SBOM states another one. | The plugin shows both, warns and publishes. |
| FC-05 | The release is started for a tag on a commit that passed the checks in a pull request but was never merged. | The workflow stops before the release credentials are available and says that the commit has not been merged. |
| FC-06 | Someone with write access starts the workflow from their own branch, where they have changed the workflow file. | The protected environment refuses the run, and nobody can authorize it. |
| FC-07 | The tag is moved to another commit after the checks or after the authorization. | Only files built from the commit that was checked and authorized can be published, never those of the other commit. |
| FC-08 | A first run has uploaded its files but stopped before the publication, and the release is started again from another commit with the same version. | The files of the first run are never published. Only files built from the newly authorized commit can be. |
| FC-09 | The status of a publication could not be read, and the workflow is started again, perhaps after the tag was moved. | The workflow first finds out what became of the first publication. If it cannot, or if the version is published or being published, it stops and publishes nothing. No build code runs next to the credentials. |
| FC-10 | The POM contains `<skip>${pia.skip}</skip>`, and the property is defined only in a profile that the publication job does not use. | The plugin fails before it obtains a token and names the option and its valid values. |
| FC-11 | A parent POM sets the skip option to `snapshots`, a value that the Maven Deploy Plugin accepts for its own skip option. | The plugin fails and says that only `true` and `false` are valid. |
| FC-12 | A CI job that can get a token starts a dry run with the value `yes` or `1`, for example after a publication with an unknown outcome. | Nothing is sent, so the SBOM is not duplicated, and the message names the valid values. |
| FC-13 | Three SBOMs are selected, and the skip option of one module cannot be read. | None of the three is sent. |
| FC-14 | The build job uses a profile that adds the module `tck`. The publication job does not, in its first run or when it is repeated after a lost answer, and the pattern of the root project finds `tck/target/bom.json`. | The publication fails and names the file. Nothing is sent under the artifactId of the root project. |
| FC-15 | The pattern finds a file in a folder that is no module, for example one that the build job has handed over or that an older branch has left behind. | The publication fails and names the file, unless its name and version are configured. |
| FC-16 | The pattern finds three SBOMs, and only one of them belongs to a module that is not in the build. | None of the three is sent. |
| FC-17 | A project in another repository has the root POM of a product as its parent. That POM lists its SBOM under the name "Whole Product", and the project calls the goal. | The inherited name is ignored, and the SBOM is published under the artifactId of this project. |
| FC-18 | The files of the build job were unpacked in the wrong place, and the SBOM of a module lies in the build folder of the root project. | The publication fails before it obtains a token and shows the name in the SBOM and the default one. |
| FC-19 | A test dependency of the plugin has been compromised, and its code runs while the release is built. | It finds neither the signing key nor the Maven Central token, because the job that builds and tests has no credentials. |
| FC-20 | The built files change between the build job and the publishing job. | The checksums do not match, and nothing is signed or published. |
| FC-21 | Signing succeeds but the upload fails, and the publishing job runs again. | It publishes the same built files and does not build again next to the credentials. |
| FC-22 | The job that builds a release and the job that signs it use the same Maven cache, and a compromised test dependency has changed the JAR of the pinned signing plugin in it. | The signing job does not use this cache, so the changed plugin never runs next to the signing key. |
| FC-23 | The signing job fails after it has signed the files and is started again. A cache that an ordinary build of the main branch has saved would fit. | It uses no cache in this run either, and takes the same finished files as before. |
| FC-24 | The finished files of a release also contain a changed POM or a `.mvn` folder. | Maven runs with the POM of the authorized commit, and nothing from the finished files is executed. |
| FC-25 | The files that the build job of a multi-module project hands over contain `.mvn/maven.config` or a changed `pom.xml` next to the SBOMs. | The documented publication job takes only the SBOMs, and no other file reaches the folder in which Maven runs. |
| FC-26 | The files of a release are handed over only in part, and the JAR of the plugin is missing in the signing job. | The job stops before it signs anything, and does not build the missing file itself. |
| FC-27 | Someone with write access creates a new tag on their own unmerged commit, in which they have changed the release workflow, and starts the workflow on this tag: for the first time, again after a refusal, or after a publication whose result never came back. | The protected environment refuses every run, nobody can authorize it, and no job with credentials starts. |
| FC-28 | Someone with write access creates a branch such as `release/9.x` from an unreviewed commit, and a maintainer starts the release of a tag on it. | The workflow stops before the credentials are available and says that the commit has not been merged. |
| FC-29 | A CI job sets the variable of the profile to `false`, `0` or `no`, for example because it only stages a release. | Nothing is published, and Maven does not load the plugin. |
| FC-30 | A POM sets the dry-run option to `false`. A CI job that can get a token starts a dry run on the command line, for example to see what it would send again after a lost answer. | The plugin obtains no token and sends nothing. |
| FC-31 | Three SBOMs are selected, the skip option is set to `true` on the command line, and one module sets it to `false` in its own POM. | None of the three is sent. |
| FC-32 | Two repositories of the same project in PIA publish a module `api` in version 1.0.0, and neither configures a product name. | The documentation has explained beforehand that PIA accepts both and that the second SBOM replaces the first one. Before it sends anything, the plugin shows the groupId behind the default name (AR-001). |
| FC-33 | PIA accepts the module `api` of the second repository and then refuses its module `engine`, which is not registered. | The message lists `api` as accepted, so that the maintainers see that it was stored although the job failed. |
| FC-34 | The second repository then registers another name and sets it in its own list of SBOMs. The first one publishes its SBOM again, and later both publish their next release. | Each SBOM is stored under the name of its own repository, and neither replaces the other one. |
| FC-35 | PIA's answer to an upload is lost, and the maintainer wants to publish again. | The message names the product and the version. It says that the SBOM may have been stored, and that another file under this name and version may replace it. |
| FC-36 | The complete pipeline of a published release runs again, and its build produces another SBOM for the same version. | The plugin shows a checksum that differs from that of the first run. The documentation says that only the file of the release may be published again. |
| FC-37 | PIA accepts the first of three SBOMs and refuses the second one, and the job runs again after the correction. | The first run has said that a new run sends the first SBOM again. The new run sends the same file and shows the same checksum. |
| FC-38 | 1.0.1 was published after 2.0.0 with the latest flag left on, and is published again with the flag turned off. | The plugin shows the flag as a request and does not claim that 1.0.1 is no longer the latest version. The documentation says that publishing again cannot correct the mark. |
| FC-39 | The service behind PIA refuses the SBOM of 1.0.1 but creates the version as the latest one, and the maintainer publishes a corrected SBOM with the flag turned off. | The message of the first failure has already said that publishing again does not remove this mark. |
| FC-40 | PIA's answer to the first upload of 1.0.1 is lost, and the version is published again with the other value of the flag. | The plugin shows the flag as a request, because the service behind PIA may ignore it if the first upload has arrived. |
| FC-41 | 1.1.0 was staged, given up and staged again, and the local Maven repository of the agent still contains the SBOM of the first attempt. | The documented job starts with an empty local Maven repository. PIA receives the SBOM of the second attempt, byte for byte the file that has become public. |
| FC-42 | Two staged attempts of 1.1.0 exist at the same time, and one address serves the files of both. | The documented job copies the file from the repository in which the release has become public, never from this address. |
| FC-43 | PIA's answer is lost, and the job for a staged release runs again on another agent. | It sends the same file as the first time and shows the same checksum. |
| FC-44 | The SBOMs of two modules have been copied from the repository, and the copy for a third module fails. | The job stops, and nothing is sent. |
| FC-45 | Maven Central shows a version as published, nothing is on GitHub Packages yet, and the workflow is started again. | It publishes the files of Maven Central, including the signatures, on GitHub Packages. It builds and signs nothing. |
| FC-46 | The upload to GitHub Packages stopped after some files of the version were stored, and the workflow is started again. | It compares the stored files with those on Maven Central, adds only the missing ones, and reports a success only when all of them are there and identical. |
| FC-47 | The answer to the last file was lost although the file was stored, and the step runs again. | The workflow finds identical files, uploads nothing and reports the version as published on GitHub Packages. |
| FC-48 | The upload of a test version that is only on GitHub Packages stopped halfway, and its signed files are gone. | The workflow stops and says that this version cannot be completed and that a new number is needed. |
| FC-49 | An administrator has deleted a test version from GitHub Packages, and somebody starts a release with the same number but other files. | The workflow refuses the number, because the earlier files may still be in use. |

These cases of specification 001 belong to the same tests:

| Case | When | Must |
| --- | --- | --- |
| 001-FC-01 | On Jenkins, the build and the publication are two steps on one agent, and a compromised build plugin has replaced the publishing plugin's jar in the local Maven repository. | The replaced jar is not executed, because the publication runs where no build code has written. |
| 001-FC-02 | The publication could restore a Maven cache that the build of the same pipeline saved. | The documented publication restores no cache and downloads the plugin again. |
| 001-FC-03 | The build hands over its whole workspace as an artifact, and a build plugin has changed the POM or added `.mvn/extensions.xml` in it. | The publication takes only the SBOM from the artifact, and Maven reads its configuration from the reviewed commit. |
| 001-FC-04 | PIA's answer was lost, and only the publication is run again, on a permanent agent that has run other builds in between. | The second run starts from a clean environment and obtains a new token. |
| 001-FC-05 | The build fails or is cancelled after it has saved its cache or uploaded its artifact. | The publication does not start and no token is obtained. |
| 001-FC-06 | The project declares no extension but its parent POM does, and the publication calls only the publishing goal. | The documentation says, next to the example, that the extension runs and can take the token, and shows the dedicated POM that avoids it (AR-001). |
| 001-FC-07 | The repository has a `.mvn/extensions.xml`, and the publication uses a dedicated POM in a subdirectory of the same checkout. | The repository's extension is not loaded. |
| 001-FC-08 | The example calls the goal without a plugin version, and a compromised version has just been released. | The job runs the version written in the example, not the latest release. |
| 001-FC-09 | SC-004 is checked on an example whose parent POM brings an extension. | The check lists the extension as code that can get the token, and passes only if the documentation says so next to the example (AR-001). |
| 001-FC-10 | The address points to a test PIA, and the repository is also registered at the Eclipse installation. | The test server has its own audience, so the Eclipse installation refuses the token that the test server received. |
| 001-FC-11 | The configured audience names another host than the configured address. | The plugin shows both values and warns about the difference before it obtains a token. |
| 001-FC-12 | A new version of the parent POM changes the PIA address, and the project itself changes nothing. | The log shows the new address before a token is obtained. |
| 001-FC-13 | Two SBOMs are published, and the first one was sent to the wrong server, which answered with an error. | No token is requested for the second SBOM, and the message names the server that received the first token. |
| 001-FC-14 | The wrong server receives the request and never answers, and the maintainer is about to run the job again. | Nothing was sent again automatically, and the message says that this address may hold a token that stays valid until it expires. |
| 001-FC-15 | A committer without release rights changes the Jenkinsfile of a branch that the instance builds, and uses the token credential in it. | The documentation has said, next to the example, that this person can publish for the project. |
| 001-FC-16 | A contributor changes the Jenkinsfile in a pull request that nobody has reviewed, and the same instance builds that pull request. | The documented setup runs the target branch's Jenkinsfile, so the contributor gets no token. |
| 001-FC-17 | The credential is created in a folder, so that only the publication job can use it. | The documentation says that PIA refuses this token because of its issuer, and does not present this setup as working. |

These cases come from the security review of this plan (see [Constitution
Check](#constitution-check)). The number is that of the finding. The findings SEC-014 and SEC-017
concern records and need no test:

| Case | When | Must |
| --- | --- | --- |
| SEC-001a | A parent POM names a repository, perhaps under the ID `central`, that offers another plugin under the coordinates of this one. | The documented job runs the plugin from Maven Central, never the other one. |
| SEC-001b | The same, and Maven Central does not answer. | The job stops, and the other plugin does not run. |
| SEC-001c | The parent POM itself lies in this repository, so the settings of the job have to allow it. | The parent POM is found, and the other plugin does not run. |
| SEC-001d | The repository that holds the parent POM still offers the SBOM of a staged attempt that was given up. | The first job for the staged release copies the SBOM that has become public. |
| SEC-002a | The `.mvn` folder of the repository contains only the settings file of the publication job, and the files of the build job contain `.mvn/jvm.config` and `.mvn/extensions.xml`. | The documented job of each platform loads neither of them. |
| SEC-003a | The example for GitLab CI is copied into a pipeline with a global `before_script` and a global `MAVEN_OPTS` that names another local repository. | The publication job runs none of these commands and downloads the plugin into a new local repository. |
| SEC-004a | On GitLab CI, code of the build job uploads a report of the type `dotenv` that the job does not declare, with `MAVEN_ARGS` and `JAVA_TOOL_OPTIONS`. | The publication job does not get these variables. |
| SEC-004b | The publication job on GitLab CI finds no build job with the expected name in its pipeline, or two, or the download fails. | The job stops before it calls Maven. |
| SEC-005a | The POM of a release gives one of the release plugins an option that the contract does not allow, such as another address or `autoPublish`, as an element or as a property. | `verify` fails and names the entry, before a job with a secret starts. |
| SEC-005b | The POM of a release names no fixed version for one of the release plugins. | `verify` fails and names the plugin. |
| SEC-006a | The proxy asks for a login and offers Digest or NTLM, alone or next to Basic. Maven names a user and a password. | The password is not sent. The message names the methods and says what to do. |
| SEC-006b | The proxy asks for a login and offers Basic, alone or next to Negotiate. | The first request contains no login. The second one contains it, and the SBOM is sent once. |
| SEC-006c | The proxy offers Basic next to Digest, and the user has allowed Basic with the property of the JDK. | The plugin logs in with Basic. |
| SEC-007a | GitHub Packages offers a file that otherwise only the repository of the project has, such as an extension. | The file from GitHub Packages is not used. |
| SEC-007b | A version of the plugin on GitHub Packages was deleted, and another JAR has the same number now. | The documented job stops, and this JAR does not run. |
| SEC-008a | A release is started while the rules for `main` are switched off. | `check` stops and names the missing rule. |
| SEC-008b | A commit was pushed to `main` without a pull request, below the tag or after it. | The summary names it before somebody authorizes the release. |
| SEC-008c | The tag is moved after Maven Central has published the version and before `record` runs. | `record` creates no GitHub Release and names both commits. The version can be completed when the tag points to the right one again. |
| SEC-009a | A change of `dependency-graph.yml` adds a trigger, a right or a secret. | The check `Workflow files` fails. |
| SEC-010a | On an unknown platform, Maven fails, or the job is cancelled, while the token file exists. | The file is deleted, and nothing is called after a signal. |
| SEC-011a | The Flatten Maven Plugin replaces the POM during the build, and the project names its product in its own POM. | The SBOM is published under this name. |
| SEC-011b | The same, and a module selects its SBOM in its own POM. | The selection of the module counts. |
| SEC-011c | The same, and a module is started alone, in its own folder or with `-pl`. Its parent POM can name it with a property, as in `<module>${parts}/api</module>`. | The plugin still recognizes it as a module and publishes nothing that only its parent selects. |
| SEC-011d | An inherited element sets a product name, and the project's own POM sets the property `pia.productName`. | The inherited name is ignored, and the project's own one counts. |
| SEC-011e | Another plugin, such as the Maven Bundle Plugin, gives a skipped module a POM file in another folder during the build. | The SBOM of this module is not sent, and the other SBOMs are found. |
| SEC-011f | An active profile of `settings.xml` and the project's own POM both set the property `pia.productName`, with different values. | Nothing is sent. The message names the profile. |
| SEC-011g | Maven does not say where a product name, or the selection of a module, was written. | Nothing is sent, and the message names the project and the option. An unknown place of another option stops nothing. |
| SEC-012a | The signing key was revoked after a version had been signed with it. | The release workflow refuses this signature, also if it only has to complete the version. |
| SEC-012b | Maven Central has a version that has no GitHub Release. | The summary of the next release names it. The release goes on. |
| SEC-013a | The project has moved to another repository, and the old one still exists. | The old repository has no environment `release` any more. |
| SEC-015a | An error that nobody has foreseen, with an invented token in its text, occurs in the goal, or at the end of the build before the first upload. | The build fails. The message names the step, the class of the error and the place in the code of the plugin, not its text. Maven's own listener is still called. |
| SEC-015b | Such an error occurs while the second of three SBOMs is being sent. | The first one is reported as accepted, the second as unknown and the third as not attempted. |
| SEC-015c | An SBOM does not fit into the memory of Maven. | The message gives its size and says how to give Maven more memory. |
| SEC-016a | A server has a certificate of a trusted authority for another host, and a property of the JDK switches the check of the host name off. | The connection is refused, and the server receives no token. |
| SEC-016b | Another plugin has replaced the default TLS context of the Java process by one that accepts every certificate. | The connection to a server with an unknown certificate is refused. |
| SEC-016c | The connection is cut after the body, and a property of the JDK asks to repeat every request. | The server receives the SBOM once, and the result is unknown. |
| SEC-018a | An option contains a token, or a request with a token may have reached a wrong server. | The message says whom to tell and what to do with the output. |
| SEC-019a | A library of the tests changes the JAR while a release is built. | The second build in `verify` shows the difference. |
| SEC-020a | A parent POM adds a library to this plugin. | The check of the examples lists it as code that can get the token, and passes only if the documentation says so. |
| SEC-020b | The POM of the plugin has a version without a pre-release part, and an example still names an older one. | The checks fail. |
| SEC-021a | With the dedicated POM, an SBOM states another version than the tag. | The version comes from the tag. With several SBOMs, nothing is sent. With a single one, the plugin shows both versions and warns. |
| SEC-021b | Two changes of the main branch start two runs with the same SNAPSHOT version. | The runs follow each other as far as the platform allows it. The documentation says that the next run corrects an older SBOM. |
| SEC-022a | A POM contains a property that starts with `pia.` and that the plugin does not know, such as `pia.skpi`. Or, for a project in which the goal does not run, it contains an unknown element in the configuration of the plugin. | The overview warns once for each place, and names the property or the element and its place. |
| SEC-022b | A project configures a product name, and the SBOM states another one. | The overview shows both. It warns if the stated name is not the artifactId of the project either. |
| SEC-022c | The command line names a product, several SBOMs are selected, and one of them states another name. | Nothing is sent, and the message shows both names. For a single SBOM, the overview shows both. |
| SEC-023a | The certificate of the server cannot be verified, because it is for another host or from an unknown authority. | The message asks to check the address first, and to trust another authority only if it belongs to the user's own organization or to the operator of the server. |

### Where the cases are tested

| Kind of test | Cases |
| --- | --- |
| Sample builds with real Maven, against the mock | FC-01 to FC-04, FC-10 to FC-18, FC-30 to FC-40, 001-FC-07, 001-FC-11 to 001-FC-14, SEC-006a to SEC-006c, SEC-011a to SEC-011f, SEC-015a, SEC-015c, SEC-018a, SEC-022a to SEC-022c, SEC-023a |
| Unit tests (R25) | SEC-011g, SEC-015a, SEC-015b, SEC-016a to SEC-016c |
| The documented jobs and POMs, taken from `docs/examples/` | FC-25, FC-29, FC-41 to FC-44, 001-FC-01 to 001-FC-06, 001-FC-08 to 001-FC-10, 001-FC-15 to 001-FC-17, SEC-001a to SEC-004b, SEC-007a, SEC-007b, SEC-010a, SEC-020a to SEC-021b |
| The workflows and the release scripts, with local servers | FC-05, FC-07 to FC-09, FC-19 to FC-24, FC-26, FC-28, FC-45 to FC-49, SEC-005a, SEC-005b, SEC-008a to SEC-009a, SEC-012a, SEC-012b, SEC-019a |
| By hand on GitHub or GitLab, listed in `docs/release.md` with a date and a name | FC-06, FC-27, SEC-013a, and once also FC-49 and SEC-004a |

- Several cases also say what the documentation has to explain: FC-32, FC-36, FC-38, SEC-020a,
  SEC-021b and those of 001 about Jenkins, extensions and audiences. A unit test looks for each of
  these texts on the page that shows the example.
- For FC-06 and FC-27, an automatic test also checks the settings of the environment that refuse
  such a run. For SEC-004a, an automatic test checks that the example contains `artifacts: false`.
- [contracts/publication-job.md](contracts/publication-job.md#how-the-examples-are-tested) and
  [contracts/ci-and-release.md](contracts/ci-and-release.md#tests) contain the details.

## Open Points

No point is left for the owner, who decided the last four on 2026-12-30:

| Point | Decision |
| --- | --- |
| Who is responsible for the accepted risks, and when they are reviewed: AR-001 and AR-002 of [001](../001-secure-token-handling/spec.md#accepted-risks), AR-001 of [003](spec.md#accepted-risks), and the missing red team for 002 (see [Constitution Check](#constitution-check)) | The maintainers of the plugin, with every pull request |
| Who answers private reports of weaknesses (`docs/maintaining.md`, `SECURITY.md`) | The maintainers |
| Which roles on GitHub count as "maintainer", for a release and for the approval of a pull request | The project moves to an official repository. `admin` and `maintain` both exist there, so they stay the default. Until then, the project is validated in the repository of a personal account |
| Under which name Maven Central knows the namespace | `org.eclipse.csi` |

The last two are settings of `release.yml`. For the approval of a pull request, the settings of the
repository count as well ([People](contracts/ci-and-release.md#settings-of-the-repository)).

In the repository of a personal account, only its owner has one of the two roles, so nobody else
could authorize a release. The settings for releases, the signing key and the first test version
therefore wait for the official repository. If the project needs a test version earlier, the owner
first adds the role `write` to the setting, until the move. The code does not wait for the move.

As soon as the rule for `main` is active, however, every merge needs a second person with write
access. This person counts as a maintainer for the approval
([People](contracts/ci-and-release.md#settings-of-the-repository)). For a release, the role of this
person counts only if the owner has added it to the setting.

What only a real platform can show is checked by hand
([contract](contracts/ci-and-release.md#tests)). One statement needs a trial on a real server
earlier: that a job on GitLab CI finds and downloads the files of the build job with its job token,
and gets no variables from the build job ([R24](research.md)). It was read in GitLab's source code.
Step 4 of the implementation tries it on a private GitLab project without a paid plan that exists
only for this trial. No version of the plugin is on Maven Central at this point, so this run ends
when Maven does not find the plugin. The files that have arrived and the names of the variables in
the job already show the result. It is written into R24, in place of the sentence that this was not
tried.

The research also lists the [points where a specification is not
exact](research.md#points-where-a-specification-is-not-exact) and how the plan reads them.

## Complexity Tracking

| No. | Violation | Why Needed | Simpler Alternative Rejected Because |
| --- | --- | --- | --- |
| 1 | Principle VIII asks for version updates of all Maven dependencies. Dependabot ignores `org.apache.maven:*` | These libraries belong to the Maven that runs the build and are not delivered with the plugin. Their version sets the oldest supported version of Maven (002, FR-019) | Without the exception, Dependabot would propose a new version with every release of Maven, and the check with Maven 3.9.0 would refuse it each time. Security updates stay on |
| 2 | Principle VIII asks for releases with the official `central-publishing-maven-plugin`. A script also calls the documented Publisher API | FR-036 asks for the validation, the publication and the status as separate steps, and for the removal of earlier uploads. The official plugin has only the goals `publish` and `help` | With `autoPublish`, one call does everything. The steps would not be separate, and the plugin would report a failure if it could not read the status of a publication that goes on. The official plugin still packs, uploads and validates |
| 3 | Principle V asks for the conventions of Maven plugins. The goal does not publish by itself. A listener does it at the end of the session | Only then it is certain that every module has been built and tested (FR-017). Maven builds the root project first, and its SBOM list applies to modules that do not exist yet | An aggregator goal was right in 1 of 14 situations, and publishing with the last module in 8 of 14. A Maven extension would be loaded in every build that names the plugin (Story 7, SC-007). The Maven Clean Plugin wraps the listener in the same way |
| 4 | Principle V asks for the conventions of Maven plugins. The on/off options and the time limits are declared as text, and the list of SBOMs as raw configuration, not with types of their own | FR-016 refuses every value except `true` and `false`. The skip option comes before every other check (FR-004) | With `boolean`, Maven turns a text such as `yes` or `1` into `false` without a word, so a misspelled skip option would publish. With the other types, Maven fails before the goal starts, even if the publication is skipped or not enabled (R5) |
| 5 | Principle VII asks for examples that do not depend on a particular instance of a platform. Those for GitHub Actions do not run unchanged on GitHub Enterprise Server. In a private project, the one for GitLab CI needs GitLab 18.3 or newer | GitHub Enterprise Server has no `cache-mode` and supports only version 3 of the artifact actions. The page next to the example says what to change. An older GitLab refuses the job token of a private project at the address where the job looks for the build job, and the job stops. The page names this version | One file cannot serve GitHub.com and GitHub Enterprise Server, because GitHub.com no longer accepts version 3. A second file would repeat the whole example and could differ from the first one. On GitLab, `artifacts: true` would work with older versions too, but the build job could then set variables of the publication job (SEC-004) |
| 6 | Principle II does not allow that publication requires a custom shell script. In the examples, the separate publication job runs some commands before it calls Maven. They copy the SBOMs from the files of the build job. On GitLab CI, they also fetch these files. A job that needs Maven's group filter also checks that the files of the filter exist | FR-033 asks that nothing but the SBOMs reaches the folder in which Maven runs. No CI platform has a setting for this. On GitLab CI, the platform's own way also hands over variables that the build has chosen, such as `MAVEN_ARGS` (SEC-004). Maven gives no warning if the file of a filter is missing (SEC-001) | Without these commands, files of the build could change what Maven runs next to the token. An option of the plugin that reads the SBOMs from another folder would replace the copy step, but no specification has it. Publishing from the main build needs no such commands, but exposes the token to all the code that the build runs (001, FR-019). The commands are a part of the example. A project copies them and changes only the names in them, such as that of its build job. The upload itself is a single call of Maven |
| 7 | The quality gates ask that a maintainer approves every pull request before it is merged. The changes before the rule for `main` is active come without an approval | The rule needs a second person with write access, because GitHub does not let authors approve their own pull requests, and its required check needs `ci.yml` on `main`. The repository of a personal account does not have such a person from the beginning (decision of the owner, 2026-12-31) | With the rule before the first change, nobody could merge the files that make the checks possible. Three things make up for the exception: another maintainer reads all files of `main` at the last commit before the rule, the code that handles the token is merged only after that, and the first security review of the code covers all these changes. No version of the plugin exists at this point |
| 8 | Principle I asks that the plugin shows the address of PIA and where it comes from, before it obtains a token. If somebody runs Maven with `-q`, Maven hides this line | Whoever sets `-q` asks Maven to show errors only. The documented jobs do not use it, and the page about the publication job says not to use it (decision of the owner, 2026-12-31) | At the level `ERROR`, which `-q` does not hide, every successful publication would print error lines, although this level is for the reason of a failure ([contract](contracts/messages.md#rules-for-every-message)). A refusal to publish with `-q` would fail builds that only want a short log |
