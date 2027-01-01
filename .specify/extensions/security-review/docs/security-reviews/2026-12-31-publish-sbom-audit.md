---
document_type: security-review
review_type: audit
assessment_date: 2026-12-31
codebase_analyzed: pia-maven-plugin (complete code)
total_files_analyzed: 85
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

# Security Review: Complete Code before the First Release

## Executive Summary

The review found no vulnerability in the plugin, its release or its examples. The plugin has one
library at runtime, sends a token only to the configured address over a checked connection, and
reports an upload without a clear answer as unknown. The review rests on the code and on tests with
local servers. No release, example or upload has run on a real platform yet.

## Scope

The whole repository, as it was on the day of the review. Most of it was not committed yet.

| Part | Files | Read for this review |
| --- | --- | --- |
| Code of the plugin in `src/main/` | 51 | All |
| Examples in `docs/examples/` | 16 | All |
| Workflows, scripts and settings of the release, `dependabot.yml` | 16 | All |
| `pom.xml` and `SECURITY.md` | 2 | All |
| Tests in `src/test/` and `src/it/`, test bench in `.github/release/tests/` | Not counted | Not read again. The tests were run, and all files were searched for secrets |
| Documents in `docs/` and `specs/` | Not counted | Used as the rules to compare with |

The author of the code made this review, an AI agent working alone. It does not replace a review by
another person.

## Vulnerability Findings

None.

Two mistakes without a security effect were corrected on the same day. The tests of the last phase
showed them, not the reading of the code:

- `check-files.sh` could stop a correct release with "contains no source", because `grep --quiet`
  ended before `unzip` had written all names. It never let a wrong file pass. A test with 5000
  sources now covers it.
- `Transport` received its answers in threads that all plugins of a build share. If another plugin
  kept them busy, an accepted upload was reported as unknown. The plugin never reported a wrong
  success and sent nothing twice. Each call now has its own thread, and a test covers it.

## Trials

| Question | Trial | Result |
| --- | --- | --- |
| Which traces of the JDK print the token? | 21 values of three Java properties with Java 17, 21 and 25, on a real local TLS connection | Exactly those that `NetworkTrace` refuses |
| Does a library or build plugin have a known vulnerability? | The 6 direct dependencies and 22 plugins of `pom.xml`, asked at `osv.dev` on 2026-12-31 | None known |
| Does the plugin behave as documented? | The 11 scenarios in section 4 of `quickstart.md` | All as described. No server got the token without a checked connection |
| Does it behave the same with every supported version? | All tests and sample builds with three pairs of Java and Maven | No failure |
| Is there a secret in the repository? | A search through all files | Only invented tokens in tests, and the throwaway token of the sample builds in `pom.xml` |
| Do the workflows and the examples follow the rules of `zizmor`? | An offline check with its strictest rules | No finding. One line is accepted, and the file names the reason |

## Confirmed Secure Patterns

**Connection**

- The client follows no redirect. It uses its own TLS context and always checks the name of the
  server, even if a Java property switches this check off.
- The client hands out the body of a request once and only when the connection asks for it. So
  "nothing was sent" is a fact and not a guess. An upload is repeated only if there was no
  connection.
- An answer is read up to 64 KiB and within a time limit. A call that reaches the limit is ended.

**Token**

- The plugin gets a new token for each SBOM and forgets it after the call.
- A token in an option of the build is refused, and the message does not repeat it.
- Messages of exceptions never reach the log. Texts of a server are cleaned, and hidden if they
  repeat 12 characters of the token.
- An address and the credential of a CI platform are checked before the first request.

**Files and publication**

- Each SBOM is read once. The plugin checks and sends these same bytes.
- File patterns cannot leave the folder of the project. Links are resolved before paths are
  compared.
- Nothing is published unless every project of the build has succeeded.

**Release**

- The report of Phase 10 names these patterns. They still apply.

## Limits

- Three accepted risks stay active: AR-001 and AR-002 of
  `specs/001-secure-token-handling/spec.md`, and AR-001 of `specs/003-publish-sbom/spec.md`.
- If Maven's settings name a user for a proxy, the plugin can allow the login method Basic for the
  whole Java process and not only for its own calls.
- `osv.dev` was asked only for the libraries and plugins that `pom.xml` names, not for the libraries
  that the build plugins use themselves. The only library of the plugin at runtime needs no other
  one.
- The settings on GitHub do not exist yet (T025 and T358). GitHub, Maven Central, GitHub Packages,
  the other CI platforms and PIA were not asked.

## Next Steps

1. The code that handles the token goes to `main` only after T025. Then a second maintainer has to
   read and approve it.
2. T186 and T358 to T363 try the plugin, the release and the examples on the real platforms.
3. Repeat this review if the code that handles the token changes before the first release.

The optional tools of the review command, Architecture Guard and flash-mem, are not installed. The
security memory was read directly.
