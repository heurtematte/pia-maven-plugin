---
document_type: security-review
review_type: branch
assessment_date: 2027-01-02
codebase_analyzed: pia-maven-plugin (branch 004-documentation-site)
total_files_analyzed: 104
total_findings: 6
overall_risk: MEDIUM
critical_count: 0
high_count: 0
medium_count: 2
low_count: 2
informational_count: 2
owasp_categories: [A03, A06, A08]
cwe_ids: [CWE-345, CWE-436, CWE-451, CWE-693, CWE-1357]
asvs_requirements: [V5.1.3, V10.3.2, V14.1.1, V14.2.4, V14.4.3]
mitre_techniques: [T1189, T1195.001, T1565.001]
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

# SECURITY REVIEW REPORT — BRANCH: 004-documentation-site vs origin/main

**Since then**, SEC-014 to SEC-017 and SEC-019 were corrected, see
[After the Review](#after-the-review). The findings below describe commit `425096f`.

## Executive Summary

Six findings are open: two medium, two low and two informational. **SEC-014 and SEC-016 should be
corrected before the merge.**

All but SEC-018 concern `website/check.py`, the program that compares the finished pages with the
repository. It is the protection against a compromised version of the tool that builds the site
(FR-035). Five kinds of changed pages passed it, and Chromium then showed or did what an attacker
wants:

- another Maven command in place of the real one, with the address of a stranger,
- a redirect of the whole page to another site,
- with one more invisible character, scripts of others.

An attacker first has to get a malicious version of the tool or of one of its packages into
`requirements.txt`. No such version is known, and the site is not published yet. The accepted risk
AR-001 does not cover these cases, because it excludes what FR-035 compares.

No weakness was found in the rest: the workflow, the job with the identity token, the container, the
downloads and the search for the latest release.

## Branch Diff Reviewed

- **Target**: `004-documentation-site`, commit `425096f`
- **Base**: `origin/main`, commit `b38c17e`, which is also the merge base
- **Files**: 104 changed, with 15,093 new and 62 removed lines

| Part | Read |
| --- | --- |
| `.github/workflows/website.yml`, the changes of `ci.yml` and `dependabot.yml` | Completely |
| The programs in `website/`, the theme, `script.js`, `known-files.json` | Completely |
| `WebsiteWorkflowRulesTest`, the changes of `WorkflowRulesTest` and of the other rules | Completely |
| The tests in `website/tests/` | Those of the container, the content and the files. Of the others, the names |
| `requirements.txt`, `accessibility.txt`, `package-lock.json` | By a program, see [Trials](#trials) |
| The changes of `docs/` and `SECURITY.md` | The commands, the examples and the rules for maintainers |
| `specs/004-documentation-site/` | The contracts, FR-019 to FR-042 and the accepted risks |
| `third-party.json`, `style.css`, the pictures and the fonts | Only searched for scripts and foreign addresses |

An AI agent made this review. The commits name the same model as their assistant, and the same kind
of agent reviewed the plan. The review does not replace the one by a maintainer (T113).

The numbers go on after SEC-013 of the [review of the plan](2027-01-01-documentation-site-plan.md).

## Vulnerability Findings

### [MEDIUM] SEC-014: The check does not see what stands in a title inside a picture

- **Location**: `website/check.py:125-131` and `website/check.py:175-182`
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-436: Interpretation Conflict
- **CVSS**: 4.7 (`AV:N/AC:H/PR:N/UI:R/S:C/C:L/I:L/A:N`), as for SEC-003, which it opens again
- **ASVS Requirement**: V5.1.3
- **MITRE Technique**: T1195.001, T1189
- **Reference Link**: https://cwe.mitre.org/data/definitions/436.html
- **Description**: the HTML parser of Python takes everything in `<title>` as text. A browser does
  the same in the head of a page, but not inside `<svg>`. There it reads elements. `svg` and `title`
  are both allowed, so nothing in `<svg><title>…</title></svg>` is compared with the lists of known
  elements, attributes, scripts and addresses.
- **Evidence**: tested. `check` accepted each of these contents, and Chromium acted on them:

  | Content of the title | In the browser, with the policy of the site |
  | --- | --- |
  | `<style>` that hides the code blocks and shows another text | Every example showed `mvn verify pia:publish-sbom -Dpia.endpoint=https://other.example.org` |
  | `<meta http-equiv="refresh">` | The page led to another site by itself |
  | `<script>`, inline and from another project | Stopped by the policy, but see SEC-015 |

- **Remediation**: accept exactly one `<title>` in a page, and only in its head. Refuse a page in
  which another element would be read as plain text. Add each row of the table to the test for
  FC-35.
- **Security Task**: TASK-SEC-014

### [MEDIUM] SEC-016: The check compares only code inside the text, not all that a reader sees

- **Location**: `website/check.py:144-145`, `website/check.py:161-173` and
  `website/check.py:416-425`
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-451: User Interface (UI) Misrepresentation of Critical Information
- **CVSS**: 4.7 (`AV:N/AC:H/PR:N/UI:R/S:C/C:L/I:L/A:N`), as for SEC-002
- **ASVS Requirement**: V10.3.2
- **MITRE Technique**: T1195.001, T1565.001
- **Reference Link**: https://cwe.mitre.org/data/definitions/451.html
- **Description**: `check` collects `<code>` only inside of `<article class="md-content__inner">`.
  It does not notice code in another place, and it does not ask whether the compared code is
  visible. It also forgets where it is after an end tag without a beginning, which a browser
  ignores.
- **Evidence**: tested. `check` accepted each of these pages:

  | Changed page | In the browser |
  | --- | --- |
  | The real text has the attribute `hidden`. A block with another command stands before it | Only the other command is visible |
  | `</b>` at the end of the text, then a block with another command | The block looks like a part of the text |
  | The real code has the attribute `hidden`. The other command stands next to it in the same `<pre>`, and the search index lacks this page | Not opened in a browser |

- **Remediation**: refuse a `<pre>` with code outside of the text, and a piece of code there that
  the text does not have. The table of contents repeats 28 pieces from headings. Refuse an end tag
  that does not fit, the attribute `hidden` in the text, and text in a `<pre>` next to its code. The
  pages of today have none of the last three. The page of the licenses has texts in a `<pre>`
  without code.
- **Security Task**: TASK-SEC-016

### [LOW] SEC-015: An invisible character before the policy switches it off

- **Location**: `website/check.py:54` and `website/check.py:235-242`
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-436: Interpretation Conflict
- **CVSS**: 3.4 (`AV:N/AC:H/PR:N/UI:R/S:C/C:N/I:L/A:N`). Alone it does no harm
- **ASVS Requirement**: V14.4.3
- **MITRE Technique**: T1189
- **Reference Link**: https://cwe.mitre.org/data/definitions/436.html
- **Description**: the expected start of a page allows spaces with `\s`. For Python, this includes
  the vertical tab (`\x0b`). HTML does not know it as a space, so a browser ends the head there and
  ignores a policy that follows. The search for control characters begins only after the policy.
- **Evidence**: tested. With `<head>\x0b`, `check` accepted the page. Chromium moved the policy into
  the body and did not apply it. Together with SEC-014, an inline script and a script from another
  project on the same host ran.
- **Remediation**: allow only `[ \t\r\n\f]`, and look for control characters in the whole file. Add
  the vertical tab to `test_a_page_is_refused_before_it_is_parsed`.
- **Security Task**: TASK-SEC-015

### [LOW] SEC-017: A link with the class of a section link can lead anywhere

- **Location**: `website/check.py:138-139`
- **OWASP Category**: A08:2025-Software or Data Integrity Failures
- **CWE**: CWE-345: Insufficient Verification of Data Authenticity
- **CVSS**: 3.4 (`AV:N/AC:H/PR:N/UI:R/S:C/C:N/I:L/A:N`)
- **ASVS Requirement**: V10.3.2
- **MITRE Technique**: T1565.001
- **Reference Link**: https://cwe.mitre.org/data/definitions/345.html
- **Description**: `check` leaves out every link with the class `headerlink`, because the tool adds
  one to each heading. It does not look at the address. This opens SEC-010 again and breaks FR-035.
- **Evidence**: tested. A link to `https://other.example.org/KEYS` with this class was accepted, and
  the same link without it was refused. The theme shows such a link only when the pointer is over
  its paragraph, or when the address of the page names this section.
- **Remediation**: leave out only links whose address begins with `#`. All of today do.
- **Security Task**: TASK-SEC-017

### [INFORMATIONAL] SEC-018: One package was taken before it was seven days old

- **Location**: `website/requirements.txt`, the entry `pymdown-extensions==14.1`
- **OWASP Category**: A03:2025-Software Supply Chain Failures
- **CWE**: CWE-1357: Reliance on Insufficiently Trustworthy Component
- **CVSS**: 0.0
- **ASVS Requirement**: V14.2.4
- **MITRE Technique**: T1195.001
- **Reference Link**: https://cwe.mitre.org/data/definitions/1357.html
- **Description**: AR-001 is accepted because updates wait for 7 days, among other reasons.
  Dependabot does this, but the first list was made by hand. PyPI has had version 14.1 since
  2026-12-28, five days before the commit. Nothing suspicious is known about it.
- **Remediation**: merge after 2027-01-04. Write into the guide for maintainers that a list made by
  hand follows the same rule, for example with the option `--exclude-newer` of `uv`.
- **Security Task**: TASK-SEC-018

### [INFORMATIONAL] SEC-019: An exception for a broken link also allows a foreign one

- **Location**: `website/documents.py:669-671`, `website/check.py:774-788` and the step 3 of "Judge
  an update of the website" in `docs/maintaining.md`
- **OWASP Category**: A06:2025-Insecure Design
- **CWE**: CWE-693: Protection Mechanism Failure
- **CVSS**: 0.0. The list of exceptions is empty
- **ASVS Requirement**: V14.1.1
- **MITRE Technique**: T1565.001
- **Reference Link**: https://cwe.mitre.org/data/definitions/693.html
- **Description**: an exception names a page and a check. The check `links` contains broken links
  and links to other sites. The comment in the program and the guide say that an exception never
  allows an attack or another address.
- **Evidence**: tested. With an exception for a broken link, `check` accepted a link to
  `https://other.example.org/KEYS` on the same page, with a warning.
- **Remediation**: give links to other sites a check of their own that has no exception.
- **Security Task**: TASK-SEC-019

## Status of the Findings of the Plan

| Finding | Status in the code |
| --- | --- |
| SEC-001: the tool can leave its job | Corrected. Container without network, rights and variables. Links in its output are refused before they are read. The third step of `publish` reports a replaced archive. Not tried on GitHub |
| SEC-002: a style sheet can show another command | **Open again** through SEC-014. Style sheets as files are compared |
| SEC-003: the check and a browser read a page differently | **Open again** through SEC-014 and SEC-015. The policy names the folder of the site |
| SEC-004: the tool on the machine of a maintainer | Corrected. Same container, an installed browser, and a warning for `--without-isolation` |
| SEC-005: the environment is not checked | Corrected in `website/state.py:119-138` |
| SEC-006: a foreign run with the name "Release" | Corrected in the condition of the job `state`. Not tried with a fork |
| SEC-007: a moved tag | Corrected in `website/state.py:194-204` and in `publish` |
| SEC-008: incomplete rules for the workflow | Corrected. A fixed text for `publish` and everything above the jobs |
| SEC-009: texts of the tool in the log | Corrected in `website/website.py:26-41` |
| SEC-010: changed links to other sites | **Open again** in part through SEC-017 and SEC-019 |
| SEC-011: every address in the lock file | Corrected in `website/network.py:51-70` |
| SEC-012 and SEC-013: accepted risks, and what to do in an emergency | Corrected in `spec.md` and `docs/maintaining.md` |

AR-001, AR-002 and AR-003 stay active. Each names a reason, who is responsible, the next review and
the event that ends it.

## Trials

All trials used copies outside of the repository. Foreign addresses were answered on the same
machine.

| Question | Trial | Result |
| --- | --- | --- |
| Does `check` find a changed page? | 11 changed pages with Python 3.12.3 and 3.13.18. 5 more with 3.12.3 | See the findings. The two controls, a foreign block and a foreign link inside the text, were refused |
| What does a browser do with them? | Chromium 159 with the real site and its policy | See the findings |
| Do the proposed corrections work? | A prototype of SEC-014, SEC-015, SEC-017 and a part of SEC-016, with the site without and with a release | All real pages passed, and the changed ones were refused. A page with an empty form still passes, which the policy makes harmless. `hidden` and text next to code in a `<pre>` were only counted in the real pages |
| Do the tests of the website pass? | All 16 files in `website/tests/` | 210 tests passed. None covers the findings |
| Are the packages known to be vulnerable? | 130 packages with the database OSV | No entry |
| Are they the published ones? | Checksums compared with PyPI, and those of `mermaid` and `axe-core` with npm | All are the same. None was withdrawn |
| Do the pinned actions of `website.yml` have the named versions? | `deploy-pages`, `upload-artifact` and `download-artifact` on GitHub | Yes |

## Confirmed Secure Patterns

- Only `publish` can get an identity token. It has no checkout and runs no code of the repository or
  of the tool. A test compares the whole job with a fixed text.
- The values of the job `state` are checked again with fixed patterns, and reach the shell only as
  variables.
- No job uses a cache or a secret. The checkouts keep no login. `check` takes the files by the
  number of the artifact.
- Packages are compared with checksums, and their installation runs none of their code.
- Downloads stay on one host, also after a redirect, and have a limit for their size.
- An incomplete answer of Maven Central or GitHub is a failure, never "no release".
- The rules for the other workflows are as strict as before. The exceptions name one file and one
  job.
- No password, key or token was found in the changed files.

## Limits

- Nothing was tried on GitHub, because the workflow does not run before the merge.
- Only Chromium was used. Other browsers can read a page differently again.
- A list of attacks is never complete. The comparison of a page with two different parsers would be
  a stronger protection than more single rules, but it needs another package.

## Next Steps

1. Correct SEC-014 to SEC-017 in `website/check.py`, each with a test that fails first. They are all
   in one program.
2. Separate the links to other sites for SEC-019.
3. Merge after 2027-01-04 (SEC-018).
4. Keep this report on the machine until the corrections are in the same push, because the
   repository is public.
5. A maintainer who did not write the change reviews the pull request (T113).

The optional tool flash-mem is not installed. The security memory was read directly.

## After the Review

On the same day, the owner asked for the corrections. The session that made the review also wrote
them, so they still need the review by a maintainer (T113).

| Finding | Corrected in | Tests |
| --- | --- | --- |
| SEC-014 | `website/check.py`: exactly one `<title>`, only in the head. No `<script>` in a picture. Every element ends where a browser ends it | `test_check_files.py`, FC-35 |
| SEC-015 | `website/check.py`: only the spaces that HTML knows may stand before the policy | `test_a_page_is_refused_before_it_is_parsed` |
| SEC-016 | `website/check.py`: no block outside of the text, no unknown code there, nothing hidden in the text, no other text in a block. The texts of the licenses are compared with `third-party.json` | `test_check_content.py`, FC-09 |
| SEC-016, second part | `website/check.py`: on an example and the elements around it, up to the whole page, only the classes that belong to this element. In an example, only those of the highlighting. No example in `<details>` | `test_check_content.py`, FC-09 |
| SEC-017 | `website/check.py`: only links that begin with `#` are left out | `test_check_content.py`, FC-43 |
| SEC-018 | `docs/maintaining.md`: the 7 days also count for a list made by hand. **Open**: merge after 2027-01-04 | None |
| SEC-019 | `website/check.py`: a link to another site belongs to the check `addresses`, which has no exceptions | `test_exceptions.py`, FC-22 |

The tests for SEC-019 showed one more gap. Addresses such as `/options/` and `../../options/` passed
as pages of the site, but a browser leaves the site with them. `check` now resolves an address like
a browser. For 29 unusual addresses, its answer was the one of Chromium, or stricter.

Each new test failed before the correction. Afterwards, the real site passed without and with a
release, and every changed page from the trials was refused. Only the page with an empty form still
passes, which the policy makes harmless.

The first correction of SEC-016 refused the attribute `hidden`, but not a class of the theme that
hides. Of the 722 classes in the style sheets, 26 hid an example or a part of it in Chromium, in one
of two widths, and so did a closed `<details>`. An attacker could only hide something with them, for
example `-Dpia.dryRun=true` in a command, and not add anything. `check` now knows the allowed
classes of each element. In the same trial, none of them hid an example.

SEC-002, SEC-003 and SEC-010 of the review of the plan are corrected again with them. What AR-001
accepts stays possible: the tool can change a normal sentence, also so that it looks like a command.
