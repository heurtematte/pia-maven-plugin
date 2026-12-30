---
document_type: security-review
review_type: plan
assessment_date: 2026-12-29
codebase_analyzed: pia-maven-plugin (plan of specs/003-publish-sbom at commit f0cf05d)
total_files_analyzed: 17
total_findings: 23
overall_risk: MEDIUM
critical_count: 0
high_count: 0
medium_count: 9
low_count: 4
informational_count: 10
owasp_categories: [A02, A03, A04, A06, A07, A08, A09, A10]
cwe_ids: [CWE-184, CWE-223, CWE-236, CWE-248, CWE-297, CWE-299, CWE-319, CWE-347, CWE-454, CWE-459, CWE-494, CWE-653, CWE-654, CWE-807, CWE-820, CWE-829, CWE-1025, CWE-1357, CWE-1395]
asvs_requirements: [V1.1.2, V1.1.7, V1.6.1, V1.10.1, V1.14.1, V1.14.3, V4.1.3, V6.4.1, V7.4.1, V7.4.2, V7.4.3, V8.1.2, V9.2.1, V9.2.2, V9.2.3, V10.3.2, V11.1.5, V11.1.6, V14.1.1, V14.1.5, V14.2.1, V14.2.4]
mitre_techniques: [T1040, T1195.001, T1195.002, T1528, T1550.001, T1552, T1552.001, T1552.004, T1553.002, T1557, T1677]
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
  asvs_requirements: "ASVS v4.0 requirements mapped to findings."
  mitre_techniques: "MITRE ATT&CK techniques applicable to findings."
  finding_id: "Unique finding identifier (SEC-NNN) for cross-referencing and task linkage."
  location: "Artifact or code path and line number supporting the finding (path/to/artifact:line)."
  owasp_category: "OWASP Top 10 2025 category for this finding (AXX:2025-Name)."
  cwe: "Common Weakness Enumeration identifier with short name (CWE-NNN: Name)."
  cvss_score: "CVSS v3.1 base score (0.0-10.0). 9.0+=Critical, 7.0-8.9=High, 4.0-6.9=Medium, 0.1-3.9=Low."
  security_task: "Security task ID for backlog tracking and remediation follow-up (TASK-SEC-NNN). Supports legacy spec_kit_task as alias."
---

# Security Review of the Plan: Publishing SBOMs to PIA

- **Plan**: `specs/003-publish-sbom/plan.md`, state of commit `f0cf05d`
- **Specifications**: 001 (token), 002 (checks and updates), 003 (publication)
- **Contract of PIA**: commit `bf859c0` of the public repository
- **Readers**: maintainers of the plugin, before `/speckit-tasks`
- **Reference lists**: OWASP Top 10 2025, CWE 5.1, ASVS 4.0.3, and the ATT&CK Enterprise list as
  downloaded on 2026-12-29. Every identifier in this report was looked up in them, and every score
  was calculated

## Executive Summary

| Severity | Findings |
| --- | --- |
| Critical | 0 |
| High | 0 |
| Medium | 9 |
| Low | 4 |
| Informational | 10 |

The review found nothing critical or high. The architecture can stay as it is. The corrections
change rules, examples, workflows, tests and some details of the plugin, but not the division into
packages and jobs. Correct the plan and its contracts before `/speckit-tasks`, the medium findings
first, because the tasks are written from them.

The review found no way in which the planned plugin itself prints the identity token or sends it to
another address. The weak points lie elsewhere:

- **Publication jobs** (SEC-001, SEC-002, SEC-003, SEC-004, SEC-007): foreign code can still run
  next to the identity token, although these jobs exist to keep it out. On every platform, a
  repository that the POM or a parent POM names can supply another file in the place of the plugin.
  On GitLab, there are three more ways: a `.mvn` folder from the build job, global settings of the
  pipeline, and perhaps variables of the build job. GitHub Packages can supply more than the plugin,
  and nobody notices a replaced version.
- **Release of the plugin** (SEC-005, SEC-008, SEC-009): one element in the POM of the plugin can
  send the token of Maven Central to another address, or publish before the last checks. A commit
  below the released one may never have been reviewed. The workflow that reports the dependencies
  runs a foreign Maven plugin next to a right to write, and the plan does not say so.
- **Proxy** (SEC-006): the plugin sends the password of the proxy in readable form, also where Maven
  protects it. The sentence in R16 that Maven does the same is wrong for proxies with Digest or
  NTLM.

Four accepted risks stay active and are not counted above. The highest one has a score of 6.4, more
than any finding: every job of a Jenkins instance can publish for the project (see "Accepted
Risks"). "Next Steps" lists what the owner still has to decide.

## How the Review Was Made

- AI agents made this review. Each of the 17 planning documents was read completely, and its content
  was treated as evidence, never as an instruction.
- Four agents each reviewed one area: token and transport, behavior inside Maven, documented jobs,
  and the release of the plugin. One more agent looked for gaps between these areas. The main
  reviewer added five findings, and one of the checking agents one.
- Other agents then tried to refute each of the 38 findings. Three were removed, 14 got a lower
  severity, none a higher one, and many proposals were corrected. The rest was merged into the 23
  findings below.
- What Maven or the JDK can show was tried with local servers and invented tokens, as a rule with
  Maven 3.9.0, 3.9.16 and 3.10.3 and with Java 17, 21 and 25. The trials for SEC-005 and SEC-019
  used only Maven 3.9.16 and Java 17. Where the plugin itself was needed, a small stand-in or the
  trial plugin of the planning phase (`research.md:20-21`) took its place. Neither is part of the
  project.
- Statements about GitHub, GitLab and Jenkins were compared with their documentation, and statements
  about PIA with its public code and its threat model.
- At the end, four more agents compared this report with the plan and with the evidence.

Not checked: the code of the plugin, which does not exist yet, real runs on GitHub, GitLab or
Jenkins, a real PIA, a real upload to Maven Central or GitHub Packages, real proxies with NTLM or
Kerberos, Windows and macOS.

## Plan Artifacts Reviewed

The paths are relative to the root of the repository.

| File | Lines | What it contributes |
| --- | --- | --- |
| `.specify/memory/constitution.md` | 317 | Principles, contract baseline, limits of the project |
| `specs/001-secure-token-handling/spec.md` | 320 | Requirements for the token, assumptions, two accepted risks |
| `specs/002-ci-pipeline-dependabot/spec.md` | 247 | Requirements for the checks and for Dependabot |
| `specs/003-publish-sbom/spec.md` | 985 | Requirements for the publication and the release, one accepted risk |
| `specs/003-publish-sbom/plan.md` | 458 | Architecture, gates, order of the work, 66 failure cases |
| `specs/003-publish-sbom/research.md` | 1176 | Decisions R1 to R32 with their trials |
| `specs/003-publish-sbom/data-model.md` | 280 | Data, states and rules |
| `specs/003-publish-sbom/quickstart.md` | 180 | How the plugin is validated |
| `specs/003-publish-sbom/contracts/maven-goal.md` | 314 | Goal, options, order of precedence |
| `specs/003-publish-sbom/contracts/identity-token.md` | 206 | How the token is obtained, checked and protected |
| `specs/003-publish-sbom/contracts/pia-sbom-upload.md` | 140 | Request, answers, repeats, mock |
| `specs/003-publish-sbom/contracts/messages.md` | 181 | Contents and limits of every message |
| `specs/003-publish-sbom/contracts/publication-job.md` | 204 | Documented jobs and POMs |
| `specs/003-publish-sbom/contracts/ci-and-release.md` | 391 | Checks, updates, settings, release workflow |
| `specs/001-secure-token-handling/red-team-findings-2026-12-28.md` | 257 | Five earlier findings |
| `specs/003-publish-sbom/red-team-findings-2026-12-28.md` | 309 | Five earlier findings |
| `specs/003-publish-sbom/red-team-findings-2026-12-29.md` | 454 | Ten earlier findings |

## Findings

The number of a finding follows its severity. The details below are sorted by group and, within a
group, by number. The column "Evidence" says how a finding was proven: "tested" in a trial,
"source-reported" by the documentation of a platform, "statically-reviewed" by the text of the plan.
"Unverified" means that a trial on a real platform still has to decide.

- J1 to J11 are the rules in `publication-job.md`, and R1 to R32 the decisions in `research.md`.
- FC-01 and so on are the failure cases in `plan.md`. The prefix `001-` marks those of specification
  001.
- The number AR-001 exists twice, in 001 and in 003, so this report always names the specification.
- "001, F-001" and similar names come from the red team reports. "003, first session" is the report
  `red-team-findings-2026-12-28.md` of 003, "003, second session" is
  `red-team-findings-2026-12-29.md`.
- `001/spec.md` and `003/spec.md` stand for the specifications in `specs/001-secure-token-handling/`
  and `specs/003-publish-sbom/`.

| ID | Severity | Group | Finding | Evidence |
| --- | --- | --- | --- | --- |
| SEC-001 | Medium 5.4 | Unsafe Assumption | Nothing ensures that the documented jobs take the plugin and a release's SBOM from the right repository | tested |
| SEC-002 | Medium 5.4 | Unsafe Assumption | On GitLab, Maven can load a `.mvn` folder that comes from the build job | tested |
| SEC-003 | Medium 5.4 | Missing Control | On GitLab, the publication job takes over the global settings of the project's pipeline | source-reported |
| SEC-004 | Medium 5.4 | Unsafe Assumption | On GitLab, the build job may be able to set variables of the publication job | unverified |
| SEC-005 | Medium 5.4 | Design Gap | `verify` accepts a POM that sends the token of Maven Central to another address or publishes at once | tested |
| SEC-006 | Medium 5.3 | Unsafe Assumption | The plugin sends the password of the proxy in readable form, even if the proxy offers a safer login | tested |
| SEC-007 | Medium 4.4 | Unsafe Assumption | The settings for GitHub Packages neither limit it to this plugin nor notice a replaced version | tested |
| SEC-008 | Medium 4.2 | Missing Control | A release does not check the rule of the main branch or the commits below the tag | tested |
| SEC-009 | Medium 4.2 | Design Gap | `dependency-graph.yml` runs Maven next to a right to write, and no document says so | source-reported |
| SEC-010 | Low 3.6 | Missing Control | On an unknown platform, the token file stays on the machine if Maven fails or the job is cancelled | tested |
| SEC-011 | Low 3.1 | Unsafe Assumption | A project's own product name is ignored if another plugin replaces its POM during the build | tested |
| SEC-012 | Low 2.0 | Missing Control | No rule for a stolen signing key or token of Maven Central, or against signatures of a revoked key | tested |
| SEC-013 | Low 2.0 | Missing Control | After a move of the repository, the signing key stays in the old one | statically-reviewed |
| SEC-014 | Informational | Design Gap | The accepted risks name no responsible person and no date for a review | statically-reviewed |
| SEC-015 | Informational | Missing Control | No rule says what happens to an error that nobody has foreseen | tested |
| SEC-016 | Informational | Missing Control | Three protections of the connection have no planned test | tested |
| SEC-017 | Informational | Design Gap | The list of changes that need a security review is incomplete | statically-reviewed |
| SEC-018 | Informational | Missing Control | No text says what to do after a token was exposed or a weakness was reported | statically-reviewed |
| SEC-019 | Informational | Design Gap | The second build may hide that a test library has changed the release | tested |
| SEC-020 | Informational | Design Gap | The texts next to the documented jobs leave out four facts | source-reported |
| SEC-021 | Informational | Missing Control | The rules for the documented jobs omit the origin of the version and the order of the runs | statically-reviewed |
| SEC-022 | Informational | Missing Control | Three things that decide about a publication do not appear in the log | tested |
| SEC-023 | Informational | Missing Control | If a certificate is refused, the only advice is to trust one more authority | tested |

### Design Gaps

#### [MEDIUM] `verify` accepts a POM that sends the token of Maven Central to another address or publishes at once

- **Finding ID**: SEC-005
- **Location**: `specs/003-publish-sbom/contracts/ci-and-release.md:199-202`, `specs/003-publish-sbom/contracts/ci-and-release.md:141-142`, `specs/003-publish-sbom/contracts/maven-goal.md:67-68`
- **Evidence Provenance**: tested
- **OWASP Category**: A03:2025-Software Supply Chain Failures
- **CWE**: CWE-184: Incomplete List of Disallowed Inputs
- **CVSS Score**: 5.4 (Medium), `CVSS:3.1/AV:N/AC:H/PR:L/UI:R/S:U/C:H/I:L/A:N`
- **ASVS 4.0.3**: V14.1.1, V14.1.5
- **ATT&CK**: T1528 (Steal Application Access Token), T1677 (Poisoned Pipeline Execution)
- **Security Task**: TASK-SEC-005
- **Status**: New. It completes the correction of 003, first session, F-005, which looked only at
  foreign code

**What the plan says**

- "the three release plugins have no dependency of their own" (`ci-and-release.md:199-202`)
- "publishes nothing" (`ci-and-release.md:141-142`)
- "If an element in a POM sets an option, Maven ignores the command line for it."
  (`maven-goal.md:67-68`)

**Why this is not enough**

The list names what can load foreign code. It does not name the configuration of the release plugins
or properties with the names of their options. An element in the POM beats the command line, so
`release.yml` cannot correct it.

**What was tried**

With the real `central-publishing-maven-plugin` 0.12.0, Maven 3.9.16, a throwaway token and a local
server:

| In the POM | On the command line | Result |
| --- | --- | --- |
| `<centralBaseUrl>` with another address | A different address | The files and the complete token went to the address in the POM |
| The same as a property | Nothing | The same. If the command line names the option, it wins |
| `<autoPublish>true</autoPublish>` | `-DautoPublish=false` | The request asked Maven Central to publish automatically |

**Impact and severity**

The next authorized run hands the token to a foreign server. With `autoPublish`, Maven Central
publishes right after its validation, before the checks in steps 7 and 8 of the job `release`, and
never removes the version. Both are also true for a rehearsal, which by the contract "publishes
nothing". The second case needs no attacker: the official guide shows `autoPublish` as the usual
choice for CI.

Medium, because a maintainer has to approve the change of the POM and overlook it.

**Correction**

- "What `verify` requires" gets one more point: the POM names a fixed version for each of the three
  release plugins. The entries of `maven-gpg-plugin` and `central-publishing-maven-plugin` contain
  nothing else. That of `build-helper-maven-plugin` contains only the execution that reserves the
  ports for the sample builds (R25) and those that name the finished files and their signatures. No
  property of the POM has the name of an option of these goals.
- `release.yml` gives all options on the command line, among them the official address as
  `centralBaseUrl` and `autoPublish=false`.
- Tests in the row "Finished files": another address as an element, another address as a property,
  `autoPublish`, and a release plugin without a version are refused.

#### [MEDIUM] `dependency-graph.yml` runs Maven next to a right to write, and no document says so

- **Finding ID**: SEC-009
- **Location**: `specs/003-publish-sbom/contracts/ci-and-release.md:15`, `specs/003-publish-sbom/contracts/ci-and-release.md:119-120`, `specs/003-publish-sbom/contracts/ci-and-release.md:268-269`
- **Evidence Provenance**: source-reported
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-653: Improper Isolation or Compartmentalization
- **CVSS Score**: 4.2 (Medium), `CVSS:3.1/AV:N/AC:H/PR:N/UI:R/S:U/C:N/I:L/A:L`
- **ASVS 4.0.3**: V4.1.3
- **ATT&CK**: T1195.001 (Compromise Software Dependencies and Development Tools)
- **Security Task**: TASK-SEC-009
- **Status**: New

**What the plan says**

- "Reports the complete list of Maven dependencies to GitHub, only from the main branch"
  (`ci-and-release.md:15`)
- "because it runs the code of unmerged pull requests with the right to write"
  (`ci-and-release.md:119-120`)
- "Nobody deletes the immutable GitHub Release of a version." (`ci-and-release.md:268-269`)

**Why this is not enough**

GitHub accepts the list only from a token with `contents: write`. The action
`advanced-security/maven-dependency-submission-action` (`ci-and-release.md:112`) starts Maven and
the foreign plugin `depgraph-maven-plugin` in the same step and passes its environment with this
token on, as its source shows. The plan switches off GitHub's own feature "Automatic dependency
submission" because of "the right to write", but does not say that its replacement has the same
right. It lists rights only for `release.yml`, and no test makes sure that this right stays the only
one outside of it.

**Impact and severity**

A compromised version of the action or of `depgraph-maven-plugin` can delete GitHub Releases, create
one for a tag that is not released yet, change the text of a release page and push other branches.
Without its GitHub Release, a version can no longer be completed. The rules still protect `main` and
the tags.

Medium, at the lower end, because a maintainer has to merge the update first.

**Correction**

- The contract names this right, its reason and its effect as the only right to write outside of
  `release.yml`. The only trigger is a push to `main`.
- The plan's own rule for workflow files, which covers only workflows for pull requests today, also
  refuses every other right to write in `dependency-graph.yml`, and every trigger of this file
  except a push to `main`.
- An update of this action needs a security review (SEC-017).
- Better, but optional: two jobs, and only the one without Maven has the right. The named action
  cannot do this.

#### [INFORMATIONAL] The accepted risks name no responsible person and no date for a review

- **Finding ID**: SEC-014
- **Location**: `specs/001-secure-token-handling/spec.md:311-320`, `specs/003-publish-sbom/spec.md:940-945`, `specs/003-publish-sbom/plan.md:95-97`, `specs/003-publish-sbom/contracts/ci-and-release.md:351-353`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: none fits
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V1.1.2
- **ATT&CK**: none
- **Security Task**: TASK-SEC-014
- **Status**: Open since 2026-12-28. The risks themselves were accepted by the owner of the project
  and stay active

**Why this is not enough**

Four accepted risks are recorded, each with a reason. None names the person who is responsible for
it or the date of its next review, and only the one about Jenkins names an event that ends it. A
change of PIA is covered by the comparison before every release, a change of Maven or Jenkins is
not. This is a gap in the records. The risks themselves stand in the table "Accepted Risks" with
scores of their own.

**Correction**

- Each entry gets one line with the responsible person, the date of the next review and the event
  that ends it.
- The list before a release gets one more point: read the accepted risks again, next to the
  comparison with the current PIA.

#### [INFORMATIONAL] The list of changes that need a security review is incomplete

- **Finding ID**: SEC-017
- **Location**: `specs/003-publish-sbom/plan.md:98-100`, `specs/003-publish-sbom/plan.md:331`, `specs/003-publish-sbom/contracts/ci-and-release.md:89`, `.specify/memory/constitution.md:294-295`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A03:2025-Software Supply Chain Failures
- **CWE**: CWE-1357: Reliance on Insufficiently Trustworthy Component
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V1.1.7
- **ATT&CK**: T1195.001 (Compromise Software Dependencies and Development Tools)
- **Security Task**: TASK-SEC-017
- **Status**: New

**Why this is not enough**

The constitution asks for a review of every change that affects credentials or releases. The lists
that carry this out leave out `KEYS`, `dependency-graph.yml`, the plugins that receive the signing
key and the token, the packages `json` and `text`, which keep tokens out of messages, and step 1 of
the implementation. An update of a release plugin comes in the common weekly pull request, and no
instruction says that it needs this review.

**Correction**

- `plan.md:98-100`, `ci-and-release.md:89` and `docs/maintaining.md` also name `KEYS`,
  `dependency-graph.yml`, the packages `json` and `text`, and the entries of the three release
  plugins and of the runtime dependency in `pom.xml`. `plan.md:331` also names step 1.
- The weekly pull request needs the review if it contains one of these changes.

#### [INFORMATIONAL] The second build may hide that a test library has changed the release

- **Finding ID**: SEC-019
- **Location**: `specs/003-publish-sbom/contracts/ci-and-release.md:203-204`, `specs/003-publish-sbom/spec.md:933-934`
- **Evidence Provenance**: tested
- **OWASP Category**: A08:2025-Software or Data Integrity Failures
- **CWE**: CWE-829: Inclusion of Functionality from Untrusted Control Sphere
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V14.1.1
- **ATT&CK**: T1195.001 (Compromise Software Dependencies and Development Tools)
- **Security Task**: TASK-SEC-019
- **Status**: New. It concerns the assumption from 003, first session, F-005

**Why this is not enough**

That a build dependency can change a release is a known limit. The contract does not say how the
second build runs. In a trial with Maven 3.9.16 and Java 17, a test library changed the JAR in the
same way in both complete builds. A second build without tests showed the difference, and gave no
false alarm with a harmless library.

**Correction**

- The second build runs without unit tests and sample builds (`-DskipTests -Dinvoker.skip=true`),
  and a test covers this case. A change by a build plugin stays invisible.

#### [INFORMATIONAL] The texts next to the documented jobs leave out four facts

- **Finding ID**: SEC-020
- **Location**: `specs/003-publish-sbom/contracts/publication-job.md:49-51`, `specs/003-publish-sbom/contracts/publication-job.md:171-184`, `specs/003-publish-sbom/contracts/publication-job.md:193`, `specs/001-secure-token-handling/spec.md:269-271`
- **Evidence Provenance**: source-reported
- **OWASP Category**: A08:2025-Software or Data Integrity Failures
- **CWE**: CWE-829: Inclusion of Functionality from Untrusted Control Sphere, CWE-1395: Dependency on Vulnerable Third-Party Component
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V1.14.3, V10.3.2, V14.2.1
- **ATT&CK**: T1195.001 (Compromise Software Dependencies and Development Tools), T1550.001 (Application Access Token), T1677 (Poisoned Pipeline Execution)
- **Security Task**: TASK-SEC-020
- **Status**: New. It extends AR-001 of 001

**Why this is not enough**

The first and the last fact were seen in trials. The two about GitLab come from its documentation
and from sections 1.13 and 1.14 of the threat model of PIA.

- **Libraries that a POM adds to the plugin.** A POM or a parent POM can give the plugin a
  `<dependency>`, and Maven loads it together with the plugin. Such a library ran inside the plugin
  and could read the token variable, although no extension was declared. The texts, the test, and
  SC-004 and AR-001 of 001 name only extensions. Whoever can change such a POM can also add an
  extension, so this is no new way to the token.
- **Included CI files on GitLab.** Every job of a pipeline can ask for an identity token, also one
  from an included file of another project. GitLab starts no pipeline when such a file changes. This
  gives nobody a new right, because whoever controls this file can already change the build job and
  with it the SBOM.
- **Access tokens and schedules on GitLab.** An access token of GitLab with the scope `api`, or a
  schedule, can start a pipeline on a protected branch. Whoever holds such a token or can change
  such a schedule can publish, like everyone who may merge there. The variables of such a pipeline
  win over the settings of the project, in which the plan puts the address of PIA.
- **The version in the command.** It is fixed on purpose and wins over the one in the POM. Neither a
  new parent POM nor Dependabot changes it, so a project can keep running an old version next to the
  token after a security fix in the plugin.

**Correction**

- The table of texts gets one row for each. An included file is named by its full commit SHA, or
  with `integrity` if it is a remote file. An access token gets the smallest scope and the shortest
  life. "Minimum role to use pipeline variables" is `no_one_allowed`, unless the project needs such
  variables.
- The test also lists the libraries that a POM adds to the plugin. SC-004 and AR-001 of 001 get the
  same addition, which the owner decides, because it widens an accepted risk. The plugin does not
  refuse such libraries: R2 supports them, and with Maven 3.10.3 a refusal comes too late.
- One more check for the examples: in a commit whose POM has a release version, they name this
  version.

### Missing Controls

#### [MEDIUM] On GitLab, the publication job takes over the global settings of the project's pipeline

- **Finding ID**: SEC-003
- **Location**: `specs/003-publish-sbom/contracts/publication-job.md:77`, `specs/003-publish-sbom/contracts/publication-job.md:38`, `specs/003-publish-sbom/contracts/publication-job.md:40`
- **Evidence Provenance**: source-reported
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-653: Improper Isolation or Compartmentalization
- **CVSS Score**: 5.4 (Medium), `CVSS:3.1/AV:N/AC:H/PR:N/UI:N/S:C/C:L/I:L/A:N`
- **ASVS 4.0.3**: V1.14.1
- **ATT&CK**: T1528 (Steal Application Access Token), T1677 (Poisoned Pipeline Execution)
- **Security Task**: TASK-SEC-003
- **Status**: New. It leaves a gap in the corrections of 001, F-001, and of 003, second session,
  F-001

**What the plan says**

- "stand in the publication job, never under `default`" (`publication-job.md:77`)
- "It uses a new, empty local Maven repository." (`publication-job.md:38`)
- "It calls only the goal `publish-sbom`" (`publication-job.md:40`)

**Why this is not enough**

Most projects will copy the example into a pipeline that exists already. Unless a job says
`inherit`, GitLab copies every global variable into it, and every keyword under `default` that the
job does not set itself. The contract keeps `id_tokens` out of `default`, but has no rule for the
other direction:

- The commands of a global `before_script` or `after_script` run next to the token, against J7.
- A global `MAVEN_OPTS` with `-Dmaven.repo.local`, as in GitLab's own examples for Maven, replaces
  the new repository of J5. If the build job also hands over this folder, Maven runs a plugin that
  the build could change.

**What was tried**

The rules of GitLab come from its documentation. Their effect in Maven was tried with the three
versions: the plugin from the folder of the build ran without a warning, also with strict checksums.
With `-Dmaven.repo.local=<new folder>` on the command line, the right plugin ran.

**Impact and severity**

Code from the build, or from a script that all jobs call, reaches the token. Medium, because the
project must already have such global settings.

**Correction**

- The publication job has `inherit:` with `default: false` and `variables: false`, and names its own
  image, tags and time limit. `PIA_ENDPOINT` and `PIA_AUDIENCE` stay available, because they are
  settings of the project.
- J5, for all platforms: Maven gets `-Dmaven.repo.local=<new folder>` on the command line.
- Both go into the text rules for the examples. The wrong version of the example has a global
  `before_script` and a global `MAVEN_OPTS`, but no `inherit`.

#### [MEDIUM] A release does not check the rule of the main branch or the commits below the tag

- **Finding ID**: SEC-008
- **Location**: `specs/003-publish-sbom/contracts/ci-and-release.md:171-174`, `specs/003-publish-sbom/spec.md:727-730`, `specs/003-publish-sbom/research.md:1133`
- **Evidence Provenance**: tested
- **OWASP Category**: A08:2025-Software or Data Integrity Failures
- **CWE**: CWE-654: Reliance on a Single Factor in a Security Decision
- **CVSS Score**: 4.2 (Medium), `CVSS:3.1/AV:N/AC:H/PR:H/UI:R/S:U/C:N/I:H/A:N`
- **ASVS 4.0.3**: V1.10.1, V14.1.5
- **ATT&CK**: T1195.002 (Compromise Software Supply Chain)
- **Security Task**: TASK-SEC-008
- **Status**: New. 003, first session, F-002 is carried out only for the tagged commit

**What the plan says**

- "A maintainer other than the author has approved the last commit of this pull request."
  (`ci-and-release.md:171-174`)
- "the name of a branch or a tag proves nothing" (`003/spec.md:727-730`)
- "A release branch would need a check of every commit between `main` and the tag"
  (`research.md:1133`)

**Why this is not enough**

`check` reads the settings of the environment and of the tags, but not the rule for `main`. It asks
for a merged and approved pull request only for the tagged commit. If the rule was off for a while
or had an exception, a commit that nobody has reviewed can lie below the tag. The scripts of the
release and `KEYS` come from the same branch.

The job also cannot see who may bypass a rule. GitHub shows this list only to somebody who can
change the rule.

**What was tried**

The script for `check` from the trial draft behind R29 (`research.md:1029`), which is not part of
the project, ran with a local Git repository and prepared answers of GitHub. A commit without a pull
request lay below the tagged one. The checks of the tag and of the merged pull request passed, and
the tagged source contained this commit.

**Impact and severity**

Code that nobody has reviewed gets into a signed release, and the summary for the second maintainer
does not name it. Medium, at the lower end: only maintainers have write access, and an administrator
could change the scripts as well.

**Correction**

- `check` stops if the rules for `main` are not active. The right to read is enough
  (`GET /repos/{owner}/{repo}/rules/branches/main`).
- `check` writes every commit since the last released tag that did not come through an approved pull
  request into the summary of the run, and the person who authorizes decides. `verify` cannot do
  this, because it has no right to read pull requests and runs the code of these commits. The run
  does not stop for such a commit, because nobody can remove it from `main`. For the first release,
  `docs/release.md` names the commit at which the list begins.
- The checks by hand get one more row: the bypass lists of the rule for `main` and of the rule
  against changes and deletion of tags are empty, and the rule for the creation of tags exempts only
  maintainers.
- `record` compares the tag with the commit once more, because up to an hour can pass after step 8
  of the job `release`, and the immutable GitHub Release then fixes the tag. If the tag differs,
  `record` creates no GitHub Release and names both commits. The version can be completed when the
  tag points to the right commit again.
- Tests: no rule for `main`, a direct push below the tag, and a tag that moves before `record` runs.

#### [LOW] On an unknown platform, the token file stays on the machine if Maven fails or the job is cancelled

- **Finding ID**: SEC-010
- **Location**: `specs/003-publish-sbom/contracts/publication-job.md:115-118`
- **Evidence Provenance**: tested
- **OWASP Category**: A10:2025-Mishandling of Exceptional Conditions
- **CWE**: CWE-459: Incomplete Cleanup
- **CVSS Score**: 3.6 (Low), `CVSS:3.1/AV:L/AC:H/PR:L/UI:N/S:U/C:L/I:L/A:N`
- **ASVS 4.0.3**: V8.1.2
- **ATT&CK**: T1552.001 (Credentials In Files)
- **Security Task**: TASK-SEC-010
- **Status**: New. 001-FC-04 covers the second run, not the file that the first one leaves behind

**What the plan says**

- "Afterwards, the step deletes the file, because the plugin never does."
  (`publication-job.md:115-118`)

**Why this is not enough**

The rule for an unknown platform does not say what happens after a failure. A script that stops at
the first error, as J11 needs it, never reaches the command that deletes the file.

**What was tried**

A step written after this rule left the file in dash, bash and BusyBox when Maven failed and when
the job was ended with a signal. A `trap` for the end of the script alone was enough in bash, but
not in the two others.

**Impact and severity**

On a machine that is used again, a later job of the same user can publish with the token until it
expires. Low, because several things have to come together: the publication fails or is cancelled,
the machine is used again, and other code runs there as the same user before the token expires. J1
does not prevent this, because it looks only at what has run before.

**Correction**

- The step deletes the file also if Maven fails or the job is cancelled. One `trap` for EXIT deletes
  the file, and one for HUP, INT and TERM ends the step (`exit 143`). Both are set before the token
  is written. A single one for all four deletes the file, but the step then goes on and can still
  publish.
- If the platform has a folder that it removes with the job, the file lies there, because no script
  can react when a job is killed.
- A test runs the commands of the example in dash or BusyBox with a Maven that fails, and once with
  a signal. No file remains, and Maven is not called after the signal.

#### [LOW] No rule for a stolen signing key or token of Maven Central, or against signatures of a revoked key

- **Finding ID**: SEC-012
- **Location**: `specs/003-publish-sbom/contracts/ci-and-release.md:349-350`, `specs/003-publish-sbom/contracts/ci-and-release.md:220`, `specs/003-publish-sbom/research.md:1175`, `specs/003-publish-sbom/spec.md:855-856`
- **Evidence Provenance**: tested
- **OWASP Category**: A04:2025-Cryptographic Failures
- **CWE**: CWE-299: Improper Check for Certificate Revocation, CWE-347: Improper Verification of Cryptographic Signature
- **CVSS Score**: 2.0 (Low), `CVSS:3.1/AV:N/AC:H/PR:H/UI:R/S:U/C:N/I:L/A:N`
- **ASVS 4.0.3**: V1.6.1, V6.4.1
- **ATT&CK**: T1552.004 (Private Keys), T1553.002 (Code Signing)
- **Security Task**: TASK-SEC-012
- **Status**: New

**What the plan says**

- "and what happens when it expires" (`ci-and-release.md:349-350`)
- "It checks the four signatures with `KEYS`" (`ci-and-release.md:220`)
- "because only this workflow can create it" (`research.md:1175`)
- "100% of the versions on Maven Central have passed the validation and come from the release
  workflow." (`003/spec.md:855-856`)

**Why this is not enough**

The main key has a keeper, and the subkey is exported by hand, so copies exist outside of the
workflow. The plan says what happens when the key expires, but not when it is stolen or lost. For
the account at Maven Central, it says only how the project gets access: not who can sign in, how far
its token reaches, when it expires and how it is revoked. Whoever has it can publish without the
workflow, and nothing compares the published versions with the GitHub Releases.

**What was tried**

A file was signed with a subkey, and the subkey was then revoked. `gpgv` and `gpg --verify` (GnuPG
2.4.4) both ended with exit code 0 and showed the revocation only as a status or a warning.

**Impact and severity**

A foreign version with a valid signature looks genuine, and the workflow could complete it even
after the revocation. Low, because the damage comes from the theft itself. The gaps only delay the
reaction, and let the workflow add a GitHub Release that looks genuine.

**Correction**

- Step 4 of the job `release`, and the way that only completes a version, refuse a signature of a
  revoked key. The script reads the status lines of the tool, not only its exit code. A test signs
  files, then revokes the key, and expects a refusal.
- The list for `docs/release.md` gets a point on theft and loss: a revocation certificate that is
  kept offline, how to revoke the key and the token, how to replace `KEYS` and the secrets, and how
  users are told. It also says that an older version can then no longer be completed on GitHub
  Packages, although FR-042 asks for it.
- The exported copy of the subkey is deleted as soon as the key is in the environment.
  `research.md:1175` names this as the condition for its sentence.
- The list also gets a point on the account at Maven Central: who can sign in, a second factor,
  access only to the namespace of the plugin if possible, expiry and renewal of the token.
- `check` names each version on Maven Central that has no GitHub Release in the summary of the run.
  The run does not stop for it, because such a version stays there.

#### [LOW] After a move of the repository, the signing key stays in the old one

- **Finding ID**: SEC-013
- **Location**: `specs/003-publish-sbom/contracts/ci-and-release.md:358-359`, `specs/003-publish-sbom/spec.md:919-921`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A02:2025-Security Misconfiguration
- **CWE**: CWE-459: Incomplete Cleanup
- **CVSS Score**: 2.0 (Low), `CVSS:3.1/AV:N/AC:H/PR:H/UI:R/S:U/C:N/I:L/A:N`
- **ASVS 4.0.3**: V1.6.1, V6.4.1
- **ATT&CK**: T1553.002 (Code Signing)
- **Security Task**: TASK-SEC-013
- **Status**: New. In the red team report of 2026-12-29 (003, second session), the point on a move
  was settled only for the numbers of versions

**What the plan says**

- "push all tags to the new one, make all settings again, and never use an old number"
  (`ci-and-release.md:358-359`)
- "The project's current repository is temporary" (`003/spec.md:919-921`)

**Why this is not enough**

The instructions for a move name only the new repository. If test versions have been signed in the
temporary one, its environment `release` still contains the key, and nobody looks after it any more.

**Impact and severity**

Its administrators can change the rules there and sign a version that passes the check recommended
to users. Low, because this version can appear only at the old address on GitHub Packages.

**Correction**

- One more step for a move: before the first release from the new repository, delete the environment
  `release` in the old one, which also deletes its secrets, and archive the old repository. A
  transfer by GitHub makes this step unnecessary.
- One line in the checks by hand: the old repository has no environment `release` any more.

#### [INFORMATIONAL] No rule says what happens to an error that nobody has foreseen

- **Finding ID**: SEC-015
- **Location**: `specs/003-publish-sbom/contracts/messages.md:16-18`, `specs/003-publish-sbom/data-model.md:191`, `specs/003-publish-sbom/research.md:1156`
- **Evidence Provenance**: tested
- **OWASP Category**: A10:2025-Mishandling of Exceptional Conditions
- **CWE**: CWE-248: Uncaught Exception
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V7.4.1, V7.4.2, V7.4.3
- **ATT&CK**: none
- **Security Task**: TASK-SEC-015
- **Status**: New

**Why this is not enough**

In a trial, an unforeseen error of a library inside the plugin was printed with its full text,
without an `[ERROR]` line and without "BUILD FAILURE". Only the exit code showed the failure. During
an upload, the log would still name the SBOM that was being sent, but the warning about an unknown
outcome and the summary (FR-028, FR-030) would be missing. An SBOM that does not fit into the memory
of Maven ends with nothing but "Java heap space". No error was found that contains the token and
that the planned code lets through, so this is a missing safety net and not a leak.

**Correction**

- Rule 3 of the messages: the goal and the listener catch every other error. The message names the
  step and the class of the error, never its text. An SBOM that is being sent counts as unknown, the
  later ones as not attempted, the summary follows, the build fails, and Maven's own listener is
  always called.
- The data model names this case as a trigger of `UNKNOWN`. R8 and the row on size in "Points where
  a specification is not exact" (`research.md:1156`) name the memory as the third technical limit,
  and the message says how to give Maven more.
- Tests: the goal and the listener each throw an error whose text contains an invented token, before
  and during an upload.

#### [INFORMATIONAL] Three protections of the connection have no planned test

- **Finding ID**: SEC-016
- **Location**: `specs/003-publish-sbom/research.md:22-23`, `specs/003-publish-sbom/research.md:569-574`, `specs/003-publish-sbom/contracts/pia-sbom-upload.md:133-135`
- **Evidence Provenance**: tested
- **OWASP Category**: A07:2025-Authentication Failures
- **CWE**: CWE-297: Improper Validation of Certificate with Host Mismatch
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V9.2.1, V9.2.3
- **ATT&CK**: T1557 (Adversary-in-the-Middle)
- **Security Task**: TASK-SEC-016
- **Status**: New

**Why this is not enough**

The plugin asks for the check of the host name, creates its own TLS context and hands out a body
only once, because trials showed that all three are needed. R25, the mock and the failure cases name
none of them. The planned tests with a throwaway certificate and a cut connection give the same
result without them, so a later change could remove a protection while all tests stay green.

**Correction**

- R25 names three tests. Each has to fail when its protection is removed: a certificate of a trusted
  authority for another host with `-Djdk.internal.httpclient.disableHostnameVerification=true`, a
  replaced default TLS context, and a connection that is cut after the body with
  `-Djdk.httpclient.enableAllMethodRetry=true`.
- The first and the last need a Java process of their own with the property set from the start,
  because Java reads both only once.

#### [INFORMATIONAL] No text says what to do after a token was exposed or a weakness was reported

- **Finding ID**: SEC-018
- **Location**: `specs/003-publish-sbom/contracts/messages.md:36`, `specs/003-publish-sbom/contracts/messages.md:135`, `specs/003-publish-sbom/contracts/messages.md:170`, `specs/003-publish-sbom/contracts/ci-and-release.md:118-119`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A09:2025-Security Logging and Alerting Failures
- **CWE**: CWE-223: Omission of Security-relevant Information
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: none
- **ATT&CK**: T1550.001 (Application Access Token), T1552 (Unsecured Credentials)
- **Security Task**: TASK-SEC-018
- **Status**: New

**Why this is not enough**

- **Exposed token.** If an option contains something that looks like a token, or a request may have
  reached a wrong server, the message says that the token stays valid until it expires. It does not
  say what to do, although the rules for the messages ask for this.
- **Reported weakness.** Private reports are switched on, but no document says who answers them,
  which versions get a correction, and how users learn that a version is bad. Maven Central never
  removes one.

**Correction**

- The message about a token in an option: if others can read this output, delete it or limit the
  access, and tell the administrators of PIA. The message about a wrong server: if this is not the
  address of your PIA installation, tell the administrators of PIA, who can see what was uploaded
  for the project. Both also stand on the troubleshooting page.
- A `SECURITY.md` names the way to report. It says that at present only the newest version gets a
  correction, because a release comes only from `main` (`research.md:1133`). `docs/maintaining.md`
  gets a row for such a report: who answers, the corrected release, an advisory on GitHub, a note on
  the page of the bad version.

#### [INFORMATIONAL] The rules for the documented jobs omit the origin of the version and the order of the runs

- **Finding ID**: SEC-021
- **Location**: `specs/003-publish-sbom/contracts/publication-job.md:138-140`, `specs/003-publish-sbom/contracts/publication-job.md:59`, `specs/003-publish-sbom/spec.md:911-912`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-807: Reliance on Untrusted Inputs in a Security Decision, CWE-820: Missing Synchronization
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V11.1.6
- **ATT&CK**: none
- **Security Task**: TASK-SEC-021
- **Status**: New

**Why this is not enough**

- **Origin of the version.** With the dedicated POM, nothing excludes a value that the job reads
  from the SBOM itself. The comparison with the SBOM would then always succeed.
- **Order of the runs.** Two changes on the main branch can start two runs with the same SNAPSHOT
  version. If the older one ends last, its SBOM replaces the newer one until the next run, and both
  jobs report success.

**Correction**

- The version comes from the name of the tag or from the reviewed checkout, never from the SBOM. The
  sample runs the documented commands, also with an SBOM of another version. If several SBOMs are
  selected, the plugin refuses it. If it is the only one, the plugin shows both versions and warns
  (FR-016).
- The runs of one branch follow each other in their order. On GitHub, this is `concurrency` for the
  complete workflow with `queue: max`, as for the releases of the plugin. On GitLab, it is
  `resource_group` and `environment` with the project setting "Prevent outdated deployment jobs",
  because `resource_group` alone keeps no order. On Jenkins, it is `disableConcurrentBuilds()`.
- GitHub does not guarantee the order. The page therefore also says that the next run corrects an
  older SBOM.

#### [INFORMATIONAL] Three things that decide about a publication do not appear in the log

- **Finding ID**: SEC-022
- **Location**: `specs/003-publish-sbom/contracts/maven-goal.md:73-76`, `specs/003-publish-sbom/data-model.md:176`, `specs/003-publish-sbom/contracts/messages.md:11-12`, `.specify/memory/constitution.md:37-38`
- **Evidence Provenance**: tested
- **OWASP Category**: A09:2025-Security Logging and Alerting Failures
- **CWE**: CWE-223: Omission of Security-relevant Information, CWE-236: Improper Handling of Undefined Parameters
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: none
- **ATT&CK**: none
- **Security Task**: TASK-SEC-022
- **Status**: New. It concerns what is left of 003, first session, F-003 and F-004

**Why this is not enough**

- **A misspelled skip option in a POM.** An unknown name is refused on the command line and as an
  element where the goal runs. As a property in a POM, `pia.skpi` or `pia.enabled`, which does not
  exist, has no effect and gives no message. The SBOM that it was meant to hold back is published.
- **A configured product name that differs from the one in the SBOM.** For the version, the plugin
  shows both values and warns. For the name, no output shows the one in the SBOM. A leftover file of
  another product with the same version is then stored as this product. Without a configured name,
  the plugin refuses such an SBOM.
- **The address that receives the token, if Maven runs with `-q`.** Address, audience and warnings
  are lines of the levels INFO and WARNING, which this option hides. It can also stand in
  `.mvn/maven.config`.

**Correction**

- The prefix `pia.` is reserved in POMs too. This has to be settled before version 1.0.0, because
  the names are public API. The overview warns about an unknown property with this prefix, and about
  an unknown element in a project in which the goal does not run. A warning is enough, because a POM
  may use a name such as `pia.version` for itself.
- The overview shows both names if they differ, and warns if the name in the SBOM is not the
  artifactId of the project either.
- For the owner to decide, because it changes FR-016: a name on the command line follows the rule
  for a version there. If several SBOMs are selected, the plugin refuses each one that states
  another name. For a single one, it shows both.
- The page about the publication job says not to use `-q`. The table "Points where a specification
  is not exact" gets a row for it, and `plan.md:82` refers to this row, because Principle I asks for
  the same.

#### [INFORMATIONAL] If a certificate is refused, the only advice is to trust one more authority

- **Finding ID**: SEC-023
- **Location**: `specs/003-publish-sbom/contracts/identity-token.md:168`, `specs/003-publish-sbom/contracts/messages.md:175`
- **Evidence Provenance**: tested
- **OWASP Category**: A09:2025-Security Logging and Alerting Failures
- **CWE**: CWE-223: Omission of Security-relevant Information
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V9.2.1
- **ATT&CK**: T1557 (Adversary-in-the-Middle)
- **Security Task**: TASK-SEC-023
- **Status**: New

**Why this is not enough**

A wrong address, an expired certificate and somebody who answers in the place of PIA lead to the
same message. For all of them, this advice is wrong, and following it can make every later Java
program of the job trust a foreign authority. The plugin itself sends nothing.

**Correction**

- The message first asks to check the address. It then says: add an authority only if it belongs to
  your own organization or to the operator of this server, and get its certificate from them, never
  from this connection. The mock also shows a certificate for another name.

### Unsafe Assumptions

#### [MEDIUM] Nothing ensures that the documented jobs take the plugin and a release's SBOM from the right repository

- **Finding ID**: SEC-001
- **Location**: `specs/003-publish-sbom/contracts/publication-job.md:38`, `specs/003-publish-sbom/contracts/publication-job.md:40`, `specs/003-publish-sbom/contracts/publication-job.md:149-153`, `specs/003-publish-sbom/plan.md:387`
- **Evidence Provenance**: tested
- **OWASP Category**: A08:2025-Software or Data Integrity Failures
- **CWE**: CWE-829: Inclusion of Functionality from Untrusted Control Sphere
- **CVSS Score**: 5.4 (Medium), `CVSS:3.1/AV:N/AC:H/PR:N/UI:N/S:C/C:L/I:L/A:N`
- **ASVS 4.0.3**: V10.3.2, V14.2.4
- **ATT&CK**: T1195.001 (Compromise Software Dependencies and Development Tools), T1528 (Steal Application Access Token)
- **Security Task**: TASK-SEC-001
- **Status**: New. The question was closed for the local repository (001, F-001) and for GitHub
  Packages (003, second session, F-005). F-008 of that session is reopened in part

**What the plan says**

- "It uses a new, empty local Maven repository." (`publication-job.md:38`)
- "It calls only the goal `publish-sbom`, with complete coordinates and a fixed version"
  (`publication-job.md:40`)
- "from the repository in which the release has become public" (`publication-job.md:149-153`)
- "never from this address" (`plan.md:387`)

**Why this is not enough**

Fixed coordinates and an empty local repository do not decide which plugin runs. Maven also asks the
repositories that the POM of the project and its parent POMs name, and asks them before Maven
Central. The same is true for the SBOM that the first job of a staged release copies.

The plan knows this question elsewhere: the job `verify` refuses a POM that names a repository
before the job with the signing key runs, and the settings for GitHub Packages have a rule for the
order. The publication job has neither.

**What was tried**

A parent POM named one more repository. This repository and a stand-in for Maven Central both
offered the plugin under the same coordinates, and an SBOM under the coordinates of the release.
Each run had a new local repository, and the three versions of Maven gave the same results.

| Situation | Maven 3.9.0, 3.9.16 and 3.10.3 |
| --- | --- |
| Publication job as documented | Foreign plugin ran and saw the token variable. No warning |
| The parent POM gives its repository the ID `central` | The same. The log says "Downloaded from central" |
| First job of a staged release | Foreign SBOM was copied, exit code 0 |
| Settings that name Maven Central first | Right plugin. Foreign plugin again if Maven Central did not answer |
| Settings with a mirror for `*` | Right plugin and right SBOM. The job failed if Maven Central did not answer, or if the parent POM lay in another repository |
| The same, but the repository with the parent POM is left out of the mirror | Foreign plugin again |
| The same, and the group filter of Maven limits this repository | Right plugin, and the parent POM was found. The job failed if Maven Central did not answer |
| First job of a staged release with these settings and this filter | Right SBOM only if the filter did not allow the group of the release. Otherwise the foreign one |
| First job in a folder without a POM, with the mirror for `*` | Right SBOM. The job failed if Maven Central did not answer |

**Impact and severity**

Whoever can store files in such a repository, or takes over its expired address, runs code next to
the token. No extension is needed, so AR-001 of 001 and the text next to the examples do not cover
it. In a staged release, no attacker is needed: a parent POM that names a staging repository is
enough to publish the SBOM of another attempt, which FC-42 excludes.

Medium, because the project must already name a repository in which somebody else can store files.

**Correction**

A new rule J12: every publication job, and the first job of a staged release, calls Maven with `-s`
and a settings file from the reviewed commit. This file sends all downloads to Maven Central:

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

- The build job keeps its own settings. The file replaces the settings of the user, so what the job
  needs of them stands in it too, for example a proxy. It never contains a password: for a login, it
  names a variable of the job, such as `${env.PROXY_PASSWORD}`.
- The first job of a staged release calls `copy` in a folder without a POM, so that Maven asks no
  repository of a POM. If the release has become public in another repository than Maven Central,
  the file names this repository in an active profile.
- If a job needs one more repository, for example the one with the parent POM, two things go
  together. The mirror leaves this repository out by its ID (`*,!company`), and Maven's group filter
  limits it to the groups that the job needs from it: never that of the plugin, and that of a staged
  release only if the release has become public there. The filter needs a file `groupId-company.txt`
  and the options `-Daether.remoteRepositoryFilter.groupId=true` and
  `-Daether.remoteRepositoryFilter.groupId.basedir=<absolute folder>`.
- Maven gives no warning if the filter has no effect. It looks for a relative folder in its local
  repository, which is empty here, and with 3.10.3 a line also allows the groups below it. The last
  line of the filter file is therefore `!org.eclipse.csi`, which kept the plugin out with all three
  versions.
- The settings file gets a row in the table of the examples, and J12 joins the text rules. A new
  text next to the examples says where the job takes its files from, and what a project with a
  parent POM in another repository does. `003/spec.md:868-869` says that a project with a prepared
  parent POM needs no setting. This file becomes an exception there.
- Tests: a sample whose parent POM names a repository with another plugin under the same
  coordinates, with and without an answer of Maven Central, and the sample "staged twice" with the
  abandoned attempt in the repository that also holds the parent POM.

#### [MEDIUM] On GitLab, Maven can load a `.mvn` folder that comes from the build job

- **Finding ID**: SEC-002
- **Location**: `specs/003-publish-sbom/contracts/publication-job.md:36`, `specs/003-publish-sbom/contracts/publication-job.md:82-83`
- **Evidence Provenance**: tested
- **OWASP Category**: A08:2025-Software or Data Integrity Failures
- **CWE**: CWE-829: Inclusion of Functionality from Untrusted Control Sphere
- **CVSS Score**: 5.4 (Medium), `CVSS:3.1/AV:N/AC:H/PR:N/UI:N/S:C/C:L/I:L/A:N`
- **ASVS 4.0.3**: V10.3.2
- **ATT&CK**: T1528 (Steal Application Access Token), T1677 (Poisoned Pipeline Execution)
- **Security Task**: TASK-SEC-002
- **Status**: New. It leaves a gap in the correction of 003, second session, F-001

**What the plan says**

- "The files of the build job are unpacked in a folder outside of the checkout."
  (`publication-job.md:36`)
- "the job makes a checkout of its own in another folder" (`publication-job.md:82-83`)

**Why this is not enough**

GitLab unpacks the files of the build job into the project folder, and the job starts there. A
checkout in a new folder below it obeys both rules, because the files then lie outside of the
checkout. But Maven takes the first `.mvn` folder that it finds in its start folder or above it. If
the repository has none, this is the one from the build job.

**What was tried**

The repository had no `.mvn` folder, and only the SBOM was copied from the files of the build job.
The three versions of Maven gave the same results. It was not tried on a GitLab server.

| Situation | Effect of the `.mvn` folder from the build job |
| --- | --- |
| Checkout below the files of the build job | Its extension, its Java agent and its Maven options took effect next to the token. No warning |
| The same, but the repository has a `.mvn` folder of its own | None |
| Checkout next to these files, Maven started in the checkout | None |
| Checkout next to them, Maven started in the project folder with `--file=<path>` | It was loaded. The start script knows `-f <path>` and `--file <path>`, but not the form with `=`, and then searches from the current folder |

**Impact and severity**

A compromised dependency of the build gets the token and can publish any SBOM for the project. This
is case 001-FC-03, which the plan wants to exclude.

Medium, because the attacker needs this layout and a repository without a `.mvn` folder.

**Correction**

- J3: the checkout and the folder with the files of the build job lie next to each other, and
  neither contains the other. Maven is started in the folder of the checkout that contains its POM.
  For the dedicated POM, this is `publish/`, because a start above it with `--file=publish/pom.xml`
  loaded the `.mvn` folder of the repository (001-FC-07). The reason belongs in the same row.
- The rule for GitLab: the job makes its checkout outside of the project folder, and changes into
  the folder with the POM before it calls Maven.
- The sample "files of the build job" runs the documented commands with the folders of each example,
  in a repository without `.mvn`, and with files that contain a `.mvn/jvm.config` or
  `.mvn/extensions.xml` that would leave a trace.

#### [MEDIUM] On GitLab, the build job may be able to set variables of the publication job

- **Finding ID**: SEC-004
- **Location**: `specs/003-publish-sbom/contracts/publication-job.md:39`, `specs/003-publish-sbom/contracts/publication-job.md:80-81`
- **Evidence Provenance**: unverified
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-454: External Initialization of Trusted Variables or Data Stores
- **CVSS Score**: 5.4 (Medium), `CVSS:3.1/AV:N/AC:H/PR:N/UI:N/S:C/C:L/I:L/A:N`
- **ASVS 4.0.3**: V1.14.1
- **ATT&CK**: T1528 (Steal Application Access Token), T1677 (Poisoned Pipeline Execution)
- **Security Task**: TASK-SEC-004
- **Status**: New. The variables of J6 come from the trials for 003, second session, F-001

**What the plan says**

- "It takes over no variable from the build job" (`publication-job.md:39`)
- "This job has no report of the type `dotenv`, because its variables would replace those of the
  publication job." (`publication-job.md:80-81`)

**Why this is not enough**

The rule relies on the configuration alone. But the code of the build holds the job token of its
job, and GitLab documents that a script can upload an artifact with this token. The types of this
request include `dotenv`. With such a report, the build could hand `MAVEN_ARGS`, `JAVA_TOOL_OPTIONS`
or `LD_PRELOAD` to the job with the token. These variables win over those of `.gitlab-ci.yml`,
`inherit` does not stop them, and no text rule notices them.

**What was tried**

The upload itself was not tried, because it needs a GitLab server. No page says whether GitLab
accepts a report that the job does not declare. A trial on Linux showed that `env -i` in the
publication job comes too late: this program itself already loads the library that `LD_PRELOAD`
names.

**Impact and severity**

If it works, a compromised dependency of the build gets the token, although the separate job exists
to prevent this. If GitLab refuses the upload, this finding falls away.

**Correction**

1. Try it once on a GitLab project: a build job without a declared report sends a `dotenv` file with
   its job token. Also try whether a job token can read the list of the jobs of its own pipeline,
   because two pages of GitLab contradict each other. Write the results into R24, and add both
   trials to the checks by hand in `docs/release.md`.
2. If the upload works, `needs` names the build job with `artifacts: false`, and the text rules ask
   for this line. GitLab then hands over neither files nor variables. The publication job fetches
   the archive of exactly this build job itself, without a stored access token, and unpacks it next
   to the checkout. It finds the number of the build job in the list of the pipeline, because a
   download by the name of the branch gives the archive of the last successful pipeline.
3. Everyone can download the archive of a public pipeline. For private projects, GitLab documents
   the download with a job token only for its paid plans, so the page names another way for private
   projects without one, for example the package registry.
4. If this effort is too large, the owner decides whether the risk is accepted. J6 and the page for
   GitLab then say that the rule does not hold there, and FR-018 and SC-004 of 001 get this
   exception.

#### [MEDIUM] The plugin sends the password of the proxy in readable form, even if the proxy offers a safer login

- **Finding ID**: SEC-006
- **Location**: `specs/003-publish-sbom/research.md:589-590`, `specs/003-publish-sbom/research.md:603-604`, `specs/003-publish-sbom/contracts/pia-sbom-upload.md:100`, `specs/003-publish-sbom/contracts/identity-token.md:169`, `specs/003-publish-sbom/contracts/messages.md:174`
- **Evidence Provenance**: tested
- **OWASP Category**: A04:2025-Cryptographic Failures
- **CWE**: CWE-319: Cleartext Transmission of Sensitive Information
- **CVSS Score**: 5.3 (Medium), `CVSS:3.1/AV:A/AC:H/PR:N/UI:N/S:U/C:H/I:N/A:N`
- **ASVS 4.0.3**: V9.2.2
- **ATT&CK**: T1040 (Network Sniffing)
- **Security Task**: TASK-SEC-006
- **Status**: New

**What the plan says**

- "If the proxy has a user name, the plugin sends it the header for Basic authentication."
  (`research.md:589-590`)
- "Maven itself sends the same password to the same proxy in the same way." (`research.md:603-604`)

**Why this is not enough**

The second sentence is wrong. Maven waits until the proxy asks for a login, and uses Digest or NTLM
if the proxy offers one of them. The plugin puts the user name and the password into its first
request, only encoded with Base64.

To do this, it sets the property `jdk.http.auth.tunneling.disabledSchemes` of the JDK to an empty
value, which switches off a protection. The JDK reads this property only once. The protection
therefore stays off for the whole Java process, although the plugin removes the property again.

**What was tried**

| The proxy offers | Maven 3.9.0, 3.9.16 and 3.10.3 | The plugin as planned |
| --- | --- | --- |
| Digest or NTLM, also next to Basic | First request without a login, then Digest or NTLM | Readable password in the first request |
| Basic, alone or next to Negotiate | First request without a login, then Basic | Readable password in the first request |
| Only Negotiate | No login | Readable password in the first request |

The token never reached the proxy. The order that is proposed below worked on Java 17, 21 and 25: a
407 without a login, the offered methods were visible, the body had not been asked for, and the
second call succeeded.

**Impact and severity**

Behind a proxy with Digest or NTLM, somebody who can listen between the CI job and the proxy reads a
password that Maven protects. With NTLM, it is often the password of an account in the directory of
the company.

Medium, because the attacker needs a place in this network, and with a proxy that offers only Basic,
Maven sends the same password.

**Correction**

- R16 and R14: the first request to a proxy contains no login. If the proxy answers 407 before the
  client has asked for the body, and offers Basic but neither Digest nor NTLM, the plugin makes the
  call once more with the login. Both calls count as one attempt and share the time limit for the
  connection, so the 403 seconds in `identity-token.md:97` stay right.
- If the proxy offers Digest or NTLM, or no Basic, the plugin sends no login and stops. The message
  names the methods and says that the password was not sent. If the proxy also offers Basic, the
  message names the property of the JDK: with an empty value, the plugin logs in with Basic, and the
  password travels in readable form. Otherwise it says that the plugin supports only Basic.
- The plugin empties this property only if Maven names a user for a proxy of this run, and R16 says
  that this lasts as long as the Java process.
- The sentence about Maven is corrected. The rows for 407 in the contracts for the upload, the token
  and the messages follow, and the data model keeps the offered methods. `research.md:1176` and the
  page about the proxy say that a proxy with Basic next to Digest or NTLM now needs the property.
- Test: the proxy of the mock offers Basic, Digest, NTLM, Digest with Basic, and Negotiate with
  Basic. The test fails if a first request contains a login or if a proxy that offers Digest or NTLM
  receives the password.

#### [MEDIUM] The settings for GitHub Packages neither limit it to this plugin nor notice a replaced version

- **Finding ID**: SEC-007
- **Location**: `specs/003-publish-sbom/contracts/publication-job.md:25`, `specs/003-publish-sbom/spec.md:674-678`, `specs/003-publish-sbom/spec.md:927-930`
- **Evidence Provenance**: tested
- **OWASP Category**: A08:2025-Software or Data Integrity Failures
- **CWE**: CWE-494: Download of Code Without Integrity Check, CWE-829: Inclusion of Functionality from Untrusted Control Sphere
- **CVSS Score**: 4.4 (Medium), `CVSS:3.1/AV:N/AC:H/PR:H/UI:N/S:C/C:L/I:L/A:N`
- **ASVS 4.0.3**: V10.3.2, V14.2.4
- **ATT&CK**: T1195.001 (Compromise Software Dependencies and Development Tools), T1195.002 (Compromise Software Supply Chain), T1528 (Steal Application Access Token)
- **Security Task**: TASK-SEC-007
- **Status**: New. The correction of 003, second session, F-005 is in the plan, but does not reach
  its aim

**What the plan says**

- "They ask Maven Central first, so that GitHub Packages supplies only this plugin"
  (`publication-job.md:25`)
- "an administrator can delete versions" (`003/spec.md:927-930`)

**Why this is not enough**

- **Other files.** Maven asks the repositories of the settings in their order, and those of the POM
  after them. GitHub Packages therefore supplies every file that Maven Central does not have or does
  not deliver at this moment, for example an extension that only the repository of a company has.
  Everyone with write access to the repository of the plugin can publish there.
- **A replaced version.** An administrator can delete a test version that has at most 5,000
  downloads, and the documentation of GitHub implies that other files can then come under the same
  number. The plan relies on the signature, but the job downloads the plugin again in every run, and
  the signature is checked only by hand.

**What was tried**

A folder on the same computer stood in for GitHub Packages. The registry itself was not tried,
because this would mean publishing something.

| Situation | Maven 3.9.0, 3.9.16 and 3.10.3 |
| --- | --- |
| Settings as planned, an extension that Maven Central does not have | The foreign extension from GitHub Packages ran and saw the token variable. No warning |
| The same with the group filter | The extension of the project ran |
| Another plugin under the same number, strict checksums | It ran. No warning |
| The same, with a checksum in the checkout that Maven has to compare | The job stopped before the plugin ran. 3.9.0 compares only SHA-1 |

**Impact and severity**

Foreign code runs next to the token of a project that follows the documentation. A replaced version
reaches every such project with its next run. Medium, because the attacker needs rights in the
repository of the plugin, and only projects with a version from GitHub Packages are concerned.

**Correction**

- `settings-github-packages.xml` has a mirror for `*,!github`, names Maven Central before GitHub
  Packages, and comes with a file `groupId-github.txt` that contains only the groupId of the plugin.
  The two options of the group filter are those of SEC-001. This combination worked with the three
  versions of Maven. The sentence in FR-033 is then true.
- A project whose parent POM or extension lies in a repository of its own leaves this one out of the
  mirror too (`*,!github,!company`) and adds a second filter file. Without them, the job stopped in
  the trial.
- A maintainer has compared the JAR and the POM of the plugin once with the immutable GitHub
  Release. Their SHA-1 checksums then stand in a file `checksums.sha1` in the reviewed commit, and
  Maven's trusted checksums refuse other files. SHA-1 is enough here, because an attacker would have
  to find another file with the checksum of an existing one.
- This needs no script, only four options:
  `-Daether.artifactResolver.postProcessor.trustedChecksums=true`,
  `-Daether.trustedChecksumsSource.summaryFile=true`,
  `-Daether.trustedChecksumsSource.summaryFile.originAware=false` and
  `-Daether.trustedChecksumsSource.summaryFile.basedir=<absolute folder>`. With a relative folder,
  or with a file `checksums.sha256` instead, they compared nothing in the trials and gave no
  warning.
- If the owner does not want this effort, the text next to the file says that such a version can be
  replaced under its number and is meant only for a test server.
- Tests: GitHub Packages holds a foreign copy of a file that otherwise only the repository of the
  project has, and in a second case a replaced JAR under the same number. Neither may run. A look at
  the text of the example is not enough, because Maven gives no warning if the filter file is
  missing or a checksum is not compared.

#### [LOW] A project's own product name is ignored if another plugin replaces its POM during the build

- **Finding ID**: SEC-011
- **Location**: `specs/003-publish-sbom/research.md:169-171`, `specs/003-publish-sbom/data-model.md:120-121`, `specs/003-publish-sbom/spec.md:427-429`
- **Evidence Provenance**: tested
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-1025: Comparison Using Wrong Factors
- **CVSS Score**: 3.1 (Low), `CVSS:3.1/AV:N/AC:H/PR:L/UI:N/S:U/C:N/I:L/A:N`
- **ASVS 4.0.3**: V11.1.5
- **ATT&CK**: none
- **Security Task**: TASK-SEC-011
- **Status**: New. It limits the remedy for 003, second session, F-004 (AR-001, FC-34)

**What the plan says**

- "compares this with the source of the project's original model" (`research.md:169-171`)
- "With another origin, they are ignored and named in the log" (`data-model.md:120-121`)
- "the second repository registers another name and sets it in its own list" (`003/spec.md:427-429`)

**Why this is not enough**

Maven's guide for `${revision}` asks for the Flatten Maven Plugin. From version 1.3.0 on, it
replaces the original model of the project by one without sources, and the POM file as well. A name,
a version or a selection in the project's own POM then counts as inherited and is ignored. The plan
names no plugin that does this.

**What was tried**

A small goal made the same calls as the Flatten plugin, whose source was read. The real plugin was
not run. With the three versions of Maven, the name in a project's own POM and the selection in a
module's own POM were ignored. With 3.9.16 and a local server, the SBOM was really stored under the
artifactId, and the build succeeded.

**Impact and severity**

The remedy for AR-001 of 003 fails: the second repository has its own name, but still replaces the
SBOM of the first one. Low, because this happens only if the publication runs in the same Maven run
as that plugin, not in the separate job.

**Correction**

- R3 takes the project's own POM from the place of `artifactId` in the effective model, because no
  project can inherit it. This place stayed right in the trials.
- R4 and the data model take the path and the folder of the project from the same place. If this
  place is missing, the plugin stops before it obtains a token.
- R4 also says how the plugin compares a project with the modules that a POM names. If it compares
  the POM files, a module that is started alone counts as a root project after such a replacement,
  and publishes an SBOM that only its parent selects (seen with 3.9.16).
- If an inherited element is ignored, the property in the project's own POM counts. The plan does
  not say this, and in a trial the project's own name was lost in this way even without another
  plugin.
- Samples with the real Flatten plugin and `${revision}`: a project with a name of its own (FC-34),
  a module with a selection of its own, and a module that is started alone.

### Verified Vulnerabilities

None. There is no code yet, so no vulnerability can be verified. "Tested" shows how Maven, the JDK
or a tool behaves with the rules of the plan.

## Status of Earlier Findings

Every earlier finding was compared with the current plan again. "Closed" means that the plan
contains a rule and a test for it, not that code exists.

| Earlier finding | Status today | Evidence in the current plan |
| --- | --- | --- |
| 001, F-001: build code reaches the token through what the job takes over | Reopened in part: three ways on GitLab (SEC-002, SEC-003, SEC-004) and the source of the plugin (SEC-001). Closed for caches and shared workspaces | `specs/003-publish-sbom/contracts/publication-job.md:34-39`, `specs/003-publish-sbom/plan.md:400-404` |
| 001, F-002: extensions run in the publication job | Accepted risk (AR-001 of 001), active. Its text leaves out libraries that a POM adds to the plugin (SEC-020) | `specs/003-publish-sbom/contracts/publication-job.md:133-142`, `specs/003-publish-sbom/plan.md:405-408` |
| 001, F-003: a token for one installation is valid at another one | Closed: no default audience, a warning, and an audience of its own for each test server | `specs/003-publish-sbom/contracts/identity-token.md:123-134`, `specs/003-publish-sbom/plan.md:409-413` |
| 001, F-004: every job of a Jenkins instance gets the token | Accepted risk (AR-002 of 001), active | `specs/003-publish-sbom/contracts/publication-job.md:91-108`, `specs/003-publish-sbom/plan.md:414-416` |
| 001, F-005: unreviewed branches can publish | Closed for branches. On GitLab, the texts do not name two more groups that can publish (SEC-020) | `specs/003-publish-sbom/contracts/publication-job.md:41`, `specs/003-publish-sbom/contracts/publication-job.md:59-65`, `specs/003-publish-sbom/contracts/publication-job.md:78-79`, `specs/003-publish-sbom/contracts/publication-job.md:173` |
| 003, first session, F-001: SBOM under the wrong version | Closed. SEC-021 concerns where the version comes from with the dedicated POM | `specs/003-publish-sbom/data-model.md:176-177`, `specs/003-publish-sbom/plan.md:346-349` |
| 003, first session, F-002: release of a commit that nobody approved | Reopened in part: the approval is checked only for the tagged commit (SEC-008) | `specs/003-publish-sbom/contracts/ci-and-release.md:165-179`, `specs/003-publish-sbom/plan.md:350-354` |
| 003, first session, F-003: an unreadable skip or dry-run option counts as "no" | Closed for values. A misspelled property in a POM stays unnoticed (SEC-022) | `specs/003-publish-sbom/contracts/maven-goal.md:60-71`, `specs/003-publish-sbom/plan.md:355-358` |
| 003, first session, F-004: SBOM of a module stored as the whole product | Closed. SEC-011 and SEC-022 concern rarer cases | `specs/003-publish-sbom/research.md:412-442`, `specs/003-publish-sbom/plan.md:359-363` |
| 003, first session, F-005: build dependencies reach the signing key | Closed for foreign code. The configuration of the release plugins is open (SEC-005) | `specs/003-publish-sbom/contracts/ci-and-release.md:150-163`, `specs/003-publish-sbom/contracts/ci-and-release.md:195-233`, `specs/003-publish-sbom/plan.md:364-366` |
| 003, second session, F-001: compromised files and caches in the next job | Reopened in part on GitLab (SEC-002, SEC-003, SEC-004) | `specs/003-publish-sbom/contracts/publication-job.md:36-38`, `specs/003-publish-sbom/contracts/ci-and-release.md:25-26`, `specs/003-publish-sbom/plan.md:367-371` |
| 003, second session, F-002: a commit brings its own release workflow | Closed. Two cases can only be tried by hand on GitHub | `specs/003-publish-sbom/contracts/ci-and-release.md:321-336`, `specs/003-publish-sbom/contracts/ci-and-release.md:377-378`, `specs/003-publish-sbom/plan.md:372-373` |
| 003, second session, F-003: an SBOM is published although the job said no | Closed | `specs/003-publish-sbom/contracts/publication-job.md:128-131`, `specs/003-publish-sbom/contracts/maven-goal.md:67-72`, `specs/003-publish-sbom/plan.md:374-376` |
| 003, second session, F-004: the same name in two repositories | Accepted risk (AR-001 of 003), active. A name of its own does not help if another plugin replaces the POM (SEC-011) | `specs/003-publish-sbom/contracts/publication-job.md:182`, `specs/003-publish-sbom/plan.md:377-379` |
| 003, second session, F-005: GitHub Packages as an additional source | Reopened in part: the settings do not limit GitHub Packages to this plugin (SEC-007) | `specs/003-publish-sbom/contracts/publication-job.md:25`, `specs/003-publish-sbom/contracts/publication-job.md:191` |
| 003, second session, F-006: a later upload replaces the SBOM of a release | Accepted risk (AR-001 of 003), active. The messages and the texts exist | `specs/003-publish-sbom/contracts/messages.md:167`, `specs/003-publish-sbom/contracts/publication-job.md:183`, `specs/003-publish-sbom/plan.md:380-382` |
| 003, second session, F-007: a wrong latest mark cannot be corrected | Closed as far as the plugin can: message and text | `specs/003-publish-sbom/contracts/messages.md:168`, `specs/003-publish-sbom/contracts/publication-job.md:184`, `specs/003-publish-sbom/plan.md:383-385` |
| 003, second session, F-008: SBOM of an abandoned staging | Reopened in part: another repository in a POM can still supply the wrong file (SEC-001) | `specs/003-publish-sbom/contracts/publication-job.md:144-167`, `specs/003-publish-sbom/plan.md:386-389` |
| 003, second session, F-009: a failed upload to GitHub Packages cannot be repeated | Closed | `specs/003-publish-sbom/contracts/ci-and-release.md:283-305`, `specs/003-publish-sbom/plan.md:390-394` |
| 003, second session, F-010: nothing shows what PIA has received | Closed for the foreseen failures. SEC-015 concerns the others | `specs/003-publish-sbom/contracts/messages.md:96-108`, `specs/003-publish-sbom/data-model.md:183-192` |

### Accepted Risks

The owner of the project has accepted these risks. This report counts a risk as active until its
entry names four things: the responsible person, the reason, the date of the next review and the
event that ends it (SEC-014). They are not part of the numbers above. None of them is higher than
medium, so the overall risk stays the same.

| Risk | Where | Score of the risk | What is missing |
| --- | --- | --- | --- |
| AR-002 of 001: every job of a Jenkins instance can publish for the project | `specs/001-secure-token-handling/spec.md:318-320` | Medium 6.4, `CVSS:3.1/AV:N/AC:L/PR:L/UI:N/S:C/C:L/I:L/A:N` | Responsible person, date of the next review. The entry already names the event that ends it: PIA accepts tokens that are limited to a folder, which it refuses today |
| AR-001 of 001: extensions of the project and its parents can take the token | `specs/001-secure-token-handling/spec.md:311-317` | Medium 5.4, `CVSS:3.1/AV:N/AC:H/PR:N/UI:N/S:C/C:L/I:L/A:N` | Responsible person, date of the next review, event that ends it |
| AR-001 of 003: two repositories with the same product name replace each other's SBOM | `specs/003-publish-sbom/spec.md:940-945` | Low 3.5, `CVSS:3.1/AV:N/AC:H/PR:L/UI:N/S:C/C:N/I:L/A:N` | Responsible person, date of the next review, event that ends it |
| No red team for 002 (`[red-team-skipped]`) | `specs/003-publish-sbom/plan.md:95-97` | None, a decision about the process | Responsible person, date of the next review, event that ends it. This review has covered the workflows of 002 |

## Confirmed Secure Patterns

These decisions are sound. They need no change, except where the last column names a finding.

| Pattern | Evidence | Open finding |
| --- | --- | --- |
| The token goes only to the configured address over HTTPS. No redirect is followed, and the address that PIA returns is only shown | `specs/003-publish-sbom/contracts/maven-goal.md:84-96`, `specs/003-publish-sbom/contracts/pia-sbom-upload.md:90`, `specs/003-publish-sbom/contracts/pia-sbom-upload.md:107-117` | None |
| The plugin uses its own TLS context and asks for the check of the host name. The property of the JDK that switches this check off, and a default TLS context that another plugin has replaced, have no effect. R15 names the settings of the Java process that still count | `specs/003-publish-sbom/research.md:567-583` | SEC-016 |
| One token for each SBOM, obtained as late as possible, kept only in memory, and no silent change to a second source | `specs/003-publish-sbom/contracts/identity-token.md:25-41`, `specs/003-publish-sbom/contracts/identity-token.md:136-148` | None |
| A token without a signature, for another audience or in another form is never sent | `specs/003-publish-sbom/contracts/identity-token.md:101-121` | None |
| The body of an upload can be handed out only once. This also stops the repeats that the JDK makes by itself | `specs/003-publish-sbom/research.md:504-536`, `specs/003-publish-sbom/contracts/pia-sbom-upload.md:95-105` | SEC-016 |
| The result is "unknown" whenever the plugin cannot be certain, and it is never repeated automatically | `specs/003-publish-sbom/contracts/pia-sbom-upload.md:55-105` | SEC-015 |
| All SBOMs and options are checked before the first token. Nothing is sent if a module has failed, or if one option cannot be read | `specs/003-publish-sbom/plan.md:136-152`, `specs/003-publish-sbom/contracts/maven-goal.md:54-82` | SEC-022 |
| The plugin stops before it obtains a token if a network trace of Java would print it. It cannot see a trace that another plugin of the same run has switched on and hidden again (R17) | `specs/003-publish-sbom/research.md:616-636` | None |
| Texts from outside are cleaned, including the commands that a CI platform reads from a log. A text of a server that contains a piece of the token is left out | `specs/003-publish-sbom/contracts/messages.md:9-36` | SEC-015 |
| JSON is read with a limit for its depth. A member that the plugin reads is refused if it occurs twice, and so is content behind the value. No part of a wrong file is quoted | `specs/003-publish-sbom/research.md:271-338` | None |
| One runtime dependency with one file. The larger alternatives were compared, and their reasons are recorded | `specs/003-publish-sbom/research.md:271-305` | None |
| The publication job runs apart from the build, takes over only regular files named `bom.json`, and restores no cache | `specs/003-publish-sbom/contracts/publication-job.md:30-51` | SEC-001, SEC-002, SEC-003, SEC-004 |
| Workflows start without rights, use actions pinned to a commit, and share no cache. No trigger runs foreign code with a secret, an identity token or a right to write | `specs/003-publish-sbom/contracts/ci-and-release.md:21-29` | SEC-009 |
| No build code runs next to the signing key or the Maven Central token. The job `verify`, which runs before the signing job, refuses a POM with a parent, module, profile, build extension or repository | `specs/003-publish-sbom/contracts/ci-and-release.md:195-233` | SEC-005 |
| A second maintainer authorizes each release, and the job itself checks this. The package is checked before Maven Central publishes it, and the files on GitHub Packages are read back and compared | `specs/003-publish-sbom/contracts/ci-and-release.md:209-215`, `specs/003-publish-sbom/contracts/ci-and-release.md:259-289`, `specs/003-publish-sbom/contracts/ci-and-release.md:321-342` | SEC-008 |
| The output of every sample build is searched for the tokens, also for pieces, Base64 forms and contents of archives | `specs/003-publish-sbom/research.md:851-868` | None |

## What Was Checked

| Question of the review | Answer |
| --- | --- |
| Are the security requirements reflected in the plan? | Yes. The plan checks each of the nine principles, and each of the 66 failure cases has a planned test or a check by hand. Three protections of the connection have no test (SEC-016) |
| Are trust boundaries and threats documented? | Mostly. They are spread over the assumptions of 001 and 003 and over R15 and R17. FR-044 asks for diagrams that show which code can reach the token. The repositories that Maven asks are missing (SEC-001) |
| Are authentication, authorization and session safe? | In the plugin, yes: OIDC only, no session, and the decision belongs to PIA. Open are foreign code next to the token in the documented jobs (SEC-001 to SEC-004, SEC-007) and the login at a proxy (SEC-006) |
| Data flow, privacy and minimization? | The plugin sends only the token and the four fields of the contract (FR-020), and shows nothing of the token except its audiences. FR-044 asks for diagrams that show who receives what |
| Dependencies and platforms? | One runtime dependency, pinned actions, no list of platforms in the plugin. Open: SEC-007 and SEC-009 |
| Validation, logging and error handling? | Explicit, except for unforeseen errors (SEC-015) and three facts that the log leaves out (SEC-022) |
| Secrets and hardening? | The rules for the release are strict. Open: the configuration of the release plugins (SEC-005), the password of a proxy (SEC-006), a token file that is left behind (SEC-010), a stolen or revoked key (SEC-012), and the old repository after a move (SEC-013) |
| Are the mappings verified? | Yes. Each identifier was looked up in the official list. The OWASP category is the one whose official CWE list contains the CWE of the finding, or one of its two, if there is such a list. "None fits" stands where a list has no suitable entry |
| Pitfalls of the ecosystem? | Many are covered by trials (R1 to R5, R12 to R17). Not covered: the order of the repositories (SEC-001), libraries that a POM adds to a plugin (SEC-020), plugins that replace the POM (SEC-011), and global settings on GitLab (SEC-003) |
| Are ambiguous decisions left for later? | Two in the plan, and both have a safe default: the roles that count as maintainer, and the name of the namespace. This report adds those under "Next Steps" |
| Was the historical status checked again? | Yes, for all 20 earlier findings and for the accepted risks. Five findings are open again in part |

## Integrations

The review command can use two optional tools. Neither is installed in this project.

- **Architecture Guard**: not installed in this project. Its review was skipped.
- **flash-mem**: not installed, and the folder `.specify/extensions/security-review/docs/memory/`
  does not exist. The documents were read directly.

## Next Steps

1. Correct the plan and its contracts before `/speckit-tasks`, the medium findings first.
2. Try on GitLab whether a build job can upload a report that it does not declare. This decides
   SEC-004.
3. The owner decides: who is responsible for each accepted risk and when it is looked at again
   (SEC-014), whether AR-001 of 001 also covers libraries that a POM adds to the plugin (SEC-020),
   whether the risk of SEC-004 is accepted if the trial confirms it and the correction is too much
   effort, how much a version from GitHub Packages has to be checked (SEC-007), who answers reports
   of weaknesses (SEC-018), and whether a product name on the command line follows the rule for a
   version if several SBOMs are selected (SEC-022).
4. Repeat this review with `/speckit-security-review-tasks` when `tasks.md` exists.
