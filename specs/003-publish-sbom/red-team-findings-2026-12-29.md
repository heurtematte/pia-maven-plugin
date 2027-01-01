# Red Team Findings: Publish SBOMs to PIA

**Session**: RT-003-publish-sbom-2026-12-29
**Target**: `specs/003-publish-sbom/spec.md`
**Date**: 2026-12-29
**Maintainer**: sebastien.heurtematte
**Attacked by**: separate agents (two agents, which did not write the spec)
**Lenses**: Trust-Boundary Adversary, Immutability Adversary
**Selection method**: auto (matched triggers: `contracts`, `multi_party` and `immutability_audit`)
**Supporting context**: constitution 1.3.0; specifications 001 and 002; the report of the first session; PIA source and documentation at `bf859c0`; source and documentation of Dependency-Track; official documentation of Maven, GitHub and Maven Central; trials with Maven 3.9.16
**Wall-clock**: 18 minutes

> This is the second session on this spec. The first one (`red-team-findings-2026-12-28.md`) is
> closed, but the spec has changed since then: publication on GitHub Packages, a parent POM that
> contains the whole setup, SBOMs of staged releases, and diagrams of the architecture.
>
> Two lenses are below the recommended minimum of three. No other lens in the catalog matches the
> triggers of this spec.

## 1. Session Summary

_Drafted by the agent that ran the session, for the maintainer to confirm or change._

Two lenses gave ten findings, eight HIGH and two MEDIUM. All of them were confirmed. They fall into
three groups, described as the spec was before the corrections:

- **A "no" is not respected.** A CI job that sets the variable to `false` publishes all the same,
  and Maven ignores a skip or a dry run on the command line if a POM says `false` (F-003).
- **PIA has the wrong SBOM, and the job is green.** Another repository of the same project or a
  later build replaces the SBOM of a release (F-004, F-006), and the SBOM of a staging that was
  given up is published for the final release (F-008). A wrong latest mark cannot be corrected by
  publishing again (F-007), and the log of a stopped job does not show what has been sent (F-010).
- **The release of the plugin still has gaps.** Code from a build can reach the signing key (F-001),
  a commit that nobody has merged can be released (F-002), GitHub Packages can supply more than the
  plugin (F-005), and a failed publication there cannot be repeated (F-009).

Eight of them are fixed in the spec. For the other two (F-004 and F-006), the messages and the
documentation now explain the problem, but the plugin cannot prevent it: two repositories of the
same project in PIA can still use the same product name. This risk is accepted (AR-001). The
maintainer confirmed the whole technical list and chose the recommended answer to both questions.

The corrections have a price: a release can only be started from the main branch, and a project
whose SBOM states no name or no version has to configure it once. The points beyond the limit that
hold are fixed as well (T8, T10 and question 2).

## 2. Findings

Findings are cited below by their last three digits: F-001 stands for
`F-RT-003-publish-sbom-2026-12-29-001`. Those of the first session are cited with its date.

### Trust-Boundary Adversary

| ID | Severity | Location | Finding | Suggested resolution | Status |
| --- | --- | --- | --- | --- | --- |
| F-RT-003-publish-sbom-2026-12-29-001 | HIGH | FR-037 and Story 8 scenario 8 (fix of F-005 of the first session); for the publication job FR-008, FR-012, FR-033 and Story 7 scenario 8 | **A compromised build reaches the signing key or the identity token through what the next job takes over.** FR-037 builds a release in one job and signs it in another, which has to check the finished files. It says nothing about the Maven cache, and 002 (FR-012) only excludes what a pull request has left behind: if both jobs use the same cache, a compromised build dependency can change the pinned signing plugin in it, and Maven runs the changed plugin next to the signing key without a warning. The publication job of a multi-module project has a similar gap, because the SBOMs have to lie in the folders of the modules and the simplest way is to unpack the artifact of the build job over the checkout: one more file in it, such as `.mvn/maven.config`, then runs code that can read the identity token. 001 (FR-018) asks this job to take only the SBOM, but it was written for a single file, and nothing says how to keep other files out. | FR-037 requires of the job with the credentials what 001 (FR-018) requires of a publication job: no cache, local Maven repository or workspace that a build has written, and a POM from the authorized commit. FR-033 requires that the examples for several SBOMs unpack the artifact in an empty folder and copy only the expected SBOM files into the checkout. | spec-fix |
| F-RT-003-publish-sbom-2026-12-29-002 | HIGH | FR-034, FR-035, Story 8 scenario 7 (fix of F-002 of the first session) | **A commit that nobody has merged can still be released, because its own workflow file makes the check.** FR-034 lets the protected environment accept protected tags and release branches, and FR-035 protects a tag only against changes, so anyone with write access can create a new tag or a new release branch with a suitable name. A workflow that is started on a tag runs the workflow file of the tagged commit, so this person can remove the check that the commit has been merged, and the environment compares only the name of the tag. What remains is the second maintainer, who sees a run that claims to have checked everything, and whose authorization gives the changed workflow the signing key and the publishing credentials. | The release workflow runs only from the protected main branch and takes the tag as an input, and the environment accepts nothing else, so that only merged code checks the commit and the tag. Only maintainers may create tags and branches whose names the protection covers. | spec-fix |
| F-RT-003-publish-sbom-2026-12-29-003 | HIGH | Story 7 (independent test, scenarios 6 and 7), FR-033 (profile in the parent POM), FR-004, FR-016, FR-018 | **An SBOM is published although the job has said no.** Story 7 describes a profile that enables the publication "when an environment variable is set", and Maven activates a profile that names only the variable for every value that is not empty. A job with `PUBLISH_SBOM=false`, for example from an on/off input of the CI platform, therefore publishes, even if the release is only being staged; the plugin cannot notice it, because Maven decides first, and FR-016 checks only the plugin's own options. The same happens with a dry run or a skip on the command line: if a POM sets this option to `false`, Maven ignores the command line, and the spec does not say which of the two counts. PIA cannot withdraw the SBOM. | The documented profile compares the variable with the value `true`, and Story 7 and FR-033 say that every other value means no. A skip or a dry run on the command line takes effect whatever the POMs say, and if the plugin cannot ensure this, it fails before it obtains a token. | spec-fix |
| F-RT-003-publish-sbom-2026-12-29-004 | HIGH | Edge case "Two projects have a module with the same artifactId", FR-008 (default name), FR-033 (registration, example of a parent POM) | **The SBOM of one repository silently replaces that of another one in the same PIA project.** The edge case says that PIA accepts a product name for one project only, so a reader expects a refusal if two repositories both have a module `api`. PIA refuses it only between two projects in PIA: all repositories that are registered for the same PIA project may publish to all its products. With the recommended parent POM, a second repository that has changed only the version of its parent therefore publishes its `api` into the product of the first one, and Dependency-Track replaces the components if the version is the same, or marks the wrong version as the latest. The SBOM states the same name as the default, so the check of FR-016 passes, and the plugin reports the SBOM as accepted. | The edge case and FR-033 say that a product name has to be unique among all repositories of a PIA project, that PIA does not refuse a second use, and that the maintainers compare the names shown by a dry run with the products already registered before they publish for the first time. FR-008 makes the plugin show the groupId next to each default name. | accepted-risk |
| F-RT-003-publish-sbom-2026-12-29-005 | MEDIUM | FR-033 (use of a version from GitHub Packages), Assumptions (right to publish on GitHub Packages) | **A valid signature of the plugin does not protect a project that adds GitHub Packages as a source.** The spec knows that everyone with write access to the repository can publish on GitHub Packages, and it relies on the signature of the plugin instead. But if a project adds this source to its POM, Maven asks it before Maven Central for every plugin and for every library that a plugin needs. Someone with write access can publish such a library there under its usual name and version, and it then runs next to the identity token, although the plugin is genuine and its signature is correct. FR-033 asks how to use this source, but not for any limit on what Maven takes from it. | FR-033 requires that the documented configuration puts Maven Central before GitHub Packages or limits GitHub Packages to this plugin. The documentation also gives the fingerprint of the signing key and says that the signature covers only the plugin's own files. | spec-fix |

### Immutability Adversary

| ID | Severity | Location | Finding | Suggested resolution | Status |
| --- | --- | --- | --- | --- | --- |
| F-RT-003-publish-sbom-2026-12-29-006 | HIGH | Edge cases "Two projects have a module with the same artifactId" and "A job that has published runs again", FR-028 (warning about a duplicate), FR-008 (default product name) | **A later upload with the same name and version silently replaces the SBOM of a release.** Dependency-Track, the service behind PIA, keeps one component list per product name and version, and a second upload removes every component that the new file does not list. The spec never says so: FR-028 and Story 4 speak of a duplicate, and the edge case on equal artifactIds says that PIA accepts a product name for one project only. In fact, PIA accepts the name from every repository of the same PIA project, so if two of them publish a module `parent` 1.0.0 under the default name, both are told "accepted" and the second SBOM has replaced the first. The same happens if a pipeline runs again with a newly built SBOM, or if a later commit on a protected branch still has the release version. | Say in the edge cases, FR-028 and FR-033 that an upload under an existing name and version replaces the stored SBOM: the same file may be sent again, another file overwrites the release. Correct the edge case on equal artifactIds, and show the groupId and the artifactId behind every default product name before anything is sent. | accepted-risk |
| F-RT-003-publish-sbom-2026-12-29-007 | HIGH | FR-008 (latest flag), FR-028, edge case "A maintenance release follows a newer version" | **A wrong latest mark cannot be corrected, but the plugin reports the corrected flag as accepted.** A maintainer publishes 1.0.1 after 2.0.0, forgets to turn the latest flag off, corrects it and publishes again. The plugin shows the new value and reports the SBOM as accepted, but Dependency-Track reads the flag only when it creates a version, so 1.0.1 stays the latest, and publishing 2.0.0 again does not change this either. PIA sets up each product so that its overview is computed from the latest version, so the overview stays wrong until an administrator of the service corrects the mark. The spec says that PIA treats every upload as the latest version unless told otherwise, and FR-028 warns about a wrongly marked version without saying that another upload cannot repair it. | State that the flag takes effect only with the first upload of a version, and let the plugin present it as requested, not as stored. FR-028 and the documentation of maintenance releases say that only an administrator of the service behind PIA can correct a wrong mark. | spec-fix |
| F-RT-003-publish-sbom-2026-12-29-008 | HIGH | Story 7 scenario 7, FR-033 (SBOM of a staged release), FR-016, edge case "A release is staged first and becomes public later" | **The SBOM of an abandoned staging is published for the final release, and every check passes.** A version is staged, abandoned and staged again under the same number. The documented job copies "the file that was staged" with a standard Maven plugin, but Maven prefers the copy in the local repository of the agent, so the SBOM of the abandoned attempt can be published for the release. FR-016 cannot notice this, because both files state the same name and version, and the job ends with a success. 001 (FR-018) keeps only the local repository of the build away from this job, not that of an earlier publication job or dry run, and 003 says neither from which repository the file comes nor how to check it. | FR-033 requires that the documented job starts with an empty local Maven repository and copies the file from the repository in which the release has become public, never from an address that serves several staging attempts. The plugin shows the SHA-256 of each SBOM, so that it can be compared with the published file. | spec-fix |
| F-RT-003-publish-sbom-2026-12-29-009 | HIGH | FR-042, FR-043, FR-037, Story 8 scenario 10, SC-011 | **A failed publication on GitHub Packages can never be repeated, or it ends with other files than on Maven Central.** The upload to GitHub Packages fails or breaks halfway, and a maintainer starts the workflow again. FR-042 applies FR-037 to this run as well, so it builds and signs again, and a new signature never equals the published one: "MUST stop if they differ" (FR-043) then ends every repeat. A version of which only some files were stored differs too, so it stays incomplete for good. A builder who makes the repeat work by leaving the signatures out of the comparison breaks SC-011, because the version then has different files in the two places. | FR-042 says that a repeat builds and signs nothing: it takes all files, signatures included, from Maven Central, adds only what is missing and stops only if a file that is already there differs. A version that is only on GitHub Packages is completed with the signed files of its first run; if these are gone, its number is given up and never used again. | spec-fix |
| F-RT-003-publish-sbom-2026-12-29-010 | MEDIUM | FR-008, FR-025, FR-030, Story 4 | **After a cancelled job or a replaced SBOM, nothing shows what PIA has received.** The plugin lists the SBOMs before the first upload and gives all outcomes at the end, but nothing requires it to say which upload it is starting. If the CI platform stops the job while the plugin waits, which can take more than a minute per SBOM (FR-022), the log does not show which SBOMs may have been stored, although Story 4 promises exactly this. The output also never identifies the content: two files with the same path, name and version look the same, and PIA logs only the size, so nobody can show later that PIA received the file that was staged. | Require one line before each upload, saying that it starts and that its outcome is unknown until reported, and each outcome as soon as it is known. Show the SHA-256 and, if there is one, the serial number of each SBOM before sending and in the final list. | spec-fix |

**Severity scale.** CRITICAL: implemented exactly as written, the feature's purpose is defeated in
the recommended setup. HIGH: the same in a supported setup that is not recommended, or after a
plausible mistake. MEDIUM: a protection is weakened, or a rule cannot be tested as written. LOW:
minor.

### Verification

Every finding was checked again after the attack, outside the attacking agents. All ten hold.

- **F-001**: reproduced with Maven 3.9.16. A plugin whose JAR had been changed in the local
  repository ran without a warning, even with strict checksums and without network access. Files of
  a build job that were unpacked over the project, among them `.mvn/maven.config`, ran code that
  could read the token. GitHub's documentation says that caches are "not signed or verified".
- **F-002**: follows from GitHub's documentation; it was not tried there. A run uses the workflow
  file of the branch or tag on which it was started. An environment compares only the names of
  branches and tags. Creating a tag has to be restricted by a rule of its own, and write access is
  enough to start a workflow.
- **F-003**: reproduced with Maven 3.9.16. A profile that names only the variable was active for
  `true`, `false` and `0`. A profile that also names the value `true` was active only for `true`.
  With `<skip>false</skip>` in the POM, setting the option to `true` on the command line had no
  effect.
- **F-004 and F-006**: follow from the source code. PIA looks for a product by the project of the
  workload and by the name, not by the repository (`pia/models.py` L436-444), and `docs/DESIGN.md`
  (L351-353) says that any workload can upload for any product of its project. Dependency-Track then
  replaces the components: its guide says that it "removes components no longer in the BOM, and adds
  the new ones". The versions 4.14.8 and 5.2.3 do this in their code. It was not tried on a running
  installation.
- **F-005**: reproduced with two repositories in local folders. The plugin was genuine, but a
  library that it needs came from the repository that was declared first. Whether GitHub Packages
  accepts a library under the name of another project was not tried, because this would have meant
  publishing one.
- **F-007**: follows from the source code of Dependency-Track (4.14.8 and 5.2.3), which reads
  `isLatest` only when it creates a version. One detail differs from the finding: the mark also
  moves when a newer version is published, so an administrator is not always needed.
- **F-008**: reproduced with Maven 3.9.16. After a second staging, `dependency:copy` still took the
  file of the first one from the local repository, even with `-U`. With an empty local repository,
  it took the right one. The documentation of the Publisher Portal confirms that its download
  address for all deployments serves "any validated deployment containing the requested file".
- **F-009**: two GPG signatures of the same file always differ, as a trial showed. If the workflow
  signs again, the comparison in FR-043 therefore stops it every time. How GitHub Packages reacts
  when the missing files of a version are added later was not tried.
- **F-010**: follows from the texts. FR-025 and FR-030 require the outcomes, but no message before
  an upload. GitHub kills a cancelled job after 10 seconds. PIA logs the name, the version, the flag
  and the size of an SBOM, but nothing that identifies its content (`pia/main.py` L391-396).

### Points beyond the limit

The two lenses named nine more points than their limit of five findings each allows. They are not
findings of this session, but they were checked as well. Seven of them hold:

- A version on the command line applies to every SBOM of the build and only causes a warning (T10).
- Nothing protects the tag of a release against deletion, and a release does not name its commit
  (T10).
- Files that a failed attempt has left on the Publisher Portal can still be published there by hand
  (T10).
- The workflow notices only after the publication on Maven Central that the version already exists
  on GitHub Packages (T8).
- Two points on version numbers: after a move of the repository, the same number can stand for
  different files at the old and the new address, and nothing says what happens to the versions at
  the old one (T8).
- An SBOM that states no name or no version passes the check in FR-016 without a word (question 2).

The other two need no change. Signed files of an old version cannot be offered under a new number:
in a trial, Maven refused a plugin whose own description states another version. The point on how
the plugin names the source of an address is already covered by an assumption: the configuration
also includes the command line.

## 3. Resolutions Log

Applied on 2026-12-29 to `specs/003-publish-sbom/spec.md`, exactly as quoted below. The attacked
version is identified by `target_sha256` in section 5.

**Where fixes can land.** The project lists `specs/*/spec.md` in `editable_paths`, so every fix is
in `specs/003-publish-sbom/spec.md`. New scenarios are at the end of their story, so that references
to the existing ones stay valid. In FR-033, two long points are split.

**Agreement.** The maintainer was asked about the technical list and the two questions in one
message, and settled both in one sentence: "apply all the corrections, with the recommended options"
(translated from French).

**Checks.** All the edits were first tried on a copy of the spec. The checks used for the earlier
versions pass, and no scenario or requirement has changed its number.

### Technical findings

These have a right answer: once applied, the feature behaves as the spec already intends. All of
them are proposed as `spec-fix`.

- **T1 (F-001)**
  - FR-037, added: "It MUST stop if one is missing, and MUST NOT build it itself. It MUST use the
    POM of the authorized commit, and no cache, local Maven repository or folder in which a build
    has written."
  - FR-033, publication job, added: "If it takes over several SBOMs, nothing but these files may
    reach the folder in which Maven runs, because another file of the build job, such as
    `.mvn/maven.config`, could run code that can read the token;"
  - Edge Cases, new entry: "**The build job hands over more than the SBOMs**, such as a `.mvn`
    folder or a changed POM. Unpacked over the project, these files would run code that can read the
    token. The documented publication job therefore takes only the SBOMs (FR-033)."
  - Story 7, new scenario 11: "**Given** files from a build job that contain a `.mvn` folder or a
    changed POM next to the SBOMs, **When** the documented publication job runs, **Then** it takes
    only the SBOMs, and nothing else reaches the folder in which Maven runs."
  - Story 8, scenario 8, added at the end: "not even through a cache or a file that it leaves
    behind."
- **T2 (F-002)**
  - FR-034, instead of "The environment MUST accept only the protected main branch, protected
    release branches and protected tags.": "The workflow MUST run from the protected main branch and
    be told which tag to release. The environment MUST accept no other branch and no tag, because a
    run that starts there uses the workflow file that it finds there."
  - FR-035, added: "A commit counts as merged only if it came through a pull request that a
    maintainer has approved; the name of a branch or a tag proves nothing."
  - Story 8, new scenario 12: "**Given** a tag on a commit that contains a changed release workflow,
    **When** somebody starts the workflow on this tag, **Then** the protected environment refuses
    the run, and nobody can authorize it." The independent test tries this as well.
- **T3 (F-003)**
  - FR-004, added: "If the command line sets the skip option, this second option or the dry run
    (FR-018) to `true`, it MUST take effect even if a POM sets it to `false`. Maven alone would then
    ignore the command line." The second option leaves out SNAPSHOT versions.
  - Story 3, new scenario 9: "**Given** a POM that sets the skip option or the dry run to `false`,
    **When** a publication starts with this option set to `true` on the command line, **Then** the
    plugin obtains no token and sends nothing."
  - FR-033, parent POM: "and a profile that enables the publication only if an environment variable
    has the value `true`, because Maven would otherwise also accept `false`;"
  - Story 7: the introduction, the independent test and scenario 6 name the value `true`. New
    scenario 9: "**Given** the parent POM of scenario 6, **When** a CI job sets the variable to
    `false`, **Then** nothing is published, and Maven does not even load the plugin."
- **T4 (F-004 and F-006, except question 1)**
  - Edge case "Two projects have a module with the same artifactId", new text: "**Two repositories
    have a module with the same artifactId**, such as `parent` or `all`. If they belong to different
    projects in PIA, PIA refuses the second one. If they belong to the same project, PIA accepts
    both, and each of them replaces the SBOM or the latest version of the other one. In both cases,
    the second repository registers another name and sets it in its own list of SBOMs, which
    replaces the inherited one (FR-010)."
  - Edge case "A job that has published runs again.", added: "With the same file, the stored SBOM
    stays as it is. If the job has built the SBOM again, the new file replaces that of the release."
  - FR-028: the warning also says "that another file under the same name and version may replace
    it."
  - FR-030, added: "If some were accepted, it MUST say that a new run sends them again."
  - FR-033, registration, added: "that each name has to be unique among all the repositories of a
    project in PIA, because PIA does not refuse a second use. A dry run shows the names to compare;"
  - FR-033, accepted SBOMs, added: "that another file under the same name and version may replace
    it, so that only the file of the release may be published again;"
  - Assumptions, new entry: "Dependency-Track keeps the components of one SBOM for each product name
    and version. Another upload replaces them, although PIA's source code speaks of a duplicate.
    Dependency-Track reads the latest flag only when it creates the version. This is what its
    documentation and its source code say (versions 4.14.8 and 5.2.3); it was not tried."
- **T5 (F-005)**
  - FR-033, use of a version from GitHub Packages, added: "with a configuration that asks Maven
    Central first, so that GitHub Packages supplies only this plugin;"
  - FR-033, new point: "how to check the signature of the plugin with the fingerprint of the key,
    that the signature does not cover the libraries that the plugin needs, and why Maven Central is
    the recommended source;"
- **T6 (F-007)**
  - FR-008, added: "It MUST present the flag as a request, because the service behind PIA may ignore
    it for a version that already exists."
  - FR-028, on a version that the service has created without an SBOM, added: "and that publishing
    again does not remove this mark."
  - Edge case "A maintenance release follows a newer version.", added: "If it forgets this,
    publishing the version again does not help, because Dependency-Track reads the flag only for a
    new version. The mark stays until it is corrected in this service or a newer version is
    published."
  - FR-033, maintenance release, added: "and that publishing it again cannot correct a wrong latest
    mark;"
- **T7 (F-008)**
  - FR-033, staged releases, instead of "with the file that was staged, which a standard Maven
    plugin can copy from the repository;": "A standard Maven plugin can copy the file from the
    repository in which the release has become public. The job starts with an empty local Maven
    repository, because Maven would otherwise take a file that it already has, even that of an
    attempt that was given up;"
  - Edge case "A release is staged first and becomes public later.", added: "If the same version is
    staged again, the SBOM has to come from the attempt that becomes public."
  - Story 7, new scenario 10: "**Given** a version that was staged, given up and staged again,
    **When** the later job publishes, **Then** PIA receives the SBOM of the attempt that has become
    public, even if the job still has a copy of the other one."
- **T8 (F-009, and points beyond the limit on version numbers)**
  - FR-042, added: "This later run MUST take the files, including the signatures, from Maven
    Central. It MUST add only those that are missing, and MUST NOT build or sign anything."
  - FR-043, instead of "If it already exists in one of them, the workflow MUST compare the files and
    MUST stop if they differ.": "Before it publishes anything, the workflow MUST compare the files
    that already exist in one of them and MUST stop if one differs."
  - FR-043, on test versions, added: "If only some of its files were stored, it MAY be completed
    with the signed files of its first run. Without them, it MUST be given up."
  - FR-043, added at the end: "The number of a version MUST NOT be used again for other files, even
    if the version has been deleted or the repository has moved."
  - Story 8, scenario 10, new end: "it takes the files from Maven Central, adds those that are
    missing on GitHub Packages, and publishes nothing on Maven Central."
- **T9 (F-010)**
  - FR-025, instead of "The plugin MUST report each upload with the category and the outcome of this
    table.": "The plugin MUST say when it begins to send an SBOM, and MUST report the category and
    the outcome of this table as soon as it knows them. The log of a stopped job thus shows which
    SBOM may have been stored."
  - FR-008: before it sends anything, the plugin shows "the file with its SHA-256 checksum". The dry
    run in Story 6 (scenario 1) shows it too.
  - Story 4, new scenario 8: "**Given** three selected SBOMs, **When** the CI platform stops the job
    while the plugin waits for the second answer, **Then** the log shows the first SBOM as accepted
    and the second one as being sent."
- **T10 (other points beyond the limit, not findings of this session)**
  - FR-016, added: "A version that is given on the command line applies to all SBOMs: if several are
    selected, the plugin MUST refuse each one that states another version." This follows from the
    answer to question 1 of the first session: a difference is accepted only if the project has
    configured the version for this SBOM.
  - FR-035, on the tag: "Its tag MUST be protected against changes and deletion, and the release
    MUST name the commit from which it was built."
  - FR-036, on the files of an earlier attempt, added: "and MUST remove them, because somebody could
    still publish them by hand."

Confirmation of this list: yes, by the maintainer, on 2026-12-29.

### Owner decisions

1. **What prevents two repositories from using the same product name? (F-004, F-006)** All the
   repositories of a project in PIA may publish to all its products. If two of them have a module
   `api` and neither configures a name, both publish as `api`. PIA accepts both, and each SBOM
   replaces the other one while the jobs stay green.
   - **A (recommended)**: the artifactId stays the default name. The documentation explains the rule
     (T4), and the plugin also shows the groupId behind each default name, so that the names of a
     dry run can be compared with those already registered. Gives up: nothing prevents it
     automatically. The remaining risk is recorded as accepted.
   - **B**: the default name also contains the groupId, for example `org.example:api`. Gives up:
     short names. Every product has to be registered in PIA under the long name, which differs from
     the name in the SBOM. Two repositories with the same groupId are still not protected.
   - **C**: the SBOMs of modules have no default name, and the project has to configure each one.
     Gives up: a prepared parent POM is no longer enough for a project with several modules.
   - Edits for A: FR-008, added: "For a default name, it MUST also show the groupId of the project
     from which the name comes." New section `## Accepted Risks` before the Clarifications, with the
     entry: "**AR-001**: Two repositories of the same project in PIA can use the same product name,
     for example for a module `api`. PIA accepts both, and they then replace each other's SBOM
     without an error. The plugin cannot notice this, because it does not know the other repository.
     Accepted because a longer default name with the groupId would have to be registered for every
     product and would differ from the name in the SBOM. The documentation explains the rule, and
     the plugin shows the groupId (FR-008, FR-033). Source: red team findings F-004 and F-006,
     2026-12-29."
   - Edits for B: FR-008 (default name), FR-016 (comparison with the SBOM), Story 1, Story 5, Story
     7, Assumptions.
   - Edits for C: FR-008, FR-010, Story 5, Story 7 (scenario 6), SC-007.
   - Answer: A, "apply all the corrections, with the recommended options" (translated from French)
   - Applied: as quoted for A. The remaining risk is accepted (AR-001).
2. **What happens if an SBOM does not state a name or a version? (beyond the limit)** The plugin
   compares the name and the version in the SBOM with those of the project, so that no SBOM ends up
   under the wrong product. If one of them is missing, it has nothing to compare, and publishes
   without a word. The SBOMs of the CycloneDX Maven plugin state both, so this concerns only other
   tools.
   - **A (recommended)**: the plugin refuses such an SBOM until the project has configured the
     missing value. This follows the answer to question 1 of the first session. Gives up: such a
     project needs one more setting, once.
   - **B**: the plugin publishes it and warns. Gives up: an SBOM that nobody can check may be stored
     under the wrong product while the job stays green.
   - Edits for A: FR-016, third point of the list: "every SBOM states the default name and version
     of FR-008 for its main component, unless the project has configured the value that differs or
     is missing;" FR-016, message: "If a name or a version is missing in the SBOM or differs from
     the default, the message MUST show this and say how to configure the right one." Story 1, new
     scenario 9: "**Given** a project that relies on the default name and version, and an SBOM that
     states no name or no version, **When** the publication runs, **Then** it fails before it
     obtains a token, and the message says which value is missing and how to configure it." Edge
     Cases, new entry: "**The SBOM does not say what it describes**, because the tool that produced
     it leaves out the name or the version. The plugin cannot tell whether it is the right one, and
     refuses it until the project has configured the missing value (FR-016)."
   - Edits for B: FR-016 (warning).
   - Answer: A, "apply all the corrections, with the recommended options" (translated from French)
   - Applied: as quoted for A.

### Resolution stubs

Every reference is to `specs/003-publish-sbom/spec.md`.

| Finding | Group | Category | downstream_ref |
| --- | --- | --- | --- |
| F-001 | technical (T1) | spec-fix | FR-033, FR-037, Story 7 scenario 11, Story 8 scenario 8, Edge Cases |
| F-002 | technical (T2) | spec-fix | FR-034, FR-035, Story 8 (independent test, scenario 12) |
| F-003 | technical (T3) | spec-fix | FR-004, FR-033, Story 3 scenario 9, Story 7 (introduction, independent test, scenarios 6 and 9) |
| F-004 | owner decision (question 1), rest technical (T4) | accepted-risk | AR-001; technical part in FR-008, FR-028, FR-030, FR-033, Edge Cases, Assumptions |
| F-005 | technical (T5) | spec-fix | FR-033 |
| F-006 | owner decision (question 1), rest technical (T4) | accepted-risk | AR-001; technical part in FR-008, FR-028, FR-030, FR-033, Edge Cases, Assumptions |
| F-007 | technical (T6) | spec-fix | FR-008, FR-028, FR-033, Edge Cases, Assumptions |
| F-008 | technical (T7) | spec-fix | FR-033, Story 7 scenario 10, Edge Cases |
| F-009 | technical (T8) | spec-fix | FR-042, FR-043, Story 8 scenario 10 |
| F-010 | technical (T9) | spec-fix | FR-008, FR-025, Story 4 scenario 8, Story 6 scenario 1 |

T10 and question 2 belong to no finding. T10 is in FR-016, FR-035 and FR-036, question 2 in FR-016,
Story 1 (scenario 9) and the Edge Cases.

## 5. Session Metadata

```yaml
report_format: 2
session_id: RT-003-publish-sbom-2026-12-29
target: specs/003-publish-sbom/spec.md
target_sha256: e142753dbd4eb2c41c7197abde4f169127e29c665dc5f2decd480dc731f75a4f
date: 2026-12-29
matched_triggers:
  - contracts           # keyword match
  - multi_party         # added by judgement: a release needs a separate authorization
  - immutability_audit  # added by judgement: a published SBOM or release must not change unnoticed
lenses:
  - name: Trust-Boundary Adversary
    started: 2026-12-29T00:38:02+01:00
    duration_seconds: 1084
    findings: 5
  - name: Immutability Adversary
    started: 2026-12-29T00:38:02+01:00
    duration_seconds: 654
    findings: 5
selection_method: auto
warnings:
  - Two lenses only, below the recommended minimum of three.
  - The constitution declares no red team trigger criteria, so the six default categories were used.
  - The spec has changed since the first session, which is why this one was started.
lens_failures: []
dropped_findings: 9
counts_by_severity:
  CRITICAL: 0
  HIGH: 8
  MEDIUM: 2
  LOW: 0
technical: 8
owner_decisions: 2
resolutions:
  spec-fix: 8
  new-OQ: 0
  accepted-risk: 2  # F-004 and F-006: fixed in part, the rest is AR-001
  out-of-scope: 0
unresolved: 0
```

## 6. Failure Cases

The Test column names the test that proves the case: a sample build with real Maven in `src/it/`, a
case of the release in `.github/release/tests/cases/`, or a unit test in
`src/test/java/org/eclipse/csi/pia/`. FC-01 to FC-21 come from the first session. They are repeated
here because the plan takes the cases of only one report, and only FC-11 is worded differently.

FC-22 to FC-49 are new. FC-27, FC-29, FC-30, FC-32 and FC-35 each merge cases that describe the same
situation. The expected results follow the texts in section 3. FC-32 concerns an accepted risk, so
it tests only what the plugin and the documentation say about it.

| Case | Finding | When | Must | Test |
| --- | --- | --- | --- | --- |
| FC-01 | 2026-12-28: F-001 | The build job runs with `-Drevision=2.1.0`. The publication job calls the goal without it, and its POM gives `0-SNAPSHOT`. | The publication fails before it obtains a token and shows both versions. | `src/it/fc-01-revision` |
| FC-02 | 2026-12-28: F-001 | Two SBOMs without a configured version are selected, and only the second one states another version than the POM. | Neither SBOM is sent. | `src/it/fc-02-second-differs` |
| FC-03 | 2026-12-28: F-001 | The SBOM of an earlier build is published again, for example because PIA's answer was lost, after the branch has moved to the next version. | It fails because the versions differ, so the SBOM is not stored under a second version. | `src/it/fc-03-next-version` |
| FC-04 | 2026-12-28: F-001 | The project configures the product version for this SBOM, and the SBOM states another one. | The plugin shows both, warns and publishes. | `src/it/fc-04-configured-version` |
| FC-05 | 2026-12-28: F-002 | The release is started for a tag on a commit that passed the checks in a pull request but was never merged. | The workflow stops before the release credentials are available and says that the commit has not been merged. | `.github/release/tests/cases/fc-05-not-merged.sh` |
| FC-06 | 2026-12-28: F-002 | Someone with write access starts the workflow from their own branch, where they have changed the workflow file. | The protected environment refuses the run, and nobody can authorize it. | `.github/release/tests/cases/fc-06-branch-in-the-environment.sh`, by hand: `docs/release.md` |
| FC-07 | 2026-12-28: F-002 | The tag is moved to another commit after the checks or after the authorization. | Only files built from the commit that was checked and authorized can be published, never those of the other commit. | `.github/release/tests/cases/fc-07-moved-tag.sh` |
| FC-08 | 2026-12-28: F-002 | A first run has uploaded its files but stopped before the publication, and the release is started again from another commit with the same version. | The files of the first run are never published. Only files built from the newly authorized commit can be. | `.github/release/tests/cases/fc-08-files-of-a-first-run.sh` |
| FC-09 | 2026-12-28: F-002, F-005 | The status of a publication could not be read, and the workflow is started again, perhaps after the tag was moved. | The workflow first finds out what became of the first publication. If it cannot, or if the version is published or being published, it stops and publishes nothing. No build code runs next to the credentials. | `.github/release/tests/cases/fc-09-unknown-status.sh` |
| FC-10 | 2026-12-28: F-003 | The POM contains `<skip>${pia.skip}</skip>`, and the property is defined only in a profile that the publication job does not use. | The plugin fails before it obtains a token and names the option and its valid values. | `src/it/fc-10-undefined-skip` |
| FC-11 | 2026-12-28: F-003 | A parent POM sets the skip option to `snapshots`, a value that the Maven Deploy Plugin accepts for its own skip option. | The plugin fails and says that only `true` and `false` are valid. | `src/it/fc-11-snapshots` |
| FC-12 | 2026-12-28: F-003 | A CI job that can get a token starts a dry run with the value `yes` or `1`, for example after a publication with an unknown outcome. | Nothing is sent, so the SBOM is not duplicated, and the message names the valid values. | `src/it/fc-12-dry-run-yes` |
| FC-13 | 2026-12-28: F-003 | Three SBOMs are selected, and the skip option of one module cannot be read. | None of the three is sent. | `src/it/fc-13-unreadable-skip` |
| FC-14 | 2026-12-28: F-004 | The build job uses a profile that adds the module `tck`. The publication job does not, in its first run or when it is repeated after a lost answer, and the pattern of the root project finds `tck/target/bom.json`. | The publication fails and names the file. Nothing is sent under the artifactId of the root project. | `src/it/fc-14-profile-module` |
| FC-15 | 2026-12-28: F-004 | The pattern finds a file in a folder that is no module, for example one that the build job has handed over or that an older branch has left behind. | The publication fails and names the file, unless its name and version are configured. | `src/it/fc-15-no-module` |
| FC-16 | 2026-12-28: F-004 | The pattern finds three SBOMs, and only one of them belongs to a module that is not in the build. | None of the three is sent. | `src/it/fc-16-one-of-three` |
| FC-17 | 2026-12-28: F-004 | A project in another repository has the root POM of a product as its parent. That POM lists its SBOM under the name "Whole Product", and the project calls the goal. | The inherited name is ignored, and the SBOM is published under the artifactId of this project. | `src/it/fc-17-whole-product` |
| FC-18 | 2026-12-28: F-001, F-004 | The files of the build job were unpacked in the wrong place, and the SBOM of a module lies in the build folder of the root project. | The publication fails before it obtains a token and shows the name in the SBOM and the default one. | `src/it/fc-18-wrong-place` |
| FC-19 | 2026-12-28: F-005 | A test dependency of the plugin has been compromised, and its code runs while the release is built. | It finds neither the signing key nor the Maven Central token, because the job that builds and tests has no credentials. | `ReleaseWorkflowRulesTest` |
| FC-20 | 2026-12-28: F-005 | The built files change between the build job and the publishing job. | The checksums do not match, and nothing is signed or published. | `.github/release/tests/cases/fc-20-changed-file.sh` |
| FC-21 | 2026-12-28: F-005 | Signing succeeds but the upload fails, and the publishing job runs again. | It publishes the same built files and does not build again next to the credentials. | `.github/release/tests/cases/fc-21-upload-fails.sh` |
| FC-22 | F-001 | The job that builds a release and the job that signs it use the same Maven cache, and a compromised test dependency has changed the JAR of the pinned signing plugin in it. | The signing job does not use this cache, so the changed plugin never runs next to the signing key. | `ReleaseWorkflowRulesTest` |
| FC-23 | F-001 | The signing job fails after it has signed the files and is started again. A cache that an ordinary build of the main branch has saved would fit. | It uses no cache in this run either, and takes the same finished files as before. | `ReleaseWorkflowRulesTest` |
| FC-24 | F-001 | The finished files of a release also contain a changed POM or a `.mvn` folder. | Maven runs with the POM of the authorized commit, and nothing from the finished files is executed. | `.github/release/tests/cases/fc-24-additional-files.sh` |
| FC-25 | F-001 | The files that the build job of a multi-module project hands over contain `.mvn/maven.config` or a changed `pom.xml` next to the SBOMs. | The documented publication job takes only the SBOMs, and no other file reaches the folder in which Maven runs. | `src/it/fc-25-files-of-the-build-job`, `DocumentedTextsTest` |
| FC-26 | F-001 | The files of a release are handed over only in part, and the JAR of the plugin is missing in the signing job. | The job stops before it signs anything, and does not build the missing file itself. | `.github/release/tests/cases/fc-26-missing-file.sh` |
| FC-27 | F-002 | Someone with write access creates a new tag on their own unmerged commit, in which they have changed the release workflow, and starts the workflow on this tag: for the first time, again after a refusal, or after a publication whose result never came back. | The protected environment refuses every run, nobody can authorize it, and no job with credentials starts. | `.github/release/tests/cases/fc-27-tag-in-the-environment.sh`, by hand: `docs/release.md` |
| FC-28 | F-002 | Someone with write access creates a branch such as `release/9.x` from an unreviewed commit, and a maintainer starts the release of a tag on it. | The workflow stops before the credentials are available and says that the commit has not been merged. | `.github/release/tests/cases/fc-28-release-branch.sh` |
| FC-29 | F-003 | A CI job sets the variable of the profile to `false`, `0` or `no`, for example because it only stages a release. | Nothing is published, and Maven does not load the plugin. | `src/it/fc-29-variable-values`, `DocumentedTextsTest` |
| FC-30 | F-003 | A POM sets the dry-run option to `false`. A CI job that can get a token starts a dry run on the command line, for example to see what it would send again after a lost answer. | The plugin obtains no token and sends nothing. | `src/it/fc-30-dry-run-wins` |
| FC-31 | F-003 | Three SBOMs are selected, the skip option is set to `true` on the command line, and one module sets it to `false` in its own POM. | None of the three is sent. | `src/it/fc-31-skip-wins` |
| FC-32 | F-004, F-006 | Two repositories of the same project in PIA publish a module `api` in version 1.0.0, and neither configures a product name. | The documentation has explained beforehand that PIA accepts both and that the second SBOM replaces the first one. Before it sends anything, the plugin shows the groupId behind the default name (AR-001). | `src/it/fc-32-two-repositories`, `DocumentedTextsTest` |
| FC-33 | F-004 | PIA accepts the module `api` of the second repository and then refuses its module `engine`, which is not registered. | The message lists `api` as accepted, so that the maintainers see that it was stored although the job failed. | `src/it/fc-33-api-engine` |
| FC-34 | F-004 | The second repository then registers another name and sets it in its own list of SBOMs. The first one publishes its SBOM again, and later both publish their next release. | Each SBOM is stored under the name of its own repository, and neither replaces the other one. | `src/it/fc-34-other-name` |
| FC-35 | F-004, F-006 | PIA's answer to an upload is lost, and the maintainer wants to publish again. | The message names the product and the version. It says that the SBOM may have been stored, and that another file under this name and version may replace it. | `src/it/fc-35-lost-answer` |
| FC-36 | F-006 | The complete pipeline of a published release runs again, and its build produces another SBOM for the same version. | The plugin shows a checksum that differs from that of the first run. The documentation says that only the file of the release may be published again. | `src/it/fc-36-other-file-same-version`, `DocumentedTextsTest` |
| FC-37 | F-006 | PIA accepts the first of three SBOMs and refuses the second one, and the job runs again after the correction. | The first run has said that a new run sends the first SBOM again. The new run sends the same file and shows the same checksum. | `src/it/fc-37-run-again` |
| FC-38 | F-007 | 1.0.1 was published after 2.0.0 with the latest flag left on, and is published again with the flag turned off. | The plugin shows the flag as a request and does not claim that 1.0.1 is no longer the latest version. The documentation says that publishing again cannot correct the mark. | `src/it/fc-38-latest-mark`, `DocumentedTextsTest` |
| FC-39 | F-007 | The service behind PIA refuses the SBOM of 1.0.1 but creates the version as the latest one, and the maintainer publishes a corrected SBOM with the flag turned off. | The message of the first failure has already said that publishing again does not remove this mark. | `src/it/fc-39-service-behind-pia-refuses` |
| FC-40 | F-007 | PIA's answer to the first upload of 1.0.1 is lost, and the version is published again with the other value of the flag. | The plugin shows the flag as a request, because the service behind PIA may ignore it if the first upload has arrived. | `src/it/fc-40-other-flag` |
| FC-41 | F-008 | 1.1.0 was staged, given up and staged again, and the local Maven repository of the agent still contains the SBOM of the first attempt. | The documented job starts with an empty local Maven repository. PIA receives the SBOM of the second attempt, byte for byte the file that has become public. | `src/it/fc-41-staged-twice`, `DocumentedTextsTest` |
| FC-42 | F-008 | Two staged attempts of 1.1.0 exist at the same time, and one address serves the files of both. | The documented job copies the file from the repository in which the release has become public, never from this address. | `StagedReleaseTest` |
| FC-43 | F-008 | PIA's answer is lost, and the job for a staged release runs again on another agent. | It sends the same file as the first time and shows the same checksum. | `src/it/fc-43-another-agent` |
| FC-44 | F-008 | The SBOMs of two modules have been copied from the repository, and the copy for a third module fails. | The job stops, and nothing is sent. | `src/it/fc-44-copy-fails`, `CopyCommandsTest`, `DocumentedTextsTest` |
| FC-45 | F-009 | Maven Central shows a version as published, nothing is on GitHub Packages yet, and the workflow is started again. | It publishes the files of Maven Central, including the signatures, on GitHub Packages. It builds and signs nothing. | `.github/release/tests/cases/fc-45-complete-github-packages.sh` |
| FC-46 | F-009 | The upload to GitHub Packages stopped after some files of the version were stored, and the workflow is started again. | It compares the stored files with those on Maven Central, adds only the missing ones, and reports a success only when all of them are there and identical. | `.github/release/tests/cases/fc-46-some-files-stored.sh` |
| FC-47 | F-009 | The answer to the last file was lost although the file was stored, and the step runs again. | The workflow finds identical files, uploads nothing and reports the version as published on GitHub Packages. | `.github/release/tests/cases/fc-47-lost-answer-of-the-last-file.sh` |
| FC-48 | F-009 | The upload of a test version that is only on GitHub Packages stopped halfway, and its signed files are gone. | The workflow stops and says that this version cannot be completed and that a new number is needed. | `.github/release/tests/cases/fc-48-test-version-given-up.sh` |
| FC-49 | F-009 | An administrator has deleted a test version from GitHub Packages, and somebody starts a release with the same number but other files. | The workflow refuses the number, because the earlier files may still be in use. | `.github/release/tests/cases/fc-49-number-used.sh`, by hand: `docs/release.md` |
