---
document_type: security-review
review_type: branch
assessment_date: 2026-12-31
codebase_analyzed: pia-maven-plugin (Phase 5 of specs/003-publish-sbom)
total_files_analyzed: 25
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

# Security Review: Phase 5 of the Plugin

## Executive Summary

The review found no vulnerability. This phase adds the ways to obtain a token: a request to the CI
platform, a variable or a file. It also adds complete publication jobs for GitHub Actions, GitLab
CI, Jenkins and other platforms, with their documentation.

## Branch Diff Reviewed

- **Target**: the changes for the tasks T132 to T185, which were not committed yet on the day of the
  review
- **Base**: the state that the review of Phase 4 describes

| Part | Files | Read for this review |
| --- | --- | --- |
| Code of the plugin that this phase changes or uses for a token: `publish` and `maven/EndOfBuild.java`, `identity` | 10 | All |
| Examples in `docs/examples/` | 8 | All |
| Pages about the platforms, security, the end-to-end test and the publication | 7 | All |
| Tests and sample builds | About 70 | Not read again. The tests were run |

The author of the code made this review, an AI agent working alone. It does not replace a review by
another person.

## Vulnerability Findings

None.

## Trials

| Question | Trial | Result |
| --- | --- | --- |
| Do the tests notice a missing rule for the token or its messages? | 19 harmed copies of the code | All were noticed |
| Do the tests notice a missing protection of a documented job? | 21 harmed copies of the examples | 20 were noticed. The other one drops a second check of the status in the job for GitLab CI. The request already asks only for successful jobs |
| Do the protections of the jobs stop foreign code? | Seven sample projects run the documented jobs with a real Maven, and also without each protection | With the protections, no foreign code ran. Without them, it did |
| Do the GitHub workflows have known weaknesses? | `zizmor`, with its strictest rules and without a network | No finding |

`mvn verify` passes with the three supported pairs of Java and Maven: 1296 tests and 64 sample builds
each.

## Confirmed Secure Patterns

- The plugin uses exactly one way to obtain a token and never tries a second one. If it requests the
  token, it says that it does not use the variable `PIA_ID_TOKEN`.
- A failure names only the variable, the file or the host, and the reason. It shows neither the
  token nor the credential nor the text of an answer.
- A file with a token is only read, at most 64 KiB. A named pipe is refused.
- A value that contains a token is never shown, whatever option it stands in.
- If two projects use different connection settings, the message names the projects and the places,
  not the values.
- The publication job of each platform takes only SBOMs from the build job. It downloads the plugin
  only from Maven Central and does not load extensions of the build.
- The actions and the image in the examples have a fixed checksum. Dependabot also reads the
  examples.

One sample build showed a wrong statement in the documentation. Maven loads the extensions of the
repository if the command says `--file=publish/pom.xml`, but not with `--file publish/pom.xml`. The
pages now warn of the right form. The documented jobs use neither of them.

## Limits

- The examples have not run on a real platform. T186 does this for GitLab, and only a person can do
  it.
- The proxy of Maven is not used yet. Until T215, the plugin connects directly.
- The messages about a failed call are still short, except for a refused identity. T216 and T217
  complete them.
- The samples of the publication jobs run only on Linux. Windows and macOS were not tried.

## Next Steps

1. T186: a maintainer runs the example for GitLab CI on a private project.
2. T221 reviews the next phase, with the login at a proxy and the messages about a failure.

The optional tools of the review command, Architecture Guard and flash-mem, are not installed. The
security memory was read directly.
