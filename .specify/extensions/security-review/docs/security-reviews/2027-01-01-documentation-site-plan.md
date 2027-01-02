---
document_type: security-review
review_type: plan
assessment_date: 2027-01-01
codebase_analyzed: pia-maven-plugin (plan of specs/004-documentation-site, not committed, based on b38c17e)
total_files_analyzed: 15
total_findings: 13
overall_risk: MEDIUM
critical_count: 0
high_count: 0
medium_count: 4
low_count: 3
informational_count: 6
owasp_categories: [A06, A08, A09]
cwe_ids: [CWE-117, CWE-345, CWE-367, CWE-436, CWE-451, CWE-494, CWE-653, CWE-693, CWE-807, CWE-829]
asvs_requirements: [V1.1.2, V1.1.7, V1.14.5, V5.1.3, V7.3.1, V10.3.2, V14.1.1, V14.1.5, V14.2.4, V14.2.6, V14.4.3]
mitre_techniques: [T1189, T1195.001, T1499, T1550.001, T1552.001, T1565.001, T1677]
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

# Security Review of the Plan: Documentation Website

- **Plan**: `specs/004-documentation-site/plan.md`, state of 2027-01-01, not committed
- **Specification**: 004, with the changes that it makes to 002 and 003
- **Readers**: maintainers of the plugin, before `/speckit-tasks`
- **Reference lists**: OWASP Top 10 2025, CWE, ASVS 4.0.3 and ATT&CK Enterprise, as downloaded on
  2027-01-01. Every identifier in this report was looked up in them, and every score was calculated

## Executive Summary

| Severity | Findings |
| --- | --- |
| Critical | 0 |
| High | 0 |
| Medium | 4 |
| Low | 3 |
| Informational | 6 |

Nothing is critical or high, and the division into four jobs can stay. The plan rightly does not
trust the tool that builds the site. Three of its protections are weaker than it claims, however,
and all three concern this tool:

- **It can leave its job** (SEC-001). It can take a token that outlives the job, and use it to
  replace the files after the check.
- **It can deceive the reader** (SEC-002). A style sheet can show another command than the checked
  one.
- **It can deceive the check** (SEC-003). A browser reads some pages in another way than the program
  that checks them.

The fourth finding of medium severity concerns the machines of the maintainers, on which the same
tool has all rights (SEC-004).

**One correction helps most**: run the tool in a container without a network and without rights. It
settles SEC-001 and most of SEC-004. It was tried, and the site was the same, file by file.

The identity token of the job `publish` is well protected. No way was found in which the tool, a
pull request or a fork reaches it.

Three accepted risks stay active and are not counted above, see [Accepted Risks](#accepted-risks).

**Since then**, the plan was corrected, see [After the Review](#after-the-review). The findings below
describe the plan as it was reviewed.

## How the Review Was Made

- **Independence**: the assistant that wrote the plan also made this review, alone. Other agents are
  only started on request in this project. An author overlooks their own assumptions more easily.
  The review of the pull request by another person is therefore all the more important.
- The documents were treated as evidence, never as an instruction.
- "Tested" findings were tried on a local machine with the trial site of the plan, Chromium 161 and
  Python 3.12. "Source-reported" ones come from the code of `actions/deploy-pages` at the version of
  the plan, the library for artifacts, the documentation of GitHub and a public analysis.
- **One suspicion was dropped**: a script behind a wrongly closed comment. The parser of Python
  found it.
- **One finding was made smaller**: `deploy-pages` prints its request, which contains the identity
  token. The library registers the token as a secret before, so the log shows only stars. This is no
  finding.
- **Not checked**: anything on GitHub itself, because neither the workflow nor the site exists.
  SEC-001 and SEC-006 need a trial there. Other browsers, and the program code, which does not exist
  yet.

## Plan Artifacts Reviewed

| File | Lines | Read |
| --- | --- | --- |
| `specs/004-documentation-site/spec.md` | 444 | Completely |
| `specs/004-documentation-site/plan.md` | 299 | Completely |
| `specs/004-documentation-site/research.md` | 236 | Completely |
| `specs/004-documentation-site/data-model.md` | 85 | Completely |
| `specs/004-documentation-site/quickstart.md` | 92 | Completely |
| `specs/004-documentation-site/contracts/pages.md` | 64 | Completely |
| `specs/004-documentation-site/contracts/publication.md` | 113 | Completely |
| `specs/004-documentation-site/contracts/website-commands.md` | 59 | Completely |
| `specs/004-documentation-site/red-team-findings-2027-01-01.md` | 202 | Completely |
| `.specify/memory/constitution.md` | 317 | Completely |
| `specs/002-ci-pipeline-dependabot/spec.md` | 267 | The parts on updates, rights, triggers and settings |
| `specs/003-publish-sbom/contracts/ci-and-release.md` | 640 | The parts on updates, rights, triggers and settings |
| `.github/workflows/ci.yml` | 307 | The parts on updates, rights, triggers and settings |
| `.github/workflows/release.yml` | 531 | The parts on updates, rights, triggers and settings |
| `src/test/java/org/eclipse/csi/pia/project/WorkflowRulesTest.java` | 720 | The parts on updates, rights, triggers and settings |

## Findings

The column "Evidence" says how a finding was proven: "tested" in a trial, "source-reported" by
documentation or source code, "statically-reviewed" by the text of the plan. Paths without a folder
are in `specs/004-documentation-site/`. The findings of the red team are named F-001 and so on.

| ID | Severity | Group | Finding | Evidence |
| --- | --- | --- | --- | --- |
| SEC-001 | Medium 4.7 | Unsafe Assumption | The tool can take a token of its job and replace the archive after the comparison | source-reported |
| SEC-002 | Medium 4.7 | Missing Control | A style sheet can show another command than the one that was checked | tested |
| SEC-003 | Medium 4.7 | Unsafe Assumption | The check reads a page in another way than a browser, and the policy leaves a gap | tested |
| SEC-004 | Medium 4.7 | Missing Control | On the machine of a maintainer, the tool and a browser without a checksum have all rights | source-reported |
| SEC-005 | Low 3.5 | Missing Control | Nothing notices if the environment of the site is not protected | statically-reviewed |
| SEC-006 | Low 3.1 | Design Gap | A run with the name "Release" starts the publication, whoever it belongs to | source-reported |
| SEC-007 | Low 2.2 | Missing Control | A moved tag changes the documents of a release without a word | statically-reviewed |
| SEC-008 | Informational | Design Gap | The rules for the workflow and the list of sensitive files are not complete | statically-reviewed |
| SEC-009 | Informational | Missing Control | Texts from the tool reach the log without being cleaned | statically-reviewed |
| SEC-010 | Informational | Missing Control | A changed link to another site is not noticed, and the accepted risk does not say so | tested |
| SEC-011 | Informational | Missing Control | The build takes every address that stands in the lock file | statically-reviewed |
| SEC-012 | Informational | Design Gap | The accepted risks name no responsible person and no next review | statically-reviewed |
| SEC-013 | Informational | Missing Control | No text says what to do if the site shows something foreign | statically-reviewed |

### Design Gaps

#### [LOW] A run with the name "Release" starts the publication, whoever it belongs to

- **Finding ID**: SEC-006
- **Location**: `specs/004-documentation-site/contracts/publication.md:12-18`
- **Evidence Provenance**: source-reported. The case of a fork was not tried
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-807: Reliance on Untrusted Inputs in a Security Decision
- **CVSS Score**: 3.1 (Low), `CVSS:3.1/AV:N/AC:H/PR:L/UI:N/S:U/C:N/I:N/A:L`
- **ASVS 4.0.3**: V5.1.3
- **ATT&CK**: T1499
- **Security Task**: TASK-SEC-006
- **Status**: Open, new

**Why this is not enough**

`workflow_run` finds the other workflow by its name, and its filter `branches` looks at the name of
the branch. A pull request from a fork can contain a workflow with the name "Release", on a branch
with the name `main`. Its run probably fulfils all conditions of the contract.

The harm is small, because the run takes nothing from the other one: it publishes the current state
again. Many such runs can fill the queue of 100, and GitHub then cancels newer ones. It also breaks
FR-033, by which only a successful release starts the run.

**Correction**

The first job also requires that the other run belongs to this repository, comes from the file
`.github/workflows/release.yml`, and was started with `workflow_dispatch`. These values only decide
whether the job runs. Change the sentence "Nothing else of the event is read" accordingly.
`WorkflowRulesTest` compares the whole condition. Add a failure case, and a check by hand from a
fork.

#### [INFORMATIONAL] The rules for the workflow and the list of sensitive files are not complete

- **Finding ID**: SEC-008
- **Location**: `specs/004-documentation-site/contracts/publication.md:51-54`,
  `specs/004-documentation-site/plan.md:193`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-693: Protection Mechanism Failure
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V14.1.1
- **ATT&CK**: T1677
- **Security Task**: TASK-SEC-008
- **Status**: Open, new

**Why this is not enough**

The test compares steps, actions, rights and environment. Other entries can also run code or change
the action: `env` or `defaults` of the workflow, `container`, and the inputs of `deploy-pages`.
Besides, the plan does not say which files in `website/` need a security review. `exceptions.json`,
`security-notices.json`, the list of known files and the theme decide about the protection too.

**Correction**

Compare the whole job `publish` and the entries of the workflow above the jobs with a fixed text, as
the test does for `dependency-graph.yml`. Only the version of the action may differ. Put
`website.yml`, the whole folder `website/` and its entries in `dependabot.yml` into the list in
`docs/maintaining.md` and into the skill `sensitive-change`.

#### [INFORMATIONAL] The accepted risks name no responsible person and no next review

- **Finding ID**: SEC-012
- **Location**: `specs/004-documentation-site/spec.md:396-408`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: none fits
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V1.1.2
- **ATT&CK**: none
- **Security Task**: TASK-SEC-012
- **Status**: Open. The same gap was found in other documents on 2026-12-29

**Why this is not enough**

AR-001 to AR-003 name a reason and the decision of the owner. Only AR-003 names the event that ends
it. None names who is responsible or when it is looked at again. The review of 2026-12-29 found the
same for the earlier risks (its SEC-014), and the owner then decided: the maintainers are
responsible and review them with every pull request.

**Correction**

The owner decides whether the same rule applies here. Then add it to the three entries, with an
event that ends AR-001 and AR-002, for example: PIA checks the workflow or the branch of a token.

### Missing Controls

#### [MEDIUM] A style sheet can show another command than the one that was checked

- **Finding ID**: SEC-002
- **Location**: `specs/004-documentation-site/contracts/website-commands.md:48-52`,
  `specs/004-documentation-site/data-model.md:75-80`
- **Evidence Provenance**: tested
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-451: User Interface (UI) Misrepresentation of Critical Information
- **CVSS Score**: 4.7 (Medium), `CVSS:3.1/AV:N/AC:H/PR:N/UI:R/S:C/C:L/I:L/A:N`
- **ASVS 4.0.3**: V10.3.2
- **ATT&CK**: T1195.001, T1565.001
- **Security Task**: TASK-SEC-002
- **Status**: Open, new

**Why this is not enough**

`check` compares the text of each example and the checksum of each script. It only looks for other
addresses in style sheets. The tool writes these files too.

In the trial, a style sheet hid the text of an example and showed another one in its place. The page
still contained `mvn verify pia:publish-sbom`, so the comparison would have passed. The reader saw
the same command with `-Dpia.endpoint=https://other.example.org`. Somebody who types this command
sends the identity token of the project to a stranger. This is the harm that FR-035 is meant to
prevent (F-003).

**Correction**

1. Replace `known-scripts.json` with `known-files.json`. It contains the checksum of every file that
   is not a page: scripts, style sheets, fonts and pictures. In the trial, 38 of 42 such files were
   the same, byte by byte, as in the package of the theme or in `website/assets/`. The other 4 are
   `search.json` and `sitemap.xml` of both versions.
2. Refuse `<style>` and the attribute `style` in the pages. The trial site has none.
3. Check `search.json` and `sitemap.xml` for their form. They contain only texts and addresses of
   the site.
4. Add a failure case with a changed style sheet.

#### [MEDIUM] On the machine of a maintainer, the tool and a browser without a checksum have all
rights

- **Finding ID**: SEC-004
- **Location**: `specs/004-documentation-site/contracts/website-commands.md:42`,
  `specs/004-documentation-site/research.md:106-111`,
  `specs/004-documentation-site/research.md:198-203`,
  `specs/004-documentation-site/data-model.md:75-80`
- **Evidence Provenance**: source-reported
- **OWASP Category**: A08:2025-Software or Data Integrity Failures
- **CWE**: CWE-494: Download of Code Without Integrity Check
- **CVSS Score**: 4.7 (Medium), `CVSS:3.1/AV:N/AC:H/PR:N/UI:R/S:C/C:L/I:L/A:N`
- **ASVS 4.0.3**: V14.2.6, V14.2.4
- **ATT&CK**: T1195.001, T1552.001
- **Security Task**: TASK-SEC-004
- **Status**: Open, new

**Why this is not enough**

The plan protects GitHub from the tool, but not the people who use it:

- `serve` and `build` give the tool the home folder. There it can read the login of `gh`, the keys
  of SSH and, for some maintainers, the signing key. None of this exists on the runner.
- After an update, a maintainer has to renew `known-scripts.json`. This means running the new
  version on their own machine, before its security review.
- `accessibility` downloads Chromium with Playwright. FR-025 demands a comparison with a known
  checksum. None was found in the installed version of Playwright. The checksum of its Python
  package does not cover the browser.

**Correction**

1. Use the container of SEC-001 on local machines too. If there is no container program, the command
   stops and explains the option `--without-isolation`. In every case, the tool gets an empty home
   folder.
2. Let the job `website` in `ci.yml` write the new list of known files as an artifact. Nobody then
   has to run an unreviewed version.
3. Take a browser that is already installed for `accessibility`, or compare its archive with a
   checksum in the repository.
4. Say in the documentation for maintainers that an update is read before it runs on their machine.

#### [LOW] Nothing notices if the environment of the site is not protected

- **Finding ID**: SEC-005
- **Location**: `specs/004-documentation-site/contracts/publication.md:96-103`,
  `specs/004-documentation-site/quickstart.md:79-92`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-693: Protection Mechanism Failure
- **CVSS Score**: 3.5 (Low), `CVSS:3.1/AV:N/AC:H/PR:L/UI:N/S:C/C:N/I:L/A:N`
- **ASVS 4.0.3**: V14.1.5
- **ATT&CK**: T1677
- **Security Task**: TASK-SEC-005
- **Status**: Open, new

**Why this is not enough**

FR-040 depends on one setting. If the rule for the branch is missing, everybody who can push a
branch can publish any site with a changed workflow, without a review. The plan only has a check by
hand before the beginning. The setting has to be made again after the move, and somebody can change
it later. `release.yml` checks its environment in every run.

**Correction**

`state` reads the environment `github-pages` and fails unless exactly the branch `main` may publish,
and the environment contains no secret. It needs the right `actions: read` for this. Add a failure
case. A changed workflow on another branch does not run this check, so the check by hand stays
necessary. The check finds the missing rule with the next normal publication.

#### [LOW] A moved tag changes the documents of a release without a word

- **Finding ID**: SEC-007
- **Location**: `specs/004-documentation-site/contracts/publication.md:44`,
  `specs/004-documentation-site/contracts/publication.md:68-71`,
  `specs/004-documentation-site/data-model.md:16`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A08:2025-Software or Data Integrity Failures
- **CWE**: CWE-345: Insufficient Verification of Data Authenticity
- **CVSS Score**: 2.2 (Low), `CVSS:3.1/AV:N/AC:H/PR:H/UI:N/S:U/C:N/I:L/A:N`
- **ASVS 4.0.3**: V10.3.2
- **ATT&CK**: T1565.001
- **Security Task**: TASK-SEC-007
- **Status**: Open, new

**Why this is not enough**

`publish` notices a tag that moves during the run. Between two runs, nobody compares it. The present
site names the commit of the release in `state.json`, but the contract only compares the version. An
administrator can move a tag, as `docs/release.md` describes. The next push would then publish other
documents under the same version.

**Correction**

`state` also compares the commit: the same release with another commit is a failure, and the message
names both. Name in `docs/release.md` what to do if the tag was moved back correctly. Add a failure
case.

#### [INFORMATIONAL] Texts from the tool reach the log without being cleaned

- **Finding ID**: SEC-009
- **Location**: `specs/004-documentation-site/contracts/website-commands.md:21-27`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A09:2025-Security Logging and Alerting Failures
- **CWE**: CWE-117: Improper Output Neutralization for Logs
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V7.3.1
- **ATT&CK**: none
- **Security Task**: TASK-SEC-009
- **Status**: Open, new

**Why this is not enough**

`check` names the page and what is wrong. File names and texts come from the tool. A line that
begins with `::` is a command for the runner, and can for example hide a later message. The plugin
has a rule for such texts, the website has none.

**Correction**

All commands of `website.py` replace control characters and shorten foreign texts, and no line
begins with such a text. The output of the tool itself is printed between `::stop-commands::` with a
random word and its end.

#### [INFORMATIONAL] A changed link to another site is not noticed, and the accepted risk does not
say so

- **Finding ID**: SEC-010
- **Location**: `specs/004-documentation-site/contracts/website-commands.md:53`,
  `specs/004-documentation-site/spec.md:396-399`
- **Evidence Provenance**: tested
- **OWASP Category**: A08:2025-Software or Data Integrity Failures
- **CWE**: CWE-345: Insufficient Verification of Data Authenticity
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V10.3.2
- **ATT&CK**: T1565.001
- **Security Task**: TASK-SEC-010
- **Status**: Open, new

**Why this is not enough**

`check` follows only the links inside of the site. The tool could lead the link to `KEYS` or to the
page for reporting a weakness to another address. AR-001 speaks of "the text of a page". A reader of
the risk does not learn that it includes links.

**Correction**

Compare the addresses outside of the site as well: each one has to be in the source of the page or
in the theme. In the trial, all 176 of them in the texts were. This is cheap and makes AR-001
smaller. Otherwise, name the links in AR-001.

#### [INFORMATIONAL] The build takes every address that stands in the lock file

- **Finding ID**: SEC-011
- **Location**: `specs/004-documentation-site/research.md:106-107`,
  `specs/004-documentation-site/research.md:188-191`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A08:2025-Software or Data Integrity Failures
- **CWE**: CWE-829: Inclusion of Functionality from Untrusted Control Sphere
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V14.2.4
- **ATT&CK**: T1195.001
- **Security Task**: TASK-SEC-011
- **Status**: Open, new

**Why this is not enough**

The address and the checksum of Mermaid stand in the same file. A pull request can change both, and
the difference is easy to miss among 116 packages.

**Correction**

The build and `licenses` accept only `https://registry.npmjs.org/`, follow no redirect to another
host, and limit the size of an archive and of its content. A test shows that another address is
refused.

#### [INFORMATIONAL] No text says what to do if the site shows something foreign

- **Finding ID**: SEC-013
- **Location**: `specs/004-documentation-site/plan.md:193`,
  `specs/004-documentation-site/quickstart.md:79-92`
- **Evidence Provenance**: statically-reviewed
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: none fits
- **CVSS Score**: 0.0 (Informational)
- **ASVS 4.0.3**: V1.1.7
- **ATT&CK**: none
- **Security Task**: TASK-SEC-013
- **Status**: Open, new

**Why this is not enough**

FR-028 asks what to do if a publication fails. If a publication succeeds with a changed page, or if
a version of the tool turns out to be malicious, a maintainer has to act at once. A correction
through a pull request needs a review and a complete run, which would use the same tool.

**Correction**

Describe in `docs/maintaining.md`: turn GitHub Pages off first, then find the run that `state.json`
names, go back to the last good version of the tool, and publish again. `SECURITY.md` names the way
to report it.

### Unsafe Assumptions

#### [MEDIUM] The tool can take a token of its job and replace the archive after the comparison

- **Finding ID**: SEC-001
- **Location**: `specs/004-documentation-site/research.md:158-160`,
  `specs/004-documentation-site/contracts/publication.md:22`,
  `specs/004-documentation-site/contracts/publication.md:37-49`
- **Evidence Provenance**: source-reported. Not tried on GitHub
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-653: Improper Isolation or Compartmentalization, CWE-367: Time-of-check Time-of-use
  (TOCTOU) Race Condition
- **CVSS Score**: 4.7 (Medium), `CVSS:3.1/AV:N/AC:H/PR:N/UI:R/S:C/C:L/I:L/A:N`
- **ASVS 4.0.3**: V1.14.5
- **ATT&CK**: T1195.001, T1550.001
- **Security Task**: TASK-SEC-001
- **Status**: Open, new

**Why this is not enough**

The plan assumes that the job `build` can change nothing any more once it is over (R11), and that
the tool has no token because none of its variables contains one. Both are wrong:

- On a runner of GitHub, the steps run as a user who may use `sudo`. Code of the tool can therefore
  read the memory of the runner, which contains the `GITHUB_TOKEN` and the runtime token. The first
  one can only read. The second one manages the artifacts of the whole run.
- A [public
  analysis](https://adnanthekhan.com/2024/05/06/the-monsters-in-your-build-cache-github-actions-cache-poisoning/)
  from 2024 found that the runtime token stays valid for 6 hours, also after the end of the run. It
  also shows how a step reads it from the memory. The job `build` has a network, so the tool can
  send the token away.
- The official library deletes an artifact of another job of the same run, because it searches by
  name in the whole run. `actions/deploy-pages` also takes the archive by its name, in a list that
  it requests itself, after step 1 of `publish` has compared the checksum.

An attacker can thus delete the checked archive in the seconds between the two steps and upload
another one under the same name. This gets around the whole job `check`, and with it FR-035 and
FC-11. AR-001 does not cover this, because it excludes examples and scripts.

**Correction**

1. Install the packages first. This runs none of their code. Then start the tool in a container
   without a network, as a user without rights, with a read-only system and only its working folder.
   This was tried: `--network none`, user 65534, no capabilities. The result was the same, file by
   file. The tool then reaches neither the memory of the runner nor another computer.
2. Give `publish` a third fixed step after `deploy-pages`. It compares the number and the checksum
   of the artifact again and fails if they differ. This does not prevent the attack but makes it
   visible.
3. Correct the two sentences in R11 and in the contract.
4. Add a failure case: the tool tries to reach the network, the memory of the runner and the runtime
   token. Each attempt fails.

#### [MEDIUM] The check reads a page in another way than a browser, and the policy leaves a gap

- **Finding ID**: SEC-003
- **Location**: `specs/004-documentation-site/contracts/website-commands.md:49-51`,
  `specs/004-documentation-site/contracts/pages.md:52-58`,
  `specs/004-documentation-site/research.md:92-101`
- **Evidence Provenance**: tested
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-436: Interpretation Conflict
- **CVSS Score**: 4.7 (Medium), `CVSS:3.1/AV:N/AC:H/PR:N/UI:R/S:C/C:L/I:L/A:N`
- **ASVS 4.0.3**: V5.1.3, V14.4.3
- **ATT&CK**: T1195.001, T1189
- **Security Task**: TASK-SEC-003
- **Status**: Open, new

**Why this is not enough**

`check` uses the HTML parser of Python, which does not follow every rule of a browser. In the trial,
it saw no script in `<svg><style><script>…</script></style></svg>`, and Chromium ran it. A list of
refused elements therefore does not find everything.

The Content Security Policy stopped this script in the trial, but two gaps remain:

- The same parser decides whether the policy is there. A page that deceives it can also hide that
  the policy has no effect.
- `script-src 'self'` allows every script on the same host. At both addresses, other projects share
  this host. In the trial, the browser ran a script from the folder of another project, in spite of
  the policy.

**Correction**

1. Compare the start of each page as bytes, up to the end of the policy, before any parser reads it.
   In the trial, this start was the same on all 40 pages.
2. Allow only known elements and attributes instead of refusing some. The trial site uses 43
   elements, 45 attributes and no comment. Such a list refuses the page of the trial. Everything
   else is an error.
3. Write the folder of the site into the policy, for example
   `https://csi.eclipse.dev/pia-maven-plugin/`, instead of `'self'`. The build knows the address
   from GitHub (R12). Try this with `serve`, whose address differs.
4. Add a failure case for the page of the trial, and one for a script of another project.

### Verified Vulnerabilities

None. There is no code yet.

## Status of Earlier Findings

| Finding | Status in this plan |
| --- | --- |
| Red team F-003: a compromised tool changes the site | Settled for scripts and the text of examples. Open again in part: SEC-001, SEC-002, SEC-003 |
| Red team F-004: the identity token of the publication | Settled by the design. SEC-008 makes the test complete |
| Red team F-006: old and parallel runs | Settled by the design. Not tried on GitHub |
| Red team F-002 and F-007: which release is the latest | Settled by the design. SEC-007 adds the moved tag |
| Red team F-001, F-005, F-008 to F-015 | Settled by the design. No new security question |
| SEC-014 of 2026-12-29: incomplete accepted risks | Came back in this specification: SEC-012 |

### Accepted Risks

| Risk | Status | What is missing |
| --- | --- | --- |
| AR-001: the tool can change the text of a page | Active. Larger than described until SEC-001 to SEC-003 are corrected | Responsible person, next review, event that ends it. Whether it includes links (SEC-010) |
| AR-002: the publishing job can get an identity token that PIA accepts | Active. `deploy-pages` asks for a token with another audience, which PIA refuses. Only other code in this job could ask for the audience of PIA | Responsible person, next review, event that ends it |
| AR-003: the site is not yet on a domain of the Foundation | Active. No security effect, except the shared host in SEC-003 | Responsible person, next review |

## Confirmed Secure Patterns

| Pattern | Evidence | Open finding |
| --- | --- | --- |
| The job with the identity token runs no code of the repository or of the tool, and has no checkout | `contracts/publication.md:24-28` | SEC-008 |
| The run after a release takes no file, name or value from it, and uses the workflow of the main branch | `contracts/publication.md:12-18` | SEC-006 |
| Maven Central and the tags decide together which release is the latest. A version that somebody publishes with a stolen token has no tag and is never shown | `contracts/publication.md:56-79` | SEC-007 |
| An incomplete answer is a failure, never "no release" | `contracts/publication.md:61-68` | None |
| The checksum of the archive comes from GitHub, not from the job that wrote it | `contracts/publication.md:45` | SEC-001 |
| Packages are compared with checksums, and their installation runs no code | `contracts/website-commands.md:38-41` | SEC-004 |
| The policy in the browser stopped a foreign address and a hidden script in the trials | `contracts/pages.md:49-58` | SEC-003 |
| No cache, no artifact of another run, no secret, no personal token | `contracts/publication.md:26-33` | None |
| The files of a release do not contain the site or its tool | `plan.md:198-200` | None |

## What Was Checked

| Question of the review | Answer |
| --- | --- |
| Are the security requirements reflected in the plan? | Yes. Each has a place, and all 31 failure cases have a planned test. SEC-001 to SEC-003 and SEC-005 to SEC-007 need further cases |
| Are trust boundaries and threats documented? | Yes, in "Where a mistake is stopped" of the plan. The boundary around the tool is drawn at the job and not at the machine (SEC-001) |
| Authentication, authorization, session? | No login and no session. The rights of each job are minimal |
| Data flow, privacy and minimization? | No cookie, no request elsewhere, and a note about GitHub as the host |
| Dependencies and platforms? | Fixed and compared, except the browser (SEC-004) and the host of the archives (SEC-011) |
| Validation, logging and error handling? | Errors are explicit. Foreign text in the log is not (SEC-009) |
| Secrets and hardening? | The site has no secret. One setting is not checked (SEC-005) |
| Are the mappings verified? | Yes. The OWASP category is the one whose official list contains the CWE. CWE-367 is in none of them, so SEC-001 has the category of CWE-653 |
| Are ambiguous decisions left for later? | One: whether links belong to AR-001 (SEC-010) |

**One mistake without an effect on security**: the contract lets `check` refuse `<form>`, but the
theme uses this element for the change of the theme. Every page would be refused. The list of
allowed elements in SEC-003 settles this.

## After the Review

On 2027-01-01, the owner asked for the corrections as recommended. They are in the documents of the
feature, and every finding with an effect on the program or a workflow has a failure case. **The
author of the plan made and checked them, and nobody else has.** There is no code yet, so a finding
is closed only when its test exists and passes.

| Finding | Corrected in | Failure cases |
| --- | --- | --- |
| SEC-001 | `research.md` R18, `contracts/website-commands.md` "How the tool is installed", `contracts/publication.md` "The job `publish`" | FC-32, FC-33, FC-45 |
| SEC-002 | `research.md` R19, `known-files.json` in `data-model.md` | FC-34 |
| SEC-003 | `research.md` R19, `contracts/pages.md`, `contracts/website-commands.md` "What `check` refuses" | FC-35, FC-36 |
| SEC-004 | `research.md` R18, the options in `contracts/website-commands.md` | FC-32, FC-37 |
| SEC-005 | `contracts/publication.md` "The environment" | FC-38 |
| SEC-006 | FR-033, `contracts/publication.md` "The workflow `website.yml`" | FC-39 |
| SEC-007 | `contracts/publication.md` "The latest release" | FC-40 |
| SEC-008 | `contracts/publication.md` "The job `publish`" and "Changes that need a security review" | FC-41 |
| SEC-009 | `contracts/website-commands.md` "Common rules" | FC-42 |
| SEC-010 | FR-035, `contracts/website-commands.md` "What `check` refuses" | FC-43 |
| SEC-011 | `contracts/website-commands.md` "How the tool is installed" | FC-44 |
| SEC-012 | AR-001 to AR-003 in `spec.md` | None, it is a text |
| SEC-013 | `contracts/publication.md` "If the site shows something foreign" | None, it is a text |

**Found while correcting SEC-001**: the recommended container was not enough. The tool can leave a
link in its output, and the upload follows it outside of the container. In a trial, a program of the
machine read a file and its own variables through such links. The plan now refuses links before the
upload (FC-45).

**Still possible**: the archive can be replaced between the comparison and the publication, if an
attacker gets a token in spite of the container. The third step of `publish` only reports this.

## Integrations

- **Architecture Guard**: not installed in this project. Its review was skipped.
- **flash-mem**: not installed. The index and the titles of the lessons were read directly.

## Next Steps

1. Done on 2027-01-01: correct the plan, its contracts and the failure cases before
   `/speckit-tasks`.
2. Done on 2027-01-01: the owner decided that the accepted risks follow the same rule as the earlier
   ones (SEC-012), and that links are compared (SEC-010).
3. Try SEC-001 and SEC-006 on GitHub with a repository that exists only for this purpose, as soon as
   the workflow exists.
4. Repeat this review with `/speckit-security-review-tasks` when `tasks.md` exists.

There is no critical or high finding, so a separate plan for remediation is not needed.
