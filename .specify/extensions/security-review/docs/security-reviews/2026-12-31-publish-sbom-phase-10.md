---
document_type: security-review
review_type: branch
assessment_date: 2026-12-31
codebase_analyzed: pia-maven-plugin (Phase 10 of specs/003-publish-sbom)
total_files_analyzed: 20
total_findings: 0
overall_risk: NONE
critical_count: 0
high_count: 0
medium_count: 0
low_count: 0
informational_count: 0
owasp_categories: []
cwe_ids: []
asvs_requirements: []
mitre_techniques: []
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

# Security Review: Phase 10 of the Plugin

## Executive Summary

The review found no vulnerability. This phase adds the release: a workflow that builds, signs and
publishes a version on Maven Central and GitHub Packages, its scripts, and the example for projects
that take the plugin from GitHub Packages. No release has run on GitHub yet, so the review rests on
the code and on tests with local servers.

## Branch Diff Reviewed

- **Target**: the changes for the tasks T304 to T356, which were not committed yet on the day of the
  review
- **Base**: the state that the review of Phases 7 to 9 describes

| Part | Files | Read for this review |
| --- | --- | --- |
| Workflow `release.yml`, the scripts in `.github/release/` and their Maven settings | 14 | All |
| Changes to `ci.yml`, `dependabot.yml` and `pom.xml` | 3 | All |
| Example in `docs/examples/github-packages/` | 3 | All |
| Test bench in `.github/release/tests/`, rules for the workflow in `src/test/` | About 50 | Not read again. The tests were run |

The author of the code made this review, an AI agent working alone. It does not replace a review by
another person.

## Vulnerability Findings

None.

## Trials

| Question | Trial | Result |
| --- | --- | --- |
| Do the scripts stop when something is wrong? | The 34 cases of the test bench, with the steps of the real workflow, local servers and a throwaway key | All passed |
| Do the cases notice a missing protection? | 65 harmed copies of the workflow and its scripts | All were noticed |
| Does `curl` send the login on when GitHub Packages names the address of a storage? | Two local servers, the first one redirects to the second one | The second one got no login |
| Can a missing answer of GitHub look like an empty list? | One failed answer for each question that the scripts ask | The release always stops. One script first named a wrong reason, and was corrected |
| Do the workflows and the examples follow the rules of `zizmor`? | An offline check with its strictest rules | No finding. One line is accepted, and the file names the reason |

## Confirmed Secure Patterns

- The credentials exist only in the environment `release`, and there only in the step that needs
  them. The jobs that run the code of the project and of its tests cannot reach them.
- A person other than the one who started or repeated the run has to authorize it. The scripts check
  this again after the authorization, because a repeated run does not repeat the first checks.
- The job that signs builds nothing. It takes the finished files and compares their SHA-256 with the
  values of the job that built them. A second build without the tests shows whether a library of the
  tests has changed a file.
- `check-pom.py` accepts only a short list of settings, so that the POM cannot reach the signing key.
- A signature counts only with a key from the newest `KEYS` on `main`, and not if this key is revoked
  or expired.
- The request that publishes a version is never repeated. An unknown result is reported as unknown.
- Files that are already stored are compared, and never replaced by others.
- A login reaches `curl` through standard input, not as an argument that other programs can see. Its
  Base64 form is hidden in the log.
- Texts from outside cannot begin a command for GitHub, because line breaks are removed.
- In the example for GitHub Packages, Maven asks this repository only for the group of the plugin,
  and stops if a file has no checksum in the list or another one.

## Limits

- The protection depends on settings on GitHub that an administrator makes by hand (T025 and T358).
  The workflow checks the most important ones, and stops without them.
- Only Maven itself is compared with a fixed checksum. The plugins that sign and upload have a fixed
  version, but come from Maven Central with the checksums that Maven Central names.
- GitHub, Maven Central and GitHub Packages were not asked. T360, T361 and T363 try the release there.

## Next Steps

1. T358 makes the settings for the release, before the first secret is entered.
2. T372 reviews the complete code.

The optional tools of the review command, Architecture Guard and flash-mem, are not installed. The
security memory was read directly.
