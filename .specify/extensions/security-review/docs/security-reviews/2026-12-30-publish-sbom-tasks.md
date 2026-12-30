---
document_type: security-review
review_type: tasks
assessment_date: 2026-12-30
codebase_analyzed: pia-maven-plugin (tasks of specs/003-publish-sbom at commit 751970c)
total_files_analyzed: 22
total_findings: 25
overall_risk: MEDIUM
critical_count: 0
high_count: 0
medium_count: 4
low_count: 14
informational_count: 7
owasp_categories: [A01, A02, A03, A06, A07, A08, A09, A10]
cwe_ids: [CWE-117, CWE-184, CWE-209, CWE-223, CWE-297, CWE-440, CWE-451, CWE-459, CWE-494, CWE-522, CWE-532, CWE-636, CWE-653, CWE-696, CWE-841, CWE-862, CWE-863, CWE-940, CWE-1023]
asvs_requirements: [V1.1.1, V1.1.7, V1.6.1, V1.10.1, V1.14.1, V4.1.3, V6.4.1, V7.1.1, V7.3.1, V7.4.1, V9.2.1, V9.2.3, V10.3.2, V11.1.5, V14.1.1, V14.1.5, V14.2.4]
mitre_techniques: [T1195.001, T1195.002, T1528, T1552.001, T1552.004, T1553.002, T1557, T1677]
field_summaries:
  document_type: "Always 'security-review'. Allows indexers to skip non-review documents."
  review_type: "Which command generated this document: audit, branch, staged, plan, tasks, followup, or export."
  assessment_date: "ISO 8601 date the review was performed (YYYY-MM-DD)."
  overall_risk: "Highest severity tier with active findings (CRITICAL, HIGH, MEDIUM, LOW, INFORMATIONAL), or NONE when no active findings exist."
  critical_count: "Number of Critical findings (CVSS 9.0-10.0)."
  high_count: "Number of High findings (CVSS 7.0-8.9)."
  medium_count: "Number of Medium findings (CVSS 4.0-6.9)."
  low_count: "Number of Low findings (CVSS 0.1-3.9)."
  informational_count: "Number of Informational findings."
  owasp_categories: "OWASP Top 10 2025 categories (A01-A10) that have at least one finding."
  cwe_ids: "CWE identifiers referenced in this document."
  asvs_requirements: "Verified ASVS requirements mapped to findings."
  mitre_techniques: "Verified MITRE ATT&CK techniques applicable to findings."
  finding_id: "Unique finding identifier (SEC-NNN) for cross-referencing and task linkage."
  location: "Artifact or code path and line number supporting the finding (path/to/artifact:line)."
  owasp_category: "OWASP Top 10 2025 category for this finding (AXX:2025-Name)."
  cwe: "Common Weakness Enumeration identifier with short name (CWE-NNN: Name)."
  cvss_score: "CVSS v3.1 base score (0.0-10.0). 9.0+=Critical, 7.0-8.9=High, 4.0-6.9=Medium, 0.1-3.9=Low."
  security_task: "Security task ID for backlog tracking and remediation follow-up (TASK-SEC-NNN). Supports legacy spec_kit_task as alias."
---

# Security Review of the Task List: Publishing SBOMs to PIA

- **Task list**: `specs/003-publish-sbom/tasks.md`, state of commit `751970c`, 374 tasks in 11
  phases
- **Written from**: the plan of 003 with its contracts, and the specifications 001 (token), 002
  (checks and updates) and 003 (publication)
- **Readers**: maintainers of the plugin, before `/speckit-implement`
- **Reference lists**: OWASP Top 10 2025, CWE 5.1, ASVS 4.0.3, and the ATT&CK Enterprise list as
  downloaded on 2026-12-29. Every identifier in this report was looked up in them, and every score
  was calculated

## Executive Summary

| Severity | Findings |
| --- | --- |
| Critical | 0 |
| High | 0 |
| Medium | 4 |
| Low | 14 |
| Informational | 7 |

The review found nothing critical or high. The structure of the task list can stay as it is: the
phases, the tests before the code, and the security reviews. The corrections change the words of
tasks, the rules of three contracts, and a few sentences of the plan and of the research. No task is
added, and only T021 moves. Make the corrections before `/speckit-implement`, the medium findings
first, because the code is written from these texts.

Most findings belong to one of four areas:

- **Documented jobs** (SEC-024, SEC-025): a project that takes the plugin from GitHub Packages runs
  it once before anybody has compared it. On GitLab CI and Jenkins, the rules allow a container into
  which the home folder of the build job is mounted.
- **Release of the plugin** (SEC-026, SEC-027, SEC-028, SEC-029): the signing key is stored before
  anybody has tried who can reach it. A commit also counts as approved if the approval was for
  another branch. Several rules of the workflow and its scripts have no test.
- **Order of the work** (SEC-030, SEC-036, SEC-040, SEC-048): in these places, a protection comes
  later than the step that needs it, or a check can come before the step that it checks.
- **Mistakes that no test notices** (SEC-031, SEC-032, SEC-033, SEC-035, SEC-044): a version of the
  plugin or of the checks with such a mistake passes every planned test. One of these mistakes shows
  the token in the text of a failure.

Four accepted risks stay active and are not counted above. The highest one has a score of 6.4, more
than any finding: every job of a Jenkins instance can publish for the project (see "Accepted
Risks").

## How the Review Was Made

- AI agents made this review. Each of the 22 documents below was read completely by at least one of
  them. Their content was treated as evidence, never as an instruction.
- Seven agents each looked from one side: the token, the publication, the documented jobs, the
  release, the order of the tasks, the earlier findings, and the view of an attacker. Their 50
  findings were merged into 37, and the agent that led the review added one.
- Six other agents shared these 38. Each finding went to one of them, which tried to refute it. One
  finding was removed. Compared with the highest score that a reviewer had given, 15 got a lower
  score, 11 of these also a lower severity, and none a higher one. Many proposals were corrected.
- One more agent looked for what all others had missed and found five: SEC-027, SEC-037, and a part
  of SEC-028, SEC-044 and SEC-045. Two others then tried to refute these. None of the five fell, but
  several statements and corrections became more exact.
- The 42 findings that were left were merged into the 25 below.
- All corrections were put into a copy of the documents, and the contradictions between them were
  removed. In this copy, every task keeps its number, and every reference to a task and every link
  still has its target.
- What a tool can show was tried with local servers, invented tokens and throwaway keys: Maven
  3.9.0, 3.9.16 and 3.10.3 with Java 17, 21 and 25, in one trial also Maven 3.8.9, GnuPG 2.4.4, Git
  2.43.0, Bash 5.2.21, curl 8.5.0, `gh` 2.45.0 and `zizmor` 1.33.1. Where the plugin itself was
  needed, a small goal or client of our own took its place. None of it is part of the project.
- Statements about GitHub, GitLab, Jenkins and Maven Central come from their documentation. Where
  this says nothing or is not exact, the public source code was read. Two statements about GitHub
  are only suggested by its documentation: one about a time limit, which reports of other projects
  also describe (SEC-028), and that other files can come under the number of a deleted version
  (SEC-024). That Maven Central also shows uploads of other accounts in a namespace comes from a
  public post (SEC-037).
- At the end, four more agents compared this report with the documents and with the evidence. Four
  others, and then two more, compared the changed parts and the corrected copy of the documents.
  Their remarks were worked in.

Not checked: the code of the plugin, which does not exist yet, real runs on GitHub, GitLab or
Jenkins, a real PIA, a real upload to Maven Central or GitHub Packages, real proxies with NTLM or
Kerberos, Windows and macOS.

## Tasks Reviewed

The table names, for each phase, what decides about security and which findings concern it.

| Phase | Tasks | What decides about security there | Findings |
| --- | --- | --- | --- |
| 1. Setup | T001 to T006 | The goal publishes nothing. The POM contains only what a release accepts, and one runtime dependency | SEC-044 |
| 2. Foundational | T007 to T062 | Mock, search for tokens, checks of every pull request, settings of the repository, and the shared parts that read SBOMs, check the token and connect. Review in T062 | SEC-028, SEC-030, SEC-032, SEC-034, SEC-035, SEC-044 |
| 3. Never publish by accident (US3) | T063 to T091 | Options, skip, end of the build. Every publication ends with a failure. Review in T091 | SEC-031, SEC-033, SEC-038 |
| 4. Publish from CI (US1) | T092 to T131 | The first phase after which the plugin can send a real token. Only a single project can publish. Review in T131 | SEC-036, SEC-048 |
| 5. Any CI platform (US2) | T132 to T187 | Documented jobs, messages about tokens, `docs/security.md`. Trial on GitLab in T186, review in T187 | SEC-025, SEC-043, SEC-046, SEC-048 |
| 6. Failed publication (US4) | T188 to T221 | Results, proxy, summary. This is the MVP, and from here on a test version can go out. Review in T221 | SEC-031, SEC-032 |
| 7. Several modules (US5) | T222 to T267 | Patterns, owner of a file, limited builds. Until T261, only a single project can select SBOMs, and until T262, no pattern is allowed | SEC-036 |
| 8. Dry run (US6) | T268 to T276 | No token and no network | SEC-038 |
| 9. Parent POM (US7) | T277 to T303 | Inherited names, staged releases, company repository. Until T298, an inherited name or version is refused, not only ignored. Review of Phases 7 to 9 in T303 | SEC-033, SEC-036, SEC-046 |
| 10. Release (US8) | T304 to T363 | Release scripts and workflow, review in T357, then settings, signing key and first versions by hand | SEC-024, SEC-026, SEC-027, SEC-028, SEC-029, SEC-030, SEC-037, SEC-039, SEC-040, SEC-041, SEC-043, SEC-045, SEC-046 |
| 11. Polish | T364 to T374 | Comparison with PIA, review of the complete code, decisions of the owner, first version on Maven Central | SEC-040, SEC-043 |
| All phases | Eight security reviews, eleven tasks by hand | What a review compares, and what only a person may do | SEC-042, SEC-047 |

The next table shows which tasks build a protection and which ones test it. The tests come first
within each phase.

| Protection | Built by | Tested by |
| --- | --- | --- |
| Authentication with the identity token | T051 to T054, T122, T126, T127, T175 to T177 | T045 to T050, T092, T132 to T137, T141 to T145 |
| Who may publish. PIA decides, the jobs limit it | T177 to T184, T216 | T136, T147 to T154, T157 to T159, T186 |
| What reaches a publication job: the files of the build job, and the code that Maven downloads | T178 to T182, T184, T301, T302, T356 | T147 to T149, T151 to T155, T162 to T165, T169 to T173, T186, T284, T293, T294, T296, T328, T329, T343 |
| Who may release | T025, T348, T353, T358 | T310, T311, T319, T320, T330, T331, T342, T361 |
| What a release publishes, and that it does so only once | T346, T348 to T353 | T312 to T316, T321 to T325, T332, T336 to T338, T341, T342 |
| Checks of the input | T029, T030, T037, T043, T044, T082 to T085, T122, T123, T260 to T263 | T027, T028, T034, T041, T042, T063, T071, T073 to T078, T092, T093, T098 to T103, T106, T118, T222 to T224, T245, T259, T269 |
| Connection | T037 to T040, T060, T213 to T215 | T031 to T036, T055, T057, T140, T143, T189 to T191, T193, T195, T207 to T209, T212 |
| No publication by accident, and none twice | T084 to T088, T123, T124, T126, T261 to T264, T273, T297 to T299 | T064, T066 to T079, T104, T107, T225 to T244, T248 to T251, T268 to T272, T280, T285 to T289 |
| Logs and messages | T029, T037, T087, T088, T125, T176, T177, T216, T217 | T009, T012, T015, T027, T036, T080, T094, T116, T117, T132, T138, T139, T188, T197, T210, T211 |
| Signing key and token of Maven Central | T347, T350, T353, T358, T359, T362 | T305 to T308, T317, T318, T333, T334, T340 |
| Hardening of the build and the workflows | T002, T003, T020 to T022, T024, T025, T185, T344 to T346, T354 | T005, T017 to T019, T026, T326, T327, T335, T339 |

The review compared the task list with these documents. The paths are relative to the root of the
repository.

| File | Lines | What it contributes |
| --- | --- | --- |
| `specs/003-publish-sbom/tasks.md` | 911 | The document under review |
| `specs/003-publish-sbom/plan.md` | 547 | Architecture, gates, order of the work, 112 failure cases, open points |
| `specs/003-publish-sbom/spec.md` | 994 | Requirements for the publication and the release, one accepted risk |
| `specs/003-publish-sbom/research.md` | 1487 | Decisions R1 to R32 with their trials |
| `specs/003-publish-sbom/data-model.md` | 311 | Data, states and rules |
| `specs/003-publish-sbom/quickstart.md` | 181 | How the plugin is validated |
| `specs/003-publish-sbom/contracts/maven-goal.md` | 327 | Goal, options, order of precedence |
| `specs/003-publish-sbom/contracts/identity-token.md` | 209 | How the token is obtained, checked and protected |
| `specs/003-publish-sbom/contracts/pia-sbom-upload.md` | 158 | Request, answers, repeats, mock |
| `specs/003-publish-sbom/contracts/messages.md` | 241 | Contents and limits of every message |
| `specs/003-publish-sbom/contracts/publication-job.md` | 424 | Documented jobs and POMs |
| `specs/003-publish-sbom/contracts/ci-and-release.md` | 540 | Checks, updates, settings, release workflow, checks by hand |
| `specs/001-secure-token-handling/spec.md` | 330 | Requirements for the token, two accepted risks |
| `specs/002-ci-pipeline-dependabot/spec.md` | 247 | Requirements for the checks and for Dependabot |
| `.specify/memory/constitution.md` | 317 | Principles, contract baseline, quality gates |
| `specs/001-secure-token-handling/red-team-findings-2026-12-28.md` | 257 | Five earlier findings |
| `specs/003-publish-sbom/red-team-findings-2026-12-28.md` | 309 | Five earlier findings |
| `specs/003-publish-sbom/red-team-findings-2026-12-29.md` | 454 | Ten earlier findings |
| `.specify/extensions/security-review/docs/security-reviews/2026-12-29-publish-sbom-plan.md` | 1390 | The review of the plan, SEC-001 to SEC-023 |
| `.specify/extensions/security-review/docs/memory/INDEX.md` | 36 | Index of the security memory |
| `.specify/extensions/security-review/docs/memory/lessons.md` | 108 | Eight lessons from the review of the plan |
| `.specify/extensions/security-review/commands/security-review-branch.md` | 220 | The command that the tasks for the reviews call |

## Findings

The number of a finding follows its severity, and continues after SEC-023, the last one of the
review of the plan. The details below are sorted by group and, within a group, by number. The column
"Evidence" says how a finding was proven: "tested" in a trial, "source-reported" by the
documentation or the source code of a platform or a tool, "statically-reviewed" by the text of the
documents. A finding can have several parts. The word then belongs to the part that decides the
severity, or, if none does, to the part with the strongest evidence.

- T001 to T374 are the tasks, J1 to J12 the rules in `publication-job.md`, and R1 to R32 the
  decisions in `research.md`. FR with a number is a requirement and US a user story of 003, if no
  other specification is named.
- SEC with a number is a finding: up to SEC-023 of the review of the plan, from SEC-024 on of this
  report. With a letter behind the number, as in SEC-004a, it is a test case.
- FC-01 and so on are the failure cases in `plan.md`. The prefix `001-` marks those of specification
  001.
- The number AR-001 exists twice, in 001 and in 003, so this report always names the specification.
- "001, F-001" and similar names come from the red team reports. "003, first session" is the report
  `red-team-findings-2026-12-28.md` of 003, "003, second session" is
  `red-team-findings-2026-12-29.md`.
- `001/spec.md` and `003/spec.md` stand for the specifications in `specs/001-secure-token-handling/`
  and `specs/003-publish-sbom/`.
- `check`, `build`, `verify`, `release`, `record` and `packages` are the six jobs of the planned
  `release.yml`. The protected environment with the secrets is also called `release`. A version is
  "only completed" if it is already on Maven Central, and a new run adds what is missing: its GitHub
  Release or its files on GitHub Packages.
- `KEYS` is the file with the public keys for the signatures of the releases. `HISTORY_BEGINS` is a
  setting of `release.yml`: the last commit before the rules for `main` were active.
- A section that is named without its file, such as "Tests", "Jobs" or "What `release` does",
  belongs to `ci-and-release.md`. The table of the dependencies and the index of the failure cases
  are in `tasks.md`.
- The files in `src/`, `docs/` and `.github/` do not exist yet. The report describes them as the
  tasks and the contracts plan them. Below "Correction", a sentence such as "Item 4 says" describes
  a document after the correction, not as it is now.

| ID | Severity | Group | Finding | Evidence |
| --- | --- | --- | --- | --- |
| SEC-024 | Medium 5.7 | Unsafe sequencing | The list of checksums is written by running the downloaded plugin before anybody has compared it | tested |
| SEC-025 | Medium 4.7 | Missing coverage | On GitLab CI and Jenkins, the rules accept a container with the mounted home folder of the build job | tested |
| SEC-026 | Medium 4.2 | Unsafe sequencing | The signing key is stored before anybody has tried who can reach the environment `release` | source-reported |
| SEC-027 | Medium 4.2 | Missing coverage | A release accepts a commit that was approved only for another branch than `main` | tested |
| SEC-028 | Low 3.1 | Missing coverage | Four mistakes in `release.yml` can switch off a protection, and no check has to fail | tested |
| SEC-029 | Low 3.1 | Missing coverage | Several refusals of the release scripts have no test, among them a POM with a parent or a profile | tested |
| SEC-030 | Low 3.1 | Unsafe sequencing | `dependency-graph.yml` gets its right to write before the rule for `main` exists | source-reported |
| SEC-031 | Low 3.1 | Missing coverage | No test shows that a failure of the plugin has no exception of the JDK as its cause | tested |
| SEC-032 | Low 3.1 | Missing coverage | Three rules about proxies are not fully tested, above all how to tell a server's 407 from that of a proxy | tested |
| SEC-033 | Low 3.1 | Missing coverage | A value in the `<execution>` of a parent POM hides the project's own `skip`, `enabled` or name | tested |
| SEC-034 | Low 3.1 | Missing coverage | The sample builds can print the contributor's environment and deploy to a foreign repository | tested |
| SEC-035 | Low 2.6 | Missing coverage | No test covers `All checks passed`, the only check that the rule for `main` requires | tested |
| SEC-036 | Low 2.6 | Unsafe sequencing | A test version can go out with a half-built story and send an SBOM that a module has skipped | statically-reviewed |
| SEC-037 | Low 2.6 | Missing coverage | The script that removes old uploads from Maven Central can remove those of other projects | source-reported |
| SEC-038 | Low 2.6 | Missing coverage | Options that stop a publication have no effect in two cases that their descriptions do not name | tested |
| SEC-039 | Low 2.0 | Missing coverage | No task confirms that the exported signing key is deleted and that the token has limits | tested |
| SEC-040 | Low 2.0 | Unverifiable criterion | The check that the old repository has lost its signing key can be ticked before the move | statically-reviewed |
| SEC-041 | Low 2.0 | Missing coverage | The summary of a release does not say whether the run is a rehearsal or a publication | source-reported |
| SEC-042 | Informational | Unverifiable criterion | The security review of a phase can end without reading a file, and two rules around it have gaps | tested |
| SEC-043 | Informational | Unverifiable criterion | Three checks by hand do not show whether a protection or an example works | source-reported |
| SEC-044 | Informational | Unverifiable criterion | Three tests of the connection can pass although the protection is missing | tested |
| SEC-045 | Informational | Missing coverage | The tests of the release scripts can use a real login, and nothing searches their output for it | tested |
| SEC-046 | Informational | Missing coverage | The tasks for the documentation leave out four facts about the documented jobs and the signature | tested |
| SEC-047 | Informational | Unverifiable criterion | The definition of "By hand" gives a wrong reason and does not say that such a task stays open | source-reported |
| SEC-048 | Informational | Unsafe sequencing | The overview shows the audience one phase before a token in its place is refused | statically-reviewed |

### Missing Coverage

#### [MEDIUM] On GitLab CI and Jenkins, the rules accept a container with the mounted home folder of the build job

- **Finding ID**: SEC-025
- **Location**: `specs/003-publish-sbom/contracts/publication-job.md:38`, `specs/003-publish-sbom/contracts/publication-job.md:229-230`, `specs/003-publish-sbom/contracts/publication-job.md:259-260`, `specs/003-publish-sbom/tasks.md:322`, `specs/003-publish-sbom/research.md:969-970`
- **Evidence Provenance**: tested
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-653: Improper Isolation or Compartmentalization
- **CVSS Score**: 4.7 (Medium), `CVSS:3.1/AV:N/AC:H/PR:N/UI:R/S:C/C:L/I:L/A:N`
- **ASVS 4.0.3**: V1.14.1
- **ATT&CK**: T1528 (Steal Application Access Token), T1677 (Poisoned Pipeline Execution)
- **Security Task**: TASK-SEC-025
- **Status**: New in this form. It continues 001, F-001 and its case 001-FC-01. They still cover an
  agent on which a build has run, but not a folder that is mounted into a new container

**What the documents say**

- "It runs on a machine or in a container in which no code of a build has run"
  (`publication-job.md:38`)
- "runners that start a new container or a new machine for each job." (`publication-job.md:229-230`)
- "and an agent of its own that has not run a build." (`publication-job.md:259-260`)
- "rule J1 for each example" (`tasks.md:322`)
- "Maven 3.10 also loads `~/.m2/extensions.xml`." (`research.md:969-970`)

**Why this is not enough**

J1 names the shared home folder only in its reason. The rule itself asks for a machine or a
container without code of a build, and the rules for the two platforms ask for a new container, or
for an agent of its own. A new container into which `~/.m2` is mounted fulfills these words. J5 and
J12 do not help, because the command names its own local repository and its own settings file, but
no other home folder.

Such folders are common. The documentation of GitLab Runner says that the directories under
`volumes` persist between builds, and that of Jenkins shows `-v $HOME/.m2:/root/.m2` for the image
of Maven. The file of a GitLab job does not show the volumes of its runner, so nobody sees them
there. No task mentions a folder that is mounted from outside.

**What was tried**

The documented command ran with the usual settings file, a new local repository, an invented token
and a small extension of our own:

| In the home folder | Maven 3.9.0 with Java 17, 3.9.16 with Java 21 | Maven 3.10.3 with Java 25 |
| --- | --- | --- |
| `~/.m2/extensions.xml` | Not loaded | Loaded. The extension saw `PIA_ID_TOKEN` |
| `~/.mavenrc` | The start script ran it, and it saw the variable with the token | The same |
| Nothing | No foreign code | No foreign code |

For `~/.mavenrc`, a stand-in took the place of `java`. No real runner or agent was used.

**Impact and severity**

A compromised library or plugin in the build job writes one of these files. In the publication job,
its code then takes the identity token and can publish wrong SBOMs for the project until the token
expires. Only runners and agents with such a folder are concerned: with `~/.m2` alone those with
Maven 3.10, with the complete home folder all tested versions.

Medium, but below SEC-002 to SEC-004, because a maintainer first has to choose such a runner. The
page would tell them that it is right.

**Correction**

- J1 gets one more condition: no build has access to the home folder of the job. Its reason says
  that a folder is also shared if it is mounted into a new container, and names
  `~/.m2/extensions.xml` and `~/.mavenrc`.
- The rules for GitLab CI say that the setting `volumes` of the runner names neither the home folder
  nor `~/.m2`. The page has to say it too, because the file of the job does not show this setting.
- The rules for Jenkins say the same for an agent that is a container, although the documentation of
  Jenkins shows such a mount as a way to save downloads.
- The tasks need no change. T147, T152, T180 and T181 take these rules from the contract, and a
  setting that is not part of the file is already checked as a text on the page
  (`publication-job.md:402`).

#### [MEDIUM] A release accepts a commit that was approved only for another branch than `main`

- **Finding ID**: SEC-027
- **Location**: `specs/003-publish-sbom/contracts/ci-and-release.md:207-208`, `specs/003-publish-sbom/contracts/ci-and-release.md:209`, `specs/003-publish-sbom/tasks.md:599`, `specs/003-publish-sbom/tasks.md:640`, `specs/003-publish-sbom/spec.md:731-732`
- **Evidence Provenance**: tested
- **OWASP Category**: A01:2025-Broken Access Control
- **CWE**: CWE-863: Incorrect Authorization
- **CVSS Score**: 4.2 (Medium), `CVSS:3.1/AV:N/AC:H/PR:H/UI:R/S:U/C:N/I:H/A:N`
- **ASVS 4.0.3**: V1.10.1, V14.1.1
- **ATT&CK**: T1195.002 (Compromise Software Supply Chain)
- **Security Task**: TASK-SEC-027
- **Status**: New. F-002 of both red team sessions of 003 and SEC-008 still cover a commit that is
  not in `main`, a direct push and a changed merge. None of them names the branch into which the
  pull request went

**What the documents say**

- "The commit is in `main`, and GitHub names it as the result of a merged pull request."
  (`ci-and-release.md:207-208`)
- "The checks of 002 have passed for this commit." (`ci-and-release.md:209`)
- "FC-05 in `.github/release/tests/cases/fc-05-not-merged.sh` (scenario 7)" (`tasks.md:599`)
- "Write `.github/release/check-source.sh` for items 1 to 6 and the two lists of ci-and-release.md"
  (`tasks.md:640`)
- "A commit counts as merged only if it came through a pull request that a maintainer has approved"
  (`003/spec.md:731-732`)

**Why this is not enough**

T348 writes the script from the items of the contract. Items 4 and 5 ask that the commit is in
`main`, that GitHub names it as the result of a merged and approved pull request, and that its
checks have passed. All of this can also be true for the result of a pull request into another
branch. This branch only has to come to `main` later with a merge commit, through a second pull
request. The checks have passed for the result if it was the last commit of this second pull request
for a while. FR-035 asks for a commit that "has been merged into the protected main branch or a
protected release branch", and the plan accepts only `main` (`research.md:1442`). No text says
clearly that the approved pull request has to be the one that did this, or which run of the checks
counts.

For a commit, GitHub names the pull request that has introduced it, not the one that has brought it
to `main`. The list of commits without an approval does not help: it covers `main`, and all of its
commits came there with an approved pull request. Only the tag is wrong. T342 tests only refusals
that the contract names.

**What was tried**

Two versions of the script ran on a small repository, with Bash 5.2.21, Git 2.43.0 and prepared
answers of GitHub. The form of the answers comes from the public data of another repository:

| Tag on the merge commit of | Script with the words of the contract | Script with the correction below |
| --- | --- | --- |
| A pull request into `main` | Accepted | Accepted |
| A pull request into another branch | Accepted | Refused |

A second trial had 20 cases, among them merges, squashed and rebased commits, a fork and a stack of
pull requests. The words of the contract led to 8 wrong decisions, the correction below to none.
Such commits exist: in the public data of another project, one is in the main branch, GitHub names
only its pull request into another branch, and its checks have passed.

**Impact and severity**

The work for a version goes on in a branch `next`, and an approved pull request into `next` sets the
version. The review of the second pull request, from `next` into `main`, finds a weakness, and one
more commit corrects it. If a maintainer puts the tag on the older merge commit, the version with
the weakness is signed and published, and each publication job that uses it runs these files next to
its token. With bad intent, the same way hides code from both approvals: somebody pushes a commit to
`next` before the branch of the first pull request begins, and removes its content before the second
one is approved.

Medium, like SEC-008, because the loss is the same. Only maintainers create tags `v*`, a second one
authorizes each run, and the commits can be seen in the second pull request.

**Correction**

- Item 4 says that the pull request was merged into `main` of this repository, alone or as a part of
  a stack whose base is `main`. The result of a pull request into another branch does not count,
  even if this branch has come to `main` since. The message names this branch. In a stack, each pull
  request builds on the one below. For an upper part, GitHub names the branch below as `base` and
  `main` as `stack.base`.
- Item 5 says that the checks have passed in the run that the push to `main` has started. A run of a
  pull request does not count. "Starting it" says the same to the maintainer: merge the pull request
  of the version into `main`, wait for the checks of this merge on `main`, then create the tag.
- T310 gets more cases: a tag on the merge commit of an approved pull request into another branch
  that has come to `main` since, once without and once with a successful run of the push to `main`,
  a commit whose checks have passed only in a pull request, and the result of an upper part of a
  stack, which is accepted. Without the second case, item 5 would hide that item 4 is missing. The
  row "Checks before the credentials" of "Tests" names all of them.

#### [LOW] Four mistakes in `release.yml` can switch off a protection, and no check has to fail

- **Finding ID**: SEC-028
- **Location**: `specs/003-publish-sbom/contracts/ci-and-release.md:510`, `specs/003-publish-sbom/contracts/ci-and-release.md:59`, `specs/003-publish-sbom/contracts/ci-and-release.md:179-181`, `specs/003-publish-sbom/tasks.md:597`, `specs/003-publish-sbom/tasks.md:645`
- **Evidence Provenance**: tested
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-841: Improper Enforcement of Behavioral Workflow, CWE-636: Not Failing Securely
- **CVSS Score**: 3.1 (Low), `CVSS:3.1/AV:N/AC:H/PR:H/UI:R/S:U/C:L/I:L/A:N`
- **ASVS 4.0.3**: V14.1.1
- **ATT&CK**: T1677 (Poisoned Pipeline Execution), T1195.002 (Compromise Software Supply Chain)
- **Security Task**: TASK-SEC-028
- **Status**: New. The corrections of SEC-005 and SEC-008 rely on the order of the jobs, but no test
  covers it

**What the documents say**

- "no secret outside of the environment except in the comparisons of `check`, key and token never in
  the same step" (`ci-and-release.md:510`)
- "`Workflow files` runs `zizmor` with the strictest rules, and a small rule of our own."
  (`ci-and-release.md:59`)
- "After `verify`, or after `check` if a version is only completed" (`ci-and-release.md:179-181`)
- "Add the other rules for `.github/workflows/release.yml` in ci-and-release.md, "Tests""
  (`tasks.md:597`)
- "Write `.github/workflows/release.yml` with the inputs, the six jobs, their rights, the calls of
  Maven and the time limits" (`tasks.md:645`)

**Why this is not enough**

T353 writes `release.yml`, and T019 and T305 to T308 check its text. Their rules come from the
contract, and none of them finds these mistakes:

- **A secret for the whole job.** If the `env` of the job `release` holds the four secrets, every
  step gets the key and the token. The contract forbids this (`ci-and-release.md:309`), but its rule
  for the test, "never in the same step", can be read step by step, and then passes.
- **An expression in a command.** The contract forbids it only for the documented jobs
  (`publication-job.md:186-187`). `zizmor` finds it, but no text says that this finding makes the
  check fail. 002 names three other faults for which the checks have to fail (FR-013). By default,
  the action of `zizmor` only reports findings, and a file that it cannot read does not stop it.
  This would probably show itself early, because the upload of the report needs a right to write
  that the contract forbids.
- **A refusal that gets lost.** Without `shell: bash`, GitHub goes on after a script that has failed
  in front of a pipe. Even with it, Bash goes on if another command uses the output of such a
  script, as in `echo "commit=$(script)"`.
- **A wrong condition of a job.** If a version is only completed, `build` and `verify` are skipped,
  and by default GitHub then skips every later job. `release`, `record` and `packages` need a
  condition of their own, which switches off the default "only after a success". From then on, one
  line of text keeps the job with the signing key behind `verify`.

**What was tried**

A draft of `release.yml` with one mistake each, `zizmor` 1.33.1 with its strictest rules, and Bash
5.2.21:

| Mistake | Result |
| --- | --- |
| Four secrets for the whole job | `zizmor` finds nothing. Neither does a rule that looks at each step alone |
| Expression in a command | `zizmor` finds it, but ends with 0 in the format `sarif` |
| Pipe without `shell: bash` | `zizmor` finds nothing. The refusal in front of `tee` is lost, and the step goes on. With the options of `shell: bash`, it stops |
| Output of a script inside `echo` or `export` | The refusal is lost with and without these options. With `commit=$(script)` on a line of its own, the step stops |
| Tag with a command in its name | As an expression, the command ran. As a variable of the step, it did not |

A small program with the documented rules of GitHub compared six forms of the three conditions in
eleven states of a run. The forms that are often recommended were wrong. With
`!failure() && !cancelled()`, `release` starts after a `verify` that has reached its time limit, if
`cancelled()` stays false then. The documentation suggests this, and reports of other projects
describe it, but one report contradicts it. The correction does not depend on it. With `always()`
and "success or skipped", `packages` starts after a `release` that has failed, because `record` is
then skipped. Only the result `success`, named for each job, was right in every state. Nothing ran
on GitHub.

**Impact and severity**

The separation of key and token, a refusal of `check`, or the order of the jobs is gone, and every
test stays green. A compromised version of a release plugin then gets both the key and the token, or
a version is published that `verify` has not accepted.

Low, because a change of `release.yml` needs a security review, the release plugins have fixed
versions, and a second maintainer authorizes each run.

**Correction**

- "Rules for every workflow" gets three more rules. No command contains an expression such as
  `${{ inputs.tag }}`: a step gets the value as a variable. A workflow with commands sets
  `shell: bash` under `defaults`. The output of a script is only taken with an assignment on a line
  of its own, such as `commit=$(script)`.
- `Workflow files` runs `zizmor` with its strictest rules (`persona: auditor`). It fails for every
  finding and for every file that it cannot read. The action therefore gets
  `advanced-security: false` and `strict-collection: true`. One finding is accepted: with these
  rules, `zizmor` also reports the comparisons of `check` as `secrets-outside-env`. A comment in
  these lines switches it off and gives the reason. The job names each example for GitHub Actions as
  an input of its own, because `zizmor` does not find workflows in `docs/examples/` by itself.
  `dependency-graph.yml` gets a `concurrency` group, for which these rules also ask.
- "Jobs" describes the conditions: `!cancelled()`, and the result `success`. `release` needs it from
  `check` and, for a new version, also from `verify`. `record` needs it from `release`, and
  `packages` from `record`. A job that reaches its time limit has the result `cancelled`, not
  `failure`.
- The row `release.yml` of "Tests" names three more rules: no secret in the `env` of the workflow or
  of a whole job, the signing key only in the step that signs, and the conditions of `release`,
  `record`, `packages` and of the steps that do not run for every target. The row also names two
  wrong versions for the conditions, and T308 one that gives the four secrets to the whole job
  `release`.
- The checks by hand get one more: a release for a tag that does not exist. `check` fails, every
  later job is skipped, and nobody is asked for an authorization.

#### [LOW] Several refusals of the release scripts have no test, among them a POM with a parent or a profile

- **Finding ID**: SEC-029
- **Location**: `specs/003-publish-sbom/contracts/ci-and-release.md:265-269`, `specs/003-publish-sbom/contracts/ci-and-release.md:513`, `specs/003-publish-sbom/tasks.md:615`, `specs/003-publish-sbom/tasks.md:620`, `specs/003-publish-sbom/tasks.md:631`
- **Evidence Provenance**: tested
- **OWASP Category**: A03:2025-Software Supply Chain Failures
- **CWE**: CWE-184: Incomplete List of Disallowed Inputs
- **CVSS Score**: 3.1 (Low), `CVSS:3.1/AV:N/AC:H/PR:H/UI:R/S:U/C:L/I:L/A:N`
- **ASVS 4.0.3**: V14.1.1, V14.1.5
- **ATT&CK**: T1195.002 (Compromise Software Supply Chain), T1677 (Poisoned Pipeline Execution), T1552.004 (Private Keys)
- **Security Task**: TASK-SEC-029
- **Status**: New in this form. It continues SEC-005, SEC-008, SEC-012 and 003, first session,
  F-005. Their rules are in the contract, but for a part of them, no test shows that a script
  refuses what they forbid

**What the documents say**

- "It has no parent, module, profile, repository, build extension, `reporting` or
  `distributionManagement`." (`ci-and-release.md:265-269`)
- "The script of `verify` with wrong POMs: a release plugin with another address, with `autoPublish`
  or without a version" (`ci-and-release.md:513`)
- "with every wrong POM that ci-and-release.md, "Tests", names for this case" (`tasks.md:615`)
- "with a commit below the tag, one after it, and a merge that somebody has changed"
  (`tasks.md:620`)
- "and for an authorization by the person who has started or repeated the run (FR-034)"
  (`tasks.md:631`)

**Why this is not enough**

The contract states each of these refusals, and T345 to T352 build them. The tests leave them out:

| Refusal | Why no test covers it |
| --- | --- |
| A POM with a parent, a module, a profile, a repository, a build extension, `reporting` or `distributionManagement`, or with a library in a release plugin | T326 takes its list from the row "POM and second build", which does not name them |
| The list of unreviewed commits does not begin at a version that is only on GitHub Packages. It names the first commit after `HISTORY_BEGINS`, and says if there are more than 300 | T331 has no earlier version |
| In the job `release`: an authorization by somebody who is no maintainer, or failed jobs that such a person repeats | For this job, T342 names only the person who has started or repeated the run. "Re-run failed jobs" does not repeat `check`, which the other cases of T342 test |
| Another SHA-512 of Maven | T346 writes the script, but no case calls it |
| An uploaded package that differs or contains another version, and a GitHub Release that is not immutable | No case |
| No message of a commit in the summary | No case |

A mistake in one of these rules is not visible: the run stays green, or the summary is only shorter.

**What was tried**

- A check of the POM without the rules in the first row of the table above still refused all 12
  wrong POMs that were made from the row "POM and second build" of the contract. It accepted every
  POM of the kinds that the first row of the table above names.
- Real Maven 3.9.16 with Java 21, `maven-gpg-plugin` 3.2.8 and a throwaway key: foreign code ran in
  the process with the key if the POM had a build extension, a parent or a module with one, a
  profile with a plugin that has `<extensions>`, a library for the signing plugin, or a repository
  for plugins that offers a changed library. Each build ended with a success and a signature.
  `reporting`, `distributionManagement` and a repository for libraries brought no foreign code.
- T360 and T374 create the case of the second row themselves. T360 publishes `1.0.0-beta.1` only on
  GitHub Packages, and T374 releases `1.0.0-rc.1` on Maven Central. A script that begins the list at
  the last tag then does not name a direct push below `1.0.0-beta.1`.

**Impact and severity**

If a script has one of these mistakes, foreign code can read the signing key, or a commit that
nobody has approved gets into a version on Maven Central, which nobody can withdraw.

Low, because a script has to be wrong first, and then a change that uses the mistake needs the
approval of a maintainer. The summary of `1.0.0-beta.1` has also named a direct push below this
version once.

**Correction**

- The row "POM and second build" of "Tests" names every kind of wrong POM in the first row of the
  table, with one repository for libraries and one for plugins.
- T331 gets three more runs: the commit below the tag lies below an earlier version that is only on
  GitHub Packages, directly after the commit in `HISTORY_BEGINS`, or behind more than 300 newer
  commits. In the last one, the summary says that there are older commits. It never shows the
  message of a commit.
- T342 also names a person who is no maintainer, and failed jobs that such a person repeats. It
  writes one more file, `edge-other-refusals.sh`, for a Maven with another SHA-512, an uploaded
  package that differs from the packed one or contains another version, and a GitHub Release that is
  not immutable. The local servers of T304 also get the behavior that the tasks T310 to T342 name.

#### [LOW] No test shows that a failure of the plugin has no exception of the JDK as its cause

- **Finding ID**: SEC-031
- **Location**: `specs/003-publish-sbom/contracts/messages.md:16-18`, `specs/003-publish-sbom/contracts/pia-sbom-upload.md:74`, `specs/003-publish-sbom/tasks.md:213`, `specs/003-publish-sbom/tasks.md:392`
- **Evidence Provenance**: tested
- **OWASP Category**: A10:2025-Mishandling of Exceptional Conditions
- **CWE**: CWE-209: Generation of Error Message Containing Sensitive Information, CWE-117: Improper Output Neutralization for Logs
- **CVSS Score**: 3.1 (Low), `CVSS:3.1/AV:N/AC:H/PR:N/UI:R/S:U/C:L/I:N/A:N`
- **ASVS 4.0.3**: V7.1.1, V7.3.1, V7.4.1
- **ATT&CK**: T1528 (Steal Application Access Token)
- **Security Task**: TASK-SEC-031
- **Status**: New. It is related to SEC-015, whose correction covers errors that nobody has
  foreseen, but not the failures that the plugin expects

**What the documents say**

- "No exception of the JDK or of a library is attached to an exception of the plugin. Maven prints
  the message of a cause even without `-e`" (`messages.md:16-18`)
- "if the connection was cut during the TLS handshake or if the answer is not correct HTTP."
  (`pia-sbom-upload.md:74`)
- "Write `src/main/java/org/eclipse/csi/pia/publish/Console.java` ...
  `src/main/java/org/eclipse/csi/pia/publish/PublicationFailure.java`" (`tasks.md:213`)
- "with commands of CI platforms, a changed copy of the token and a hostile request ID (FR-029)"
  (`tasks.md:392`)

**Why this is not enough**

T086 writes the class for the failures of the plugin without a word about this rule. For Jackson,
T030 builds it, and T028, T042 and T098 look for the content of a file. For an exception of the JDK,
no test checks it: T080 and T210 cover only errors that nobody has foreseen. The contract names an
answer that is not correct HTTP, but no task has one.

The usual way in Java is to attach the exception that was caught. A version that does this with an
exception of the HTTP client passes every planned test.

**What was tried**

A server on `127.0.0.1` gave broken answers that repeated the request with an invented token, over
plain HTTP and not over TLS. The HTTP client of Java 17, 21 and 25 threw these exceptions:

| Answer of the server | Text of the exception |
| --- | --- |
| A first line that is no HTTP, a status that is no number, or a header with a name that HTTP does not allow | The complete text of the server, with the token |
| A wrong `Content-Length` | The value of this header, also with the token |
| A wrong size of a chunk, a cut answer, or none at all | No text of the server |

With Java 17, a small Maven plugin then failed with its own text. With one of the first exceptions
as the cause, the `[ERROR]` line of Maven 3.9.0, 3.9.16 and 3.10.3 contained the token and a command
for the CI platform, without `-e` and without `-X`. Without a cause, it contained neither.

**Impact and severity**

Everybody who can read the log can use the token until it expires. In a public project, this is
everybody. The text of a server also reaches the log without being cleaned.

Low, because the server that sends such an answer already has the token, the token lives only for a
short time, and the code has to contain the mistake first.

**Correction**

- T086 says that `PublicationFailure.java` takes only a text of the plugin and never another
  exception (`messages.md`, rule 3).
- T197 gets one more build. The mock answers with a header whose name HTTP does not allow, because
  it contains a command for a CI platform and the token. The result is "unknown" (FR-025). The
  output contains neither the command nor the token. The test ignores upper and lower case, because
  the HTTP server of the JDK, with which the mock is built, changes them in the name of a header:
  the token arrives in lower case.

#### [LOW] Three rules about proxies are not fully tested, above all how to tell a server's 407 from that of a proxy

- **Finding ID**: SEC-032
- **Location**: `specs/003-publish-sbom/research.md:733-734`, `specs/003-publish-sbom/tasks.md:384`, `specs/003-publish-sbom/tasks.md:411`, `specs/003-publish-sbom/tasks.md:413`, `specs/003-publish-sbom/tasks.md:94`
- **Evidence Provenance**: tested
- **OWASP Category**: A07:2025-Authentication Failures
- **CWE**: CWE-940: Improper Verification of Source of a Communication Channel, CWE-532: Insertion of Sensitive Information into Log File
- **CVSS Score**: 3.1 (Low), `CVSS:3.1/AV:N/AC:H/PR:N/UI:R/S:U/C:N/I:L/A:N`
- **ASVS 4.0.3**: V9.2.3, V7.1.1
- **ATT&CK**: T1557 (Adversary-in-the-Middle)
- **Security Task**: TASK-SEC-032
- **Status**: New. It continues SEC-006. The rules of its correction are in the tasks, but one of
  them has no test, and the case of a server that answers 407 is new

**What the documents say**

- "A status 407 has two meanings, which R13 separates." (`research.md:733-734`)
- "for every row of the first table in R16, with a right, a wrong and no login and each form of the
  property" (`tasks.md:384`)
- "decides by the first table in R16 and prepares the property of the JDK" (`tasks.md:411`)
- "and never in a dry run, `EndOfBuild.java` also lets the class of T213 prepare the property of the
  JDK" (`tasks.md:413`)
- "The search has to find every token and the credential of a token request" (`tasks.md:94`)

**Why this is not enough**

- **A 407 of a server.** If the HTTP client of the JDK has not asked the plugin for the body of the
  upload, nothing was sent, and the 407 comes from the proxy. Otherwise, it is the answer of a
  server, like any other 4xx. The table in R16, by which T213 decides and which T189 tests, does not
  contain this condition, and no task has a server that answers 407.
- **The property of the JDK.** With `jdk.http.auth.tunneling.disabledSchemes`, the JDK switches the
  login with Basic off for HTTPS. The plugin may set this property to an empty text only if Maven
  names a user for a proxy, and never in a dry run (R16). T215 repeats only the second condition,
  and no task tests either of them.
- **The password of a proxy in a log.** `messages.md` and `data-model.md` forbid to show it. T188
  tests this only for the text of the message. The search of T009, which covers the output of every
  sample, looks for the tokens and for the credential of a token request, but not for this password.

**What was tried**

An HTTPS server read the complete upload and answered 407 with `Proxy-Authenticate: Basic`. Two
clients with a login for a proxy gave the same results with Java 17, 21 and 25:

| Client | Result |
| --- | --- |
| Looks only at the status | Sent the upload with the token twice, gave the login to a proxy that had not asked for it, and ended with "no server has received the token" |
| Also looks at the body | One upload, and an ordinary 4xx |

- The plugin removes the property of the JDK again after its use, so a test that only reads it
  afterwards sees no mistake. A test that first removes it and then records every write saw the
  mistake.
- With `-X` and a proxy that asked for a login, Maven printed the name of the user, but neither the
  password nor the login in Base64. A search for the password therefore gives no false alarm.

**Impact and severity**

A foreign server has received the token, and the message says the opposite. Nobody then tells the
administrators of PIA, and the SBOM was sent twice. The other two points cause no loss by
themselves.

Low, because the second copy goes to the same server, this server never gets the login of the proxy,
and the token expires soon.

**Correction**

- T189 gets a server that answers 407 after it has read the upload: without a proxy, through a
  proxy, and after a login there. The server gets one upload, no other call follows, and
  `Answer.proxyRefusal` stays empty. T213 says that the second call and the refusal apply only to a
  407 for which the client has not asked for the body.
- T190 also shows that the plugin does not touch the property if Maven names a user for neither
  proxy, or in a dry run. All unit tests share one process, and the JDK reads the property only
  once. As in T189, the test therefore first creates an empty body with
  `HttpRequest.BodyPublishers.ofString("")`. This call makes the JDK read the property (R16). The
  test then removes the property, records every write and restores it at the end.
- T009, R25 and "Constitution Check" in the plan add the password of a proxy to the search, also in
  the form of the header `Proxy-Authorization`. Only the settings file that gives the password to
  Maven is left out.

#### [LOW] A value in the `<execution>` of a parent POM hides the project's own `skip`, `enabled` or name

- **Finding ID**: SEC-033
- **Location**: `specs/003-publish-sbom/spec.md:524-525`, `specs/003-publish-sbom/research.md:232-234`, `specs/003-publish-sbom/tasks.md:198`, `specs/003-publish-sbom/tasks.md:542`, `specs/003-publish-sbom/tasks.md:563`
- **Evidence Provenance**: tested
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-440: Expected Behavior Violation
- **CVSS Score**: 3.1 (Low), `CVSS:3.1/AV:N/AC:H/PR:L/UI:N/S:U/C:N/I:L/A:N`
- **ASVS 4.0.3**: V11.1.5
- **ATT&CK**: none
- **Security Task**: TASK-SEC-033
- **Status**: New in this form. It continues SEC-011, whose correction still covers an own property
  behind an inherited element, for the name and the version

**What the documents say**

- "A project MUST be able to inherit every option from a parent POM and to replace each inherited
  value" (`003/spec.md:524-525`)
- "If an inherited element sets the product name or the version, Maven does not look at the
  property" (`research.md:232-234`)
- "an element and a property of a POM next to the command line" (`tasks.md:198`)
- "Create `src/it/s7-02-one-setting/` and `src/it/s7-03-own-values/` for scenarios 2 and 3 (FR-010)"
  (`tasks.md:542`)
- "that the project's own POM sets as a property, also behind an inherited element" (`tasks.md:563`)

**Why this is not enough**

FR-010 and Story 7, scenario 3, promise that a project can replace an inherited value. If the parent
POM sets an option inside an `<execution>`, however, Maven prefers it to the value that the project
sets at the level of the plugin or as a property. The documents know only the second trap, an own
property behind an inherited element, and only for the name and the version. No task has a build for
the first one, so a version that takes the value that Maven hands over in this case passes every
test.

**What was tried**

A small goal of our own showed the values that it got. Maven 3.9.0 with Java 17, 3.9.16 with Java 21
and 3.10.3 with Java 25 gave the same results:

| Parent POM | Project's own POM | Values that count |
| --- | --- | --- |
| `enabled`, `skip`, name and list inside the `<execution>` | Other values at the level of the plugin | Those of the parent POM |
| The same | Properties for `skip` and the name | Those of the parent POM |
| Elements at the level of the plugin | Properties | Those of the parent POM |
| As in the documented parent POM | Elements at the level of the plugin, or properties | Those of the project |

Maven's model still contained both values with their places, so the plugin can find the project's
own one. In a direct call of the goal, the project's values counted, and an own `<execution>` with
the same ID always won.

**Impact and severity**

A project wants no SBOM in PIA and writes `<enabled>false</enabled>`, but its parent POM has
`<enabled>true</enabled>` inside the `<execution>`. The SBOM is sent and becomes the latest version
of the product. An own name is lost in the same way, although it is the remedy for two repositories
with the same name (AR-001 of 003). A later publication does not undo either.

Low, because the documented parent POM sets nothing inside its `<execution>`, the recommended job
calls the goal directly, and the log shows the address, the name and every file before the first
token.

**Correction**

- `maven-goal.md`, rule 5, says that the value of the project's own POM counts in both cases: if
  only the parent POM sets the option inside an `<execution>`, and if the parent POM sets an element
  and the project only a property. For `enabled`, `skip`, `skipSnapshots` and `dryRun`, it counts
  there only if it prevents a publication. An own `<skip>false</skip>` therefore does not cancel a
  `true` that Maven takes from the parent POM. A project that wants this sets the value in an own
  `<execution>` with the same ID (FR-010). R3 describes the trap.
- T074 gets a build with `<skip>true</skip>` and `<enabled>false</enabled>` in the project, and the
  opposite inside the `<execution>` of the parent POM.
- T279 gets a build for the name, the address and the list. T297 finds a name or a version behind an
  inherited `<execution>` too.

#### [LOW] The sample builds can print the contributor's environment and deploy to a foreign repository

- **Finding ID**: SEC-034
- **Location**: `specs/003-publish-sbom/tasks.md:99`, `specs/003-publish-sbom/tasks.md:94`, `specs/003-publish-sbom/tasks.md:111`, `specs/003-publish-sbom/research.md:1452`
- **Evidence Provenance**: tested
- **OWASP Category**: A09:2025-Security Logging and Alerting Failures
- **CWE**: CWE-532: Insertion of Sensitive Information into Log File
- **CVSS Score**: 3.1 (Low), `CVSS:3.1/AV:N/AC:H/PR:N/UI:R/S:U/C:L/I:N/A:N`
- **ASVS 4.0.3**: V7.1.1
- **ATT&CK**: T1552.001 (Credentials In Files)
- **Security Task**: TASK-SEC-034
- **Status**: New

**What the documents say**

- "`maven-invoker-plugin` with `failIfNoProjects` and `streamLogsOnFailures`" (`tasks.md:99`)
- "the output of the two plugins that print every environment variable" (`tasks.md:94`)
- "`-Dinvoker.mergeUserSettings=true` for a contributor behind a mirror (002, FR-008)"
  (`tasks.md:111`)
- "In a complete build, some plugins print every environment variable, among them a token"
  (`research.md:1452`)

**Why this is not enough**

- **Environment.** T014 runs every sample with `-X` and shows the log of a failed one on the
  console. A sample inherits the environment of the contributor, and with `-X`, the Maven Resources
  Plugin and the Maven Bundle Plugin print all of it. The documents know this output, but only as a
  problem for the token of a job. The contributor has asked for no debug log and gets no warning.
- **Uploads.** Behind a mirror, the documentation asks for `-Dinvoker.mergeUserSettings=true`. Every
  sample then gets the contributor's own settings. If an active profile there names another
  repository for deployments, the Maven Deploy Plugin prefers it to the folder in the POM of the
  sample.

**What was tried**

A small project with `maven-invoker-plugin` 3.10.1, an invented variable and invented settings.
Maven 3.9.0 with Java 17, 3.9.16 with Java 21 and 3.10.3 with Java 25 gave the same results:

| Sample | Result |
| --- | --- |
| With a resource | The variable stood twice in `build.log` |
| Fails while it is compiled | The variable stood once in `build.log` and once on the console |
| With the Maven Bundle Plugin | The variable stood there once more |
| All three, with the log levels of the correction | The variable stood nowhere |
| `mvn deploy`, with a profile that sets `altDeploymentRepository` | The files went to the repository of the profile, and the build was green |
| The same, with the two repositories of the correction | Nothing went to the repository of the profile |

**Impact and severity**

The shell of a contributor contains a token, a sample fails, and the contributor puts its log into a
public issue. Everybody can use this token until it is revoked. GitHub looks for known kinds of
tokens in public issues and tells the provider, but a token of another kind stays valid. In the
other case, artifacts of invented projects arrive in the repository of a company, with the login of
the contributor.

Low, because the contributor has to publish the log, or to have such a profile. The checks on GitHub
have no secret and no such settings.

**Correction**

T014 gives every sample four properties, through `<properties>` of `maven-invoker-plugin`:

- `altReleaseDeploymentRepository` and `altSnapshotDeploymentRepository` name a folder in the
  `target/` of the sample, such as `samples::file:target/deployed`. Both are needed, because the
  Maven Deploy Plugin looks at them before `altDeploymentRepository`.
- `org.slf4j.simpleLogger.log.org.apache.maven.shared.filtering` and
  `org.slf4j.simpleLogger.log.org.apache.felix` are `info`.

With these levels, the Maven Resources Plugin and the Maven Bundle Plugin print no variable any
more. T009 therefore loses the exception for their output, and its search also tests the two levels.
`tasks.md:58-59` then speaks of one exception, and the last sentence of `research.md:1452` names
only the configured token.

#### [LOW] No test covers `All checks passed`, the only check that the rule for `main` requires

- **Finding ID**: SEC-035
- **Location**: `specs/003-publish-sbom/contracts/ci-and-release.md:47-49`, `specs/003-publish-sbom/contracts/ci-and-release.md:509`, `specs/003-publish-sbom/tasks.md:108`, `specs/003-publish-sbom/tasks.md:114`, `specs/003-publish-sbom/research.md:1171`
- **Evidence Provenance**: tested
- **OWASP Category**: A10:2025-Mishandling of Exceptional Conditions
- **CWE**: CWE-636: Not Failing Securely
- **CVSS Score**: 2.6 (Low), `CVSS:3.1/AV:N/AC:H/PR:L/UI:R/S:U/C:N/I:L/A:N`
- **ASVS 4.0.3**: V1.10.1, V14.1.1
- **ATT&CK**: T1677 (Poisoned Pipeline Execution)
- **Security Task**: TASK-SEC-035
- **Status**: New

**What the documents say**

- "It always runs and compares the list of results exactly, because GitHub counts a skipped check as
  passed." (`ci-and-release.md:47-49`)
- "a unit test that compares the versions in `ci.yml` with the POM and the documentation"
  (`ci-and-release.md:509`)
- "the job `All checks passed`, the time limits" (`tasks.md:108`)
- "A maintainer makes the checks that name 002 in the last table" (`tasks.md:114`)
- "A first version with a loop accepted an empty list." (`research.md:1171`)

**Why this is not enough**

T020 writes this job, and no other task names it. T026 tries one pull request with a failed check,
once, and does not say which check fails. T185, T302 and T354 change the same file later, and nobody
repeats this trial. `research.md` says that a first version of the job was wrong, but no test keeps
this result.

**What was tried**

One right and five wrong versions of the job, with six states of a run. The commands ran in Bash.
Whether the job starts, and whether GitHub then allows the merge, follows the documentation of
GitHub:

| Mistake | A merge stays possible | Found by T026 |
| --- | --- | --- |
| `Workflow files` is missing in `needs` | If only this job fails | No |
| The command looks only for `failure` | If a job reaches its time limit or is skipped, or if the run is cancelled | No |
| `!cancelled()` in place of `always()` | If somebody cancels the run | No |
| No `always()`, or a loop and no `needs` | Even after a failed unit test | Yes |

`zizmor` 1.33.1 reported nothing for these files.

**Impact and severity**

A change that has not passed all checks reaches `main`, against FR-006 of 002. The checks run again
on `main`, but `All checks passed` can be green there too. Then only the single job shows the
mistake.

Low, because the pull request shows the failed or cancelled job, and a maintainer has to approve it.
`verify` looks at the POM once more before a release. If only this check finds a wrong entry, the
number of the version is lost, because its protected tag exists by then.

**Correction**

- T019 gets a rule for `ci.yml`: `All checks passed` always runs, names every other job of the file
  in `needs`, and accepts only the result `success` of each one. The rule also covers a later change
  of the file.
- The row `ci.yml` of "Tests" names the wrong versions that have to fail: a job that is missing in
  `needs`, an `All checks passed` that does not always run, and one that accepts a cancelled job, a
  skipped one or an empty list.

#### [LOW] The script that removes old uploads from Maven Central can remove those of other projects

- **Finding ID**: SEC-037
- **Location**: `specs/003-publish-sbom/contracts/ci-and-release.md:320-321`, `specs/003-publish-sbom/contracts/ci-and-release.md:439-440`, `specs/003-publish-sbom/research.md:1291-1292`, `specs/003-publish-sbom/tasks.md:602`, `specs/003-publish-sbom/tasks.md:642`
- **Evidence Provenance**: source-reported
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-1023: Incomplete Comparison with Missing Factors
- **CVSS Score**: 2.6 (Low), `CVSS:3.1/AV:N/AC:H/PR:H/UI:R/S:C/C:N/I:N/A:L`
- **ASVS 4.0.3**: V4.1.3
- **ATT&CK**: none
- **Security Task**: TASK-SEC-037
- **Status**: New. FC-08 and FR-036 cover only the uploads of this workflow

**What the documents say**

- "It removes every other upload of this version." (`ci-and-release.md:320-321`)
- "The Eclipse Foundation can have registered `org.eclipse.csi` or its parent `org.eclipse`."
  (`ci-and-release.md:439-440`)
- "The script therefore finds every upload by its name, which contains the version, the run and the
  commit." (`research.md:1291-1292`)
- "FC-08 in `.github/release/tests/cases/fc-08-files-of-a-first-run.sh`" (`tasks.md:602`)
- "Write `.github/release/central.sh` for ci-and-release.md, "What `release` does": steps 6 to 10"
  (`tasks.md:642`)

**Why this is not enough**

T350 writes the script from step 6. This step means earlier attempts of the same workflow, but no
text says how the script recognizes them. By R29, the name of an upload contains the version, the
run and the commit, and a later run does not know the run and the commit of an earlier one. A script
that searches for the version alone fits this text, and it removes every upload with this number in
its name. The list of Maven Central also shows uploads of other accounts in the same namespace.
Other projects can share this namespace, above all if it is the parent `org.eclipse`.

In the other direction, an upload of this version that somebody has made by hand can have any name.
Such a search does not find it, and somebody can still publish it. The local server of the tests
lists only uploads of this plugin, so no case notices either mistake.

**What was tried**

Small servers on `127.0.0.1` with the documented filters listed uploads of the plugin and of other
projects:

| How the script recognizes an upload | Result |
| --- | --- |
| By the version in the name | It removed the earlier upload of the plugin, but also those of other projects with this number. It left the one that was made by hand. While another project published its own version with this number, the release stopped |
| By the component, or by a name that begins with the coordinates and the version | It removed only uploads of the plugin. But it took a published `1.0.0-rc.1` for `1.0.0`, and the release stopped |
| The same, and the whole version has to be equal | Right in every case, if the script read all pages of the list. With the first page alone, it overlooked older uploads |

Nothing was sent to the real Maven Central.

**Impact and severity**

Another project loses an upload that waits for its publication, or a failed one that its owner has
kept, during the release of this plugin.

Low, because a published version cannot be removed, the other project can upload again, and the
account has to see a namespace that others use.

**Correction**

- Step 6 of "What `release` does" and R29 say how the script recognizes an upload of this version:
  by the component that Maven Central names for it,
  `pkg:maven/org.eclipse.csi/pia-maven-plugin@<version>`, or by a name that begins with the
  coordinates and the version. The whole version has to be equal, so an upload of `1.0.0-rc.1` does
  not belong to `1.0.0`. The script reads every page of the list, and never removes an upload of
  another project.
- Step 7: the name of an upload begins with the coordinates and the version, and also contains the
  run and the commit.
- A published version without an immutable GitHub Release: the job finds its upload in the same way,
  and also stops if the name contains no commit. The contract adds that this works for about 90 days
  only, because Maven Central then removes the upload from its list. T314 tests a name without a
  commit, and an upload that is no longer in the list.
- The row "Maven Central" of "Tests" and T313: the list of the server has more than one page. It
  also contains an upload of this version under a name that somebody has chosen by hand, which is
  gone at the end, and uploads of other artifacts, one of them with the same version number, which
  are still there. A published `1.0.0-rc.1` and an upload of another artifact with the version 1.0.0
  that is being published do not stop the release of 1.0.0.
- T363: the upload without a signature comes only after the end of the run, because step 6 could
  remove it.

#### [LOW] Options that stop a publication have no effect in two cases that their descriptions do not name

- **Finding ID**: SEC-038
- **Location**: `specs/003-publish-sbom/contracts/maven-goal.md:58-59`, `specs/003-publish-sbom/contracts/maven-goal.md:111`, `specs/003-publish-sbom/spec.md:484-485`, `specs/003-publish-sbom/tasks.md:216`, `specs/003-publish-sbom/tasks.md:507`
- **Evidence Provenance**: tested
- **OWASP Category**: A09:2025-Security Logging and Alerting Failures
- **CWE**: CWE-223: Omission of Security-relevant Information
- **CVSS Score**: 2.6 (Low), `CVSS:3.1/AV:N/AC:H/PR:L/UI:R/S:U/C:N/I:L/A:N`
- **ASVS 4.0.3**: V11.1.5
- **ATT&CK**: none
- **Security Task**: TASK-SEC-038
- **Status**: New. FR-004, the result of 003, second session, F-003, settles the command line for
  the Maven that publishes, but not for a second one

**What the documents say**

- ""Command line" means a `-D` property that is given to Maven or to its Java process, for example
  in `MAVEN_OPTS`." (`maven-goal.md:58-59`)
- "In a build, the goal publishes only if this option is `true` for the project."
  (`maven-goal.md:111`)
- "it MUST take effect even if a POM sets it to `false`" (`003/spec.md:484-485`)
- "Write `docs/options.md`: every option and environment variable with its default and an example,
  the rules for all options" (`tasks.md:216`)
- "a build that enables only some of its projects shows only their SBOMs" (`tasks.md:507`)

**Why this is not enough**

- **A second Maven.** The Maven Release Plugin builds the tag with a second Maven, and hands on only
  what its own option `arguments` contains. `-Dpia.skip=true` or `-Dpia.dryRun=true` in the command
  of `mvn release:perform` therefore never reaches the build that publishes. The plugin cannot
  notice this, and no document says it.
- **`enabled` in a module.** This option decides about the SBOMs that a project selects, not about
  those that belong to it. In a module, `false` therefore does not hold back an SBOM that the root
  project selects. `skip` does, and for a SNAPSHOT version also `skipSnapshots` (FR-001, FR-004).
  The section `enabled` does not say so, and T271, the only sample for this rule, can be read both
  ways.

**What was tried**

A real `release:prepare` and `release:perform` with `maven-release-plugin` 3.3.1, and a small goal
of our own that showed its options. Maven 3.9.0 with Java 17, 3.9.16 with Java 21 and 3.10.3 with
Java 25 gave the same results:

| Where the option says `true` | What the second Maven got |
| --- | --- |
| In the command of `release:perform` | `false`. The release was deployed, without a warning |
| In `-Darguments=` | `true` |
| In `-Darguments=`, while a POM sets `<arguments>` | `false` |
| In the variable `MAVEN_ARGS` | `true`, also if a POM sets `<arguments>` |

**Impact and severity**

The SBOM of a release is stored in PIA, although the command asked for a dry run or for no
publication. Its name and its version are right, but a later publication does not undo it. The
second point breaks no rule and only leads to a wrong reading.

Low, because a release on a computer without a token fails instead, the recommended job does not use
the Maven Release Plugin, and the documented parent POM publishes only if the variable
`PUBLISH_SBOM` is `true`.

**Correction**

- `maven-goal.md`, rule 2: a second Maven that another plugin starts has a command line of its own.
  The text names `mvn release:perform`, the way through `-Darguments=-Dpia.skip=true`, its limit if
  a POM sets `arguments`, and the variable `MAVEN_ARGS`, which reaches both.
- `maven-goal.md`, `enabled`: in a module, `false` does not hold back an SBOM that the root project
  selects. `skip` does.
- T271 shows only the SBOMs that the enabled projects select, among them that of a module that is
  not enabled. T089 takes both texts from the contract and needs no change.

#### [LOW] No task confirms that the exported signing key is deleted and that the token has limits

- **Finding ID**: SEC-039
- **Location**: `specs/003-publish-sbom/tasks.md:657`, `specs/003-publish-sbom/tasks.md:660`, `specs/003-publish-sbom/contracts/ci-and-release.md:473-475`, `specs/003-publish-sbom/contracts/ci-and-release.md:480-481`, `specs/003-publish-sbom/research.md:1486`
- **Evidence Provenance**: tested
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-459: Incomplete Cleanup, CWE-522: Insufficiently Protected Credentials
- **CVSS Score**: 2.0 (Low), `CVSS:3.1/AV:N/AC:H/PR:H/UI:R/S:U/C:N/I:L/A:N`
- **ASVS 4.0.3**: V6.4.1, V1.6.1
- **ATT&CK**: T1552.004 (Private Keys), T1553.002 (Code Signing)
- **Security Task**: TASK-SEC-039
- **Status**: New in this form. It continues SEC-012. Two points of its correction are in the
  contract and in `docs/release.md`, but not in the tasks that carry them out

**What the documents say**

- "The person who keeps the signing key creates it as `docs/release.md` says" (`tasks.md:657`)
- "They enter the two parts of the token in the environment `release` (FR-040, FR-041)"
  (`tasks.md:660`)
- "The exported copy of the subkey is deleted as soon as the key is in the environment"
  (`ci-and-release.md:473-475`)
- "access only to the namespace of the plugin if possible, and when its token expires and is
  renewed" (`ci-and-release.md:480-481`)
- "This is true only if no copy of the key exists outside of the environment." (`research.md:1486`)

**Why this is not enough**

The contract makes these conditions topics of `docs/release.md`. The two tasks that create the
credentials do not carry them out: T359 ends with the secrets, and T362 names no condition for the
account or its token. No check by hand asks for the result, so nobody notices a forgotten copy, or a
token without a noted end date. The copy also matters for the workflow: when a version is only
completed, the signature takes the place of the checks and of the approval.

**What was tried**

With GnuPG 2.4.4 and a throwaway key, a second key ring imported the exported subkey. With the
passphrase, it signed a foreign file, and the check of a user with `KEYS` gave `GOODSIG`. With a
wrong passphrase, it signed nothing. Nothing was tried on Maven Central.

**Impact and severity**

The exported file stays on a laptop and in its backup. Whoever gets it together with the passphrase
signs files that users accept. In the same way, a stolen token does more harm if the account can
publish for the complete parent namespace.

Low, like SEC-012, because the harm comes from a theft, and the key and the token can be revoked.
The key alone publishes nothing on Maven Central.

**Correction**

- T359 gets a last step: directly after the secrets are stored, the person deletes the exported copy
  of the subkey and notes this with a date and a name in `docs/release.md`.
- T362 names the conditions: a second factor, access only to the namespace of the plugin if
  possible, and an end date of the token. The maintainers write into `docs/release.md` who can sign
  in, where the account can publish and when the token expires.

#### [LOW] The summary of a release does not say whether the run is a rehearsal or a publication

- **Finding ID**: SEC-041
- **Location**: `specs/003-publish-sbom/contracts/ci-and-release.md:161`, `specs/003-publish-sbom/contracts/ci-and-release.md:296-297`, `specs/003-publish-sbom/tasks.md:641`, `specs/003-publish-sbom/tasks.md:661`
- **Evidence Provenance**: source-reported
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-451: User Interface (UI) Misrepresentation of Critical Information
- **CVSS Score**: 2.0 (Low), `CVSS:3.1/AV:N/AC:H/PR:H/UI:R/S:U/C:N/I:L/A:N`
- **ASVS 4.0.3**: V14.1.1
- **ATT&CK**: none
- **Security Task**: TASK-SEC-041
- **Status**: New. SEC-005 covers another way in which a rehearsal could publish

**What the documents say**

- "`maven-central`, `maven-central-and-github-packages`, `github-packages` (only a test version,
  such as `1.0.0-beta.1`), or `rehearsal`" (`ci-and-release.md:161`)
- "The summary shows the version, the commit, the checksums, the result of the second build"
  (`ci-and-release.md:296-297`)
- "Write `.github/release/plan.sh` for the decision table of ci-and-release.md" (`tasks.md:641`)
- "Two maintainers start the workflow with the target `rehearsal` and the tag of a new version such
  as `1.0.0-beta.2`" (`tasks.md:661`)

**Why this is not enough**

One input decides between a rehearsal, which publishes nothing, and a publication that nobody can
take back. The person who authorizes the run is the second pair of eyes for this step. No document
asks that the run shows its target: the summary names other facts, and the name of the run has to
contain only the tag. `check` accepts a test version for Maven Central too, so nothing stops a wrong
choice.

**What was tried**

Nothing was tried on GitHub. Its pages about starting, viewing and authorizing a run do not say that
a run shows its inputs.

**Impact and severity**

In T363, the first maintainer picks `maven-central` in place of `rehearsal`. The second one reads a
summary in which everything is right, and authorizes the run as a rehearsal. The test version is
then on Maven Central for ever, before the review of the complete code (T372) and before the
decisions of the owner (T373).

Low, because only maintainers can start a run, the files are genuine, and it is only a test version.

**Correction**

- `check` writes the target and the result of its decision table into the summary. The person who
  authorizes then sees whether the run publishes a version on Maven Central for ever, stores a test
  version on GitHub Packages, only completes a version, or publishes nothing. `verify` cannot do
  this, because it does not run when a version is only completed.
- T349 writes these lines, and T342 tests them for every row of the table.

#### [INFORMATIONAL] The tests of the release scripts can use a real login, and nothing searches their output for it

- **Finding ID**: SEC-045
- **Location**: `specs/003-publish-sbom/tasks.md:593`, `specs/003-publish-sbom/quickstart.md:153`, `specs/003-publish-sbom/contracts/ci-and-release.md:358-367`, `specs/003-publish-sbom/spec.md:745-746`, `specs/003-publish-sbom/tasks.md:97`
- **Evidence Provenance**: tested
- **OWASP Category**: A09:2025-Security Logging and Alerting Failures
- **CWE**: CWE-532: Insertion of Sensitive Information into Log File
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V7.1.1
- **ATT&CK**: T1552.001 (Credentials In Files)
- **Security Task**: TASK-SEC-045
- **Status**: New

**Why this is not enough**

- **Login.** T304 does not say what happens if a case uses none of the prepared answers. On the
  computer of a maintainer, the stored login of `gh` and the personal key ring are then used,
  although the quickstart promises the opposite.
- **Output.** FR-037 forbids the credentials of a release in a log. The search for tokens (T012,
  T015) covers only the sample builds. No task searches the output of the release scripts, and no
  text says how they give a login to `curl`.
- **ID of the server.** The contract names the option `publishingServerId` of the official plugin,
  but gives it no value. The examples in the guide of this plugin use `central`, which is also the
  ID of the repository from which Maven downloads.

**What was tried**

- `gh` 2.45.0 without a network, with an invented login and a small local server: a case without a
  prepared answer created a GitHub Release there and ended with 0. With new, empty folders for
  `HOME`, `GNUPGHOME` and `GH_CONFIG_DIR` and without a token variable, `gh` stopped before any
  request.
- `curl --verbose` printed the login in its Base64 form, and `set -x` also the raw values. By its
  source code, the runner of GitHub hides the raw values. In the Base64 form, it hides the password
  except for at most two characters, but the user name can stay readable. `base64` breaks a login of
  more than 57 bytes into two lines, and the complete password can then stay readable.
- With the ID `central`, Maven 3.9.16 and 3.10.3 sent the login to a download server that asked for
  one. A local server played the official address of Maven Central for this. With `central-portal`,
  neither version did.

**Impact and severity**

A maintainer creates a real GitHub Release with their own login while they test. Or a later change
prints a secret, and only the protection of the runner is left.

Informational, because nobody else can cause the first two, the job that runs the tests in CI has no
secret and no right to write, and the runner hides most forms of a secret. A server that gets the
token because of the ID `central` belongs to Maven Central itself.

**Correction**

- T304: each case gets new, empty folders as `HOME`, `GNUPGHOME` and `GH_CONFIG_DIR`, and no token
  of the person who starts it. After each case, `run.sh` searches the output and the summary for
  each line of the key that is not empty, its passphrase and every token, also in the Base64 form of
  a login. It passes over only the lines that begin with `::add-mask::`, because GitHub reads this
  command and does not print its value. The search also has to find each of them in a prepared text.
- `ci-and-release.md:358-367`: `publishingServerId=central-portal`, with the reason, and
  `settings.xml` (T350) names the same ID. The scripts give a login to `curl` only through standard
  input. Before the first call, they register its Base64 form with `::add-mask::`, on one line and
  on standard error.

#### [INFORMATIONAL] The tasks for the documentation leave out four facts about the documented jobs and the signature

- **Finding ID**: SEC-046
- **Location**: `specs/003-publish-sbom/tasks.md:566`, `specs/003-publish-sbom/contracts/publication-job.md:374`, `specs/003-publish-sbom/contracts/publication-job.md:40`, `specs/003-publish-sbom/contracts/publication-job.md:379-380`, `specs/003-publish-sbom/contracts/publication-job.md:212-215`, `specs/003-publish-sbom/tasks.md:358`, `specs/003-publish-sbom/tasks.md:648`, `.specify/extensions/security-review/docs/memory/lessons.md:81-82`
- **Evidence Provenance**: tested
- **OWASP Category**: A09:2025-Security Logging and Alerting Failures
- **CWE**: CWE-223: Omission of Security-relevant Information
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: none
- **ATT&CK**: none
- **Security Task**: TASK-SEC-046
- **Status**: New. It continues SEC-020, and SEC-012 with its lesson about signatures

**Why this is not enough**

- **Parent POM.** `docs/parent-pom.md` shows the only complete example that publishes from the main
  build. Neither T300 nor T296 asks for the warning that all code of this build can reach the token
  (001, FR-019).
- **Dedicated POM.** No task asks that a page shows what changes in the job: Maven starts in
  `publish/`, never above it with `--file`, and gets the version from the tag. The same is true for
  the command that prints the filter file. The sample builds bring commands of their own, so they
  pass even if no page shows one.
- **GitLab.** By its source code, GitLab accepts the job token of a private project for the list of
  the jobs of a pipeline only from version 18.3 on. For the Jobs API, its page about job tokens
  still names only the address `GET /job`. T180 promises the example "for any instance". On an older
  one, the job stops, which is safe. The obvious way out, `artifacts: true`, opens SEC-004 again.
- **Signature.** FR-033 names only the fingerprint of the key, which does not change when the key is
  revoked, and T356 says nothing about a revoked key. A user also needs the newest `KEYS`, and has
  to look at the status, because `gpg --verify` ends with 0 for a revoked key too. The tasks apply
  this lesson only to the release scripts.

**What was tried**

- GnuPG 2.4.4 with throwaway keys: with an older `KEYS`, nothing showed that the key was revoked.
  With the newest one, the exit code was still 0. Only a warning and the status `REVKEYSIG` showed
  it.
- For GitLab, the source code of 18.2.8 and 18.3.0 was compared. The effect of `--file` was already
  tried for R24.

**Impact and severity**

A project chooses the more exposed way, or trusts a file that was signed with a stolen key, without
knowing it.

Informational, like SEC-018 and SEC-020, because these are missing texts. `docs/security.md` has the
warning about the main build (T184), and the release workflow itself reads the status.

**Correction**

- T300 and T296: next to the profile, `docs/parent-pom.md` says that it publishes from the main
  build, what this exposes, and where the recommended separate job is.
- `publication-job.md`, table of "What the documentation says next to the examples": a new row says
  what changes in the job with the dedicated POM. It runs only for a protected tag. Maven starts in
  `publish/`, never above it with `--file`, and gets `-Dpia.productVersion` from the name of the
  tag. The page of each platform shows these lines. Line 380 also names the command that prints the
  filter file directly before the call of Maven.
- `publication-job.md:212-215`: the page names GitLab 18.3, and says that `artifacts: true` is no
  way around it. T180 names this limit in place of "for any instance". The constitution asks for
  examples that do not depend on an instance, so the plan records this exception next to the one for
  GitHub Enterprise Server ("Complexity Tracking", entry 5).
- T356: the user takes the newest `KEYS` of `main`, and only the status `GOODSIG` counts.

### Unsafe Sequencing

#### [MEDIUM] The list of checksums is written by running the downloaded plugin before anybody has compared it

- **Finding ID**: SEC-024
- **Location**: `specs/003-publish-sbom/contracts/publication-job.md:144-146`, `specs/003-publish-sbom/contracts/publication-job.md:147-149`, `specs/003-publish-sbom/tasks.md:618`, `specs/003-publish-sbom/tasks.md:648`, `.specify/extensions/security-review/docs/security-reviews/2026-12-29-publish-sbom-plan.md:1213-1215`
- **Evidence Provenance**: tested
- **OWASP Category**: A08:2025-Software or Data Integrity Failures
- **CWE**: CWE-494: Download of Code Without Integrity Check
- **CVSS Score**: 5.7 (Medium), `CVSS:3.1/AV:N/AC:H/PR:H/UI:R/S:U/C:H/I:H/A:N`
- **ASVS 4.0.3**: V10.3.2, V14.2.4
- **ATT&CK**: T1195.002 (Compromise Software Supply Chain)
- **Security Task**: TASK-SEC-024
- **Status**: New in this form. It continues SEC-007, whose correction asked to compare first. The
  contract has the order reversed. SEC-007b still covers a job with a finished list

**What the documents say**

- "They call the command of the job, with the filter files in place ... Maven then writes
  `.mvn/checksums.sha1`, and nothing is published." (`publication-job.md:144-146`)
- "They compare the two lines of the plugin, for its JAR and its POM, with those in the immutable
  GitHub Release of this version." (`publication-job.md:147-149`)
- "with a list of checksums that is right, one that names another version, and none"
  (`tasks.md:618`)
- "how to use a version from GitHub Packages" (`tasks.md:648`)
- "A maintainer has compared the JAR and the POM of the plugin once with the immutable GitHub
  Release." (`2026-12-29-publish-sbom-plan.md:1213-1215`)

**Why this is not enough**

T356 takes its text from the contract. There, step 1 runs the goal of the downloaded plugin, and
only step 2 compares its checksum with the immutable GitHub Release. The option `pia.skip` protects
nothing here, because it is code of the genuine plugin. Maven writes the list at the end of the
build, so the comparison always comes too late.

Maven also gives no warning if it ignores the list, for example because `<activeProfiles>` does not
name the profile. The contract names this case, but no step checks it before the plugin runs.

No task tests how the list is written. T329 tests only the use of a finished one.

**What was tried**

A small plugin of our own, with a library, a parent POM and an imported BOM, took the place of the
real one. One folder was Maven Central and another one GitHub Packages. The settings were those of
the contract. Maven 3.9.0 with Java 17, 3.9.16 with Java 21 and 3.10.3 with Java 25 gave the same
results:

| Call | Offered on GitHub Packages | Result |
| --- | --- | --- |
| Step 1 as documented | Replaced JAR | The foreign code ran in spite of `-Dpia.skip=true` and saw `GITHUB_TOKEN`. Its checksum was written down |
| Step 1 as documented | Replaced POM that adds a library | The code of this library ran |
| Step 2 of the correction, the check with `maven-help-plugin` | Not asked | Maven stopped at the wrong checksum, and nothing ran |
| Step 3 of the correction | Replaced JAR or replaced POM | Maven stopped, and no foreign code ran |
| Step 3 of the correction | Genuine files | Success |
| Step 3 of the correction, but the two lines name another version than the command | Replaced JAR | The foreign code ran, and Maven said nothing about it |
| Step 3 of the correction, but Maven ignores the list | Replaced JAR | The foreign code ran, and Maven said nothing about it. In each of these cases, step 2 had already shown it: `maven-help-plugin` ran |
| Step 4 of the correction, same local repository | Replaced JAR | The genuine plugin ran, and the list was right |
| Step 4 of the correction, new local repository | Replaced JAR | The foreign code ran, and the right line was overwritten |
| Normal job with the new list | Replaced JAR | Maven stopped |

All three versions ignored the list if only the version of Java made the profile active, or if the
list was missing, had another name or was searched in a relative folder. Maven 3.8.9 does not know
the list at all. With it, the foreign code ran too, and in step 2, `maven-help-plugin` 3.6.0 refused
this version of Maven.

**Impact and severity**

The foreign code gets all rights of the account in which a maintainer of another project makes step
1, probably on their own computer. It can read the GitHub token for packages. An identity token for
PIA is not there. Only projects that use a version from GitHub Packages are concerned, and only
while they write the list.

Medium, because the attacker needs administrator rights in the repository of the plugin, or a stolen
token with them, and has to replace the version before a project writes its list. The documentation
of GitHub only implies that other files can come under the number of a deleted version, and this was
not tried. With the impact that SEC-007 used, the score is 4.0, which is also medium.

**Correction**

`publication-job.md`, "The list of checksums", gets another order:

1. A maintainer of the project that uses the plugin raises the version in the command of the job.
   Then they begin a new file `.mvn/checksums.sha1` with three lines. Two belong to the plugin, for
   its JAR and its POM. They come from the file that is attached to the immutable GitHub Release of
   exactly this version (`ci-and-release.md:375-377`), never from the text of its page, because this
   text can still change. The third line has a wrong checksum, 40 zeros, for the JAR of
   `maven-help-plugin`, which the job does not use.
2. They check that Maven uses the list. With the filter files in place, they call the command of the
   job, but with the goal `help` of `maven-help-plugin` in place of that of the plugin, and add
   `-Daether.artifactResolver.postProcessor.trustedChecksums.failIfMissing=false`. Maven has to stop
   and to name the 40 zeros. Otherwise it ignores the list, and they correct this first.
3. They call the command itself, with the same option and with `-Dpia.skip=true`. Maven compares the
   two files before it runs the plugin, and stops if one of them was replaced. This only holds if
   the command and the two lines name the same version. With this option, Maven says nothing about a
   file without a line.
4. Only after a success, they repeat this call with the same local Maven repository, and with
   `-Daether.artifactResolver.postProcessor.trustedChecksums.record=true` in place of the option of
   step 2. Maven then adds the other lines. The local repository matters: this call would not stop
   at a replaced file, but write it down.
5. They check that the two lines of the plugin are still the same, and that the list has no other
   line for the plugin. A line for a second version shows that step 3 has compared nothing. Then
   they commit the list together with the new version in the command.

- The last paragraph of this section says that "step 1 wrote this extension down"
  (`publication-job.md:161-162`). This is step 1 of the old order, so the text becomes "Maven wrote
  this extension down".
- The line with the zeros stays in the list, so a project can repeat step 2 after each change of the
  settings file. The example contains this line too.
- T329 gets one more build, which begins with only the two lines of the plugin, as in step 3. The
  replaced plugin runs in none of these builds, only in the one without the protection
  (`publication-job.md:417-419`). The check of step 2 has to stop, and to go on if the list has
  another name. The plan names `maven-help-plugin` among the plugins that only the tests need.

#### [MEDIUM] The signing key is stored before anybody has tried who can reach the environment `release`

- **Finding ID**: SEC-026
- **Location**: `specs/003-publish-sbom/tasks.md:656`, `specs/003-publish-sbom/tasks.md:657`, `specs/003-publish-sbom/tasks.md:659`, `specs/003-publish-sbom/tasks.md:712`, `specs/003-publish-sbom/contracts/ci-and-release.md:215-217`, `specs/003-publish-sbom/contracts/ci-and-release.md:518-519`, `specs/003-publish-sbom/plan.md:514-521`
- **Evidence Provenance**: source-reported
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-522: Insufficiently Protected Credentials
- **CVSS Score**: 4.2 (Medium), `CVSS:3.1/AV:N/AC:H/PR:H/UI:R/S:U/C:H/I:N/A:N`
- **ASVS 4.0.3**: V6.4.1, V14.1.5
- **ATT&CK**: T1552.004 (Private Keys), T1553.002 (Code Signing)
- **Security Task**: TASK-SEC-026
- **Status**: New. It completes F-002 of both red team sessions of 003 and the correction of
  SEC-008. They say what has to be checked, but not when

**What the documents say**

- "without the secrets: the environment `release`, the two rules for tags, and immutable releases"
  (`tasks.md:656`)
- "and enters `GPG_PRIVATE_KEY` and `GPG_PASSPHRASE` in the environment `release`" (`tasks.md:657`)
- "(FC-06, FC-27, FC-49, SEC-004a, SEC-008, SEC-013a)" (`tasks.md:659`)
- "T360 needs the MVP, and T361 also US7, because it tries every example on its CI platform"
  (`tasks.md:712`)
- "The job cannot see it, so this stays a check by hand." (`ci-and-release.md:215-217`)
- "A maintainer checks them by hand after the first setup, after a move of the repository and after
  a change of the settings" (`ci-and-release.md:518-519`)

**Why this is not enough**

T358 makes the settings, T359 stores the key, T360 publishes a test version, and only T361 makes the
checks by hand. T361 also waits for US7, because it tries every example, while T359 needs only US2,
and T360 the MVP. The key can therefore lie for a long time in an environment that nobody has tried.

The job `check` compares the settings of the environment, but it runs for the first time in T360,
and a changed workflow on a branch does not contain it. It also cannot see who may bypass a rule.
T311 and T319 read only prepared answers of GitHub.

One decision comes too late as well. In a repository of a personal account, only the owner has one
of the two default roles of a maintainer, so nobody else can authorize the run of T360. The owner of
the project decides about the roles only in T373.

**What was tried**

Nothing was tried on GitHub. Its documentation says that a run uses the workflow file of its own
branch, that an environment without a restriction accepts every branch and tag, that administrators
can bypass its rules by default, and that only somebody who can change a rule sees who may bypass
it.

**Impact and severity**

One setting is wrong, for example the environment accepts every branch. Somebody with the stolen
account of a maintainer starts a changed `release.yml` on a branch, and another maintainer, who
expects the first release, authorizes the run. The changed job then reads the signing key and its
passphrase. Files that somebody signs with this key pass the check of a user. The project has to
revoke the key and tell every user, and can no longer complete the versions that were signed with
it.

Medium, at the lower end, like SEC-008: the attacker needs the account of a maintainer, and a
setting has to be wrong at the same time. The key alone publishes nothing on Maven Central.

**Correction**

- T358 also makes three checks that need no secret, while the environment has none: FC-06 (a changed
  `release.yml` on a branch), FC-27 (the same on a tag) for the first start and again after a
  refusal, and the check for SEC-008 (the bypass lists of the rules for `main` and for tags). An
  administrator and another maintainer make them together and write the results into
  `docs/release.md`. The trial on a tag uses one that is no version, because nobody can delete a tag
  `v*`. T359 begins only when all three have the expected result.
- In a repository of a personal account, T358 also decides which roles count as maintainer, before
  the key is stored. "Open Points" in the plan says the same.
- T361 keeps every other check of the last table of "Tests" about a release or an example. Among
  them are FC-27 after a publication whose result never came back, FC-49, SEC-004a, and the refusal
  of an authorization by the person who has started the run (FR-034). T311 and T319 name T358 as the
  place of the trial.
- The table of the dependencies says that T358 needs T357, because its checks start `release.yml`.
  The index of the failure cases names T358 among the checks by hand.
- `ci-and-release.md`, above the last table of "Tests", says that these checks come before the first
  secret, after the first setup and after a move.

#### [LOW] `dependency-graph.yml` gets its right to write before the rule for `main` exists

- **Finding ID**: SEC-030
- **Location**: `specs/003-publish-sbom/tasks.md:109`, `specs/003-publish-sbom/tasks.md:113`, `specs/003-publish-sbom/tasks.md:740-741`, `specs/003-publish-sbom/research.md:1217-1218`, `specs/003-publish-sbom/contracts/ci-and-release.md:234-235`
- **Evidence Provenance**: source-reported
- **OWASP Category**: A01:2025-Broken Access Control
- **CWE**: CWE-862: Missing Authorization
- **CVSS Score**: 3.1 (Low), `CVSS:3.1/AV:N/AC:H/PR:N/UI:R/S:U/C:N/I:L/A:N`
- **ASVS 4.0.3**: V4.1.3, V1.10.1
- **ATT&CK**: T1195.001 (Compromise Software Dependencies and Development Tools)
- **Security Task**: TASK-SEC-030
- **Status**: New in this form. It continues SEC-009 and SEC-008. Their corrections are in the
  tasks, but they count only from the moment at which the rule for `main` is active

**What the documents say**

- "with one job, two steps and the only right `contents: write` (002, FR-017)" (`tasks.md:109`)
- "An administrator of the repository makes the settings that `docs/maintaining.md` lists"
  (`tasks.md:113`)
- "and a third one `text`, `json` and the shared parts." (`tasks.md:740-741`)
- "because the rules for `main` and for the tags hold against this right too."
  (`research.md:1217-1218`)
- "The summary says if there are older ones that it has not looked at" (`ci-and-release.md:234-235`)

**Why this is not enough**

R27 accepts the right `contents: write` for a foreign action for two reasons: the action runs only
for commits that are already in `main`, and the rules for `main` and for the tags hold against it.
The rules for the tags can wait until T358, because no version exists before, and `check` later
refuses a tag on a commit without an approved pull request. The rule for `main` cannot wait, but
T021 writes this workflow, and T025 makes the rule only after it. The time between them can be long,
for example until there is a second maintainer, whom the rule needs. From the merge of T021 on, each
push to `main` starts the action and a foreign Maven plugin with a token that can write.

`tasks.md:740-741` also lets one person write the shared parts, among them the code for the token,
while the rule does not exist yet. `tasks.md:693-695` puts this code after the checks of 002, so the
two places contradict each other.

What comes to `main` before the rule is not in the summary of a release. The list of commits without
an approval begins after the last commit before the rules, and the summary does not say so. No task
asks a second person to read what came before, although the constitution wants the approval of a
maintainer for every pull request.

**What was tried**

Nothing was tried on GitHub. The public source code of the action shows that Maven inherits the
token of the run. In a small repository, a list that begins after `HISTORY_BEGINS` left out an
earlier direct push without a word.

**Impact and severity**

If the action, the foreign Maven plugin that it starts or one of its libraries is compromised in
this time, it can push a change to `main`. A push with this token starts no workflow, so no check
turns red, and no summary of a release ever names the commit.

Low, because no version exists at this time, the history shows the commit, and T372 reads the
complete code again. T062 does so too, once it gets the two arguments of SEC-042.

**Correction**

- T021 keeps its number, but moves behind T025 and loses its mark `[P]`, because only a task without
  the mark waits for the tasks before it. The order is then: `ci.yml` (T020), the settings (T025),
  `dependency-graph.yml` (T021), the checks by hand (T026).
- T018 says that the test brings its own copy of the right workflow, and that it also checks the
  real file as soon as this exists.
- `tasks.md:740-741` says that `transport`, `identity` and `service`, the code that handles the
  token, are merged only after T025.
- T025 already writes the last commit before the rules into `docs/release.md`. It gets one more
  step: another maintainer reads the files of `main` at this commit, and adds a date and a name to
  this entry.
- The summary of a release says where its list of commits begins (`ci-and-release.md:234-235`), and
  T331 tests this.

#### [LOW] A test version can go out with a half-built story and send an SBOM that a module has skipped

- **Finding ID**: SEC-036
- **Location**: `specs/003-publish-sbom/tasks.md:848-849`, `specs/003-publish-sbom/tasks.md:482`, `specs/003-publish-sbom/tasks.md:714-715`, `specs/003-publish-sbom/tasks.md:271`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-696: Incorrect Behavior Order
- **CVSS Score**: 2.6 (Low), `CVSS:3.1/AV:N/AC:H/PR:L/UI:R/S:U/C:N/I:L/A:N`
- **ASVS 4.0.3**: V1.1.1
- **ATT&CK**: none
- **Security Task**: TASK-SEC-036
- **Status**: New

**What the documents say**

- "version can go to GitHub Packages after any checkpoint from the MVP on." (`tasks.md:848-849`)
- "read `skip` and `skipSnapshots`, and look for unknown names, in every project that Maven knows"
  (`tasks.md:482`)
- "They keep every checkpoint safe" (`tasks.md:714-715`)
- "`position` is `SINGLE` only if the build has one project, its POM names no module and no parent
  POM lies in the same checkout" (`tasks.md:271`)

**Why this is not enough**

A release contains everything that is on `main` when its version is set, not the state of a
checkpoint. `tasks.md:848-849` asks only for a checkpoint and for the scripts and settings of a
release, and says nothing about the state of `main`. With several developers, a part of US5 can be
on `main` at this time. T262 lets the root project select the SBOMs of modules by a pattern, but
only T263 reads the skip option of a module in which the goal does not run, and only T264 compares
the addresses. Between these tasks, all checks are green. No text asks for a complete security
review of a story that has begun either: T303 reviews Phases 7 to 9 only at their end, and before a
merge, only the parts that `plan.md` lists need a review.

The first temporary restriction has a gap too. Until T261, T123 lets only a single project select
SBOMs, but it does not look at the `pom.xml` files in the folders above, as R4 asks for the finished
plugin. A module whose parent POM comes from a repository therefore counts as a single project if it
is started alone. No test covers what T123 refuses only for now.

**What was tried**

- With `<inherited>false</inherited>` in the root project, a goal ran only there in a complete build
  (Maven 3.9.16 with Java 21). The skip option of a module counts then only if the plugin looks for
  it.
- A module whose parent POM came from a repository was started in its folder and with `-pl`. With
  Maven 3.9.0, 3.9.16 and 3.10.3, it met all three conditions of T123: one project in the build, no
  module, and no file of a parent POM.

**Impact and severity**

Two maintainers release a test version between T262 and T263, and a project with several modules
tries it. The SBOM of a module that has set the skip option is sent and stored in PIA, and the
plugin cannot take it back. In the other case, a module that is started alone publishes an SBOM that
the finished plugin refuses.

Low, because only test versions are concerned, both cases need a special layout of the project, and
PIA stores only the SBOMs of registered products.

**Correction**

- `tasks.md:848-849` gets two more conditions. When the version is set, each of US5, US6 and US7 is
  either complete on `main` or not begun, and every change there has had its security review.
- T123: `position` is `SINGLE` only if Maven knows no other project at all, also none that this
  build leaves out, and if no `pom.xml` in the folders above names this one as a module. The two
  other conditions stay: its POM names no module, and no parent POM lies in the same checkout.
- T093 also tests what T123 refuses for now: a project that is not `SINGLE`, a pattern, and an
  inherited name or version. T261, T262 and T298, which each end one of these restrictions, remove
  its case there. `tasks.md:714-719` then names all three rules, and T261 names the one that it
  ends.

#### [INFORMATIONAL] The overview shows the audience one phase before a token in its place is refused

- **Finding ID**: SEC-048
- **Location**: `specs/003-publish-sbom/tasks.md:237`, `specs/003-publish-sbom/tasks.md:270`, `specs/003-publish-sbom/tasks.md:273`, `specs/003-publish-sbom/tasks.md:281-283`, `specs/003-publish-sbom/tasks.md:353`, `specs/003-publish-sbom/research.md:899`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A09:2025-Security Logging and Alerting Failures
- **CWE**: CWE-532: Insertion of Sensitive Information into Log File
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V7.1.1
- **ATT&CK**: none
- **Security Task**: TASK-SEC-048
- **Status**: New. It is related to SEC-018, because T145 is the first part of its case SEC-018a

**Why this is not enough**

R22 refuses a token in the option `audience`, because the overview prints this option. The overview
is the text that the plugin writes into the log before the first token, with the address, the
audience and the SBOMs. The task list builds the overview in Phase 4 (T125), but this refusal and
its test only in Phase 5 (T175, T145). T092 and T122, which build the rules of the connection in
Phase 4, do not name it. The checkpoint of Phase 4 says: "Everything that is wrong at home is found
before a token is obtained." (`tasks.md:281-283`) For this mistake, it is not true.

**Impact and severity**

Whoever tries the state between the two phases with a real token, and puts it into `PIA_AUDIENCE` by
mistake, prints the token into the log.

Informational, because nobody else can use the plugin before the first test version after Phase 6,
and no task before that runs the plugin with a real token.

**Correction**

- T092 also tests a token in `audience`, and T122 refuses it with the rule of T052 and without
  showing the value.
- T175 keeps only the part about `tokenSource`.

### Unverifiable Acceptance Criteria

#### [LOW] The check that the old repository has lost its signing key can be ticked before the move

- **Finding ID**: SEC-040
- **Location**: `specs/003-publish-sbom/tasks.md:659`, `specs/003-publish-sbom/tasks.md:684`, `specs/003-publish-sbom/tasks.md:866-868`, `specs/003-publish-sbom/contracts/ci-and-release.md:530`, `specs/003-publish-sbom/spec.md:336-338`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A02:2025-Security Misconfiguration
- **CWE**: CWE-459: Incomplete Cleanup
- **CVSS Score**: 2.0 (Low), `CVSS:3.1/AV:N/AC:H/PR:H/UI:R/S:U/C:N/I:L/A:N`
- **ASVS 4.0.3**: V1.6.1, V6.4.1
- **ATT&CK**: T1553.002 (Code Signing)
- **Security Task**: TASK-SEC-040
- **Status**: New in this form. It continues SEC-013. Its rule is in the contract, in T309 and in
  T355, but the check stands at the wrong place

**What the documents say**

- "that concerns a release, a move of the repository or an example on its CI platform"
  (`tasks.md:659`)
- "a maintainer repeats the checks of T361 that have ended at the download" (`tasks.md:684`)
- "FC-06, FC-27, FC-49, SEC-004a and SEC-013a are also checked by hand in T186 or T361."
  (`tasks.md:866-868`)
- "After a move: the old repository has no environment `release` any more" (`ci-and-release.md:530`)
- "the current repository is temporary and has no access to the namespace yet."
  (`003/spec.md:336-338`)

**Why this is not enough**

T361 comes before the project even asks for access to the namespace (T362). If the project has not
moved by then, there is no old repository, so the check for SEC-013a passes, and the task is ticked.
No text says when the project moves. It only has to happen before T374, because no release for Maven
Central can go out from the present repository. T374 repeats only the checks that have ended at the
download, and no later task names the move.

**Impact and severity**

The project moves to another repository. Nobody deletes the environment `release` of the old one,
because its check is already ticked. Later, somebody with the stolen account of an administrator of
the old repository switches the protection off and signs foreign files with the key that users
trust. If the token of Maven Central was stored there before the move, this person can also release
a foreign version.

Low, like SEC-013, because `docs/release.md` describes the deletion, the key can be revoked, and
only administrators of the old repository can change its environment.

**Correction**

- T374 begins with the move, if there was one. The maintainers go through the steps in
  `docs/release.md`, repeat the checks by hand in the new repository, those of T358 before the first
  secret is entered there, and confirm that the old one, if it still exists, has no environment
  `release` any more.
- T361 no longer names a move or SEC-013a. T309 and the index of the failure cases name T374.
- The steps for a move (`ci-and-release.md:500-503`) say that the secrets come last, after the
  checks that need none.

#### [INFORMATIONAL] The security review of a phase can end without reading a file, and two rules around it have gaps

- **Finding ID**: SEC-042
- **Location**: `specs/003-publish-sbom/tasks.md:165`, `specs/003-publish-sbom/tasks.md:732-734`, `specs/003-publish-sbom/plan.md:107-108`, `specs/003-publish-sbom/plan.md:354`, `specs/003-publish-sbom/contracts/ci-and-release.md:110`, `specs/003-publish-sbom/contracts/ci-and-release.md:115`, `.specify/memory/constitution.md:294-295`
- **Evidence Provenance**: tested
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: none fits
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V1.1.1, V1.1.7
- **ATT&CK**: none
- **Security Task**: TASK-SEC-042
- **Status**: New. It continues SEC-017, whose correction completed the list, and SEC-018, whose
  correction gave an order for a weakness that others report

**Why this is not enough**

- **What a review compares.** T062, T091, T131, T187, T221, T303 and T357 ask
  `/speckit-security-review-branch` for the changes of whole phases. Without an argument, this
  command compares the current commit with `main`. All changes of a phase are on `main` by then, so
  the comparison is empty. The report has no findings, and the task gets its tick, although no file
  was read.
- **Which change needs a review before its merge.** The list "Security review of a change" in
  `plan.md` leaves out four classes: `Publication` obtains and forgets the token (T126),
  `EndOfBuild` hands over the environment variables (T127), `MavenProxy` gets the password of the
  proxy (T215), and `PublicationFailure` is the error that Maven prints (T086). The constitution
  asks for a review of every change that affects credentials.
- **When a report becomes public.** If a review finds a weakness in a version that others can
  already download, the report in the public repository can describe it before the corrected version
  exists. The contract has an order only for a weakness that others report.

**What was tried**

The Git command that the review uses, on a test repository with Git 2.43.0. Three pull requests of
one phase were merged, once with merge commits and once as squash commits, with the same results.
The exit code was always 0:

| Where | Arguments | Files in the comparison |
| --- | --- | --- |
| Branch of the last pull request | None | 1 of 3 |
| `main` after the merge | None, or only `main` | 0 of 3 |
| `main` after the merge | `main`, then the last commit before the phase | 3 of 3 |
| `main` after the merge | The same two in the wrong order | 0 of 3 |

**Impact and severity**

A review is on record that never took place. A mistake that it would have found can stay until T372,
and test versions can go out before.

Informational, like SEC-017 and SEC-018, because a pull request that touches a listed part has its
own review before the merge, every pull request needs an approval, and T372 reviews the complete
code before the first release on Maven Central.

**Correction**

- `tasks.md:732-734`: for changes that are already on `main`, the command gets two arguments, first
  `main` and then the last commit before these changes. The report names both by their full SHA. A
  task for a review is done when its reports together cover every change of its phases.
- `plan.md`: the four classes get an entry in this list. Line 354 names the steps of the
  implementation that need a security review. It also names steps 5 and 6 then, because T263, T264
  and T273 change `EndOfBuild` and `Publication`.
- `ci-and-release.md:115`: for a weakness that the project finds itself in a published version, an
  administrator writes a draft advisory, which is private. The report of the review names it only
  when the corrected version is available, and `tasks.md:732-734` points to this rule. The
  correction itself still gives a hint, because its pull request is public.

#### [INFORMATIONAL] Three checks by hand do not show whether a protection or an example works

- **Finding ID**: SEC-043
- **Location**: `specs/003-publish-sbom/tasks.md:364`, `specs/003-publish-sbom/tasks.md:659`, `specs/003-publish-sbom/contracts/ci-and-release.md:532-533`, `specs/003-publish-sbom/contracts/publication-job.md:270-271`, `specs/003-publish-sbom/contracts/publication-job.md:387`, `specs/003-publish-sbom/contracts/publication-job.md:417-419`, `.specify/memory/constitution.md:190-191`
- **Evidence Provenance**: source-reported
- **OWASP Category**: A02:2025-Security Misconfiguration
- **CWE**: none fits
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V14.1.5
- **ATT&CK**: none
- **Security Task**: TASK-SEC-043
- **Status**: New. It continues SEC-002 and SEC-004. Their protections are unchanged

**Why this is not enough**

- **GitLab.** T186 expects that some variables are missing in the publication job. They are also
  missing if GitLab has refused their upload. For the samples, the contract asks for a run without
  the protection. For this trial it does not, although R24 will rely on its result.
- **Jenkins.** Nothing shows whether the option against links in a stash is in effect. The
  publication works in the same way without it, and Jenkins gives no warning. A value that is set on
  the controller does not reach the agents. For the group filter and for the list of checksums, the
  page asks for such a test (`publication-job.md:380` and `:383`).
- **Examples on their platforms.** `ci-and-release.md:532` asks to run each example on its platform.
  It names no expected result for one that really runs, and does not repeat that no test publishes
  to a PIA installation in production. A maintainer cannot tell a right failure from a wrong one.

**What was tried**

Nothing was tried on a real GitLab or Jenkins. In the source code of Jenkins, the agent reads the
option in its own process. The controller hands on only the names that Jenkins has registered for
this, and this one is not among them.

**Impact and severity**

A record says more than the check has shown. On Jenkins, the protection of SEC-002 is missing
without a sign if an administrator sets the option in the wrong place.

Informational, because the rules for these protections are right, and a project that follows them is
protected.

**Correction**

- T186 and `ci-and-release.md:533`: one more run leaves out `artifacts: false`, and the variables
  have to arrive there.
- `publication-job.md:387` and `ci-and-release.md:532`: the page "System Information" of this agent
  shows `hudson.FilePath.ALLOW_UNTAR_SYMLINK_RESOLUTION` with the value `false`. The last paragraph
  of `publication-job.md` names this check too.
- Below the last table of "Tests" in `ci-and-release.md`: no check sends the SBOM of a sample to a
  PIA installation in production. A sample keeps the invented address of the examples, and the
  expected result is "not published". With the test installation of `docs/end-to-end-test.md`, it is
  "accepted".

#### [INFORMATIONAL] Three tests of the connection can pass although the protection is missing

- **Finding ID**: SEC-044
- **Location**: `specs/003-publish-sbom/tasks.md:74`, `specs/003-publish-sbom/tasks.md:125-126`, `specs/003-publish-sbom/plan.md:135-142`, `specs/003-publish-sbom/research.md:1115-1125`
- **Evidence Provenance**: tested
- **OWASP Category**: A07:2025-Authentication Failures
- **CWE**: CWE-297: Improper Validation of Certificate with Host Mismatch
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V9.2.1
- **ATT&CK**: T1557 (Adversary-in-the-Middle)
- **Security Task**: TASK-SEC-044
- **Status**: New. It continues SEC-016, whose correction added T031 and T032

**Why this is not enough**

- **T031, the name of the host.** If the test only replaces the default TLS context, as T032 does,
  the plugin does not know the authority of the test. It refuses the connection for this reason, and
  the test passes without the check of the name.
- **T032, the TLS context of the plugin.** If the server of this test also has a wrong name, the
  check of the name can refuse the connection. The test then passes although the plugin has no
  context of its own.
- **T005, the borders of the packages.** The test compares the packages of the plugin, of Maven and
  of Jackson, because the table "Units" names a limit only for these. It does not notice a class in
  `identity` that opens a connection itself, without the protections of `transport`. Several texts
  ask for one client for PIA and the token service, such as R12 and T053. None says that only
  `transport` may open a connection.

**What was tried**

- A client in place of the plugin, an authority of our own and a small proxy gave the same results
  with Java 17, 21 and 25. With the authority only in the default TLS context, T031 passed with and
  without the check of the name. With the authority there and in `javax.net.ssl.trustStore`, it was
  right, also if the process had used the HTTP client before. T032 passed without the protection if
  the name was wrong and the replaced context used an `X509TrustManager`. With an
  `X509ExtendedTrustManager`, or with the right name, it failed, as it has to.
- A test after the words of T005 passed for a class in `identity` with an `HttpClient` of its own,
  for one with `URL.openConnection()`, and for one in `publish` with a `SocketChannel`.
  `jdeps -verbose:class` shows all three. A list of packages is not enough: the second one then
  looks like right code with `URI`, and a rule against all of `java.net.http` refuses the body of an
  upload in `service`.

**Impact and severity**

A later change can remove one of these protections, and every test still passes.

Informational, like SEC-016, because T040 builds both protections, and all tasks use `transport`.
Harm needs a later mistake that its security review overlooks, and for the first two tests also a
special property of the Java process or a replaced TLS context.

**Correction**

- T031: the test names its authority in the default TLS context and in `javax.net.ssl.trustStore`,
  and restores both at the end. The plugin first has to reach the right server, `pia.example.org`,
  through the proxy of T013 and with the same certificate, so that only the name can be the reason
  for the refusal.
- T032: the server has the right name, and only its authority is unknown.
- T005 and `plan.md:139-142`: only `transport` opens a connection. The test reads the classes in
  `target/classes` and also compares the classes of the JDK that they use. In every other package,
  it refuses `java.net.http.HttpClient`, `javax.net` and the classes of `java.net` and
  `java.nio.channels` that open a connection. The rest of `java.net.http` stays allowed, because
  `service` describes the body of an upload with `HttpRequest.BodyPublisher` (T061, R8). "Adding a
  token interface" in the plan says that the new class sends its request with `transport`.

#### [INFORMATIONAL] The definition of "By hand" gives a wrong reason and does not say that such a task stays open

- **Finding ID**: SEC-047
- **Location**: `specs/003-publish-sbom/tasks.md:40-41`, `specs/003-publish-sbom/tasks.md:656-657`, `specs/003-publish-sbom/tasks.md:660`
- **Evidence Provenance**: source-reported
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: none fits
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V6.4.1
- **ATT&CK**: none
- **Security Task**: TASK-SEC-047
- **Status**: New. It is related to SEC-012, whose correction relies on a signing key without a
  second copy

**Why this is not enough**

The definition says that such a task "needs rights that no code and no assistant has"
(`tasks.md:40-41`). On a computer with the stored login of an administrator, an assistant has them:
`gh secret set --env` enters a secret into an environment. The command that carries out the list,
`/speckit-implement`, asks to complete each phase and knows no task for a person. An assistant that
compares the reason with its own rights can conclude that it may create the signing key (T359) or
enter the token (T362).

**What was tried**

Only the help of `gh` 2.45.0 was read, without a login. No assistant was started with the task list.

**Impact and severity**

The signing key passes through the session of an assistant, or `docs/release.md` names a result that
nobody has checked.

Informational, because the first sentence of the definition already says that a person does the
task, and an administrator has to start the assistant on such a computer.

**Correction**

The definition becomes: "**By hand**: A person does this task on GitHub, GitLab, Jenkins or Maven
Central, or makes a decision. The text says who does it. An assistant never does it, even if a login
on the computer gives it the rights. It leaves the task open and says who has to do it."

### Verified Vulnerabilities

None. There is no code yet, so no vulnerability can be verified. "Tested" shows how Maven, the JDK
or a tool behaves with the rules of the task list and its contracts.

## Status of Earlier Findings

Every earlier finding was compared with the current tasks again. "Covered" means that tasks build
and test its correction, not that code exists. Of the 43 findings, 31 are covered and 12 only in
part.

The eight lessons in `.specify/extensions/security-review/docs/memory/lessons.md` were compared too.
The tasks follow all of them, with two exceptions. The lesson about the exit code of GnuPG is
missing in the text for the users (SEC-046). Two of the tests that have to fail without their
protection can pass without it (SEC-044).

| Earlier finding | Status today | Built by | Tested by |
| --- | --- | --- | --- |
| SEC-001: the documented jobs could take the plugin from any repository that a POM names | Covered. No task asks for the text about the command that prints the filter file, see SEC-046 | T178 to T182, T184, T301, T302 | T152, T161, T171, T172, T294 to T296 |
| SEC-002: on GitLab, Maven could load a `.mvn` folder of the build job | Covered. On Jenkins, nothing shows whether the protection is in effect, see SEC-043 | T178 to T182 | T164, T169, T170, T173 |
| SEC-003: on GitLab, the publication job took over the global settings of the pipeline | Covered | T179 to T182 | T148, T152, T153 |
| SEC-004: on GitLab, the build job could set variables of the publication job | Covered. The trial on GitLab has no control run, see SEC-043 | T180 | T152, T154, T165, by hand T186 and T361 |
| SEC-005: `verify` accepted a POM that sends the token of Maven Central away | Covered. Other kinds of a wrong POM have no test, see SEC-029 | T002, T344, T345, T353, T354 | T308, T326, T327 |
| SEC-006: the password of a proxy was sent in readable form | Partly covered: one of its rules has no test, see SEC-032 | T013, T213 to T216, T219 | T008, T188, T189, T207 to T209 |
| SEC-007: GitHub Packages was neither limited to the plugin nor compared | Partly covered: the plugin runs before its checksum is compared, see SEC-024 | T352, T356 | T328, T329, T343, by hand T360 and T361 |
| SEC-008: a release did not check the rule for `main` or the commits below the tag | Partly covered: see SEC-026, SEC-027, SEC-030 and SEC-029 | T025, T348, T352, T355, T358 | T330 to T332, by hand T361 |
| SEC-009: `dependency-graph.yml` runs Maven next to a right to write | Partly covered: the workflow comes before the rule that protects it, see SEC-030 | T020, T021, T024 | T018, T019 |
| SEC-010: the token file stayed on an unknown platform after a failure | Covered | T182 | T166 |
| SEC-011: the own name of a project was ignored if a plugin replaces its POM | Covered. A similar case is new, see SEC-033 | T085, T261, T297 | T063, T223, T254 to T258, T287 to T289 |
| SEC-012: no rule for a stolen key or token, or for signatures of a revoked key | Partly covered: see SEC-039 and SEC-046 | T347, T348, T350 to T352, T355, T359 | T309, T333, T334 |
| SEC-013: after a move, the signing key stayed in the old repository | Partly covered: the check can come before the move, see SEC-040 | T355 | T309, by hand T361 |
| SEC-014: the accepted risks name no person and no date | Covered. T373 collects the missing people and dates. Until then, the risks stay active | T355, T373 | T309 |
| SEC-015: errors that nobody has foreseen | Covered. A similar case is new, see SEC-031 | T040, T087, T088, T125, T216, T217 | T035, T080, T116, T117, T188, T210 |
| SEC-016: three protections of the connection had no test | Partly covered: two of the tests can pass without the protection, see SEC-044 | T014, T038, T040 | T031 to T033 |
| SEC-017: the list of changes that need a security review was incomplete | Partly covered: four classes are missing in the list, see SEC-042 | T024 | none, it is a rule for the work |
| SEC-018: an exposed token and a reported weakness | Covered. Two related gaps are new, see SEC-042 and SEC-048 | T023 to T025, T175, T216, T218, T373 | T094, T145, T188, T211 |
| SEC-019: the second build could hide a changed release | Covered | T346 | T335 |
| SEC-020: four facts were missing next to the documented jobs | Covered. More texts are missing, see SEC-046 | T179 to T184 | T161 to T163, T167 |
| SEC-021: origin of the version and order of the runs | Covered | T178 to T181 | T152, T160, T174 |
| SEC-022: three facts that decide about a publication were missing in the log | Covered | T085, T089, T123, T125, T263 | T073, T094, T118 to T120, T161, T259 |
| SEC-023: the advice for a refused certificate | Covered | T013, T176, T216 | T008, T132, T188, T212 |
| 001, F-001: build code reaches the token through what the job takes over | Partly covered: a mounted home folder is not excluded, see SEC-025 | T178 to T182 | T147 to T150, T164, T170 |
| 001, F-002: extensions run in the publication job | Covered. The rest is accepted risk AR-001 of 001 | T178, T184 | T151, T155, T162, T163, T169 |
| 001, F-003: a token for one installation is valid at another one | Covered | T054, T177, T183, T216 | T049, T114, T115, T156, T205, T206 |
| 001, F-004: every job of a Jenkins instance gets the token | Covered. The rest is accepted risk AR-002 of 001 | T181 | T157 to T159 |
| 001, F-005: unreviewed branches can publish | Covered | T176, T179 to T182 | T132, T137, T152, T161, by hand T361 |
| 003, first session, F-001: SBOM under the wrong version | Covered | T123 | T100, T108 to T111, T251 |
| 003, first session, F-002: release of a commit that nobody approved | Partly covered: an approval for another branch counts too, see SEC-027 | T348 to T350, T353, T358 | T310 to T314, T320, T342, by hand T361 |
| 003, first session, F-003: an unreadable skip or dry-run option counts as "no" | Covered | T085 | T063, T071, T075 to T078, T246 |
| 003, first session, F-004: SBOM of a module stored as the whole product | Covered | T262, T298 | T224, T248 to T251, T280, T285 |
| 003, first session, F-005: build dependencies reach the signing key | Partly covered: some kinds of a wrong POM have no test, see SEC-029 | T345, T346, T350, T353 | T305, T308, T314 to T317, T326, T327 |
| 003, second session, F-001: compromised files and caches in the next job | Covered | T178 to T182, T350, T353 | T164, T170, T284, T306, T307, T317, T318 |
| 003, second session, F-002: a commit brings its own release workflow | Partly covered: the checks by hand come after the key, see SEC-026 | T353, T358 | T311, T319, T320, by hand T361 |
| 003, second session, F-003: an SBOM is published although the job said no | Covered. Related cases are new, see SEC-038 and SEC-033 | T085, T300 | T072, T079, T247, T272, T286 |
| 003, second session, F-004: the same name in two repositories | Covered. The rest is accepted risk AR-001 of 003 | T130, T265, T267, T275 | T201, T252 to T254 |
| 003, second session, F-005: GitHub Packages as an additional source | Covered. For the first list of checksums, see SEC-024 | T356, T359 | T328, T329, T343 |
| 003, second session, F-006: a later upload replaces the SBOM of a release | Covered. The rest is accepted risk AR-001 of 003 | T216, T220 | T201 to T203, T252 |
| 003, second session, F-007: a wrong latest mark cannot be corrected | Covered | T125, T129, T216 | T112, T113, T204 |
| 003, second session, F-008: SBOM of an abandoned staging | Covered | T302 | T290 to T293, T295, T296 |
| 003, second session, F-009: a failed upload to GitHub Packages cannot be repeated | Covered | T349 to T352 | T321 to T325, by hand T361 |
| 003, second session, F-010: nothing shows what PIA has received | Covered | T125, T126, T216 | T094, T191, T193, T198, T203 |

### Accepted Risks

The owner of the project has accepted these risks. This report counts a risk as active until its
entry names four things: the responsible person, the reason, the date of the next review and the
event that ends it. Every entry names the reason and the event by now. The person and the date are
still missing, and T373 asks the owner for them. The risks are not part of the numbers above. None
of them is higher than medium, so the overall risk stays the same.

| Risk | Where | Score of the risk | What is missing |
| --- | --- | --- | --- |
| AR-002 of 001: every job of a Jenkins instance can publish for the project | `specs/001-secure-token-handling/spec.md:326-330` | Medium 6.4, `CVSS:3.1/AV:N/AC:L/PR:L/UI:N/S:C/C:L/I:L/A:N` | Responsible person, date of the next review |
| AR-001 of 001: extensions, and libraries that a POM adds to the plugin, can take the token | `specs/001-secure-token-handling/spec.md:314-325` | Medium 5.4, `CVSS:3.1/AV:N/AC:H/PR:N/UI:N/S:C/C:L/I:L/A:N` | Responsible person, date of the next review |
| AR-001 of 003: two repositories with the same product name replace each other's SBOM | `specs/003-publish-sbom/spec.md:943-951` | Low 3.5, `CVSS:3.1/AV:N/AC:H/PR:L/UI:N/S:C/C:N/I:L/A:N` | Responsible person, date of the next review |
| No red team for 002 (`[red-team-skipped]`) | `specs/003-publish-sbom/plan.md:96-102` | None, a decision about the process | Responsible person, date of the next review |

## Confirmed Secure Patterns

These parts of the task list are sound. The last column names the findings that concern the pattern
itself. Other findings still change some words of a task in the evidence, for example SEC-031 in
T086 and SEC-039 in T362.

| Pattern | Evidence | Open finding |
| --- | --- | --- |
| The plugin fails closed while it is being built. Until T126, every publication without a problem ends with a failure, and until T175 also one with the option `tokenSource` | `specs/003-publish-sbom/tasks.md:213`, `specs/003-publish-sbom/tasks.md:275` | SEC-036 |
| The story that prevents a publication by accident comes before the first code that can publish. The MVP also contains the messages about unknown results | `specs/003-publish-sbom/tasks.md:22-24`, `specs/003-publish-sbom/tasks.md:174-177`, `specs/003-publish-sbom/tasks.md:832-840` | None |
| Tests stand before the code of their phase and have to fail first. One that passes at once needs a wrong version or a run without the protection | `specs/003-publish-sbom/tasks.md:723-724`, `specs/003-publish-sbom/tasks.md:318-319`, `specs/003-publish-sbom/tasks.md:589-591` | SEC-044 |
| The search for tokens exists before the first code that handles a token, and every sample build calls it, as a rule with `-X` | `specs/003-publish-sbom/tasks.md:57-59`, `specs/003-publish-sbom/tasks.md:94`, `specs/003-publish-sbom/tasks.md:97-100` | SEC-032, SEC-034, SEC-045 |
| Only `TokenCheck` can create a token object, and the client for PIA accepts no other type. A value that has not passed the check cannot be sent | `specs/003-publish-sbom/tasks.md:151`, `specs/003-publish-sbom/tasks.md:160` | None |
| An SBOM is sent at most once in a call. Unit tests and samples cover a cut connection, a late answer and a server that cannot be reached | `specs/003-publish-sbom/tasks.md:127`, `specs/003-publish-sbom/tasks.md:386`, `specs/003-publish-sbom/tasks.md:388` | SEC-032 |
| No redirect is followed, for PIA or for the token service, and `polling_url` is never called | `specs/003-publish-sbom/tasks.md:129`, `specs/003-publish-sbom/tasks.md:134`, `specs/003-publish-sbom/tasks.md:158`, `specs/003-publish-sbom/tasks.md:312`, `specs/003-publish-sbom/tasks.md:390` | None |
| Only HTTPS is allowed, except for a loopback address after an explicit decision. Negative tests exist for both services | `specs/003-publish-sbom/tasks.md:128`, `specs/003-publish-sbom/tasks.md:309`, `specs/003-publish-sbom/tasks.md:407` | SEC-044 |
| Errors that nobody has foreseen are tested with an invented token in their text, in the goal, at the end of the build and during an upload | `specs/003-publish-sbom/tasks.md:204`, `specs/003-publish-sbom/tasks.md:261-262`, `specs/003-publish-sbom/tasks.md:405` | SEC-031 |
| The final rules for several modules and for inherited names have their tests before the temporary restrictions go away | `specs/003-publish-sbom/tasks.md:438-475`, `specs/003-publish-sbom/tasks.md:480-481`, `specs/003-publish-sbom/tasks.md:564`, `specs/003-publish-sbom/tasks.md:714-719` | SEC-036 |
| At most one publication for each build, also with parallel modules, two class loaders and a foreign listener. With two versions of the plugin in one build, nothing is published, and the build fails | `specs/003-publish-sbom/tasks.md:188`, `specs/003-publish-sbom/tasks.md:447`, `specs/003-publish-sbom/tasks.md:454-456` | None |
| The rules J1 to J12 for the documented jobs are tested on the example files themselves, and each rule has to refuse a wrong version of the example | `specs/003-publish-sbom/tasks.md:318-319`, `specs/003-publish-sbom/tasks.md:321-327`, `specs/003-publish-sbom/tasks.md:339`, `specs/003-publish-sbom/tasks.md:556` | SEC-025, SEC-046 |
| The rules for workflow files are written before the workflows. The POM contains only what a release accepts from the first commit on | `specs/003-publish-sbom/tasks.md:71`, `specs/003-publish-sbom/tasks.md:105-109` | SEC-028, SEC-030, SEC-035 |
| The settings for releases come first and without secrets, and the token of Maven Central comes after the checks by hand | `specs/003-publish-sbom/tasks.md:656`, `specs/003-publish-sbom/tasks.md:659-660` | SEC-026 |
| The scripts of a release and `KEYS` come from `main`, never from the tagged commit. The job with the credentials checks the settings, the tag, the authorization, the decision and the files once more | `specs/003-publish-sbom/contracts/ci-and-release.md:183-191`, `specs/003-publish-sbom/contracts/ci-and-release.md:301-308`, `specs/003-publish-sbom/tasks.md:639-641` | SEC-027 |
| Each phase or group of phases ends with a security review. A pull request that touches a listed part needs its review before the merge, and the complete code is reviewed before the first version on Maven Central | `specs/003-publish-sbom/tasks.md:165`, `specs/003-publish-sbom/tasks.md:218`, `specs/003-publish-sbom/tasks.md:279`, `specs/003-publish-sbom/tasks.md:365`, `specs/003-publish-sbom/tasks.md:419`, `specs/003-publish-sbom/tasks.md:569`, `specs/003-publish-sbom/tasks.md:649`, `specs/003-publish-sbom/tasks.md:682`, `specs/003-publish-sbom/tasks.md:732-734` | SEC-042 |
| The mock listens only on `127.0.0.1`. Its tokens are throwaway values, and its certificates are created when the tests run, so no key gets into the public repository | `specs/003-publish-sbom/tasks.md:96`, `specs/003-publish-sbom/tasks.md:98` | None |
| The parallel marks are consistent. A script compared the 264 marked tasks in their 32 groups: no two tasks of a group name the same file | `specs/003-publish-sbom/tasks.md:738-739` | None |

## What Was Checked

| Question of the review | Answer |
| --- | --- |
| Do tasks exist for authentication, authorization, validation, logging, secrets and hardening? | Yes, for each of them, with tests (see the table of protections above). Single rules have a gap, see the 15 findings of the group "Missing coverage" |
| Do the secure foundations come first? | Mostly. The options that prevent a publication, the end of the build and the checks of the input exist before the first code that can publish. At the wrong place: SEC-024, SEC-026, SEC-030 |
| Are tests written before risky code? | Yes. In each phase with a user story, the tests stand before the code and have to fail first |
| Do dependencies hide security work in later phases? | In three places: SEC-026, SEC-036, SEC-048 |
| Do parallel tasks bypass a protection? | A script found no two of the 264 marked tasks in one group that name the same file. One sentence lets the code for the token begin before the rule for `main` is active (SEC-030) |
| Are there negative tests, abuse cases and hardening checks? | Yes. Each of the 112 failure cases has at least one task. Most corrections add a case or a wrong version to an existing test, above all SEC-027, SEC-028, SEC-029, SEC-032 |
| Do sensitive features have security checkpoints? | Yes: eight reviews, and one before the merge of every pull request that touches a listed part. The words of both need a correction (SEC-042) |
| Does the task list keep the intent of the plan and of the memory? | Yes, except for two lessons: one is missing in the text for the users (SEC-046), and two tests can pass without their protection (SEC-044) |
| Was the historical status checked again? | Yes, for all 43 earlier findings, the eight lessons and the four accepted risks |

## Integrations

The review command can use two optional tools. Neither is installed in this project.

- **Architecture Guard**: not installed. Its review of the tasks was skipped.
- **flash-mem**: not installed. The documents and the security memory were read directly.

## Next Steps

1. Correct six documents before `/speckit-implement`: `tasks.md`, `plan.md`, `research.md`,
   `maven-goal.md`, `publication-job.md` and `ci-and-release.md`. Begin with the medium findings.
2. The owner names the person and the date for each accepted risk, and the person who answers
   reports of a weakness (T373).
3. The owner decides which roles count as maintainer, at the latest in T358 if the repository then
   belongs to a personal account (SEC-026).
4. No finding is critical or high, so `/speckit-security-review-followup` is not needed.

After this review, still on 2026-12-30, the owner agreed to all corrections and decided points 2 and
3. The documents contain both. The rest of this report describes them as they were before.
