---
document_type: security-review
review_type: branch
assessment_date: 2026-12-31
codebase_analyzed: pia-maven-plugin (Phase 3 of specs/003-publish-sbom)
total_files_analyzed: 15
total_findings: 1
overall_risk: LOW
critical_count: 0
high_count: 0
medium_count: 0
low_count: 1
informational_count: 0
owasp_categories: [A10]
cwe_ids: [CWE-636]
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

# Security Review: Phase 3 of the Plugin

## Executive Summary

The review found one weakness with a low risk, SEC-050, which is already corrected. This phase reads
the options and decides whether a build may publish. The plugin still sends nothing: every
publication ends with a failure that says so.

## Branch Diff Reviewed

- **Target**: the changes for the tasks T063 to T090, which were not committed yet on the day of the
  review
- **Base**: the state that the review of Phases 1 and 2 describes

| Part | Files | Read for this review |
| --- | --- | --- |
| Code of the plugin: `maven`, `publish`, `text/Unexpected.java` | 15 | All |
| Tests, sample builds and documents of this phase | About 130 | Not read again. The tests were run |

The author of the code made this review, an AI agent working alone. It does not replace a review by
another person.

## Vulnerability Findings

### [LOW] SEC-050: A profile in `settings.xml` could turn off what a POM turns on

- **Location**: `src/main/java/org/eclipse/csi/pia/maven/Options.java`
- **OWASP Category**: A10:2025-Mishandling of Exceptional Conditions
- **CWE**: CWE-636: Not Failing Securely ('Failing Open')
- **Reference Link**: https://cwe.mitre.org/data/definitions/636.html
- **Evidence**: a new test failed before the correction, for each of the three options
- **Description**: `skip`, `skipSnapshots` and `dryRun` are on as soon as a POM or the command line
  says so. Maven prefers a property in an active profile of `settings.xml` to the same property in a
  POM, and no longer tells the plugin the value of the POM. With `pia.skip` set to `false` in the
  settings, a project that its POM holds back would have been published without a word.
- **Severity**: low, because it needs control over the settings of the build and a project that has
  enabled the publication
- **Remediation**: the publication now fails and names the profile, unless the command line turns
  the option on. `OptionsTest` covers it. The rule is in `data-model.md`, "Option value", in
  `maven-goal.md` and in `messages.md`.
- **Security Task**: TASK-SEC-050, corrected

## Trials

| Question | Trial | Result |
| --- | --- | --- |
| Do the tests notice a missing rule for the options? | 81 harmed copies of the code | The tests now notice each of them |
| Do the sample builds notice a missing protection? | 9 harmed copies, each with real Maven builds | Seven were noticed. In the other two, a second protection made up for the missing one |
| Can several executions in a parallel build start two publications? | Eight executions at the same moment | One publication |
| Is an error that nobody has foreseen shown without its message? | An error with a secret in its message, in the goal and at the end of the build | Only the class of the error and places in the code are shown |

`mvn verify` passes with the three supported pairs of Java and Maven: 940 tests and 15 sample builds
each.

## Confirmed Secure Patterns

- Without `enabled`, no build publishes. Wrong or undefined values of an option that holds a
  publication back lead to a failure, never to a publication.
- The publication starts only after every project of the build has succeeded.
- A message shows the name of an unknown option, never its value. A value that contains a token is
  not shown.
- Values from outside are cleaned before they reach the log.

## Limits

- The publication itself does not exist yet. T126 adds it, and T131 reviews it.
- If Maven does not tell where a value comes from, the plugin cannot always tell the value of a
  parent POM from the own one of the project. Only POMs that another plugin has built in memory are
  affected.
- `RootProject` contains a temporary rule until T261.
- Not tried: Windows and macOS.

## Next Steps

1. T131 reviews the publication, with the first upload.

The optional tools of the review command, Architecture Guard and flash-mem, are not installed. The
security memory was read directly.
