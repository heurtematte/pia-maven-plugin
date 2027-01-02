# Instructions for coding assistants

`pia-maven-plugin` publishes existing CycloneDX JSON SBOMs to PIA from a CI job. It has one goal,
`pia:publish-sbom`, and handles a short-lived identity token. It needs Java 17 and Maven 3.9.0 or
newer. It is a public repository.

If this page and another document differ, the [constitution](.specify/memory/constitution.md) wins,
then the specifications in `specs/`.

## Commands

| Purpose | Command |
| --- | --- |
| Tests of one package, about 20 seconds | `mvn test '-Dtest=org/eclipse/csi/pia/identity/**'` |
| Rules for documents, workflows and packages, about 10 seconds | `mvn test '-Dtest=org/eclipse/csi/pia/project/**'` |
| Some sample builds | `mvn verify -DskipTests '-Dinvoker.test=setup-*,s3-*'` |
| Everything, before a commit | `mvn verify` |
| Correct the format | `mvn spotless:apply` |
| Tests of the release | `bash .github/release/tests/run.sh [NAME...]` |
| The website on this machine, with Docker | `python3 website/website.py serve --release none` |
| Tests of the website, about 2 minutes | `python3 -m unittest discover --start-directory website/tests` |

The skill `verify-change` says which of them a change needs. Two runs of Maven in the same folder
disturb each other.

## Where things are

| Place | Content |
| --- | --- |
| `src/main/java/org/eclipse/csi/pia/` | `maven` (the goal), `publish`, `sbom`, `identity` (the token), `service` (PIA), `transport` (HTTPS), `json`, `text` |
| `src/test/java/org/eclipse/csi/pia/` | The same packages, `mock` (PIA and the token service), `samples` (checks of the sample builds), `project` (rules for the repository) |
| `src/it/` | Sample builds with a real Maven. `setup-*` prepares files for the others |
| `.github/release/` | The scripts of the release and their tests |
| `docs/` | The documentation for users and maintainers |
| `website/` | The programs, the theme and the tests of the website that shows `docs/` |
| `specs/003-publish-sbom/` | The specification, the plan with the borders of the packages, the contracts and the open tasks |
| `specs/004-documentation-site/` | The same for the website |

Read only the part that the task needs. The documents are long.

## How to work

- **Bug fix, update or documentation**: a failing test first, then the smallest change.
- **Change of a behavior that the specification already describes**: use the skill `change-note`.
- **New feature**: the constitution demands the Spec Kit flow. Begin with `/speckit-specify`.
- **The token, the connection, the release, the website or a documented CI job**: also use the skill
  `sensitive-change`. The complete list is in
  [maintaining.md](docs/maintaining.md#security-review-of-a-change).
- Tests, documentation and behavior change together. [CONTRIBUTING.md](CONTRIBUTING.md) says what
  else belongs to a change.
- Work alone. Start other agents only if the user asks for them. Review a result once.
- Say what was tested, with the result, and what was not.

## Never

- Never print, log or store a token, a key or a password, also not in a test. Use invented values.
- Never contact a real PIA, publish anything or start a release. The tests use local servers.
- Never weaken or skip a test or a rule to make a build pass.
- Never invent an address, a field or a token claim of PIA. The current code of PIA decides.
- Never add a runtime dependency without a decision of the maintainers.
- Never mark a task as done that `tasks.md` leaves to a person, and never claim an approval or a
  review that did not happen.
- Never commit, push, merge, or change a pull request or a setting of the repository unless the user
  asks for it.
- Never describe an unknown weakness in a public place. [SECURITY.md](SECURITY.md) says how to
  report it.

## Texts and commits

- Everything in the repository is in plain, neutral English, in lines of at most 100 characters.
  Tables and links may be longer. No local paths and no names of persons.
- Commit messages follow Conventional Commits, for example `fix: report a lost answer as unknown`.
  The text says why.
- Commits are signed (`-S`) and signed off (`-s`). An `Assisted-by` line names the assistant. If the
  signature fails, stop and tell the user.
