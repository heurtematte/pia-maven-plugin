# Feature Specification: Publish SBOMs to PIA

**Feature Branch**: `003-publish-sbom`

**Created**: 2026-12-28

**Status**: Draft

**Input**: User description: "Define the initial feature specification for pia-maven-plugin, strictly following .specify/memory/constitution.md. The plugin enables Maven projects to publish existing CycloneDX JSON SBOMs to PIA (https://github.com/eclipse-csi/pia) through standard Maven goals and lifecycle integration." The complete request also lists ten user needs, the situations to cover, the delivery requirements and the scope.

## User Scenarios & Testing *(mandatory)*

Many Maven projects already produce an SBOM, the list of the components that their product contains.
This feature publishes it to PIA, which checks which project is publishing and passes the SBOM on to
the service that analyzes it. It is the main feature of the plugin.

Two other specifications complete it: [001](../001-secure-token-handling/spec.md) protects the
identity token that a CI job presents to PIA, and [002](../002-ci-pipeline-dependabot/spec.md)
defines the checks that every change to the plugin has to pass. Their requirements apply here.

### User Story 1 - Publish an existing SBOM from CI (Priority: P1)

A maintainer's build already produces an SBOM. They add the plugin to the project's POM, with the
address and the audience of their PIA installation, and a CI job publishes the SBOM. They write no
script and change nothing in the way the SBOM is produced.

**Why this priority**: This is what the plugin is for. The other stories make it safer or easier to
use.

**Independent Test**: In a single-module project, produce an SBOM in one job and publish it in
another one by calling the goal directly. The mock PIA receives the exact content of the file, once,
with the expected product name, product version and latest flag.

**Acceptance Scenarios**:

1. **Given** a project registered in PIA and an SBOM produced by an earlier job, **When** a CI job
   calls the publication goal directly, **Then** PIA receives the SBOM once and unchanged, and the
   build reports it as accepted, not as processed.
2. **Given** a project whose POM enables the publication, **When** a CI job runs `mvn deploy`,
   **Then** the SBOM is published in the `deploy` phase, after the build and its tests have
   succeeded.
3. **Given** a configuration without a product name, a product version or a latest flag, **When**
   the publication runs, **Then** PIA receives the project's artifactId and version and treats them
   as the latest version, and the plugin has shown these values before it sent anything.
4. **Given** a configuration that sets these three values, **When** the publication runs, **Then**
   PIA receives them instead of the defaults.
5. **Given** an SBOM that is missing, empty, malformed or not in the CycloneDX JSON format, **When**
   the publication runs, **Then** it fails before it obtains a token, and the message names the
   file, the problem and the correction, but quotes nothing from the file.
6. **Given** no address, **When** the publication runs, **Then** it fails, and the message names the
   option and the environment variable that can supply it. **Given** an address but no audience, the
   audience is the host of the address, and the plugin says so before it obtains a token.
7. **Given** a project that relies on the default name and version, and an SBOM that states another
   name or version, **When** the publication runs, **Then** it fails before it obtains a token, and
   the message shows both values and says how to configure the right one.
8. **Given** SBOMs in the versions 1.4, 1.5, 1.6 and 1.7 of CycloneDX, and one in a version that the
   plugin does not know, **When** each of them is published, **Then** PIA receives every file
   unchanged, and the plugin has shown which version each one states.
9. **Given** a project that relies on the default name and version, and an SBOM that states no name
   or no version, **When** the publication runs, **Then** it fails before it obtains a token, and
   the message says which value is missing and how to configure it.

---

### User Story 2 - Authenticate from any CI platform (Priority: P1)

The CI platform vouches for the project with a short-lived identity token (OIDC). The maintainer
stores no password and no API key, whether the job runs on GitHub Actions, GitLab CI, Jenkins or a
platform that the plugin does not know. PIA alone decides whether the project may publish.

**Why this priority**: Without an identity, PIA accepts nothing. A stolen token would let someone
else publish in the project's name.

**Independent Test**: Publish with the documented setup for GitHub Actions, GitLab CI, Jenkins and
an unknown platform, then with unsuitable tokens and with identities that the mock PIA refuses. Only
the first four publications are accepted, and no token appears in the output.

**Acceptance Scenarios**:

1. **Given** a GitHub Actions job that may request a token, **When** the publication runs, **Then**
   the plugin requests the token itself and PIA accepts the SBOM.
2. **Given** GitLab CI, Jenkins or an unknown platform, which supplies the token in an environment
   variable or a file, **When** the publication runs, **Then** PIA accepts the SBOM in the same way.
3. **Given** a value that is not an identity token, or a token for another audience, **When** the
   publication runs, **Then** nothing is sent to PIA, and the message says what is wrong without
   showing the value.
4. **Given** an expired token, or an identity that PIA does not know or does not accept, **When**
   the plugin sends the SBOM, **Then** PIA's refusal fails the build, and the message lists every
   possible cause without choosing one.
5. **Given** a job that cannot obtain a token, **When** the publication runs, **Then** it fails
   without trying another way to authenticate.
6. **Given** the most detailed logs, **When** a publication succeeds, or fails in any way described
   in this specification, **Then** the output contains neither the token nor the credential used to
   request it.

---

### User Story 3 - Never publish by accident (Priority: P1)

A developer builds the project on their own machine, or inherits the plugin from a parent POM
without knowing it. Nothing is published, because the plugin publishes only where somebody has
enabled it. Where it is enabled, one option is enough to skip the publication, and another one
leaves out SNAPSHOT versions.

**Why this priority**: PIA cannot withdraw an SBOM, so an accidental publication is worse than a
missing one.

**Independent Test**: Run ordinary local builds in a project that inherits the plugin, first without
enabling the publication and then with it. Then run a complete build with the skip option, and a
complete build of a SNAPSHOT version with the option that leaves such versions out. The mock PIA
receives no connection.

**Acceptance Scenarios**:

1. **Given** a project that declares or inherits the plugin without enabling the publication,
   **When** any build runs, including `mvn deploy`, **Then** nothing is published. If the goal was
   due to run, the plugin says in one line that the publication is not enabled.
2. **Given** a project that enables the publication in the default phase, **When** a developer runs
   `mvn verify` or `mvn install`, **Then** nothing is published and no token is requested.
3. **Given** a project that enables the publication, **When** a build runs with the plugin's skip
   option, **Then** nothing is checked, read or published, and the plugin says that the publication
   was skipped.
4. **Given** a project whose POMs and parent POMs do not configure the plugin, **When** somebody
   calls the goal directly, **Then** it fails without publishing and explains how to configure the
   plugin.
5. **Given** a project that enables the publication, **When** a test fails during the build,
   **Then** nothing is published.
6. **Given** a skip option, an option for SNAPSHOT versions or a dry-run option whose value is
   neither `true` nor `false`, or uses an undefined property, **When** the publication runs,
   **Then** it fails before it obtains a token, and the message names the option and its valid
   values.
7. **Given** a project that enables the publication and leaves out SNAPSHOT versions, **When** it
   builds the version `1.1.0-SNAPSHOT` and later `1.1.0`, **Then** the first build succeeds,
   publishes nothing and gives the reason in one line, and the second one publishes.
8. **Given** the same option and a separate publication job that does not know the release version,
   so that its project still has the version `1.1.0-SNAPSHOT`, **When** the SBOM states the version
   `1.1.0`, **Then** the publication fails and shows both versions, instead of leaving the SBOM out.
9. **Given** a POM that sets the skip option or the dry run to `false`, **When** a publication
   starts with this option set to `true` on the command line, **Then** the plugin obtains no token
   and sends nothing.

---

### User Story 4 - Know what a failed publication has done (Priority: P1)

A publication fails. The message tells the maintainer which step failed, what to do next and, above
all, whether PIA may have stored the SBOM anyway. They can then decide whether to publish again.

**Why this priority**: PIA reports some errors after the SBOM has been stored, and publishing again
may duplicate it. A wrong message would lead to duplicates or to missing SBOMs.

**Independent Test**: Make the mock PIA give each answer of the table in FR-025, answer too late,
drop the connection and be unreachable. Each time, the plugin reports the category and the outcome
of the table, and the mock PIA receives the SBOM at most once.

**Acceptance Scenarios**:

1. **Given** a PIA that does not answer in time, or a connection lost after sending has begun,
   **When** the publication runs, **Then** the plugin reports an unknown outcome, warns that the
   SBOM may have been stored and does not send it again.
2. **Given** an error in PIA or in the service behind it (500 or 502), **When** the publication
   runs, **Then** the plugin reports an unknown outcome in the same way and shows PIA's request ID.
3. **Given** a PIA that cannot be reached, **When** the publication runs, **Then** the plugin tries
   a limited number of times, then fails and says that nothing was sent.
4. **Given** a request that PIA finds invalid (422), **When** the publication runs, **Then** the
   plugin reports an invalid request with PIA's explanation, and does not call it an authorization
   problem.
5. **Given** a server that redirects to another address, **When** the publication runs, **Then** the
   plugin sends nothing to that address, shows it and asks the maintainer to check the configured
   one.
6. **Given** a server that reports a success but does not answer like PIA, such as a login page,
   **When** the publication runs, **Then** the plugin reports an unknown outcome, not a success.
7. **Given** an error text that is very long, contains control characters or repeats the token,
   **When** the plugin shows it, **Then** the text is shortened and harmless, and does not contain
   the token.
8. **Given** three selected SBOMs, **When** the CI platform stops the job while the plugin waits for
   the second answer, **Then** the log shows the first SBOM as accepted and the second one as being
   sent.

---

### User Story 5 - Publish the right SBOMs of a multi-module project (Priority: P2)

A project with several modules produces an SBOM for the whole product and one for each module. The
maintainer selects those to publish, often only the first one. They list the files or a pattern in
the root project, or let a module select its own SBOM in its own POM. The plugin publishes these and
no others, once each, and only if the whole build has succeeded.

**Why this priority**: Many Maven projects have several modules. This story comes second because a
single-module project can publish without it.

**Independent Test**: In a project with several modules that uses the CycloneDX Maven plugin, select
SBOMs by path, by pattern and in the POM of a module. Build the project normally, in parallel, with
a failing module and with an SBOM that PIA refuses. The mock PIA never receives an SBOM that was not
selected, and never the same one twice in a build.

**Acceptance Scenarios**:

1. **Given** a root project that lists only the SBOM of the whole product, **When** its build
   publishes, **Then** PIA receives this SBOM once, after all modules have been built and tested,
   and receives no SBOM of a module.
2. **Given** a root project that lists the pattern `*/target/bom.json`, **When** the publication
   runs, **Then** the plugin shows every SBOM that the pattern finds before it sends the first one,
   and PIA receives each of them once, under the artifactId and the version of its module.
3. **Given** a root project that sets a product name for the SBOM of the whole product, and a module
   that selects its SBOM in its own POM without a product name, **When** a build of the whole
   project publishes, **Then** PIA receives each of the two SBOMs once, that of the module under the
   artifactId of the module.
4. **Given** a multi-module project that selects no SBOM, or only by a pattern that finds none,
   **When** the publication runs, **Then** it fails without publishing, and the message explains how
   to select one.
5. **Given** two selected SBOMs, one of them missing or malformed, **When** the publication runs,
   **Then** neither is published.
6. **Given** a file that is selected twice, for example by the root project and by a module, or two
   SBOMs with the same product name and version, **When** the publication runs, **Then** nothing is
   published, and the message names the files and the places where they are selected.
7. **Given** a module that fails and a Maven option to continue with the others, **When** the build
   ends, **Then** nothing has been published, not even the SBOM that a successful module selects
   itself.
8. **Given** a parallel build whose modules all inherit the plugin's configuration, **When** it
   publishes, **Then** each selected SBOM is published once.
9. **Given** three selected SBOMs, **When** PIA accepts the first and refuses the second, **Then**
   the third is not sent, the build fails, and the message lists one SBOM as accepted, one as not
   published and one as not attempted.
10. **Given** a module that selects its SBOM in its own POM, **When** the publication is started in
    the folder of this module, or in a build limited to it, **Then** only this SBOM is published,
    and the plugin says that the list of the root project does not apply.
11. **Given** a module that only inherits the list of the root project, **When** the publication is
    started in its folder, or in a build limited to it, **Then** nothing is published, and the
    message explains how to publish from the root project or to select an SBOM in the module.
12. **Given** a module that sets the plugin's skip option, **When** a pattern of the root project
    finds its SBOM, **Then** the plugin leaves this SBOM out, says so and publishes the others.
13. **Given** a pattern that also finds the SBOM of a module that is not in the build, **When** the
    publication runs, **Then** nothing is published, and the message names this file and explains
    how to correct the selection.
14. **Given** the pattern `**/target/bom.json`, **When** it is used unchanged in a single-module
    project, in a project with modules at several levels and in one whose root project has no SBOM,
    **Then** PIA receives every SBOM of these three projects once.
15. **Given** a build that leaves out SNAPSHOT versions, and in which a single module still has such
    a version, **When** it publishes, **Then** the plugin leaves out the SBOM of this module, says
    so and publishes the others.

---

### User Story 6 - Check everything without publishing (Priority: P2)

Before they change the CI, a maintainer starts a dry run on their own machine. It makes all the
local checks, shows what would be published and where, and sends nothing.

**Why this priority**: It finds configuration mistakes in seconds, where CI would need one run for
each. Projects can publish without it.

**Independent Test**: On a machine without network access, start a dry run on a correct project, and
on one project for each kind of input error. It finds the same errors as a real publication.

**Acceptance Scenarios**:

1. **Given** a correct project that has not enabled the publication yet, **When** a dry run runs
   without a token and without network access, **Then** it succeeds and shows, for each SBOM, the
   file with its checksum, the version of CycloneDX, the product name, the product version, the
   latest flag, the address and the audience.
2. **Given** an error in the configuration or in an SBOM, **When** a dry run runs, **Then** it fails
   with the same message as a publication.
3. **Given** a dry run that succeeds, **When** the maintainer reads its result, **Then** it says
   that the identity, the registration and the access to PIA have not been checked.
4. **Given** a project that leaves out SNAPSHOT versions, **When** a dry run runs on such a version,
   **Then** it makes the same checks as for a release, shows the same values, and says that a
   publication would leave this version out.

---

### User Story 7 - Offer the publication through a parent POM (Priority: P2)

The maintainers of a parent POM that many projects share add the plugin once, with the address and
the audience of PIA and the SBOMs to publish. They can also enable the publication there, in a
profile that a CI job activates by setting an environment variable to `true`. A project then only
has to use the new version of its parent, and sets only the values that differ. All other builds
stay as they are.

**Why this priority**: It spares many projects the same configuration. A project can also do without
it and configure the plugin itself.

**Independent Test**: Add the plugin to a parent POM that runs the CycloneDX Maven plugin only in
its release profile, together with a profile that enables the publication when an environment
variable has the value `true`. One project only inherits from it, and another one also sets its own
product name. Without the variable, or with the value `false`, neither of them publishes. With
`true`, the first publishes with the inherited values, and the second with its own name.

**Acceptance Scenarios**:

1. **Given** a parent POM that already produces SBOMs with the CycloneDX Maven plugin, **When** its
   maintainers add this plugin and its configuration, **Then** nothing else in the parent changes,
   and the projects that do not enable the publication build as before.
2. **Given** a project whose parent POM configures the plugin without enabling the publication,
   **When** the project enables it with one setting, **Then** its SBOM is published to the inherited
   address.
3. **Given** a project that sets its own product name or address, **When** the publication runs,
   **Then** its values replace the inherited ones.
4. **Given** a parent POM that runs and enables the publication only in a profile, **When** a
   project builds without this profile, **Then** nothing is published, and Maven does not even load
   the plugin.
5. **Given** a parent POM that sets a product name for its own SBOM, **When** a project that
   inherits from it publishes without a name of its own, **Then** PIA receives the artifactId of
   this project, and the plugin says that it has ignored the inherited name.
6. **Given** a parent POM whose profile is activated by an environment variable, and a project that
   has changed only the version of its parent, **When** a CI job sets this variable to `true` and
   releases the project, **Then** PIA receives each SBOM of the project once, under the artifactId
   and the version of its module.
7. **Given** a release that one job stages and a later job makes public, **When** only the later job
   enables the publication, with the SBOM that was staged, **Then** PIA receives nothing from the
   first job, and exactly the staged SBOM from the later one.
8. **Given** a parent POM that configures the plugin, and a multi-module project that has changed
   only the version of its parent, **When** a separate job that has only the POMs of the project and
   the SBOMs of the release calls the goal directly, **Then** PIA receives each SBOM once, and no
   other goal runs.
9. **Given** the parent POM of scenario 6, **When** a CI job sets the variable to `false`, **Then**
   nothing is published, and Maven does not even load the plugin.
10. **Given** a version that was staged, given up and staged again, **When** the later job
    publishes, **Then** PIA receives the SBOM of the attempt that has become public, even if the job
    still has a copy of the other one.
11. **Given** files from a build job that contain a `.mvn` folder or a changed POM next to the
    SBOMs, **When** the documented publication job runs, **Then** it takes only the SBOMs, and
    nothing else reaches the folder in which Maven runs.

---

### User Story 8 - Release the plugin through Maven Central (Priority: P3)

A maintainer releases a new version of the plugin under the namespace `org.eclipse.csi`. A workflow
checks everything that will be released, publishes it on Maven Central once it is authorized, and
announces a success only when the version is really available. If the maintainer wants it, the
workflow also publishes the version on GitHub Packages, the package registry of the repository.

**Why this priority**: An incomplete or compromised release would reach every project that uses the
plugin, and Maven Central never removes a version. This story comes last because the others have to
work before there is something to release. It describes the target: the current repository is
temporary and has no access to the namespace yet. Until then, only test versions can be published,
and only on GitHub Packages.

**Independent Test**: Take a test version up to the end of the validation, once complete and once
without a signature, and drop it before publication. Only the complete one passes. As long as the
project has no access to the namespace, this part ends with the workflow's own checks. Then try to
publish a release from a pull request, to start the workflow on a tag, and to authorize a release
that you have started yourself: all three are refused. Finally, publish a test version on GitHub
Packages only, and use it in a sample project.

**Acceptance Scenarios**:

1. **Given** a version that is ready, **When** one maintainer starts the release and another one
   authorizes it, **Then** the workflow validates it, publishes it, and reports a success only when
   Maven Central shows the version as published.
2. **Given** a release that lacks a file, a signature or required project information, **When** the
   workflow validates it, **Then** it stops before anything is published and names what is missing.
3. **Given** a pull request or an ordinary build, **When** it tries to publish a release, **Then**
   it has neither the credentials nor the right to do so.
4. **Given** a publication whose status cannot be read, **When** the workflow ends, **Then** it
   reports the status as unknown and does not publish again by itself.
5. **Given** a published version, **When** somebody builds its tag again, **Then** they obtain the
   same files, except for the documented differences.
6. **Given** a repository without access to the namespace, **When** a maintainer starts a release,
   **Then** the workflow checks the release, sends nothing to Maven Central and says that the access
   is missing.
7. **Given** a tag on a commit that has not been merged, **When** a maintainer starts the release,
   **Then** the workflow stops before the credentials are available and says that the commit has not
   been merged.
8. **Given** a build dependency or a test that has been compromised, **When** it runs during a
   release, **Then** it can reach neither the signing key nor the publishing credentials, not even
   through a cache or a file that it leaves behind.
9. **Given** a release that the maintainer also wants on GitHub Packages, **When** Maven Central
   shows it as published, **Then** the workflow publishes the same files on GitHub Packages and
   reports the two results separately.
10. **Given** a release that is on Maven Central but whose publication on GitHub Packages failed,
    perhaps after some files were stored, **When** a maintainer starts the workflow again, **Then**
    it takes the files from Maven Central, adds those that are missing on GitHub Packages, and
    publishes nothing on Maven Central.
11. **Given** a repository without access to the namespace, **When** a maintainer publishes on
    GitHub Packages only, **Then** a test version such as `1.0.0-beta.1` is accepted after the same
    checks and the same authorization, and a version such as `1.0.0` is refused.
12. **Given** a tag on a commit that contains a changed release workflow, **When** somebody starts
    the workflow on this tag, **Then** the protected environment refuses the run, and nobody can
    authorize it.

---

### Edge Cases

- **An option uses a Maven property that is not defined.** Maven then silently applies the default,
  or leaves `${…}` in the value. An address written in the POM could thus be replaced by the one in
  the environment. The plugin refuses the option instead (FR-009). Maven also reads values such as
  `yes` or `snapshots` as `false`, so a misspelled skip option would not prevent the publication.
  The plugin refuses such a value as well (FR-016). Maven's deploy plugin accepts `snapshots`. For
  this value, the message therefore names the option that leaves out SNAPSHOT versions.
- **The SBOM belongs to another product or version**, for example because it comes from an older
  build, or because the build set its version on the command line and the publication job did not.
  If the project relies on the default name and version, the plugin refuses the SBOM. If the project
  has configured the value that differs, the plugin does not refuse it, but shows both values
  (FR-016).
- **The SBOM does not say what it describes**, because the tool that produced it leaves out the name
  or the version. The plugin cannot tell whether it is the right one, and refuses it until the
  project has configured the missing value (FR-016).
- **A maintenance release follows a newer version.** PIA treats every upload as the latest version
  unless told otherwise. The project has to turn the latest flag off, once for all its SBOMs, and
  the documentation says so. If it forgets this, publishing the version again does not help, because
  Dependency-Track reads the flag only for a new version. The mark stays until it is corrected in
  this service or a newer version is published.
- **The same profile deploys SNAPSHOT versions and releases.** Each SNAPSHOT version would then
  become the latest version in PIA. An option leaves them out (FR-004). The plugin still checks
  them, so that mistakes show up before the release.
- **A release is staged first and becomes public later.** An SBOM that is published during the
  staging stays in PIA as the latest version, even if the release is abandoned. The documentation
  shows how to publish it only when the release becomes public (FR-033). If the same version is
  staged again, the SBOM has to come from the attempt that becomes public.
- **The address is that of the upload service itself**, as in PIA's own examples. The plugin refuses
  it and shows the address to use.
- **A pattern finds fewer SBOMs than expected**, for example because a module has not produced any
  or lies in a deeper folder. The plugin cannot know this and fails only if the pattern finds none.
  It shows every SBOM that it has found. A maintainer who needs all of them lists them one by one.
- **A pattern finds an SBOM that is not meant for PIA**, such as that of a test module. A dry run
  shows it. The skip option, set in this module, leaves it out.
- **A module selects its SBOM without a product name, and the root project sets one for its own.**
  Maven then hands this name to the module as well, and the SBOM of the module would be published as
  the whole product. The plugin uses the artifactId of the module instead (FR-013).
- **A project in another repository has the root POM of a product as its parent.** It then inherits
  the product name that this POM sets for its own SBOM. The plugin ignores this name, says so and
  uses the artifactId of the project (FR-010).
- **Two repositories have a module with the same artifactId**, such as `parent` or `all`. If they
  belong to different projects in PIA, PIA refuses the second one. If they belong to the same
  project, PIA accepts both, and each of them replaces the SBOM or the latest version of the other
  one. In both cases, the second repository registers another name and sets it in its own list of
  SBOMs, which replaces the inherited one (FR-010).
- **The build does not contain the module to which an SBOM belongs**, for example because of Maven's
  `-N` option, because only an inactive profile declares the module, or because an older version has
  left its folder behind. The plugin does not guess the product name and the version. If they are
  not configured, it fails, names the file and asks the maintainer to set them, to include the
  module or to correct the selection (FR-008).
- **The publication fails after the project's artifacts have been deployed.** The build fails,
  although the artifacts are available. The maintainer publishes the same SBOM with a direct call,
  without building again.
- **A later step of the build fails after the publication.** The SBOM stays in PIA. The
  documentation explains how to make the publication the last step.
- **The release job does not reach the `deploy` phase**, because it calls the goals of other plugins
  directly. The publication does not run, and the plugin cannot say so. Such a job has to call the
  publication goal as well, or leave it to a separate job.
- **A job that has published runs again.** It publishes again, because PIA does not recognize an
  SBOM that it has already received. With the same file, the stored SBOM stays as it is. If the job
  has built the SBOM again, the new file replaces that of the release.
- **The build job hands over more than the SBOMs**, such as a `.mvn` folder or a changed POM.
  Unpacked over the project, these files would run code that can read the token. The documented
  publication job therefore takes only the SBOMs (FR-033).
- **A project publishes in an earlier phase**, such as `verify`. Its local builds then try to
  publish and fail because they have no token. The documentation advises such projects to enable the
  publication only in a profile for CI.
- **Maven works offline.** The publication fails before it obtains a token. A dry run works.
- **The SBOM is very large.** The plugin sets no limit of its own. If a server refuses the SBOM, the
  message shows its size.

## Requirements *(mandatory)*

The numbers in parentheses are the principles of the
[constitution](../../.specify/memory/constitution.md) that each requirement implements.

### Functional Requirements

**Enabling the publication**

- **FR-001**: Publication MUST be off by default. Adding the plugin to a POM, or inheriting it, MUST
  NOT be enough. A build MUST publish the SBOMs that a project selects only if the POM of this
  project, a parent POM or an active profile enables the publication. (II)
- **FR-002**: The publication goal MUST also work when it is called directly, on SBOMs produced
  earlier and without building the project. A direct call needs no other activation, but a POM of
  the project or a parent POM has to configure the plugin. Otherwise the goal MUST fail without
  publishing. (II)
- **FR-003**: In a build, the publication MUST run in the `deploy` phase unless the project chooses
  another one. This phase comes after the one in which the CycloneDX Maven plugin produces the SBOM
  by default. An ordinary local build, such as `mvn verify` or `mvn install`, does not reach it and
  MUST NOT publish anything. (II)
- **FR-004**: The plugin MUST have its own skip option, which takes precedence over all its other
  options. When it is set, the plugin MUST NOT check, read or send anything. When it is set for a
  module only, this applies to the SBOMs of this module, even if the root project selects them, and
  to those in its folder that belong to no project (FR-008). The skip options of other plugins, such
  as `maven.deploy.skip`, MUST have no effect on the publication, and the documentation MUST say so.
  A second option, off by default, MUST leave out SNAPSHOT versions: the plugin makes all its checks
  as usual, but MUST NOT send an SBOM whose product version is a SNAPSHOT version. If nothing else
  is left to send, it MUST NOT obtain a token. If the command line sets the skip option, this second
  option or the dry run (FR-018) to `true`, it MUST take effect even if a POM sets it to `false`.
  Maven alone would then ignore the command line. (II)
- **FR-005**: If the goal runs for a project but publishes nothing for it, the plugin MUST say so in
  one line and give the reason: the publication is skipped or not enabled, it leaves out SNAPSHOT
  versions, or the project selects no SBOM itself. (II, IV)

**Configuring the publication**

- **FR-006**: The address (endpoint) of the PIA installation MUST have no default. The address and
  the audience each come from the plugin configuration or from a documented environment variable.
  The configuration MUST take precedence. If neither supplies an audience, it MUST be the host of
  the address, in lower case, without the port, the path and a dot at the end. An audience that the
  configuration sets without a complete value is a mistake, and the plugin MUST NOT replace it.
  Nothing else supplies one of the two values. Before it obtains a token, the plugin MUST show both
  values and where each one comes from. If PIA answers with 401 and the audience comes from the
  address, the message MUST say so and name the option and the variable that set another one. All
  the SBOMs of a build MUST go to the same installation: if the projects that select them have
  different addresses or audiences, the publication MUST fail. (I, III)
- **FR-007**: The configured address is the base address of the installation, and the plugin MUST
  add the path of the service itself, so that the same address can serve later PIA services. It MUST
  refuse an address that already contains this path, a user name or a password, and MUST NOT show
  this user name or password. (I, III)
- **FR-008**: The product name, the product version and the latest flag MUST be configurable for
  each SBOM. The defaults are:
  - for the name and the version, the artifactId and the version of the project to which the SBOM
    belongs. This is the module that selects it in its own POM, or the project in the build whose
    build folder (`target` by default) contains it. In a single-module project, an SBOM that is
    given by its path always belongs to the project;
  - for the flag, the default of PIA: the upload becomes the latest version. A project MUST also be
    able to set the flag once for all the SBOMs of a build, for example for a maintenance release.
    The flag set for one SBOM takes precedence over this one.

  If an SBOM belongs to no project in the build, its name and its version have to be configured.
  Otherwise the publication MUST fail, and MUST NOT use those of another project. Before it sends
  the first SBOM, the plugin MUST show the file with its SHA-256 checksum, the version of CycloneDX,
  the product name, the product version and the latest flag of every selected SBOM. For a default
  name, it MUST also show the groupId of the project from which the name comes. It MUST present the
  flag as a request, because the service behind PIA may ignore it for a version that already exists.
  (III)
- **FR-009**: If the configuration sets an option of the plugin, but Maven finds no complete value
  for it, because it is empty or uses an undefined property, the plugin MUST fail. It MUST NOT use
  the default or the environment variable instead. This applies to every option, except to a name or
  a version that the plugin ignores (FR-010). (I, II)
- **FR-010**: A project MUST be able to inherit every option from a parent POM and to replace each
  inherited value, with two exceptions. The product name and the product version of an SBOM MUST
  take effect only if the project that selects it sets them in its own POM, or if they are given on
  the command line. If a selected SBOM would inherit one, the plugin MUST ignore it, whatever its
  value, and MUST say so. FR-013 defines the other exception, for modules. A parent POM MUST be able
  to contain the complete configuration, including the activation, so that its projects need no
  setting of their own. The publication MUST NOT require a script or a change to the production of
  the SBOM. (II)

**Choosing and checking the SBOMs**

- **FR-011**: The plugin MUST publish only CycloneDX JSON files that already exist. It MUST NOT
  create, complete or change an SBOM, and PIA MUST receive exactly the content that the plugin has
  checked. The plugin MUST support the versions 1.4, 1.5, 1.6 and 1.7 of CycloneDX. It MUST NOT
  refuse a file only because it states another version, because this decision belongs to the service
  behind PIA. (II, III)
- **FR-012**: A project MUST be able to select an SBOM by the path of its file, or several at once
  by a pattern for the files in its folder and in the folders below, such as `**/target/bom.json`.
  Patterns MUST use Maven's usual notation. A path or a pattern that finds no file MUST count as a
  missing SBOM. In a single-module project, the default MUST be the JSON file that the CycloneDX
  Maven plugin produces by default. (II)
- **FR-013**: In a multi-module project, SBOMs MUST be selectable in two ways, which can be
  combined:
  - in the list of the root project, which can contain the SBOMs of its modules and can come from a
    parent POM, except for the names and the versions in it (FR-010);
  - in a module's own POM, for the SBOMs of this module.

  There MUST be no default: the plugin MUST NOT publish any other SBOM, and the publication MUST
  fail if none is selected. A module MUST NOT inherit a selection, neither the files nor the product
  name, the product version and the latest flag that go with them. (II, III)
- **FR-014**: If a build does not contain the root project, because it was started in the folder of
  a module or is limited to some modules, the list of the root project MUST NOT apply. The plugin
  MUST publish only the SBOMs that the modules in this build select themselves, and MUST say so. If
  they select none, the publication MUST fail, and the message MUST explain how to publish from the
  root project. (II)
- **FR-015**: The plugin MUST publish each selected SBOM at most once per build, even if the build
  is parallel or runs the goal several times. It MUST refuse to publish if the same file is selected
  twice, in one project or in two, or if two SBOMs have the same product name and version. (II)
- **FR-016**: Before it obtains a token, the plugin MUST check that:
  - the address is set and valid, and an audience that is set has a complete value;
  - each path and each pattern finds a file, and each selected file can be read and contains
    well-formed JSON that identifies itself as CycloneDX and states the version of this format;
  - every SBOM states the default name and version of FR-008 for its main component, unless the
    project has configured the value that differs or is missing;
  - each product name and version is not empty and has only printable characters, as PIA requires;
  - each option that can only be on or off is either `true` or `false`: the latest flag, the skip
    option, the option for SNAPSHOT versions, the dry run and the activation.

  If these options show that there is nothing to do, for example because the publication is skipped
  or not enabled, the plugin MUST NOT make any other check. Otherwise it MUST report all the
  problems together. If a name or a version is missing in the SBOM or differs from the default, the
  message MUST show this and say how to configure the right one. The plugin MUST NOT quote anything
  else from a refused file, because the wrong file could contain a secret. If the project has
  configured the name or the version and the SBOM states another one, the plugin MUST show both. It
  MUST warn if the versions differ, or if the stated name is not the default name of FR-008 either.
  A name or a version that is given on the command line applies to all SBOMs: if several are
  selected, the plugin MUST refuse each one that states another name or version. (I, II, III, IV)
- **FR-017**: The first upload MUST start only when these checks have succeeded and, in a build,
  every module has been built and tested successfully. This also applies to an SBOM that a module
  selects itself. If a module has failed, the plugin MUST NOT upload anything, even if Maven
  continues with the others. (II)
- **FR-018**: A dry run MUST make every check that a publication makes before it obtains a token,
  and MUST show what would be published and where, and which SNAPSHOT versions would be left out. It
  MUST NOT contact PIA or a token service, or read a token. It MUST work without enabling the
  publication, and MUST say that it has not checked the identity, the registration or the access to
  PIA. (IV)

**Sending the SBOMs**

- **FR-019**: The plugin MUST obtain, check, use and protect the identity token as specification 001
  requires. This applies to GitHub Actions, GitLab CI, Jenkins and any other platform that supplies
  a suitable token in an environment variable or a file. The plugin MUST NOT offer another way to
  authenticate. (I, IX)
- **FR-020**: Of PIA's services, the plugin MUST call only the one for SBOM uploads,
  `POST /v1/upload/sbom`. It MUST send it only the token, the product name, the product version, the
  SBOM and the latest flag. It MUST NOT contact a service behind PIA. (I, III)
- **FR-021**: The decision whether a project may publish belongs to PIA. The plugin MUST NOT refuse
  a publication because of the CI platform, the event, the branch or a product that may not be
  registered. (I, III, IX)
- **FR-022**: The plugin MUST limit the time that it waits for a connection and for an answer. Both
  limits MUST be configurable and documented. By default, the limit for the answer MUST be longer
  than the time that PIA allows itself, about one minute today. (IV)
- **FR-023**: The plugin MUST repeat an upload by itself only if no connection to PIA was
  established, and only a limited number of times. Once it has begun to send an SBOM, it MUST NOT
  send it again. (IV)
- **FR-024**: The plugin MUST send several SBOMs one after the other and MUST stop at the first one
  that is not accepted. The order MUST be the same even in a parallel build: first the SBOMs of the
  root project's list, then those that the modules select themselves, in Maven's build order. Within
  a project, it is the order of its list, with the files of a pattern in alphabetical order. (II,
  IV)

**Reporting the outcome**

- **FR-025**: The plugin MUST say when it begins to send an SBOM, and MUST report the category and
  the outcome of this table as soon as it knows them. The log of a stopped job thus shows which SBOM
  may have been stored. "Not published" means that the SBOM has not been stored, and "unknown" that
  it may have been. (III, IV)

  | What the plugin sees | Category | Outcome |
  | --- | --- | --- |
  | 200 with the content that PIA documents | Success | Accepted |
  | 401 | Authentication or authorization | Not published |
  | 422 | Invalid request | Not published |
  | Any other 4xx | Refusal by PIA, the service behind it or a server in between | Not published |
  | 3xx | Redirect | Not published |
  | 500, 502 or any other 5xx | Server error | Unknown |
  | Any other answer, such as a 200 with other content | Unexpected answer | Unknown |
  | No complete answer once sending has begun | Transport error | Unknown |
  | No connection, or a server whose identity cannot be verified | Transport error | Not published |

- **FR-026**: The plugin MUST report an accepted SBOM as accepted, never as processed. It MUST show
  the address that PIA gives for following the processing, and MUST NOT contact it. (I, III)
- **FR-027**: If an answer can have several causes, the message MUST list them all and MUST NOT
  present one as certain. For a 401, they are: an invalid or expired token; an audience that the
  installation does not expect; a platform, instance, repository, project or event that it does not
  accept; a token service that PIA cannot reach; a product that is not registered under exactly this
  name; and a refusal by the service behind PIA. (III)
- **FR-028**: Every failure MUST fail the build. The message MUST give the failing step, the SBOM,
  the category, the outcome and what to do next. It MUST give the request ID of PIA's answer, or say
  that an answer without one may come from another server, such as a proxy. If the outcome is
  unknown, it MUST warn that the SBOM may have been stored, that publishing it again may duplicate
  it, and that another file under the same name and version may replace it. If the service behind
  PIA may have refused the SBOM, the message MUST say that this service may have created the version
  all the same, without an SBOM and marked as the latest, and that publishing again does not remove
  this mark. It MUST also show the version of CycloneDX that the SBOM states, because the service
  may not accept it. (III, IV)
- **FR-029**: Text that comes from a server or from an SBOM MUST be shortened and cleaned before it
  is shown, so that it can neither imitate other log lines nor trigger a command of the CI platform.
  The names of the files that a pattern finds MUST be cleaned in the same way, because the build job
  has chosen them. The plugin's decisions MUST NOT depend on the wording of PIA's messages.
  (I, III, IV)
- **FR-030**: If several SBOMs are selected, the plugin MUST end with the outcome of each one:
  accepted, not published, unknown or not attempted. It MUST NOT suggest that they are published
  either all together or not at all. If some were accepted, it MUST say that a new run sends them
  again. (II)

**Testing and documenting**

- **FR-031**: Automated tests MUST run real Maven builds, with a single module and with several,
  against a mock PIA server that follows the contract baseline of the constitution. At least one
  build MUST produce its SBOMs with the CycloneDX Maven plugin, configured in a release profile of a
  parent POM. The other SBOMs MUST be valid for the version of CycloneDX that they state, unless a
  test needs an invalid one. The tests MUST cover every scenario of Stories 1 to 7, the edge cases
  and every row of the table in FR-025. The tests of failures MUST also run with the most detailed
  logs and find no token in the output. (VI, VIII)
- **FR-032**: These tests MUST be part of the checks of specification 002 and MUST NOT need a real
  PIA or real credentials. An optional end-to-end test against a test PIA, in a separately
  authorized GitHub Actions workflow, MUST be documented. (VI, VIII)
- **FR-033**: The documentation MUST contain:
  - how to install the plugin, its goal and default phase, and every option and environment variable
    with its default;
  - the diagrams of the architecture that FR-044 defines;
  - how to use a version from GitHub Packages, which asks for a GitHub token even for a public
    package, with a configuration that asks Maven Central first, so that GitHub Packages supplies
    only this plugin;
  - how to check the signature of the plugin with the fingerprint of the key, that the signature
    does not cover the libraries that the plugin needs, and why Maven Central is the recommended
    source;
  - how to add the plugin to an existing parent POM, with a complete example: one configuration that
    serves both a build and a direct call, a pattern that fits projects with and without modules,
    and a profile that enables the publication only if an environment variable has the value `true`,
    because Maven would otherwise also accept `false`;
  - how to select the SBOMs of a multi-module project in a list, by a pattern or in the modules, and
    that a pattern cannot tell that an SBOM is missing;
  - how to publish a maintenance release, and that publishing it again cannot correct a wrong latest
    mark;
  - how to make the publication the last step of a build, and what to do if the release job does not
    reach the `deploy` phase;
  - how to leave out SNAPSHOT versions, and how to publish the SBOM of a staged release only when
    the release becomes public. A standard Maven plugin can copy the file from the repository in
    which the release has become public. The job starts with an empty local Maven repository,
    because Maven would otherwise take a file that it already has, even that of an attempt that was
    given up;
  - which versions of CycloneDX the plugin supports, and that the service behind PIA decides which
    ones it accepts;
  - where to set the environment variables so that no build job can change them;
  - the publication job for GitHub Actions, GitLab CI, Jenkins and a platform that the plugin does
    not know (001, FR-018). If it takes over several SBOMs, nothing but these files may reach the
    folder in which Maven runs, because another file of the build job, such as `.mvn/maven.config`,
    could run code that can read the token;
  - the difference between the platforms that the plugin supports and those that a PIA installation
    accepts;
  - who registers the project, the repositories that publish for it (on Jenkins, the instance) and
    its products in PIA before the first publication, that a project can publish only these
    products, under exactly the same name, and that each name has to be unique among all the
    repositories of a project in PIA, because PIA does not refuse a second use. A dry run shows the
    names to compare;
  - that an accepted SBOM is not processed yet, that PIA does not attest its content, and that
    another file under the same name and version may replace it, so that only the file of the
    release may be published again;
  - a troubleshooting guide for every row of the table in FR-025, the CI events that PIA refuses and
    the safe use of debug logs. (II, III, VII, IX)

**Releasing the plugin**

- **FR-034**: Releases MUST be published on Maven Central under the namespace `org.eclipse.csi`,
  through the Publisher Portal and with the official `central-publishing-maven-plugin`. Only a
  release workflow MAY publish them. It MUST be started by a maintainer, wait until another
  maintainer authorizes it in a protected environment, and have no more rights than it needs. The
  person who starts a release MUST NOT be able to authorize it, and administrators MUST NOT be able
  to bypass this. The workflow MUST run from the protected main branch and be told which tag to
  release. The environment MUST accept no other branch and no tag, because a run that starts there
  uses the workflow file that it finds there. (VIII)
- **FR-035**: A release MUST contain the plugin JAR, the POM, the sources JAR, the Javadoc JAR, a
  signature and checksums for each of them, and the project information that Maven Central requires.
  The license is the EPL-2.0: the project information MUST name it, and the repository, the plugin
  JAR and the sources JAR MUST contain its text. A release MUST be built from a tagged commit that
  has been merged into the protected main branch or a protected release branch and has passed all
  the checks of specification 002. A commit counts as merged only if it came through a pull request
  that a maintainer has approved; the name of a branch or a tag proves nothing. Its tag MUST be
  protected against changes and deletion, and the release MUST name the commit from which it was
  built. The workflow MUST check the commit and the tag before the credentials are available, and
  everything else before it publishes. It MUST publish only files built from the commit that was
  checked and authorized. (VIII)
- **FR-036**: The workflow MUST treat the validation, the publication and the check of the
  publication status as separate steps. It MUST report a success only when Maven Central states that
  the version is published. If it cannot find out, it MUST say so and MUST NOT publish again by
  itself. When a release is started again, the workflow MUST first find out what became of the
  earlier attempt. It MUST stop if it cannot, or if the version is already published or being
  published, unless only GitHub Packages is missing (FR-042). It MUST NOT publish files that an
  earlier attempt has uploaded without publishing them, and MUST remove them, because somebody could
  still publish them by hand. (VIII)
- **FR-037**: The publishing credentials and the signing key MUST be available only in the protected
  environment of the release workflow. They MUST NOT be in the repository or in a log, or available
  to pull requests and ordinary builds. The plugin MUST be built and tested in a job that does not
  have them. The job that has them MUST take the finished files and MUST check that they are
  unchanged before it signs them. It MUST stop if one is missing, and MUST NOT build it itself. It
  MUST use the POM of the authorized commit, and no cache, local Maven repository or folder in which
  a build has written. Apart from the pinned steps of the workflow, it MUST run only Maven and the
  pinned plugins that package, sign and publish. (VIII)
- **FR-038**: Building the tag of a release again SHOULD give identical files. Known exceptions MUST
  be documented. (VIII)
- **FR-039**: Releases MUST follow Semantic Versioning. An incompatible change to the goal, its
  options, the environment variables, a default or the default phase MUST come with a new major
  version and migration instructions. (V, VII)
- **FR-040**: The release process MUST be documented so that any authorized maintainer can perform
  it. It MUST say how the project gets access to the namespace, and MUST include a comparison of the
  contract baseline with the current PIA implementation before each release. (III, VIII, Governance)
- **FR-041**: Only the release workflow MAY depend on the access to the namespace. Without it, the
  checks of specification 002 MUST pass as usual. The release workflow MUST then make every check
  that it can, stop before it sends anything to Maven Central, and name what is missing. Test
  versions for GitHub Packages do not need this access (FR-043). (VIII)
- **FR-042**: If the maintainer who starts a release wants it, the workflow MUST also publish the
  version on GitHub Packages. It MUST do so last, once Maven Central shows the version as published,
  and MUST report the two results separately. The same authorization, the same checks and the same
  separation from the build apply as for Maven Central (FR-034 to FR-037). Only the job that
  publishes MAY have the right to publish there. This right MUST come from the token that GitHub
  creates for each run, not from a stored credential. If only GitHub Packages is missing, it MUST be
  possible to publish there later. This later run MUST take the files, including the signatures,
  from Maven Central. It MUST add only those that are missing, and MUST NOT build or sign anything.
  (VIII)
- **FR-043**: A version MUST have the same files on GitHub Packages as on Maven Central. Before it
  publishes anything, the workflow MUST compare the files that already exist in one of them and MUST
  stop if one differs. A version MAY be published on GitHub Packages alone, for example as long as
  the project has no access to the namespace. It MUST then be a test version, that is, a pre-release
  in the sense of Semantic Versioning, such as `1.0.0-beta.1`. If only some of its files were
  stored, it MAY be completed with the signed files of its first run. Without them, it MUST be given
  up. Every other version MUST go through Maven Central. The number of a version MUST NOT be used
  again for other files, even if the version has been deleted or the repository has moved. None of
  this applies to SNAPSHOT versions, which are no releases and which 002, FR-021, describes. (VIII)

**Explaining the architecture**

- **FR-044**: The documentation MUST explain the architecture with diagrams that follow the C4
  model, so that a maintainer understands how a publication works and where the plugin belongs in a
  build without reading the code. It MUST contain at least:
  - a system context diagram of a Maven build that uses the plugin: the maintainers, the CI
    platform, PIA with its administrators and the service behind it, and what they exchange;
  - a container diagram of this build: the POM and its parent POM, the tool that produces the SBOMs,
    the SBOM files and the plugin, and how they work together;
  - a component diagram of the plugin, for contributors: the separate units that Principle V of the
    constitution requires, and the task of each one;
  - a dynamic diagram of a publication: every step in its order, the new token for each upload, the
    point up to which nothing has been sent, and what happens if a step fails;
  - two deployment diagrams, one for a separate publication job (001, FR-018) and one for the main
    build (001, FR-019): the jobs, what one job passes to the next, and which code can reach the
    identity token.

  The diagrams MUST apply to every supported CI platform. Each one MUST be understandable on its
  own: it has a title and a key, it gives the type and the task of every element, and every arrow
  says what is exchanged. A change that makes a diagram wrong MUST include its correction. (V, VII)
- **FR-045**: The documentation MUST be neutral: it MUST suit any project, any instance of a
  supported CI platform and any PIA installation. It MUST NOT name projects that use the plugin,
  report how far they have integrated it or take one of them as an example. The projects, products
  and PIA addresses in its examples MUST be invented, such as `my-product` and
  `https://pia.example.org`. (III, VII, IX)

### Key Entities

- **SBOM**: the list of the components of a product, in a CycloneDX JSON file that another tool has
  produced.
- **Selected SBOM**: an SBOM to publish, with its product name, its product version and its latest
  flag, which tells PIA whether this is the latest version of the product.
- **Product**: what an SBOM describes. PIA accepts only the products that are registered for the
  project to which the identity token belongs.
- **Root project**: the project from which Maven builds all the modules. In a single-module project,
  it is the project itself.
- **Own POM** of a project or a module: its POM file, with its active profiles, without what it
  inherits.
- **Pattern**: a path with wildcards, which can stand for several files. `*/target/bom.json`, for
  example, finds the SBOM of each module directly below the root project, but not that of the root
  project itself. `**/target/bom.json` finds all of them, at any depth.
- **SNAPSHOT version**: a version that is still in development. Maven recognizes it by its ending,
  as in `1.1.0-SNAPSHOT`.
- **Direct call**: a Maven command that runs only the publication goal, without a build.
- **C4 model** (c4model.com): a common way to describe software with a few diagrams that zoom in
  step by step. In this model, a container is a running program or a place where data is stored, not
  a container image.

Specification 001 defines the identity token, the audience and the PIA installation.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Ordinary local builds, dry runs, skipped publications, SNAPSHOT versions that are left
  out and projects that only inherit the plugin make 0 connections to PIA.
- **SC-002**: In 100% of the successful test builds that publish, each selected SBOM that is not
  left out (FR-004) is uploaded exactly once and 0 other SBOMs are uploaded. This includes SBOMs in
  each of the versions 1.4, 1.5, 1.6 and 1.7 of CycloneDX.
- **SC-003**: 100% of the situations in the table of FR-025 are reported with the category and the
  outcome that it gives, and 0 failures are reported as a success.
- **SC-004**: The plugin repeats 0 uploads by itself once it has begun to send an SBOM.
- **SC-005**: 100% of the input errors described here are found before a token is obtained, and a
  dry run finds the same ones.
- **SC-006**: A maintainer whose project is registered in PIA and already produces an SBOM can
  publish it from CI in under 30 minutes with the documentation, with 0 scripts and 0 changes to the
  production of the SBOM.
- **SC-007**: Once a parent POM is prepared, a project can publish with 0 settings of its own, apart
  from the version of its parent. Builds that do not ask for the publication load 0 additional
  plugins.
- **SC-008**: For 100% of the failures described here, the message alone tells the maintainer what
  to do next and whether the SBOM may have been stored.
- **SC-009**: With the most detailed logs, the output of all the scenarios described here contains 0
  tokens and 0 credentials.
- **SC-010**: 100% of the versions on Maven Central have passed the validation and come from the
  release workflow.
- **SC-011**: 100% of the versions that are both on Maven Central and on GitHub Packages have the
  same files in the two places.
- **SC-012**: The documentation contains 100% of the diagrams that FR-044 requires and names 0
  projects that use the plugin.

## Assumptions

- PIA's current implementation is the contract. It was compared with the contract baseline of the
  constitution on 2026-12-28, and there was no difference.
- The recommended setup is a separate publication job that calls the goal directly (001, FR-018).
  Such a project configures the plugin but does not enable the publication in its build. Otherwise
  the build job would also try to publish, and would fail because it has no token. With a prepared
  parent POM, the separate job needs no setting in the POM of the project either. Apart from its
  definition in the CI configuration, it only needs Maven settings from the same commit. They
  decide from where Maven downloads the plugin. The profile of Story 7 is for projects that publish
  from their release build, where the code of the build can reach the token (001, FR-019).
- A direct call counts as the explicit activation that the constitution requires, because a POM has
  to configure the plugin.
- The plugin trusts the environment of the CI job and its own configuration, which Maven takes from
  the POM, its parents, the active profiles and the command line. Whoever can change them decides
  what is published and where. It does not trust the content of an SBOM, the answer of a server or
  the value supplied as a token.
- A pattern counts as the explicit selection that the constitution requires, because a maintainer
  writes it and the plugin shows what it finds before it sends anything.
- For PIA, the SBOM of a module is a product of its own, which has to be registered under its own
  name. Its default name is therefore the artifactId of the module, which the CycloneDX Maven plugin
  also writes in the SBOM. With the artifactId of the root project, two SBOMs would count as
  duplicates.
- Maven builds the root project before its modules. The publication nevertheless has to wait for all
  of them, even if only a module selects an SBOM. A trial with Maven 3.9.16 showed that this is
  possible. The plan decides how.
- A module has failed if Maven reports it as failed. If a project tells Maven to ignore test
  failures, Maven reports none, and the plugin does not see them.
- Some parent POMs produce SBOMs only in their release profiles. The projects that inherit from them
  then have an SBOM to publish only in a release build.
- A trial with Maven 3.9.16, a stand-in for the plugin and a shared parent POM showed that both ways
  work: a profile activated by an environment variable, and a separate job that calls the goal
  directly. The projects changed only the version of their parent.
- The variable that activates such a profile serves only this purpose. The presence of a token would
  not be a suitable condition: a job can have one for another service, and a job that lacks one has
  to be told so.
- A project whose release job still uses Java 8 or 11 can inherit such a parent POM, as long as this
  job does not ask for the publication. Maven then does not load the plugin. A separate job with a
  newer version of Java can publish the SBOMs.
- "Once per build" means once per Maven run.
- Beyond the checks of FR-016, the plugin does not judge whether an SBOM is complete, up to date or
  valid in every detail. The service behind PIA may still refuse it.
- The plugin does not follow the processing of an accepted SBOM. PIA has no service for this, and
  the address that it returns may not be reachable from outside.
- SNAPSHOT versions are published like any other version by default, because a project may want to
  have them analyzed. A parent POM can leave them out for all its projects (FR-004).
- The values that the plugin reads in an SBOM are in the same place in the versions 1.4 to 1.7 of
  CycloneDX. PIA passes the SBOM on without reading it, so the service behind it decides which
  versions it accepts. Dependency-Track, the service that PIA uses today, accepts 1.7 only from its
  versions 4.14.4 and 5.1.0 on.
- Dependency-Track keeps the components of one SBOM for each product name and version. Another
  upload replaces them, although PIA's source code speaks of a duplicate. Dependency-Track reads the
  latest flag only when it creates the version. This is what its documentation and its source code
  say (versions 4.14.8 and 5.2.3); it was not tried.
- The current CycloneDX Maven plugin (2.9.3) writes 1.6 at most, even if it is asked for 1.7. The
  tests for 1.7 therefore need a prepared file.
- Connections use the proxy that is configured in Maven.
- The supported versions of Java and Maven are those of specification 002.
- The project's current repository is temporary. It belongs to a personal account and serves to
  test and validate the project, which then moves to an official repository (decision of the owner,
  2026-12-30). The current one has no access to the namespace `org.eclipse.csi`. No release can be
  published from it, which is accepted for now, but test versions on GitHub Packages are possible
  (FR-043), if a second maintainer can authorize them (FR-034). Maven Central remains the target,
  once the project has access. Stories 1 to 7 do not depend on it.
- GitHub Packages is an additional source, and Maven Central remains the reference. GitHub asks for
  a token even to install a public package. On GitLab CI or Jenkins, this would be a stored
  credential, which the publication of an SBOM otherwise does not need. For the same reason, a
  public parent POM can in practice use the plugin only once it is on Maven Central.
- GitHub Packages cannot limit the right to publish to the release workflow. Everyone with write
  access to the repository has this right, and an administrator can delete versions. Only the
  release workflow has the signing key (FR-037), so the signature shows whether a version comes from
  it.
- The address of the plugin on GitHub Packages contains the owner and the name of the repository. It
  changes when the project leaves its temporary repository.
- Separating the build of a release from its publication protects the credentials, not the content
  of the files. A compromised build dependency can still change what is released.
- This feature does not produce or change SBOMs, manage credentials of the services behind PIA,
  register projects or products, or decide who may publish. The constitution excludes all of this.

## Accepted Risks

- **AR-001**: Two repositories of the same project in PIA can use the same product name, for example
  for a module `api`. PIA accepts both, and they then replace each other's SBOM without an error.
  The plugin cannot notice this, because it does not know the other repository. Accepted because a
  longer default name with the groupId would have to be registered for every product and would
  differ from the name in the SBOM. The documentation explains the rule, and the plugin shows the
  groupId (FR-008, FR-033). Source: red team findings F-004 and F-006, 2026-12-29.
  Responsible: the maintainers of the plugin, who review it with every pull request (decision of the
  owner, 2026-12-30). The risk ends when PIA, or the service behind it, keeps the SBOMs of two
  repositories apart or refuses the second one.

## Clarifications

### Session 2026-12-28

- Q: What enables the publication? A: In a build, only a POM or one of its profiles. An option on
  the command line is not enough. A direct call of the goal needs nothing else if a POM configures
  the plugin.
- Q: Where are the SBOMs of a multi-module project selected? A: In a list in the root project, or
  directly in the modules. A pattern can define the files.
- Q: What happens if PIA does not accept an SBOM? A: The plugin stops there and fails the build. It
  has no lenient mode.
- Q: What is the default product name? A: The artifactId of the root project. If the product has
  another name in PIA, the project has to configure it. FR-008 extends this to the SBOMs of modules.
- Q: Under which Maven Central namespace and under which license is the plugin released? A: Under
  `org.eclipse.csi` and the Eclipse Public License (EPL-2.0, like PIA). This is the target. It
  cannot work yet, because the current project is temporary.
- Q: Where can the plugin be published besides Maven Central? A: Also on GitHub Packages. FR-042 and
  FR-043 define the conditions.

### Session 2026-12-29

- Q: What does a project have to set in its own POM if its parent POM is prepared? A: Nothing except
  the new version of its parent. The parent contains the configuration, and a profile in it enables
  the publication in the CI jobs that ask for it. A separate job that calls the goal directly does
  not need this profile.
- Q: Which SBOMs does the documented example of a parent POM select? A: All those that the pattern
  `**/target/bom.json` finds. The SBOM of the root project alone is not enough, because some
  projects do not produce it.
- Q: Are SNAPSHOT versions published? A: Yes, unless an option leaves them out. It is off by
  default. The plugin checks them in both cases.
- Q: Which versions of CycloneDX does the plugin support? A: 1.4, 1.5, 1.6 and 1.7. It does not
  refuse the others.
- Q: What happens if a product name on the command line differs from the one in the SBOM? A: The
  same rule applies as for a version. If several SBOMs are selected, the plugin refuses each one
  that states another name. For a single one, it shows both names (FR-016).
- Q: When is the SBOM of a staged release published? A: When the release becomes public, with the
  SBOM that was staged with it.
- Q: How does the documentation explain the architecture? A: With diagrams that follow the C4 model.
  FR-044 defines them. They are drawn with the documentation, not before, and the plan chooses the
  tool.
- Q: May the documentation refer to projects that use the plugin? A: No. It stays neutral, without a
  report on such projects and without examples taken from them (FR-045).

### Session 2026-12-30

- Q: Who is responsible for the accepted risks, and when are they reviewed? A: The maintainers of
  the plugin, with every pull request. This also holds for the accepted risks of 001 and for the
  missing red team for 002.
- Q: Who answers a private report of a weakness? A: The maintainers.
- Q: Which roles on GitHub count as "maintainer"? A: The project will have an official repository.
  Until then, it stays in the repository of a personal account, where it is validated. The plan
  therefore keeps the roles `admin` and `maintain`, which both exist in the official repository.
- Q: Under which name does Maven Central know the namespace? A: Under `org.eclipse.csi`.

### Session 2026-12-31

- Q: May a change be merged into `main` without an approval? A: Only until an administrator has made
  the settings of the repository, because the rule that asks for an approval needs a second person
  with write access. The plan records this exception to the constitution and what makes up for it.
- Q: May Maven hide the address and the audience if somebody runs it with `-q`? A: Yes. This option
  asks Maven for errors only, and the documented jobs do not use it. The plan records this exception
  too.

### Session 2027-01-01

- Q: How can the newest state of the plugin be tried out before a release? A: Each change of the
  main branch whose checks pass stores a SNAPSHOT version on GitHub Packages (002, FR-021). It is
  unsigned and no release. Releases keep their own rules (FR-034 to FR-043).
- Q: Does a project have to set the audience if it is the host of the address? A: No. Without an
  audience, the plugin uses this host (FR-006). A token that a wrong address receives then names the
  host of this address, so an installation with another audience refuses it. PIA itself does not
  take its audience from its address. If both differ, the project still has to set the audience.
