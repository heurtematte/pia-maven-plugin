# Specification Quality Checklist: Publish SBOMs to PIA

**Purpose**: Validate specification completeness and quality before proceeding to planning
**Created**: 2026-12-28
**Feature**: [spec.md](../spec.md)

## Content Quality

- [x] No implementation details (languages, frameworks, APIs)
- [x] Focused on user value and business needs
- [x] Written for non-technical stakeholders
- [x] All mandatory sections completed

## Requirement Completeness

- [x] No [NEEDS CLARIFICATION] markers remain
- [x] Requirements are testable and unambiguous
- [x] Success criteria are measurable
- [x] Success criteria are technology-agnostic (no implementation details)
- [x] All acceptance scenarios are defined
- [x] Edge cases are identified
- [x] Scope is clearly bounded
- [x] Dependencies and assumptions identified

## Feature Readiness

- [x] All functional requirements have clear acceptance criteria
- [x] User scenarios cover primary flows
- [x] Feature meets measurable outcomes defined in Success Criteria
- [x] No implementation details leak into specification

## Coverage of the request

| User need | Requirements | Stories |
| --- | --- | --- |
| 1. Configuration in the POM, including inherited configuration | FR-001, FR-010, FR-013 | 1, 7 |
| 2. Explicit activation, nothing published by ordinary local builds | FR-001, FR-003, FR-005 | 3 |
| 3. Standalone publication of an SBOM produced earlier | FR-002, FR-011 | 1 |
| 4. Identity tokens on any CI platform | FR-019 and specification 001 | 2 |
| 5. Token security, authorization left to PIA | FR-019 to FR-021 and specification 001 | 2 |
| 6. Endpoint, audience, product name, product version, latest flag | FR-006 to FR-009 | 1 |
| 7. SBOM selection, checks before upload, no duplicates | FR-008, FR-012 to FR-017, FR-024, FR-030 | 5 |
| 8. Useful and harmless messages, unknown outcomes, no unsafe retries | FR-022 to FR-030 | 4 |
| 9. Dry run | FR-018 | 6 |
| 10. Skip option | FR-004, FR-005 | 3 |

| Situation to cover | Scenarios (story.number) |
| --- | --- |
| Successful publication | 1.1 to 1.4, 1.8, 2.1, 2.2 |
| Unauthorized identity | 2.4 |
| Invalid token, incorrect audience | 2.3, 2.4 |
| Missing or malformed SBOM | 1.5, 5.4, 5.5, 6.2 |
| Multi-module build | 5.1 to 5.15 |
| Partial failure | 5.9 |
| Timeout | 4.1 |
| Redirect | 4.5 |
| Backend error | 4.2 |
| Secret redaction | 2.3, 2.6, 4.7 |

The maintainer added the following after the first red team session. The second one, on 2026-12-29,
has examined it:

| Addition | Requirements | Scenarios (story.number) |
| --- | --- | --- |
| GitHub Packages | FR-036, FR-041 to FR-043 | 8.9 to 8.11 |
| Parent POM without a setting in its projects | FR-010, FR-033 | 7.2, 7.4, 7.6, 7.8, 7.9 |
| One pattern for projects of different structures | FR-012, FR-033 | 5.14 |
| SNAPSHOT versions | FR-004, FR-005, FR-016, FR-018 | 3.6 to 3.8, 5.15, 6.4 |
| CycloneDX 1.4 to 1.7 | FR-008, FR-011, FR-028, FR-031 | 1.8, 6.1 |
| Staged releases | FR-033 | 7.7, 7.10 |
| Architecture in C4 diagrams, neutral documentation | FR-033, FR-044, FR-045 | By review |

Principle VIII of the constitution is covered by two specifications. Specification 002 covers the
checks of every pull request, pinned actions and Dependabot. This one covers the tests of the
publication (FR-031, FR-032), Maven Central, GitHub Packages and the releases (FR-034 to FR-043,
Story 8). The constitution does not mention GitHub Packages and is still respected, because every
release goes through Maven Central.

## Notes

- Audience: the readers are the maintainers of Maven projects and, for Story 8, those of the plugin.
  They are not a general public.
- The specification names Maven concepts, PIA's upload service with its status codes, the CycloneDX
  Maven plugin, the Maven Central tools and the C4 model, because the request or the constitution
  requires them and users see them. How the plugin is built is left to the plan.
- Each functional requirement ends with the principles that it implements.
- The section Clarifications of the specification records the choices that the maintainer has made.
- FR-033, FR-039, FR-040, FR-044 and FR-045 concern documentation and rules, and are verified by
  review. FR-034 and FR-037 also depend on settings of the repository, which are verified on GitHub.
  Story 8 can only be verified completely once the project has access to its namespace on Maven
  Central.
- "Feature meets measurable outcomes" means that every success criterion is covered by requirements.
  The outcomes themselves can only be measured once the feature exists.
- Red team: the specification matches the trigger category `contracts`. In the current catalog, only
  the lens "Trust-Boundary Adversary" covers this category.
