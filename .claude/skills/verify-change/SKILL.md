---
name: verify-change
description: Choose and run the right checks for a change of this repository, fast ones while working and the complete ones before a commit. Use after every change of code, tests, workflows, release scripts or documents, and before saying that something works, is fixed or is ready.
---

# Verify a change

Two levels: a fast check after each step, and the complete check once before a commit.

## 1. Fast check, after each step

Look at `git status --short`, and run only what belongs to the changed files.

| Changed | Run |
| --- | --- |
| A package in `src/main/java/org/eclipse/csi/pia/` | `mvn test '-Dtest=org/eclipse/csi/pia/PACKAGE/**'` |
| The goal, its options or the order of the steps | The same for `maven`, and the sample builds of the story, for example `mvn verify -DskipTests '-Dinvoker.test=setup-*,s3-*'` |
| `src/it/NAME/` | `mvn verify -DskipTests '-Dinvoker.test=setup-*,NAME'` |
| `docs/`, a Markdown file in the main folder, `.github/workflows/`, `dependabot.yml` | `mvn test '-Dtest=org/eclipse/csi/pia/project/**'` |
| `docs/examples/` | The line above while working, then the complete `mvn verify`, because many samples take their commands from these files |
| `.github/release/`, `release.yml`, the release part of `pom.xml` | `bash .github/release/tests/run.sh NAME`, with the cases in `.github/release/tests/cases/` that fit. Also the rules of the project, as for `docs/` |
| `website/`, `docs/`, or another document of the site | `python3 website/website.py build --rehearse-release` and then `python3 website/website.py check target/website/files`. They see only what is committed |
| A program in `website/` | In `website/tests/`: `python3 -m unittest test_NAME`, with the tests of the changed unit |
| The theme or the version of the tool | `python3 website/website.py accessibility`, which needs Docker and a browser |

The sample builds need `setup-*` each time.

## 2. Complete check, before a commit

1. Run `mvn verify`.
2. If a release file changed, also run `bash .github/release/tests/run.sh` without a name.
3. If something in `website/` or `website.yml` changed, also run
   `python3 -m unittest discover --start-directory website/tests`. It needs Docker or Podman.
4. If the change concerns time limits, parallel work, servers or processes, repeat step 1 with few
   processors, as in CI. On Linux: `taskset --cpu-list 0-3 mvn verify`.
5. If the change uses another function of Java or Maven, or changes `pom.xml`, run step 1 with the
   oldest and the newest pair of versions in `.github/workflows/ci.yml`. If a version is not
   installed, say so and leave this pair to CI. Do not install anything without asking.

A documentation change without code needs only the rules of the project from the first table.

## Keep it fast and reliable

- Send the output into a file outside of the repository, and read its end and the lines with
  `ERROR`. Do not print complete logs. Keep the exit code: a pipe into `tail` hides it.
- Run the complete check in the background, and go on with work that changes no file of the
  repository.
- Never run Maven twice at the same time in one folder, because both write to `target/`. Two pairs
  of versions at the same time need two worktrees of Git. Do not run more than two at once.
- Steps 1 and 2 can run at the same time. Then give the release tests fewer processors, for example
  with `CASES_AT_ONCE=4`.
- Repeat a complete run only after a change, not to feel safer.

## If something fails

1. Read the report: `target/surefire-reports/`, or `target/it/NAME/build.log` for a sample.
2. Find the cause before changing anything. Repeat only the failed test.
3. A test that fails only sometimes has a cause too. Repeat it with few processors. Never answer
   with a longer time limit or a second attempt without an explanation.
4. Never delete, skip or weaken a test to get a passing build. If a test is wrong, show why.

## Report

Name each command, its result with the number of tests, and the versions of Java and Maven. Then
name what did not run and why. "Passes" means that the command ran after the last change.
