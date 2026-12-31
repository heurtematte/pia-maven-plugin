# Red Team Findings: Secure Handling of the CI Identity Token

**Session**: RT-001-secure-token-handling-2026-12-28
**Target**: `specs/001-secure-token-handling/spec.md`
**Date**: 2026-12-28
**Maintainer**: sebastien.heurtematte
**Attacked by**: separate agents (one agent, which did not write the spec)
**Lenses**: Trust-Boundary Adversary
**Selection method**: explicit (`--lenses`)
**Supporting context**: constitution 1.1.0; PIA source, design and threat model at `bf859c0`; official OIDC documentation of the CI platforms; PyPI and OWASP guidance
**Wall-clock**: 14 minutes

> One lens is below the recommended minimum of three, so this session covers trust assumptions only.
> The maintainer chose the lens explicitly.

## 1. Session Summary

_Drafted by the agent that ran the session, for the maintainer to confirm or change._

One lens gave five findings, and all of them were confirmed. The spec described the separation of
the build and the publication too loosely (F-001) and overlooked inherited Maven extensions (F-002).
It also assumed that each PIA installation has its own audience (F-003), that a Jenkins job can keep
the token to itself (F-004), and that only pull requests contain unreviewed code (F-005).

Three findings are fixed in the spec. The other two are fixed in part, and the rest is an accepted
risk: Maven extensions of the project's existing POM (AR-001) and the other jobs of a Jenkins
instance (AR-002).

## 2. Findings

Findings are cited below by their last three digits: F-001 stands for
`F-RT-001-secure-token-handling-2026-12-28-001`.

### Trust-Boundary Adversary

| ID | Severity | Location | Finding | Suggested resolution | Status |
| --- | --- | --- | --- | --- | --- |
| F-RT-001-secure-token-handling-2026-12-28-001 | CRITICAL | FR-018, SC-004, edge case on other code in the same job | **A separate step, or a job that reuses the build's files, still lets build code reach the token.** The spec treats "a separate job or step" as the barrier, but sets no condition on what the build hands over. A Jenkins step shares the agent, the workspace and the local Maven repository with the build, and a separate job may restore the build's cache or unpack its workspace. Maven runs the plugin jar it finds in its local repository without checking it again, so a compromised build dependency only has to replace the publishing plugin's jar to run with the token. Such an example meets FR-017, FR-018 and SC-004 as written. | Define the separation by its property: the publication runs where no build code has written or is running, and takes only the SBOM from the build, as data. Check it in SC-004 for every example, and state that the build still decides what the SBOM contains. | spec-fix |
| F-RT-001-secure-token-handling-2026-12-28-002 | HIGH | US1, FR-017, FR-018, SC-004, assumption on code in the same job | **The recommended publication job runs third-party code that SC-004 does not count.** When Maven starts in the project's checkout, extensions that the project declares, inherits from a parent POM or lists in `.mvn/extensions.xml` run before and after the goal, even if only that goal is called, and can read the request credential. The Assumptions mention only extensions that the project declares, so whoever controls a parent POM is missing. SC-004 counts only "the project's own code or tests", so it reports 0 while an extension, or a plugin version that nobody chose, has access. | Have the documented publication load no extension from the project, its parents or `.mvn`, for example with a small dedicated POM without a parent and a fixed plugin version. Make SC-004 count all code that can get the token, and extend the stated limit to inherited extensions. | accepted-risk (AR-001), rest fixed |
| F-RT-001-secure-token-handling-2026-12-28-003 | HIGH | Key Entities (Audience), FR-012, FR-014, US1 independent test | **A token sent to one PIA installation can be valid at another.** The spec says that each installation has its own audience, but every PIA installation starts with the same default, `pia.eclipse.org`. FR-012 compares the token only with the configured audience, and FR-014 accepts whatever address is configured, including one inherited from a parent POM, so nothing notices that the two belong to different installations. A token sent to a test server or a mistyped address can then be used at the Eclipse installation until it expires. | Correct the definition, and require a separate audience for every test server. Before it obtains a token, the plugin shows the address and the audience, and warns when the audience names another host than the address. | spec-fix |
| F-RT-001-secure-token-handling-2026-12-28-004 | HIGH | FR-018 (Jenkins example), SC-004, Assumptions | **On Jenkins, every job can get the token that PIA accepts.** FR-018 requires an example in which only the publication can get the token. PIA accepts only the issuer of the whole instance, so the credential has to be global, and every job of that instance can use it; a credential limited to a folder has another issuer, which PIA refuses. PIA also checks no event for Jenkins, so a committer without release rights, or a pull request job that runs the contributor's Jenkinsfile, can get an accepted token, valid for one hour by default. | State that every job on the instance, and everyone who can change one, can publish for the project, and that the instance must not run Jenkinsfiles from unreviewed pull requests. Reword FR-018 for Jenkins to what can be enforced, and ask PIA to accept folder-level issuers. | accepted-risk (AR-002), rest fixed |
| F-RT-001-secure-token-handling-2026-12-28-005 | MEDIUM | Edge case on pull requests, FR-016, FR-018, US1 scenario 4 | **Only pull requests are excluded, so unreviewed branches can publish.** A push to any branch can also run code that nobody has reviewed, and PIA accepts pushes and manual runs from every branch. An example that publishes on every push meets FR-018, so a committer without release rights, or a bot that pushes a dependency update, publishes before any review. The message required by US1 scenario 4 and FR-016 explains how to allow a token request without saying that the permission belongs only in the publication job. | Have every example publish only from protected release branches or tags, and have the message name the publication job as the only place for the permission. State that PIA checks neither the branch nor the workflow, so everyone with write access can publish. | spec-fix |

**Severity scale.** CRITICAL: implemented exactly as written, the feature's purpose is defeated in
the recommended setup. HIGH: the same in a supported setup that is not recommended, or after a
plausible mistake. MEDIUM: a protection is weakened, or a rule cannot be tested as written. LOW:
minor.

### Verification

Every finding was checked again after the attack, outside the attacking agent. All five hold.

- **F-001**: reproduced with Maven 3.9.16. A plugin jar replaced in the local repository ran without
  a warning, even with strict checksums (`-C`) and forced updates (`-U`). With an empty local
  repository, the genuine plugin ran again. GitLab passes earlier artifacts to later jobs by
  default, and its Maven template caches `.m2/repository` for every job.
- **F-002**: reproduced with Maven 3.9.16. An extension brought by a parent POM ran before and after
  the single goal and could read the job's environment. The same happened with
  `.mvn/extensions.xml`, including from a dedicated POM in a subdirectory. It did not happen when
  that subdirectory had its own empty `.mvn` directory, or when the POM was outside the checkout. A
  goal called without a version ran the latest release. Checked after the owner's answer: code from
  a plugin marked with `<extensions>true</extensions>` runs even if none of its goals is called, and
  code from the same plugin without that mark does not. In a profile, it runs only when the profile
  is active. The EE4J parent 2.0.6 declares one extension, in its `oss-release` profile, and a
  project that inherits this parent loads none by default.
- **F-003**: `pia/config.py` L24 (default audience), `docker-compose.yml` L12 (same default),
  `pia/oidc.py` L174-186 (the audience is the only part of the token that names an installation).
- **F-004**: `pia/sync.py` L134-141 and `pia/models.py` L339 (exact issuer), L404-433 (no check for
  Jenkins), `docs/DESIGN.md` L597 (global scope), threat model `D-JENKINS-JOB`; Jenkins plugin
  `FolderIssuer.java` L67-69 and `IdTokenConfiguration.java` L59 (3600 seconds).
- **F-005**: threat model `D-EVENT-SEMANTICS` (branch, workflow and environment are not examined)
  and §1.13 (release refs, protected branches and tags, optional approval).

## 3. Resolutions Log

Applied on 2026-12-28 to `specs/001-secure-token-handling/spec.md`. The attacked version is
identified by `target_sha256` in section 5.

**Where fixes can land.** The red team never edits files under `specs/` unless the project lists
them in `editable_paths`. This project listed none and has no other version of the spec, so
`editable_paths: ["specs/*/spec.md"]` was added to
`.specify/extensions/red-team/red-team-config.yml`.

**Agreement.** The maintainer was asked about this setting, the technical list and the three
questions in one message. They answered the three questions and did not object to the rest. That was
taken as agreement; there is no explicit yes on record.

### Technical findings

These have a right answer: once applied, the feature behaves as the spec already intends. All of
them are proposed as `spec-fix` in `specs/001-secure-token-handling/spec.md`.

The list is kept as it was proposed. The points where the final wording differs are given after it.

- **T1 (F-001)**
  - FR-018, new text: "The documentation MUST recommend a publication that is separate from the
    build, with an example for GitHub Actions, GitLab CI, Jenkins and a platform that the plugin
    does not know. The publication MUST run where no build code has written or is running: it shares
    no agent, workspace, Maven repository or cache with the build, and takes only the SBOM from it,
    as data. Each example MUST fix the version of this plugin, and the token MUST live as briefly as
    the platform allows."
  - US1, new scenario 6: "**Given** a build that has altered its workspace, its cache or its local
    Maven repository, **When** the publication runs, **Then** it uses nothing from the build except
    the SBOM."
  - Edge case on other code in the same job, last sentence: "Only a separate publication can
    (FR-018)."
  - Assumptions, new entry: "The build still decides what the SBOM contains. A separate publication
    protects the token, not the content of the SBOM."
- **T2 (F-002, except question 1)**
  - SC-004, new text: "In every documented example, 0 pieces of code other than Maven, this plugin
    and the pinned CI steps of the example run where the token can be obtained."
  - Assumption on other code in the same job: "including Maven extensions that the project declares,
    inherits from a parent POM or lists in `.mvn/extensions.xml`".
- **T3 (F-003)**
  - Key Entities, Audience: "the identifier of the service a token is meant for. PIA installations
    that keep PIA's default share the same audience, and a token sent to one of them is then valid
    at the others."
  - FR-003, added: "Before it obtains a token, the plugin MUST show the configured PIA address and
    audience, and MUST warn when the audience names another host than the address."
  - FR-016, added: "Once a call has reached a server and failed, the plugin MUST NOT obtain another
    token, and the message MUST name the address that received the token and say that the token
    stays valid until it expires."
  - FR-019, added: "It MUST ask for a separate audience for every test server."
  - US1 independent test: "against a test PIA that has its own audience".
  - US4, new scenario 4: "**Given** an audience that names another host than the PIA address,
    **When** the publication runs, **Then** the plugin shows both and warns before it obtains a
    token."
- **T4 (F-004, except question 2)**
  - Assumptions, new entry: "On Jenkins, PIA accepts only tokens issued by the whole instance. Every
    job on the instance, and everyone who can change one, can therefore publish for the project. A
    credential limited to a folder is refused."
  - FR-018, added: "The Jenkins example MUST NOT run a Jenkinsfile from an unreviewed pull request."
- **T5 (F-005, except question 3)**
  - FR-016, added: "If the job may not request a token, the message MUST say that this permission
    belongs only in the publication job."
  - Assumptions, new entry: "PIA checks neither the branch nor the workflow that asks for a token.
    Everyone with write access to the repository can therefore publish."

Confirmation of this list: no objection, no explicit yes (see Agreement above).

The final wording in the spec differs from this list in these points:

- FR-018 is now a list of conditions that includes the answers to questions 1 and 3. It says "local
  Maven repository", because a remote repository may be shared.
- SC-004 follows question 1 and lists extensions separately. It counts goals instead of plugins,
  because a plugin marked as an extension runs even if none of its goals is called.
- FR-016 forbids another token only in the same run, because a second run needs a new one (FC-04).
- US1 scenario 4 names the publication job, and US2 has a new scenario 7, so that both additions to
  FR-016 have an acceptance scenario.
- FR-019 also says where the dedicated POM has to be placed (FC-07).

### Owner decisions

1. **Which POM does the recommended publication use? (F-002)** Maven runs the extensions that the
   project's POM declares or inherits, and they can take the token, even if only the publication is
   called.
   - **A (recommended)**: a small dedicated POM without a parent. No third-party code runs with the
     token, and the parent POM does not change. Gives up: the settings inherited from the parent.
     The product name and version have to be given in the small POM or by the pipeline.
   - **B**: the project's own POM, which inherits its settings. Gives up: the guarantee. Every
     extension of the project and its parents can take the token, and US1 and SC-004 have to say so.
   - Answer: "pom dédié est la bonne pratique, mais dans la réalité les projets utiliserons surement
     le pom déjà existant, indiquer l'utilisation du pom dédié en bonne pratique uniquement. ou bien
     job dédié avec appel du goal maven directement."
   - Applied: the examples use a dedicated job that calls the goal directly, with the project's
     existing POM (FR-018). The dedicated POM is documented as a good practice only (FR-019). The
     remaining risk is accepted (AR-001).
2. **Is the Jenkins example kept, although every job on the instance can publish? (F-004)** PIA
   recognizes a Jenkins instance as a whole, not one job.
   - **A (recommended)**: keep it, with this limit stated next to it, until PIA accepts tokens
     limited to a folder. Recorded as an accepted risk. Gives up: on Jenkins, the spec no longer
     promises that only the publication can get the token.
   - **B**: no Jenkins example until PIA changes. Gives up: a documented way to publish from
     Jenkins. The constitution requires this example (Principle VII) and would have to be amended.
   - Answer: "A"
   - Applied: the Jenkins example stays, with the limit stated next to it (FR-018, FR-019, SC-004).
     The remaining risk is accepted (AR-002).
3. **From which branches do the examples publish? (F-005)** A push to any branch can run code that
   nobody has reviewed, and PIA accepts it.
   - **A (recommended)**: only from protected release branches and tags, as PIA's threat model
     advises, with a manual approval shown as an option. Gives up: an SBOM for every merge to the
     main branch.
   - **B**: also from the protected main branch. Gives up: a merge is then enough to publish.
   - **C**: like A, with a mandatory approval. Gives up: fully automatic releases.
   - Answer: "B"
   - Applied: the examples publish from the protected main branch, protected release branches and
     protected tags (FR-018). The documentation says that a merge to main is enough to publish
     (FR-019).

### Resolution stubs

| Finding | Group | Category | downstream_ref |
| --- | --- | --- | --- |
| F-001 | technical | spec-fix | `specs/001-secure-token-handling/spec.md`: FR-018, US1 scenario 6, Edge Cases, Assumptions |
| F-002 | owner decision (question 1), rest technical | accepted-risk | AR-001; technical part in `specs/001-secure-token-handling/spec.md`: US1, FR-018, FR-019, SC-004, Assumptions |
| F-003 | technical | spec-fix | `specs/001-secure-token-handling/spec.md`: Key Entities (Audience), FR-003, FR-016, FR-019, US1 independent test, US2 scenario 7, US4 scenario 4 |
| F-004 | owner decision (question 2), rest technical | accepted-risk | AR-002; technical part in `specs/001-secure-token-handling/spec.md`: FR-018, FR-019, SC-004, Assumptions |
| F-005 | owner decision (question 3), rest technical | spec-fix | `specs/001-secure-token-handling/spec.md`: FR-016, FR-018, FR-019, US1 scenario 4, Edge Cases, Assumptions |

## 5. Session Metadata

```yaml
report_format: 2
session_id: RT-001-secure-token-handling-2026-12-28
target: specs/001-secure-token-handling/spec.md
target_sha256: af2011851d550a4998c3e291e920447ca48f2bd5cd5a6ad86216d644f6a1db7e
date: 2026-12-28
matched_triggers: []  # trigger matching is bypassed by --lenses
lenses:
  - name: Trust-Boundary Adversary
    started: 2026-12-28T00:00:51+01:00
    duration_seconds: 837
    findings: 5
selection_method: explicit
warnings:
  - One lens only, below the recommended minimum of three.
lens_failures: []
dropped_findings: 0
counts_by_severity:
  CRITICAL: 1
  HIGH: 3
  MEDIUM: 1
  LOW: 0
technical: 2
owner_decisions: 3
resolutions:
  spec-fix: 3
  new-OQ: 0
  accepted-risk: 2
  out-of-scope: 0
unresolved: 0
```

## 6. Failure Cases

The Test column names the test that proves the case: a sample build with real Maven in `src/it/`, a
case of the release in `.github/release/tests/cases/`, or a unit test in
`src/test/java/org/eclipse/csi/pia/`. FC-06 merges two cases of the attacker that describe the same
situation. FC-06 and FC-09 were updated after the answer to question 1.

| Case | Finding | When | Must | Test |
| --- | --- | --- | --- | --- |
| FC-01 | F-001 | On Jenkins, the build and the publication are two steps on one agent, and a compromised build plugin has replaced the publishing plugin's jar in the local Maven repository. | The replaced jar is not executed, because the publication runs where no build code has written. | `PublicationJobRulesTest` |
| FC-02 | F-001 | The publication could restore a Maven cache that the build of the same pipeline saved. | The documented publication restores no cache and downloads the plugin again. | `PublicationJobRulesTest` |
| FC-03 | F-001 | The build hands over its whole workspace as an artifact, and a build plugin has changed the POM or added `.mvn/extensions.xml` in it. | The publication takes only the SBOM from the artifact, and Maven reads its configuration from the reviewed commit. | `CopyCommandsTest` |
| FC-04 | F-001 | PIA's answer was lost, and only the publication is run again, on a permanent agent that has run other builds in between. | The second run starts from a clean environment and obtains a new token. | `PublicationJobRulesTest` |
| FC-05 | F-001 | The build fails or is cancelled after it has saved its cache or uploaded its artifact. | The publication does not start and no token is obtained. | `PublicationJobRulesTest` |
| FC-06 | F-002 | The project declares no extension but its parent POM does, and the publication calls only the publishing goal. | The documentation says, next to the example, that the extension runs and can take the token, and shows the dedicated POM that avoids it (AR-001). | `DocumentedTextsTest` |
| FC-07 | F-002 | The repository has a `.mvn/extensions.xml`, and the publication uses a dedicated POM in a subdirectory of the same checkout. | The repository's extension is not loaded. | `src/it/001-fc-07-dedicated-pom`, `DocumentedTextsTest` |
| FC-08 | F-002 | The example calls the goal without a plugin version, and a compromised version has just been released. | The job runs the version written in the example, not the latest release. | `PublicationJobRulesTest` |
| FC-09 | F-002 | SC-004 is checked on an example whose parent POM brings an extension. | The check lists the extension as code that can get the token, and passes only if the documentation says so next to the example (AR-001). | `ForeignCodeTest` |
| FC-10 | F-003 | The address points to a test PIA, and the repository is also registered at the Eclipse installation. | The test server has its own audience, so the Eclipse installation refuses the token that the test server received. | `DocumentedTextsTest`, `PublicationJobRulesTest` |
| FC-11 | F-003 | The configured audience names another host than the configured address. | The plugin shows both values and warns about the difference before it obtains a token. | `src/it/001-fc-11-audience-names-another-host` |
| FC-12 | F-003 | A new version of the parent POM changes the PIA address, and the project itself changes nothing. | The log shows the new address before a token is obtained. | `src/it/001-fc-12-parent-changes-the-address` |
| FC-13 | F-003 | Two SBOMs are published, and the first one was sent to the wrong server, which answered with an error. | No token is requested for the second SBOM, and the message names the server that received the first token. | `src/it/001-fc-13-wrong-server` |
| FC-14 | F-003 | The wrong server receives the request and never answers, and the maintainer is about to run the job again. | Nothing was sent again automatically, and the message says that this address may hold a token that stays valid until it expires. | `src/it/001-fc-14-wrong-server-never-answers`, `DocumentedTextsTest` |
| FC-15 | F-004 | A committer without release rights changes the Jenkinsfile of a branch that the instance builds, and uses the token credential in it. | The documentation has said, next to the example, that this person can publish for the project. | `DocumentedTextsTest` |
| FC-16 | F-004 | A contributor changes the Jenkinsfile in a pull request that nobody has reviewed, and the same instance builds that pull request. | The documented setup runs the target branch's Jenkinsfile, so the contributor gets no token. | `DocumentedTextsTest` |
| FC-17 | F-004 | The credential is created in a folder, so that only the publication job can use it. | The documentation says that PIA refuses this token because of its issuer, and does not present this setup as working. | `DocumentedTextsTest` |
