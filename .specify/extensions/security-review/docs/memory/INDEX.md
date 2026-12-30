# Security Memory

An index of the security reviews of this repository, and the lessons that later reviews need. A
review reads this file first. Every review adds a row to the first table.

## Security Reviews

| Document | Type | Date | Risk | Findings | OWASP |
|---|---|---|---|---|---|
| .specify/extensions/security-review/docs/security-reviews/2026-12-29-publish-sbom-plan.md | plan | 2026-12-29 | MEDIUM | C:0 H:0 M:9 L:4 | A02,A03,A04,A06,A07,A08,A09,A10 |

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

## Accepted Risks

The owner has accepted these risks. A review counts a risk as active until its entry names the
responsible person, the reason, the date of the next review and the event that ends it. In all four
entries, the person and the date are still missing.

| Risk | Entry |
|---|---|
| Extensions, and libraries that a POM adds to the plugin, can take the token | AR-001 in `specs/001-secure-token-handling/spec.md` |
| Every job of a Jenkins instance can publish for the project | AR-002 in `specs/001-secure-token-handling/spec.md` |
| Two repositories with the same product name replace each other's SBOM | AR-001 in `specs/003-publish-sbom/spec.md` |
| Specification 002 has no red team report | "Constitution Check" in `specs/003-publish-sbom/plan.md` |
