---
document_type: security-review
review_type: branch
assessment_date: 2026-12-31
codebase_analyzed: pia-maven-plugin (Phases 7 to 9 of specs/003-publish-sbom)
total_files_analyzed: 23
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

# Security Review: Phases 7 to 9 of the Plugin

## Executive Summary

The review found no vulnerability. These phases add the selection of several SBOMs, their names and
versions, the publication from builds with several modules, and the ways to use the plugin with a
parent POM and in a job that first publishes the artifacts.

## Branch Diff Reviewed

- **Target**: the changes for the tasks T222 to T302, which were not committed yet on the day of the
  review
- **Base**: the state that the review of Phase 6 describes

| Part | Files | Read for this review |
| --- | --- | --- |
| Code that these phases add or change: the selection in `publish`, the options, the root project and the end of the build in `maven` | 10 | All |
| Examples for a company repository, a parent POM and a staged release | 5 | All |
| Pages about publication, options, security, several modules, parent POMs, GitHub Actions and Jenkins | 8 | The new sections |
| Tests and sample builds | About 90 | Not read again. The tests were run |

The author of the code made this review, an AI agent working alone. It does not replace a review by
another person.

## Vulnerability Findings

None.

## Trials

| Question | Trial | Result |
| --- | --- | --- |
| Do the tests notice a missing rule about parent POMs or the documented jobs? | 23 harmed copies of the code, the examples and the pages | All were noticed, one of them only after a test was added |
| Do the sample builds notice a missing protection? | Four harmed copies, each with a real Maven | All were noticed |
| Can the repository of a company replace the plugin? | A sample build in which it offers another plugin under the same coordinates | It did not run with the documented filter. It ran without the filter, so the filter is necessary |
| Do the examples follow the rules of `zizmor`? | An offline check with its strictest rules | No finding |

`mvn verify` ran with the three supported pairs of Java and Maven: 1572 tests each. All 150 sample
projects passed with two pairs. With Java 17 and Maven 3.9.0, one of them expected the wording that
a newer Maven uses for the same refusal. Its check was corrected, and it passes with all three
pairs. The complete run was not repeated after this correction.

## Confirmed Secure Patterns

- A name or version that a project only inherits is not used, so a parent POM cannot publish the
  SBOMs of all its children under one name. The log says that it was ignored.
- `skip`, `skipSnapshots` and `dryRun` are on if the POM or the command line says `true`. A `false`
  in one of them does not switch off what the other one asks for.
- An SBOM is published only after every module of the build has succeeded.
- If a file is selected twice, or two SBOMs have the same product name, the build stops before
  anything is sent. The comparison uses the real path, so a symbolic link does not hide a file.
- A token in an option is refused without showing it.
- In the example for a staged release, only the last job can get an identity token. It takes only
  the SBOMs from the job before, and calls only this plugin.
- The examples name no address of a real PIA installation and contain no secret.

## Limits

- A parent POM can still give the plugin a library of its own. This is the accepted risk AR-001 of
  specification 001.
- The sample builds with the documented jobs run only on Linux, and no example has run on a real
  platform yet.

## Next Steps

1. T357 reviews the release workflow and its scripts.
2. T372 reviews the complete code.

The optional tools of the review command, Architecture Guard and flash-mem, are not installed. The
security memory was read directly.
