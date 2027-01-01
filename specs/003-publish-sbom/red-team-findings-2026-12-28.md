# Red Team Findings: Publish SBOMs to PIA

**Session**: RT-003-publish-sbom-2026-12-28
**Target**: `specs/003-publish-sbom/spec.md`
**Date**: 2026-12-28
**Maintainer**: sebastien.heurtematte
**Attacked by**: separate agents (one agent, which did not write the spec)
**Lenses**: Trust-Boundary Adversary
**Selection method**: auto (matched triggers: `contracts` and `multi_party`)
**Supporting context**: constitution 1.3.0; specifications 001 and 002; PIA source and documentation at `bf859c0`; official documentation of Maven, GitHub and Maven Central; trials with Maven 3.9.16
**Wall-clock**: 16 minutes

> One lens is below the recommended minimum of three, so this session covers trust assumptions only.
> No other lens in the catalog matches the triggers of this spec.

## 1. Session Summary

_Drafted by the agent that ran the session, for the maintainer to confirm or change._

One lens gave five findings, all of them HIGH, and all of them were confirmed. The spec accepted an
SBOM made for another version or another product, at most with a warning (F-001, F-004), and read an
unclear skip option as "no" (F-003). The release of the plugin was also too open: a commit that
nobody had merged could be published (F-002), and the code that builds the plugin could reach the
signing key (F-005).

All five are fixed in the spec, and no risk was accepted. For each of the three questions, the
maintainer chose the stricter answer. This has a price: a release needs two maintainers, a project
whose SBOM states another name or version has to configure it once, and a parent POM cannot set the
product names of its children. Six smaller points beyond the limit of five findings are fixed as
well (T5).

## 2. Findings

Findings are cited below by their last three digits: F-001 stands for
`F-RT-003-publish-sbom-2026-12-28-001`.

### Trust-Boundary Adversary

| ID | Severity | Location | Finding | Suggested resolution | Status |
| --- | --- | --- | --- | --- | --- |
| F-RT-003-publish-sbom-2026-12-28-001 | HIGH | FR-016 (version warning), FR-008 (default version), edge case "The SBOM belongs to another version", assumption on the separate publication job | **An SBOM is stored under the wrong version while the job stays green.** In the recommended setup, one job produces the SBOM and another job reads the default version from the POM. If the build job sets the version itself, for example with `-Drevision=2.1.0` or in a release checkout, the publication job sees a different one. The plugin notices this, but FR-016 only makes it warn, so it sends the SBOM of 2.1.0 as `0-SNAPSHOT`, marked as the latest version. The release then has no SBOM, and PIA cannot withdraw the wrong one, although Story 3 says that an accidental publication is worse than a missing one. | If the version is the default one and the SBOM states another version for its main component, the plugin fails before it obtains a token, shows both versions and says how to set the right one. The warning stays for a version that the project has configured for this SBOM. | spec-fix |
| F-RT-003-publish-sbom-2026-12-28-002 | HIGH | FR-034, FR-035, Story 8 scenario 1 | **A commit that no maintainer has approved can be released on Maven Central.** FR-035 accepts every tagged commit that has passed the checks of 002, but these checks also pass on a pull request that was never approved or merged, even on one that weakens them. Anyone with write access can push such a tag and start the workflow from it, and FR-034 neither limits the protected environment to protected branches and tags nor says whether one person may both start and authorize a release. 002 (FR-011) forbids running unmerged code next to a secret, but the list of what the release workflow has to check does not include it, so nothing would notice. PIA itself has already pushed a release tag to an unmerged branch by accident. | FR-035 requires that the commit is on the protected main branch or a protected release branch and that its tag cannot be moved, and the workflow checks both before the credentials are available. FR-034 requires that the protected environment accepts only these branches and tags, and says who may authorize a release that they started themselves. | spec-fix |
| F-RT-003-publish-sbom-2026-12-28-003 | HIGH | FR-009, FR-016, FR-004 (skip option), FR-018 (dry run), edge case "An option uses a Maven property that is not defined" | **A skip or dry-run option that Maven cannot read counts as "no", and the SBOM is published.** FR-009 and FR-016 refuse an unreadable address, audience, name, version, flag or path, but they do not mention the skip and dry-run options. For a boolean option, Maven silently turns an undefined property, and every value other than `true`, into `false`. A maintainer who writes `<skip>snapshots</skip>`, as the EE4J parent does for the deploy plugin, or whose property is defined only in a profile that the publication job does not use, publishes exactly what they wanted to hold back. The two options that prevent an accident are the ones that fail open, and PIA cannot undo the result. | Extend FR-009 to every option of the plugin. Extend FR-016 to the skip, dry-run and activation options: only `true` and `false` are valid, and any other value stops the plugin before it obtains a token. | spec-fix |
| F-RT-003-publish-sbom-2026-12-28-004 | HIGH | FR-008, FR-010, FR-013, Story 5 scenario 2, edge case "The build does not contain the module to which an SBOM belongs" | **The SBOM of a module or of another project is stored as the SBOM of the whole product.** FR-008 gives an SBOM the name of the innermost module whose folder contains it, "and otherwise the root project". Maven does not know a module that only an inactive profile declares, or a folder that is no longer a module, so a pattern such as `*/target/bom.json` publishes its SBOM under the artifactId of the root project, and the skip option of that module is not even read. FR-008 forbids this for modules that are not in the build, but does not say how to recognize one. In the same way, a separate project whose parent is the root POM of a product inherits the product name, because FR-013 protects only the modules of the same build. | State that a file found by a pattern outside the folders of the modules in the build, or below a folder with a POM that is not in the build, needs a configured name and version, and that the publication fails otherwise. A product name and a version apply only to the project whose own POM sets them, whether or not it is a module. | spec-fix |
| F-RT-003-publish-sbom-2026-12-28-005 | HIGH | FR-034, FR-035, FR-037 | **Any dependency of the release build can take the signing key and the publishing token.** FR-037 keeps the credentials in the protected environment, but does not keep them away from the code that builds and tests the plugin. The usual way to use the official publishing plugin is a single `mvn deploy` that compiles, tests, signs and uploads, so every build plugin and test dependency runs next to the signing key and the Maven Central token. One compromised update is then enough to publish malicious versions in the project's name. 001 (FR-018) asks the users of the plugin to separate the build from the publication for exactly this reason, but 003 does not ask it of its own release. | Require that a release is built and tested in a job without credentials. The job in the protected environment takes only the finished files, compares them with the checksums of the build, and runs nothing but Maven and the pinned plugins that sign and publish. | spec-fix |

**Severity scale.** CRITICAL: implemented exactly as written, the feature's purpose is defeated in
the recommended setup. HIGH: the same in a supported setup that is not recommended, or after a
plausible mistake. MEDIUM: a protection is weakened, or a rule cannot be tested as written. LOW:
minor.

### Verification

Every finding was checked again after the attack, outside the attacking agent. All five hold.

- **F-001**: reproduced with Maven 3.9.16 and the CycloneDX Maven plugin 2.9.3. A build with
  `-Drevision=3.4.0` wrote an SBOM for version 3.4.0. A direct goal call without this property saw
  version `0.0.0-SNAPSHOT` and ended with a success. Maven's own guide to CI-friendly versions sets
  the version on the command line, and `release:perform` builds in a checkout of its own. In
  ordinary builds, including those of snapshots, the SBOM states exactly the artifactId and the
  version of the project, so a strict comparison does not affect them.
- **F-002**: follows from the texts. The checks of 002 run on every pull request (FR-001), and the
  approval is a condition of the merge, not a check (FR-006). According to GitHub's documentation,
  write access is enough to start a workflow from any branch. An environment limits branches and
  tags, prevents people from authorizing their own runs and binds administrators only if it is
  configured to do so. PIA's `CHANGELOG.md` (L23-27) describes the tag on an unmerged branch.
- **F-003**: reproduced with Maven 3.9.16 and a plugin written for the trial. An undefined property,
  `snapshots`, `yes` and `1` were all read as `false`, without a warning. The EE4J parent 2.0.6
  (L410) sets `<skip>snapshots</skip>` for the deploy plugin, which documents this value.
- **F-004**: reproduced with Maven 3.9.16. After a build with a profile that adds a module,
  `*/target/bom.json` found the SBOM of this module, that of an ordinary module and that of a folder
  that is no longer a module. A call without the profile knew only the root project and the ordinary
  module. A separate project with this root POM as its parent received its product name.
- **F-005**: follows from the texts and from the documentation of Maven Central, in which one
  `mvn deploy` builds, signs and uploads. A trial with `central-publishing-maven-plugin` 0.12.0
  showed that the fix works: the publishing job took the finished files, ran no test code and put
  the same JARs into the bundle. If a JAR was missing or a class had changed, Maven silently built
  the JAR again, so the job has to compare the checksums itself.

### Points beyond the limit

The lens reported seven more points than its limit of five findings allows. They are not findings of
this session, but they were checked as well. Six of them hold and are fixed too (T5 in section 3).
The seventh is already covered: a project that replaces only the inherited address still sends a
token for the audience of its parent POM, and 001 (FR-003) makes the plugin warn about this.

## 3. Resolutions Log

Applied on 2026-12-28 to `specs/003-publish-sbom/spec.md`. The attacked version is identified by
`target_sha256` in section 5.

**Where fixes can land.** The project lists `specs/*/spec.md` in `editable_paths`, so every fix is
in `specs/003-publish-sbom/spec.md`. New scenarios are at the end of their story, so that references
to the existing ones stay valid.

**Agreement.** The maintainer was asked about the technical list and the three questions in one
message. They first answered the questions, and then confirmed the whole list, T1 to T5, in a second
message.

### Technical findings

These have a right answer: once applied, the feature behaves as the spec already intends. All of
them are proposed as `spec-fix`.

The list is kept as it was proposed. The points where the final wording differs are given after it.

- **T1 (F-002, except question 2)**
  - FR-034, added: "This environment MUST accept only the protected main branch, protected release
    branches and protected tags."
  - FR-035, instead of the last two sentences: "A release MUST be built from a tagged commit that
    has been merged into the protected main branch or a protected release branch and has passed all
    the checks of specification 002. Its tag MUST be protected against changes. The workflow MUST
    check the commit and the tag before the credentials are available, and everything else before it
    publishes. It MUST publish only files built from the commit that was checked and authorized."
  - FR-036, added: "When a release is started again, the workflow MUST first find out what became of
    the earlier attempt. It MUST stop if it cannot, or if the version is already published or being
    published. It MUST NOT publish files that an earlier attempt has uploaded."
  - Story 8, new scenario 7: "**Given** a tag on a commit that has not been merged, **When** a
    maintainer starts the release, **Then** the workflow stops before the credentials are available
    and says that the commit has not been merged."
- **T2 (F-003)**
  - FR-009, first sentence: it applies to every option of the plugin, no longer only to those of
    FR-006 and FR-008 and to the path or the pattern of an SBOM.
  - FR-016, last point of the list: "each option that can only be on or off is either `true` or
    `false`: the latest flag, the skip option, the dry run and the activation."
  - FR-016, added after the list: "If these options show that there is nothing to do, because the
    publication is skipped or not enabled, the plugin MUST NOT make any other check." Projects that
    only inherit the plugin therefore build as before.
  - Edge case on undefined properties, added: "Maven also reads values such as `yes` or `snapshots`
    as `false`, so a misspelled skip option would not prevent the publication. The plugin refuses
    such a value (FR-016)."
  - Story 3, new scenario 6: "**Given** a skip or dry-run option whose value is neither `true` nor
    `false`, or uses an undefined property, **When** the publication runs, **Then** it fails before
    it obtains a token, and the message names the option and its valid values."
- **T3 (F-004, except questions 1 and 3)**
  - FR-008, first default: "for the name and the version, the artifactId and the version of the
    project to which the SBOM belongs. This is the module that selects it in its own POM, or the
    project in the build whose build folder (`target` by default) contains it. In a single-module
    project, an SBOM that is given by its path always belongs to the project;"
  - FR-008, after the list: "If an SBOM belongs to no project in the build, its name and its version
    have to be configured." The rest of the paragraph stays. In a multi-module project, this now
    also applies to an SBOM that lies outside all build folders.
  - Edge case "The build does not contain the module to which an SBOM belongs", first sentence: "for
    example because of Maven's `-N` option, because only an inactive profile declares the module, or
    because an older version has left its folder behind."
  - Story 5, new scenario 13: "**Given** a pattern that also finds the SBOM of a module that is not
    in the build, **When** the publication runs, **Then** nothing is published, and the message
    names this file and explains how to correct the selection."
- **T4 (F-005)**
  - FR-037, added: "The plugin MUST be built and tested in a job that does not have them. The job
    that has them MUST take the finished files, MUST check that they are unchanged before it signs
    them, and MUST run only Maven and the pinned plugins that package, sign and publish."
  - Story 8, new scenario 8: "**Given** a build dependency or a test that has been compromised,
    **When** it runs during a release, **Then** it can reach neither the signing key nor the
    publishing credentials."
  - Assumptions, new entry: "Separating the build of a release from its publication protects the
    credentials, not the content of the files. A compromised build dependency can still change what
    is released."
- **T5 (points beyond the limit, not findings of this session)**
  - FR-027, two more causes of a 401: an audience that the installation does not expect, and a token
    service that PIA cannot reach (`pia/oidc.py` L85-88 and L115-130, `pia/main.py` L301-309).
  - FR-028, added: "If the service behind PIA may have refused the SBOM, the message MUST say that
    this service may have created the version all the same, without an SBOM and marked as the
    latest." Dependency-Track 4.14.0 creates the version before it checks the SBOM.
  - FR-007, added: the message that refuses an address does not repeat a user name or a password
    that it contains.
  - FR-029, added: the names of the files that a pattern finds are cleaned in the same way, because
    the build job has chosen them.
  - FR-008, added: the latest flag of an SBOM takes precedence over the one for the whole build.
  - Assumptions, new entry: a module counts as failed if Maven reports it as failed. If a project
    tells Maven to ignore test failures, the plugin does not see them. A trial confirmed this.

Confirmation of this list: yes, by the maintainer, on 2026-12-28.

Apart from single words, the text in the spec differs from this list in these points:

- FR-004 was not in the list but has changed as well. After T3, an SBOM in the folder of a module,
  but outside its build folder, no longer belongs to this module. FR-004 now says that the skip
  option of the module still covers it.
- FR-007 forbids the plugin to show this user name or password anywhere, not only in the message
  that refuses the address.
- FR-009 does not apply to an inherited name or version, because the plugin ignores it (question 3).
- FR-016 gives "skipped or not enabled" only as examples. A dry run and a direct call also have
  something to do if the publication is not enabled (FR-002, FR-018).
- FR-037 also allows the pinned steps of the workflow, because the job has to fetch the finished
  files before Maven can publish them.
- The edge case on a module that is not in the build also says that the message names the file and
  how to correct the selection, as in Story 5, scenario 13.

### Owner decisions

1. **What happens if the SBOM states another name or version than the default one? (F-001, F-004)**
   An SBOM says for which product and version it was made. If this differs from what the plugin
   takes from the POM, it is probably the wrong SBOM, or the build had set another version.
   - **A (recommended)**: the publication fails before it obtains a token, shows both values and
     says how to set the right one. If the project has configured the version for this SBOM, the
     plugin only warns. Gives up: a project whose SBOM differs on purpose, for example because
     another tool produced it, has to configure the name or the version once.
   - **B**: the plugin only warns, as it does now for the version. Gives up: an SBOM can be stored
     under the wrong version or product while the job stays green, and PIA cannot withdraw it.
   - Edits for A: FR-016 (last sentence), edge case "The SBOM belongs to another version", Story 1
     (new scenario 7).
   - Answer: "A"
   - Applied: a new check in FR-016, which also says what the message shows and when the plugin only
     warns; the edge case on an SBOM of another product or version; Story 1 (scenario 7); the
     assumption on what the plugin does not judge.
2. **May the person who starts a release also authorize it? (F-002)** If one person can do both, one
   stolen account or one mistake is enough to publish a version that Maven Central never removes.
   - **A (recommended)**: no. Another maintainer authorizes it, and administrators cannot bypass
     this. Gives up: a release is not possible while only one maintainer is available. Specification
     002 assumes that there are at least two.
   - **B**: yes. Gives up: the check by a second person. The remaining risk is recorded as accepted.
   - Edits for A: FR-034, Story 8 (scenario 1).
   - Answer: "A"
   - Applied: FR-034 and Story 8 (independent test and scenario 1).
3. **Does a product name in a parent POM apply to the projects that inherit from it? (F-004)** A
   project in another repository can use the root POM of a product as its parent. It then inherits
   the name of this product, and its own SBOM would be stored as that product.
   - **A (recommended)**: no. The name and the version of an SBOM count only in the project's own
     POM or on the command line, and the plugin says when it ignores an inherited one. All other
     options can still be inherited. Gives up: a parent POM cannot set the names of its children,
     not even with a rule such as `${project.name}`.
   - **B**: yes, like any other option, and the documentation warns about it. Gives up: a project
     that does not set its own name publishes as the product of its parent. The remaining risk is
     recorded as accepted.
   - Edits for A: FR-010, FR-013, Key Entities (Own POM), Edge Cases, Story 7 (new scenario 5).
   - Answer: "A"
   - Applied: FR-010 contains the rule, because it also applies to single-module projects, and
     FR-013 refers to it; Key Entities (Own POM); a new edge case; Story 7 (scenario 5).

### Resolution stubs

| Finding | Group | Category | downstream_ref |
| --- | --- | --- | --- |
| F-001 | owner decision (question 1) | spec-fix | `specs/003-publish-sbom/spec.md`: FR-016, Story 1 scenario 7, Edge Cases, Assumptions |
| F-002 | owner decision (question 2), rest technical (T1) | spec-fix | `specs/003-publish-sbom/spec.md`: FR-034, FR-035, FR-036, Story 8 (independent test, scenarios 1 and 7) |
| F-003 | technical (T2) | spec-fix | `specs/003-publish-sbom/spec.md`: FR-009, FR-016, Story 3 scenario 6, Edge Cases |
| F-004 | owner decision (questions 1 and 3), rest technical (T3) | spec-fix | `specs/003-publish-sbom/spec.md`: FR-004, FR-008, FR-010, FR-013, FR-016, Story 5 scenario 13, Story 7 scenario 5, Key Entities (Own POM), Edge Cases |
| F-005 | technical (T4) | spec-fix | `specs/003-publish-sbom/spec.md`: FR-037, Story 8 scenario 8, Assumptions |

T5 belongs to no finding. It is in FR-007, FR-008, FR-027, FR-028, FR-029 and the Assumptions.

## 5. Session Metadata

```yaml
report_format: 2
session_id: RT-003-publish-sbom-2026-12-28
target: specs/003-publish-sbom/spec.md
target_sha256: 622287e2252fe08856ba51ac385ddfb70f040ecc3feb1edd79c57382eba4de50
date: 2026-12-28
matched_triggers:
  - contracts    # keyword match
  - multi_party  # added by judgement: a release needs a separate authorization
lenses:
  - name: Trust-Boundary Adversary
    started: 2026-12-28T11:06:17+01:00
    duration_seconds: 946
    findings: 5
selection_method: auto
warnings:
  - One lens only, below the recommended minimum of three.
  - The constitution declares no red team trigger criteria, so the six default categories were used.
lens_failures: []
dropped_findings: 7
counts_by_severity:
  CRITICAL: 0
  HIGH: 5
  MEDIUM: 0
  LOW: 0
technical: 2
owner_decisions: 3
resolutions:
  spec-fix: 5
  new-OQ: 0
  accepted-risk: 0
  out-of-scope: 0
unresolved: 0
```

## 6. Failure Cases

The Test column names the test that proves the case: a sample build with real Maven in `src/it/`, a
case of the release in `.github/release/tests/cases/`, or a unit test in
`src/test/java/org/eclipse/csi/pia/`. FC-03, FC-09, FC-12 and FC-14 each merge two cases of the
attacker that describe the same situation. FC-18 was added during the verification. The expected
results of FC-01 to FC-03, FC-17 and FC-18 follow the answers to questions 1 and 3. Those of FC-07
to FC-10 were adapted to the final wording of the spec.

| Case | Finding | When | Must | Test |
| --- | --- | --- | --- | --- |
| FC-01 | F-001 | The build job runs with `-Drevision=2.1.0`. The publication job calls the goal without it, and its POM gives `0-SNAPSHOT`. | The publication fails before it obtains a token and shows both versions. | `src/it/fc-01-revision` |
| FC-02 | F-001 | Two SBOMs without a configured version are selected, and only the second one states another version than the POM. | Neither SBOM is sent. | `src/it/fc-02-second-differs` |
| FC-03 | F-001 | The SBOM of an earlier build is published again, for example because PIA's answer was lost, after the branch has moved to the next version. | It fails because the versions differ, so the SBOM is not stored under a second version. | `src/it/fc-03-next-version` |
| FC-04 | F-001 | The project configures the product version for this SBOM, and the SBOM states another one. | The plugin shows both, warns and publishes. | `src/it/fc-04-configured-version` |
| FC-05 | F-002 | The release is started for a tag on a commit that passed the checks in a pull request but was never merged. | The workflow stops before the release credentials are available and says that the commit has not been merged. | `.github/release/tests/cases/fc-05-not-merged.sh` |
| FC-06 | F-002 | Someone with write access starts the workflow from their own branch, where they have changed the workflow file. | The protected environment refuses the run, and nobody can authorize it. | `.github/release/tests/cases/fc-06-branch-in-the-environment.sh`, by hand: `docs/release.md` |
| FC-07 | F-002 | The tag is moved to another commit after the checks or after the authorization. | Only files built from the commit that was checked and authorized can be published, never those of the other commit. | `.github/release/tests/cases/fc-07-moved-tag.sh` |
| FC-08 | F-002 | A first run has uploaded its files but stopped before the publication, and the release is started again from another commit with the same version. | The files of the first run are never published. Only files built from the newly authorized commit can be. | `.github/release/tests/cases/fc-08-files-of-a-first-run.sh` |
| FC-09 | F-002, F-005 | The status of a publication could not be read, and the workflow is started again, perhaps after the tag was moved. | The workflow first finds out what became of the first publication. If it cannot, or if the version is published or being published, it stops and publishes nothing. No build code runs next to the credentials. | `.github/release/tests/cases/fc-09-unknown-status.sh` |
| FC-10 | F-003 | The POM contains `<skip>${pia.skip}</skip>`, and the property is defined only in a profile that the publication job does not use. | The plugin fails before it obtains a token and names the option and its valid values. | `src/it/fc-10-undefined-skip` |
| FC-11 | F-003 | A parent POM sets the skip option to `snapshots`, as the EE4J parent does for the deploy plugin. | The plugin fails and says that only `true` and `false` are valid. | `src/it/fc-11-snapshots` |
| FC-12 | F-003 | A CI job that can get a token starts a dry run with the value `yes` or `1`, for example after a publication with an unknown outcome. | Nothing is sent, so the SBOM is not duplicated, and the message names the valid values. | `src/it/fc-12-dry-run-yes` |
| FC-13 | F-003 | Three SBOMs are selected, and the skip option of one module cannot be read. | None of the three is sent. | `src/it/fc-13-unreadable-skip` |
| FC-14 | F-004 | The build job uses a profile that adds the module `tck`. The publication job does not, in its first run or when it is repeated after a lost answer, and the pattern of the root project finds `tck/target/bom.json`. | The publication fails and names the file. Nothing is sent under the artifactId of the root project. | `src/it/fc-14-profile-module` |
| FC-15 | F-004 | The pattern finds a file in a folder that is no module, for example one that the build job has handed over or that an older branch has left behind. | The publication fails and names the file, unless its name and version are configured. | `src/it/fc-15-no-module` |
| FC-16 | F-004 | The pattern finds three SBOMs, and only one of them belongs to a module that is not in the build. | None of the three is sent. | `src/it/fc-16-one-of-three` |
| FC-17 | F-004 | A project in another repository has the root POM of a product as its parent. That POM lists its SBOM under the name "Whole Product", and the project calls the goal. | The inherited name is ignored, and the SBOM is published under the artifactId of this project. | `src/it/fc-17-whole-product` |
| FC-18 | F-001, F-004 | The files of the build job were unpacked in the wrong place, and the SBOM of a module lies in the build folder of the root project. | The publication fails before it obtains a token and shows the name in the SBOM and the default one. | `src/it/fc-18-wrong-place` |
| FC-19 | F-005 | A test dependency of the plugin has been compromised, and its code runs while the release is built. | It finds neither the signing key nor the Maven Central token, because the job that builds and tests has no credentials. | `ReleaseWorkflowRulesTest` |
| FC-20 | F-005 | The built files change between the build job and the publishing job. | The checksums do not match, and nothing is signed or published. | `.github/release/tests/cases/fc-20-changed-file.sh` |
| FC-21 | F-005 | Signing succeeds but the upload fails, and the publishing job runs again. | It publishes the same built files and does not build again next to the credentials. | `.github/release/tests/cases/fc-21-upload-fails.sh` |
