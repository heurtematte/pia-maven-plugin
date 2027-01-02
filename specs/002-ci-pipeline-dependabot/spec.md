# Feature Specification: Continuous Integration with Dependabot

**Feature Branch**: `002-ci-pipeline-dependabot`

**Created**: 2026-12-28

**Status**: Draft

**Input**: User description: "CI pipeline for the plugin on GitHub Actions, with Dependabot"

## User Scenarios & Testing *(mandatory)*

The plugin runs inside the builds of other projects, so a defect or a compromised dependency reaches
all of them. This feature defines the checks that every change passes before it is merged, and how
dependencies are kept up to date. Publishing releases is left to a separate specification.

### User Story 1 - Know whether a change can be merged (Priority: P1)

A contributor opens a pull request. Within minutes, and without asking anyone, they see whether the
plugin still builds, passes its tests and works in real Maven projects with the supported versions
of Java and Maven. If a check fails, they see which one and why, and can reproduce it on their own
machine. A maintainer can merge only when everything passes.

**Why this priority**: Every other change depends on these checks, including the updates of Story 3.

**Independent Test**: Open one correct pull request, then one for each kind of defect: a failing
test, a code quality violation, a parameter without a description, and code that fails only with the
oldest supported versions. Only the correct one can be merged.

**Acceptance Scenarios**:

1. **Given** a correct change, **When** its pull request is opened or updated, **Then** all checks
   run and pass, and it can be merged once a maintainer has approved it.
2. **Given** a change that breaks a test, a code quality rule or the description of a goal or
   parameter, **When** the checks run, **Then** it cannot be merged, and the pull request shows
   which check failed and why.
3. **Given** a change that works only with the newest supported versions of Java and Maven, **When**
   the checks run, **Then** the checks with the oldest versions fail.
4. **Given** a change that works in a single-module project, but not in a multi-module one or not
   with an SBOM from the CycloneDX Maven plugin, **When** the checks run, **Then** the integration
   tests fail.
5. **Given** a failed test, **When** the contributor runs the documented command on their own
   machine with the same versions, **Then** they see the same failure.
6. **Given** two pull requests that pass separately but not together, **When** both are merged,
   **Then** the checks of the main branch fail.

---

### User Story 2 - Check code from anyone safely (Priority: P1)

Anyone can open a pull request, and the pipeline runs its code before a maintainer has read it.
Whatever this code does, it cannot publish anything, change the repository or influence a later
build.

**Why this priority**: Without this protection, opening a pull request could be enough to attack
every project that uses the plugin. It is needed from the first run of the pipeline.

**Independent Test**: From a fork, open a pull request whose tests try to read a secret, change the
repository, request an identity token, and leave a changed file in a cache. The first three attempts
fail, and the next build of the main branch does not use the file.

**Acceptance Scenarios**:

1. **Given** a pull request from a fork, **When** the checks run, **Then** they are as complete as
   for a maintainer's pull request, although no secret is available.
2. **Given** a pull request from a fork whose code tries to change the repository, publish something
   or request an identity token, **When** the checks run, **Then** the attempt is refused.
3. **Given** a pull request whose run leaves files in a cache or an artifact, **When** the main
   branch or a release is built later, **Then** these files are not used.
4. **Given** a pull request that adds an action without pinning it to a commit, or a workflow that
   has more rights than it needs or runs unreviewed code with a secret, **When** the checks run,
   **Then** they fail.
5. **Given** a SNAPSHOT version in the POM, **When** a pull request is checked, **Then** nothing is
   stored on GitHub Packages. **When** it has been merged and the checks of the main branch have
   passed, **Then** the version is stored there.

---

### User Story 3 - Keep dependencies up to date with little effort (Priority: P2)

Each week, Dependabot opens a few pull requests that update the Maven dependencies, the build
plugins and the GitHub Actions. The checks show whether an update works, so a maintainer only has to
read the changes and approve them. The fix for a known vulnerability does not wait for the weekly
update.

**Why this priority**: It needs the checks of Story 1 to judge each update. Without it, the actions
would stay at their pinned commit, and GitHub raises no alert when one of them is vulnerable.

**Independent Test**: Start with an outdated dependency, an outdated build plugin and an outdated
action. After the next weekly update, pull requests cover all three, have gone through all the
checks and wait for a maintainer.

**Acceptance Scenarios**:

1. **Given** minor and patch versions that are at least 7 days old, **When** the weekly update runs,
   **Then** one pull request contains those for Maven and another one those for GitHub Actions.
2. **Given** a new major version, **When** the weekly update runs, **Then** it has its own pull
   request.
3. **Given** a version that is less than 7 days old, **When** the weekly update runs, **Then** it is
   not proposed yet.
4. **Given** a vulnerable Maven dependency that the plugin declares itself and for which a fixed
   version exists, **When** GitHub raises the alert, **Then** Dependabot proposes the fix without
   waiting for the weekly update or for the 7 days.
5. **Given** a pull request from Dependabot, **When** its checks run, **Then** none of them is
   skipped, and it is not merged without a maintainer's approval.
6. **Given** an action pinned to a commit, **When** Dependabot updates it, **Then** the pull request
   changes both the commit and the version written next to it.
7. **Given** a new version of the Maven libraries that the plugin is compiled against, **When** the
   weekly update runs, **Then** it is not proposed, because it would raise the oldest supported
   version of Maven.

---

### Edge Cases

- **A pull request changes the pipeline.** The changed pipeline checks it, so it could weaken the
  checks that judge it. The maintainer who approves it has to review these changes first.
- **A pinned action is vulnerable.** GitHub raises no alert. The fix comes with the weekly update,
  at most 14 days after its release, unless a maintainer applies it by hand.
- **An indirect dependency is vulnerable.** GitHub raises an alert, but Dependabot cannot always
  propose a fix, because another dependency determines the version. Maintainers then fix it by hand.
- **A Maven library that the plugin is compiled against is vulnerable.** Dependabot proposes the
  fix. Maintainers can decline it, because builds use the libraries of their own Maven and the fix
  could raise the oldest supported version.
- **A check fails for an outside reason**, such as an unavailable server. It can be run again
  without a new commit. The merge stays blocked until it passes.
- **A new commit arrives while the checks run.** Only the result for the latest commit counts.
- **One update makes a group fail.** A maintainer can leave it out, so that it does not hold back
  the others.
- **Too many updates are left open.** Dependabot stops proposing new versions once a certain number
  of its pull requests are open, 5 by default. Maintainers have to merge or close some of them
  first. Security updates have a separate limit.
- **A new version of Java or Maven is released.** Dependabot does not propose it. Maintainers add it
  to the checks themselves, and decide whether a new version of Java or a new Maven line becomes
  supported.

## Requirements *(mandatory)*

### Functional Requirements

**Checking every change**

- **FR-001**: The checks MUST run on every pull request, whoever opened it, and on every change
  merged into the main branch.
- **FR-002**: The checks MUST build the plugin and run its unit tests, its integration tests and its
  code quality rules.
- **FR-003**: The checks MUST validate the plugin descriptor: it matches the code, and every goal
  and parameter has a description.
- **FR-004**: The integration tests MUST use the plugin that was just built, in real single-module
  and multi-module projects, against a mock PIA server. At least one of these projects MUST produce
  its SBOM with the CycloneDX Maven plugin.
- **FR-005**: The tests MUST run with every supported version of Java, with the oldest supported
  version of Maven, and with the newest version of each supported Maven line. Not every combination
  of the two is needed.
- **FR-006**: The main branch MUST accept a change only through a pull request whose checks have all
  passed on its latest commit and that a maintainer has approved.
- **FR-007**: When a check fails, the pull request MUST show which one and lead to the test or rule
  that failed. The test reports MUST stay available for at least 30 days.
- **FR-008**: Contributors MUST be able to run the checks of FR-002 to FR-004 on their own machine
  with one documented command, using the versions of Java and Maven that they have installed. This
  MUST NOT need a secret or access to GitHub.

**Running unreviewed code safely**

- **FR-009**: The checks MUST NOT need a secret and MUST NOT contact a real PIA installation.
- **FR-010**: The checks MUST have read-only access to the repository. They MUST NOT be able to
  publish anything or to request an identity token. Only the job of FR-021 MAY write, and only
  packages.
- **FR-011**: The code of an unmerged pull request MUST NOT run in any other workflow that has a
  secret or more rights than these.
- **FR-012**: Builds of the main branch and releases MUST NOT use anything that the run of a pull
  request left behind, such as a cache or an artifact.
- **FR-013**: Every action MUST be pinned to a full commit SHA, with its version written next to it.
  The checks MUST fail if a workflow uses an action that is not pinned, has more rights than it
  needs, or breaks FR-011.

**Keeping dependencies up to date**

- **FR-014**: Dependabot MUST look for new versions every week and propose them in pull requests.
  This covers the GitHub Actions, the Maven dependencies and the build plugins, including those of
  the sample projects used by the integration tests. It also covers the tool for the website
  of specification 004.
- **FR-015**: Minor and patch versions MUST be grouped in one pull request for Maven and one for
  GitHub Actions. Each major version MUST have its own pull request. Everything for the website
  comes in one more pull request, also its major versions. Those of Mermaid are left out until the
  theme supports them.
- **FR-016**: Dependabot MUST propose a version only once it is 7 days old, so that a faulty or
  malicious release has time to be discovered. Security updates MUST NOT wait.
- **FR-017**: Dependabot security updates MUST be enabled, so that the fix for a known vulnerability
  is proposed as soon as GitHub raises the alert. Alerts MUST also cover indirect Maven
  dependencies, which GitHub does not fully see by default.
- **FR-018**: Dependabot's pull requests MUST pass the same checks as any other and MUST NOT be
  merged without a maintainer's approval.
- **FR-019**: Dependabot MUST NOT propose new versions of the Maven libraries that the plugin is
  compiled against, except as security updates. These libraries determine the oldest supported
  version of Maven, and they are not delivered with the plugin: each build uses those of its own
  Maven. Maintainers decide when to raise them.
- **FR-020**: The maintainer documentation MUST explain how to handle Dependabot's pull requests,
  including how to leave one update out of a group, and how to add a new version of Java or Maven to
  the checks. It MUST say that passing checks do not prove that an update is harmless, that GitHub
  raises no alert for a pinned action, and that updating an action of a release workflow needs a
  security review.

**Trying out the newest state**

- **FR-021**: When all checks of a commit on the main branch have passed, the pipeline MUST store
  its SNAPSHOT version on GitHub Packages, with exactly the files that the checks have built and
  tested.
  It MUST store nothing for a pull request, after a failed check, for a version that is no SNAPSHOT
  version, or if the main branch has a newer commit. Code of the project MUST NOT run with the right
  to write packages. A failure MUST be visible and repeatable, and MUST NOT change the result of the
  checks. The documentation MUST say that these versions are unsigned and only for trials.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of the changes on the main branch passed every check and were approved by a
  maintainer before they were merged. This counts from the moment at which the branch rule that
  FR-006 needs is active. The plan records the changes before it as an exception to the
  constitution.
- **SC-002**: For 95% of pull requests, the complete result is available in under 15 minutes.
- **SC-003**: Every pull request is checked with 100% of the supported versions of Java and 100% of
  the supported Maven lines.
- **SC-004**: The test of Story 2 ends with 0 secrets read, 0 changes to the repository, 0 identity
  tokens obtained and 0 later builds influenced.
- **SC-005**: For 100% of failed checks, contributors can find the cause from the pull request
  without help from a maintainer.
- **SC-006**: As long as maintainers handle the open updates, 100% of new versions are proposed at
  most 14 days after their release, except those of the libraries of FR-019. For the Maven
  dependencies that the plugin declares itself, 100% of available security fixes are proposed at
  most 1 day after the alert.
- **SC-007**: In a week without a major version or a security fix, maintainers receive at most 3
  update pull requests. One of them is for the website.

## Assumptions

- The plugin is hosted in a public repository on GitHub. Branch rules, alerts and security updates
  are settings of that repository, and the people who administer it have to apply them.
- The project has at least two maintainers, because GitHub does not let authors approve their own
  pull requests.
- Releases are left to a separate specification, including the checks of the release artifacts and
  of reproducible builds. A SNAPSHOT version is no release. Everyone who can merge into the main
  branch can therefore cause one to be stored, without the authorization that a release needs
  (decision of the owner, 2027-01-01).
- GitHub has no right that covers only SNAPSHOT versions. The job of FR-021 could store any version
  of a package of this repository. Its fixed steps and the signature of the releases limit this.
- An end-to-end test against a real PIA is optional and runs in a separately authorized workflow
  (constitution, Principles VI and VIII). It is not part of these checks.
- This feature runs the tests but does not write them. They come with the features that they test,
  as do the sample projects and the mock PIA server. No code exists yet: if this feature is
  implemented first, it also creates the minimal plugin project that the checks need.
- The supported versions are a proposal until the plugin's documentation sets them: Java 17, 21 and
  25, with Maven 3.9 (from 3.9.0) and 3.10. These are the versions of Java with long-term support
  from 17 on, and 17 is the minimum for Maven 4, which is not final yet. The Apache Maven team
  maintains these two lines of Maven and keeps its own plugins compatible down to 3.9.0.
- The weekly rhythm and the 7-day wait follow the practice of the PIA repository. Dependabot waits 3
  days by default.
- The sample projects take the versions of their dependencies and plugins from the plugin's own
  build file. Otherwise, Dependabot would open separate pull requests for these projects, which
  FR-015 and SC-007 do not allow.
- FR-019 is an exception to Principle VIII of the constitution, which requires version updates for
  Maven dependencies. The plan has to record it with its justification, as the constitution
  requires.
- FR-014, FR-015 and SC-007 were extended on 2027-01-02 for the website of specification 004. The
  owner decided on 2027-01-01 that its updates may add a third pull request in a week.
- The checks run on Linux only, like most CI jobs that will use the plugin.
- By default, GitHub gives pull requests from forks no secret and only read access, and treats those
  of Dependabot in the same way.
- The checks protect against outside contributors, not against people with write access. They can
  change a workflow on their own branch and give it more rights before anyone reviews it. Release
  credentials are therefore protected separately (constitution, Principle VIII).
