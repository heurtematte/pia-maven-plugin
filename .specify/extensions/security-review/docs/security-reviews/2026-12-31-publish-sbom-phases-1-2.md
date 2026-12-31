---
document_type: security-review
review_type: branch
assessment_date: 2026-12-31
codebase_analyzed: pia-maven-plugin (Phases 1 and 2 of specs/003-publish-sbom)
total_files_analyzed: 48
total_findings: 1
overall_risk: INFORMATIONAL
critical_count: 0
high_count: 0
medium_count: 0
low_count: 0
informational_count: 1
owasp_categories: [A09]
cwe_ids: [CWE-532]
asvs_requirements: [V7.1.1]
mitre_techniques: [T1528]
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

# Security Review: Phases 1 and 2 of the Plugin

## Executive Summary

The review found no vulnerability. It has one informational finding, SEC-049, which is already
corrected. The plugin still publishes nothing: its goal only writes one line, and no code of the
goal calls the packages for the token and for PIA yet.

## Branch Diff Reviewed

- **Target**: commit `c30dd35`, and the changes for the tasks T031 to T061 that were not committed
  yet on the day of the review
- **Base**: commit `acade75`, the last one before the code. Part of the changes is already on
  `main`, so a comparison with `main` alone would have missed it
- **Size**: 114 changed files

| Part | Files | Read for this review |
| --- | --- | --- |
| Code of the plugin, `src/main/java/` | 28 | All |
| `pom.xml`, `.github/`, `.gitignore`, `SECURITY.md`, settings of the sample builds | 7 | All |
| Mock servers, search for tokens, tests of the package `service` | 13 | All |
| Other tests, their files, documents, license and task list | 66 | Not read again. The tests were run |

The author of the code made this review, an AI agent working alone. It does not replace a review by
another person.

## Vulnerability Findings

### [INFORMATIONAL] SEC-049: The printed form of an answer contains text of the server

- **Location**: `src/main/java/org/eclipse/csi/pia/transport/Answer.java`
- **OWASP Category**: A09:2025-Security Logging and Alerting Failures
- **CWE**: CWE-532: Insertion of Sensitive Information into Log File
- **ASVS Requirement**: V7.1.1
- **MITRE Technique**: T1528
- **Reference Link**: https://cwe.mitre.org/data/definitions/532.html
- **Evidence**: statically reviewed
- **Description**: Java gives a record a printed form with all of its fields. That of `Answer`
  contained the request ID and the address of a redirect as the server had sent them. A server can
  repeat the token there. No code prints an answer, so nothing could leak. A later message or a
  line for debugging could have changed that.
- **Remediation**: `Answer` has a fixed printed form now, and `TransportTest` checks it. T213 adds
  the user and the password to `ProxySetting`, which is a record too. It needs the same protection
  in that task.
- **Security Task**: TASK-SEC-049, corrected for `Answer`, open for `ProxySetting` until T213

## Trials

All of them used local servers and throwaway tokens, with Java 17, 21 and 25.

| Question | Trial | Result |
| --- | --- | --- |
| Can an answer bring the token into a text of the plugin? | 18 answers that repeat the token or try to write commands into the log: in the status line, in headers, in broken HTTP, in JSON, behind the shown part, with a space after each character | In no case did the outcome contain 12 characters of the token, a control character, `::` or `##` |
| Does the check for network traces (R17) find every trace that prints the token? | 22 values of the Java properties for traces | Four of them printed the token. The check finds all four |
| Can the JDK send an SBOM twice after a cut connection? | A cut connection behind a proxy, with and without the property that lets the JDK repeat a POST | With the property, the JDK opens a second tunnel. The server received one upload in every case |
| Do the tests notice a missing protection? | Harmed copies of the code: 45 for `transport`, 42 for `identity`, 44 for `service` | The tests now notice each harmed protection. Five copies went unnoticed at first. Three of them led to a better test. Two showed code without an effect, which was removed |

`mvn verify` passes with the three supported pairs of Java and Maven.

## Confirmed Secure Patterns

- Only `TokenCheck` can create an `IdentityToken`, and `PiaClient` accepts no other type. The token
  is forgotten after the call.
- Only the package `transport` opens connections. A test reads the compiled classes and refuses
  every other use.
- `transport` sets the certificates, the check of the host name, the proxy and the ban on redirects
  itself. A property of the JDK or another plugin cannot switch off the check of the host name.
- The JDK gets the body of an upload only once. Only a missing connection leads to another attempt.
- The status decides about the result, never a text of the server.
- Exceptions of the JDK and of the JSON library are never passed on, because they can quote a header
  or an answer.
- Token, credential and address are checked before the JDK sees them, because it would repeat a
  wrong header in its message.
- No workflow has a secret or a right to write. The actions are pinned to a commit, and the archive
  of Maven is compared with a checksum.
- The mock servers listen only on `127.0.0.1`. Their key is created when the tests run.

## Limits

- Not tried: a real PIA, the token service of a real CI platform, a real proxy, Windows and macOS.
- The message for a failure does not exist yet (T125, T176, T216). The trials looked at the values
  that it will show.
- The accepted risks in the security memory stay active. This part of the code does not change
  them.

## Next Steps

1. An administrator makes the settings of T025 before the code of `transport`, `identity` and
   `service` is merged into `main`.
2. T213 gives `ProxySetting` a printed form without the password.

The optional tools of the review command, Architecture Guard and flash-mem, are not installed. The
security memory was read directly.
