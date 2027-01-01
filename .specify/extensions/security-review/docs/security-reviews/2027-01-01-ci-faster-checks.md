---
document_type: security-review
review_type: branch
assessment_date: 2027-01-01
codebase_analyzed: pia-maven-plugin (pull request 6, ci/faster-checks)
total_files_analyzed: 8
total_findings: 1
overall_risk: LOW
critical_count: 0
high_count: 0
medium_count: 0
low_count: 1
informational_count: 0
owasp_categories: [A03]
cwe_ids: [CWE-693]
asvs_requirements: [V14.1.1]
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

# Security Review: Faster Checks of a Pull Request

## Executive Summary

The review found one weakness with a low risk, SEC-051, which is already corrected. The branch
divides the checks between more jobs. It adds no right, secret, trigger, action or dependency, and
the jobs together still run everything.

## Branch Diff Reviewed

- **Target**: `ci/faster-checks`, commit `a3ed126`. The correction of SEC-051 came after it
- **Base**: `origin/main`, commit `51c7d83`, which is also the merge base
- **Files**: `.github/workflows/ci.yml`, `.github/release/tests/run.sh`, `CONTRIBUTING.md`,
  `specs/003-publish-sbom/contracts/ci-and-release.md`, and the tests `PartsOfTheChecksTest`,
  `ReleaseWorkflowRulesTest`, `SnapshotJobTest` and `SupportedVersionsTest`

An AI agent made this review and the correction. The commit names the same model as its assistant.
The review does not replace the one by a maintainer.

## Vulnerability Findings

### [LOW] SEC-051: The guard for the unit tests ran only if the unit tests ran

- **Location**: `.github/workflows/ci.yml`, the jobs `verify` and `workflows`
- **OWASP Category**: A03:2025-Software Supply Chain Failures
- **CWE**: CWE-693: Protection Mechanism Failure
- **CVSS**: 2.0 (`AV:N/AC:H/PR:H/UI:R/S:U/C:N/I:L/A:N`)
- **ASVS Requirement**: V14.1.1
- **Reference Link**: https://cwe.mitre.org/data/definitions/693.html
- **Description**: the value `unit-tests` in the matrix decides whether a job runs the unit tests
  and SpotBugs. `PartsOfTheChecksTest` has to notice a wrong value, but it is a unit test itself,
  and the job `Workflow files` did not run it. With `unit-tests: false` in both parts, no job would
  have run the tests for the token, TLS and redirects, and `All checks passed` would have succeeded.
- **Evidence**: two wrong versions of `ci.yml`. The 174 tests of the job `Workflow files` passed
  with both. If `LEAVE_OUT` was always `true`, all 696 tests of the package `project` passed too.
- **Severity**: low, because a maintainer has to approve such a change
- **Remediation**: `Workflow files` now also runs `PartsOfTheChecksTest`. This test compares the
  whole step that starts Maven, and `ReleaseWorkflowRulesTest` requires the command of
  `Workflow files`. With the command of this job, both wrong versions now fail.
- **Security Task**: TASK-SEC-051, corrected

## Trials

| Question | Trial | Result |
| --- | --- | --- |
| Do the jobs leave out a sample build or a case of the release? | The log of the checks for `a3ed126` | No. The two parts ran 64 and 90 sample builds: all 152, with the two samples `setup-*` in both parts. The jobs for the release ran 10 and 24 cases, which are all 34 |
| Do both parts build the same files? | Three builds with Java 25 and Maven 3.10.2, two with unit tests and SpotBugs, one without | The POM and the three JARs are the same |
| Do the tests notice the weakness of SEC-051? | The old `ci.yml` and the two wrong versions | Each of them fails |

With the correction, `mvn verify` passes with Java 25 and Maven 3.10.2, divided into the two parts:
1,841 unit tests, SpotBugs and all 152 sample builds. The other pairs of versions, `zizmor` and the
tests of the release passed for `a3ed126`, and have not run with the correction yet.

## Confirmed Secure Patterns

- `All checks passed` needs every other check and accepts no result other than `success`.
- The new job `release` can only read the source. Its checkout keeps no credentials.
- Only the job `snapshot` has a right to write, and only after a change on `main`. It still has no
  checkout.
- The values of the matrix reach the shell as variables. They are fixed texts in the workflow.
- The job `snapshot` stores nothing if a file of one part is missing or differs from the other part.
  It therefore also notices a unit test that changes a JAR.
- A case of the release that fails still lets the complete run fail.

## Limits

- The job `snapshot` does not run for a pull request. Its first run on `main` is its first real
  trial. `SnapshotJobTest` runs its last step with prepared files.
- The files of the two parts were not compared with Java 21, which this job uses.
- If the files differ, "Re-run failed jobs" compares the same files again. Only a repetition of all
  jobs helps. Until then, the release of this commit stops, because its run has not succeeded. This
  is no weakness, but `docs/maintaining.md` and the comment in `ci.yml` do not say it yet.

## Next Steps

1. A maintainer reviews the pull request, with the correction.
2. After the merge, somebody looks at the first run of the job `snapshot`.

The optional tool flash-mem is not installed. The security memory was read directly.
