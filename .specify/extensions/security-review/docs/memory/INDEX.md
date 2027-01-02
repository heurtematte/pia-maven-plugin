# Security Memory

An index of the security reviews of this repository, and the lessons that later reviews need. A
review reads this file first. Every review adds a row to the first table.

## Security Reviews

| Document | Type | Date | Risk | Findings | OWASP |
|---|---|---|---|---|---|
| .specify/extensions/security-review/docs/security-reviews/2026-12-29-publish-sbom-plan.md | plan | 2026-12-29 | MEDIUM | C:0 H:0 M:9 L:4 | A02,A03,A04,A06,A07,A08,A09,A10 |
| .specify/extensions/security-review/docs/security-reviews/2026-12-30-publish-sbom-tasks.md | tasks | 2026-12-30 | MEDIUM | C:0 H:0 M:4 L:14 | A01,A02,A03,A06,A07,A08,A09,A10 |
| .specify/extensions/security-review/docs/security-reviews/2026-12-31-publish-sbom-phases-1-2.md | branch | 2026-12-31 | INFORMATIONAL | C:0 H:0 M:0 L:0 | A09 |
| .specify/extensions/security-review/docs/security-reviews/2026-12-31-publish-sbom-phase-3.md | branch | 2026-12-31 | LOW | C:0 H:0 M:0 L:1 | A10 |
| .specify/extensions/security-review/docs/security-reviews/2026-12-31-publish-sbom-phase-4.md | branch | 2026-12-31 | NONE | C:0 H:0 M:0 L:0 | - |
| .specify/extensions/security-review/docs/security-reviews/2026-12-31-publish-sbom-phase-5.md | branch | 2026-12-31 | NONE | C:0 H:0 M:0 L:0 | - |
| .specify/extensions/security-review/docs/security-reviews/2026-12-31-publish-sbom-phase-6.md | branch | 2026-12-31 | NONE | C:0 H:0 M:0 L:0 | - |
| .specify/extensions/security-review/docs/security-reviews/2026-12-31-publish-sbom-phases-7-9.md | branch | 2026-12-31 | NONE | C:0 H:0 M:0 L:0 | - |
| .specify/extensions/security-review/docs/security-reviews/2026-12-31-publish-sbom-phase-10.md | branch | 2026-12-31 | NONE | C:0 H:0 M:0 L:0 | - |
| .specify/extensions/security-review/docs/security-reviews/2026-12-31-publish-sbom-audit.md | audit | 2026-12-31 | NONE | C:0 H:0 M:0 L:0 | - |
| .specify/extensions/security-review/docs/security-reviews/2027-01-01-ci-faster-checks.md | branch | 2027-01-01 | LOW | C:0 H:0 M:0 L:1 | A03 |
| .specify/extensions/security-review/docs/security-reviews/2027-01-01-documentation-site-plan.md | plan | 2027-01-01 | MEDIUM | C:0 H:0 M:4 L:3 | A06,A08,A09 |
| .specify/extensions/security-review/docs/security-reviews/2027-01-02-documentation-site-branch.md | branch | 2027-01-02 | MEDIUM | C:0 H:0 M:2 L:2 | A03,A06,A08 |

## Lessons

| Lesson | Read it when a change touches |
|---|---|
| [Fixed coordinates do not decide which plugin runs](lessons.md#fixed-coordinates-do-not-decide-which-plugin-runs) | A documented job, a settings file, a repository in a POM |
| [Files of a build job can take effect outside of their folder](lessons.md#files-of-a-build-job-can-take-effect-outside-of-their-folder) | How a documented job takes over files, `.mvn`, the example for Jenkins |
| [A build job on GitLab CI can set variables in later jobs](lessons.md#a-build-job-on-gitlab-ci-can-set-variables-in-later-jobs) | The example for GitLab CI, `needs`, `dependencies`, artifacts |
| [An element in a POM beats the command line](lessons.md#an-element-in-a-pom-beats-the-command-line) | A plugin of the release, `release.yml`, an option of the goal |
| [Compiling the tests runs code of their libraries](lessons.md#compiling-the-tests-runs-code-of-their-libraries) | The second build in `verify`, a library of the tests |
| [The exit code of GnuPG does not show a revoked key](lessons.md#the-exit-code-of-gnupg-does-not-show-a-revoked-key) | Signatures, `KEYS` |
| [Another plugin can replace the POM during the build](lessons.md#another-plugin-can-replace-the-pom-during-the-build) | Where a value was configured, which project is the root project |
| [Some protections need a test that fails without them](lessons.md#some-protections-need-a-test-that-fails-without-them) | `transport`, the mock, TLS, repeated requests |
| [A list of checksums does not help if the replaced file writes it](lessons.md#a-list-of-checksums-does-not-help-if-the-replaced-file-writes-it) | The list of checksums, GitHub Packages, how a project changes to a new version of the plugin |
| [A new container can contain a folder of the build](lessons.md#a-new-container-can-contain-a-folder-of-the-build) | The examples for GitLab CI and Jenkins, the page for a runner or an agent |
| [GitHub names the pull request that has introduced a commit](lessons.md#github-names-the-pull-request-that-has-introduced-a-commit) | The job `check`, the rules for `main`, the approval of a release |
| [A job that was skipped or cancelled has not failed](lessons.md#a-job-that-was-skipped-or-cancelled-has-not-failed) | The conditions of a job in a workflow, `All checks passed` |
| [A value inside the execution of a parent POM wins](lessons.md#a-value-inside-the-execution-of-a-parent-pom-wins) | An option of the goal, values from a parent POM |
| [Maven prints the text of a cause](lessons.md#maven-prints-the-text-of-a-cause) | Exceptions and messages of the plugin, `transport` |
| [A review of merged changes needs two commits](lessons.md#a-review-of-merged-changes-needs-two-commits) | A task for a security review, the rules for a pull request that needs one |
| [A job of its own does not isolate a tool](lessons.md#a-job-of-its-own-does-not-isolate-a-tool) | A workflow or a command that runs a tool from outside, and what happens with its output |
| [A style sheet can show another command](lessons.md#a-style-sheet-can-show-another-command) | The website, a check that compares the text of a page |
| [A browser and a parser read a page differently](lessons.md#a-browser-and-a-parser-read-a-page-differently) | The website, a check of HTML, the Content Security Policy |
| [Known elements can still hide something from the parser](lessons.md#known-elements-can-still-hide-something-from-the-parser) | `website/check.py`, a list of allowed elements, a pattern with `\s` |

## Accepted Risks

The owner has accepted these risks. A review counts a risk as active until its entry names who is
responsible, the reason, when it is reviewed next and the event that ends it. All entries name
them: the maintainers of the plugin are responsible and review the risks with every pull request
(decisions of the owner, 2026-12-30 and 2027-01-01).

| Risk | Entry |
|---|---|
| Extensions, and libraries that a POM adds to the plugin, can take the token | AR-001 in `specs/001-secure-token-handling/spec.md` |
| Every job of a Jenkins instance can publish for the project | AR-002 in `specs/001-secure-token-handling/spec.md` |
| Two repositories with the same product name replace each other's SBOM | AR-001 in `specs/003-publish-sbom/spec.md` |
| The tool for the website can change the text of a page | AR-001 in `specs/004-documentation-site/spec.md` |
| The job that publishes the website can get an identity token that PIA accepts | AR-002 in `specs/004-documentation-site/spec.md` |
| The website is not yet on a domain of the Foundation | AR-003 in `specs/004-documentation-site/spec.md` |
| Specification 002 has no red team report | "Constitution Check" in `specs/003-publish-sbom/plan.md` |
