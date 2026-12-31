---
document_type: security-review
review_type: branch
assessment_date: 2026-12-31
codebase_analyzed: pia-maven-plugin (Phase 4 of specs/003-publish-sbom)
total_files_analyzed: 14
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

# Security Review: Phase 4 of the Plugin

## Executive Summary

The review found no vulnerability. With this phase, the plugin publishes for the first time: it
selects the SBOMs of a project with a single module, checks everything, obtains a token for each
SBOM and sends it to PIA.

## Branch Diff Reviewed

- **Target**: the changes for the tasks T092 to T130, which were not committed yet on the day of the
  review
- **Base**: the state that the review of Phase 3 describes

| Part | Files | Read for this review |
| --- | --- | --- |
| New or changed code of the plugin: `publish`, `maven/EndOfBuild.java`, `maven/Options.java`, `maven/RootProject.java`, `sbom/CycloneDxReader.java` | 12 | All |
| Code from earlier phases that handles the token for the publication: `service/PiaClient.java`, `identity/IdentityToken.java` | 2 | Again, together with its new callers |
| Tests, sample builds and documents of this phase | About 90 | Not read again. The tests were run |

The author of the code made this review, an AI agent working alone. It does not replace a review by
another person.

## Vulnerability Findings

None.

## Trials

| Question | Trial | Result |
| --- | --- | --- |
| Do the unit tests notice a missing rule? | 83 harmed copies of the code and of one page | The tests now notice 82. The other one only gives memory back before a message is written, and no test can see this |
| Do the sample builds notice a missing protection? | 8 harmed copies, each with real Maven builds | All were noticed |
| Does an SBOM that does not fit into the memory reveal anything? | An SBOM of 300 MB, and Maven with little memory | The message names the file and its size. No token was obtained |
| Does a damaged library reveal anything? | An empty library in the place of `jackson-core` | Only the class of the error and places in the code are shown |

`mvn verify` passes with the three supported pairs of Java and Maven: 1049 tests and 44 sample builds
each.

## Confirmed Secure Patterns

- Every check of the configuration and of all SBOMs comes before the first token. One problem stops
  the whole publication.
- Each SBOM gets a token of its own. The plugin checks it before use, sends it in one header to the
  configured address only, and forgets it after the call, also if the call ends with an error.
- The first SBOM that PIA does not accept ends the publication. The plugin does not send it again by
  itself, and says so if PIA may have stored it.
- PIA receives the bytes that were checked. The file is read only once.
- If a value looks like a token, the publication is refused, and the message does not show the
  value.
- Texts from a server, from an SBOM and from a file name are cleaned before they reach the log. A
  text that repeats a part of the token is not shown.
- A network trace of Java that would print the token stops the publication, also a dry run.
- A project that could belong to a larger build counts as a module and is refused for now.

## Limits

- The proxy of Maven is not used yet. Until T215, the plugin connects directly.
- The option `tokenSource`, patterns, builds with several projects and inherited names are refused
  until T175, T261, T262 and T298.
- The messages about a failed call are still short. T176, T177, T216 and T217 complete them.
- Not tried: Windows, macOS and a real installation of PIA.

## Next Steps

1. T187 reviews the next phase, with the ways to obtain a token.

The optional tools of the review command, Architecture Guard and flash-mem, are not installed. The
security memory was read directly.
