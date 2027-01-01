# Maintaining the plugin

This page is for the maintainers. It says how to judge and merge changes, how to handle updates and
reports of weaknesses, and which settings the repository on GitHub needs.

## Pull requests

### Approve a pull request

- Review a change of a workflow, a rule or a test first. A pull request that changes the checks is
  judged by its own version of them.
- Check that the change follows the [constitution](../.specify/memory/constitution.md).
- If it relies on the behavior of PIA, compare it with the current code of PIA, not only with the
  [contract](../specs/003-publish-sbom/contracts/pia-sbom-upload.md).
- Check that it corrects every diagram in [architecture.md](architecture.md) that it makes wrong,
  and that it adds an entry to [CHANGELOG.md](../CHANGELOG.md) if users notice the change.
- Check whether it needs a [security review](#security-review-of-a-change).
- Check whether it changes a threat or a protection in [threat-model.md](threat-model.md), and
  whether it corrects this page too.
- Check whether it makes one of the [accepted risks](#accepted-risks) larger.

### Merge

Do not write `[skip ci]` or a similar text into the message of a merge. It prevents the checks on
the main branch.

Two pull requests can pass separately but not together. The checks of the main branch then fail.
Correct this before the next merge.

### Security review of a change

A pull request needs a security review before it is merged if it touches

- the packages `identity`, `transport`, `service`, `json` or `text`, or the options for the
  connection,
- the classes `EndOfBuild`, `MavenProxy`, `Publication` or `PublicationFailure`, which handle the
  token, the environment variables, the login of a proxy and the error that Maven prints,
- the documented jobs in `docs/examples/` and their settings files,
- `release.yml`, `dependency-graph.yml`, the job `snapshot` in `ci.yml`, `.github/release/` or
  `KEYS`,
- in `pom.xml`, the runtime dependency or the entries of the three release plugins
  `maven-gpg-plugin`, `central-publishing-maven-plugin` and `build-helper-maven-plugin`.

This is also true for the weekly pull request of Dependabot if it contains one of these changes.
Some of them never come with an update, such as those of `KEYS`, of the release scripts and of the
packages `json` and `text`.

## SNAPSHOT versions

After each merge, the job `SNAPSHOT version` in [ci.yml](../.github/workflows/ci.yml) stores the
version of the main branch on GitHub Packages, once all checks have passed. It needs no secret and
no authorization. [security.md](security.md#a-snapshot-version-for-a-trial) says how to use it.

- Everyone who can merge can publish such a version. It has no signature and is no release.
- The job stores nothing if the version in `pom.xml` has no `-SNAPSHOT`, or if the main branch
  already has a newer commit. Its notice gives the reason.
- If the job fails, the checks are still valid. Choose "Re-run failed jobs", within 7 days.
- GitHub keeps every stored version. Delete old ones from time to time on the page of the package.
  Never delete a version without `-SNAPSHOT` there.

## Updates

Once a week, Dependabot proposes new versions of the Maven dependencies, of the build plugins and of
the GitHub Actions. A version is proposed when it is 7 days old. Minor and patch versions come in
one pull request for Maven and one for GitHub Actions. Each major version comes alone. Security
updates do not wait.

### Judge an update

Passing checks do not prove that an update is harmless. Read what has changed.

- GitHub raises no alert for a pinned action. Only `zizmor`, in the check `Workflow files`, reports
  it.
- GitHub raises no alert for a build plugin either. Only the weekly updates cover it.
- These updates need a [security review](#security-review-of-a-change), also if they are a part of
  the weekly pull request: an action in `release.yml`, `dependency-graph.yml` or `docs/examples/`,
  one of the three release plugins, and the runtime dependency.

### Leave one update out of a group

Add the exact version to `ignore` in [dependabot.yml](../.github/dependabot.yml), with the reason as
a comment:

```yaml
      # Fails with Java 17, see the pull request of the update.
      - dependency-name: "org.example:library"
        versions: ["2.1.0"]
```

You can also write `@dependabot ignore <name> minor version` in the pull request. This also holds
back security fixes in this range.

### Keep room for updates

Dependabot proposes no new version while 5 of its pull requests are open. Merge or close some of
them first. Security updates have a limit of their own.

### Handle an alert

- **A library of Maven**, `org.apache.maven:*`: it is not delivered with the plugin, because each
  build uses the libraries of its own Maven. Dismiss the alert with this reason, or raise the oldest
  supported version of Maven.
- **An indirect library**: Dependabot cannot always propose a fix. Then set the fixed version by
  hand in [pom.xml](../pom.xml).

### Raise the oldest version of Maven

Dependabot does not propose it. Change the property `version.maven` in [pom.xml](../pom.xml), the
entry of the oldest version in [ci.yml](../.github/workflows/ci.yml) with its checksum, the
[README](../README.md) and the changelog. Then decide on the version number of the release.

### Take over a new version of a supported line of Maven

Dependabot does not propose it either. Before each release at the latest, replace the entry of this
line in [ci.yml](../.github/workflows/ci.yml) together with its checksum, and the version in the
[README](../README.md). The same applies to the Maven of `release.yml`.

The checksum is the SHA-512 that the Maven project publishes next to each archive, on
[Maven Central](https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/) and in the
[archive of Apache](https://archive.apache.org/dist/maven/maven-3/).

### Add a version of Java or a line of Maven

Add an entry to the list in [ci.yml](../.github/workflows/ci.yml) and the version to the
[README](../README.md). A unit test compares both with the POM.

## Follow PIA

When a release of PIA changes its API or its threat model, compare the
[contract baseline](../.specify/memory/constitution.md) with it. If they differ, change the
constitution, the contract and the mock in `src/test/java/org/eclipse/csi/pia/mock/`.

## Accepted risks

The maintainers are responsible for these risks. Whoever approves a pull request also checks whether
the change makes one of them larger, and whether the event that ends one has happened. The entry is
then corrected.

| Risk | Where it stands |
| --- | --- |
| AR-001 and AR-002 of the protection of the token | [Specification 001](../specs/001-secure-token-handling/spec.md#accepted-risks) |
| AR-001 of the publication | [Specification 003](../specs/003-publish-sbom/spec.md#accepted-risks) |
| No red team has examined the specification of the checks | [Plan](../specs/003-publish-sbom/plan.md#constitution-check), "Quality gates of the constitution" |

## Answer a report of a weakness

The maintainers answer it.

1. GitHub shows a private report only to administrators and, in an organization, to its security
   managers. It tells them about a new one only if they watch the repository, at least for "Security
   alerts". One of them adds the other maintainers to the report.
2. Only the newest version gets a correction, because a release comes only from `main`. Release the
   corrected version.
3. Publish an advisory on GitHub that names the affected versions, and add a note to the page of
   each of them. Maven Central never removes a version.

A weakness that the project finds itself in a published version goes the same way: an administrator
describes it in a draft advisory, which is private. The report of a security review names it only
when the corrected version is available.

## Settings of the repository

An administrator makes these settings once and checks them after every move of the repository. They
are not part of the code.

### Rule for the main branch

Settings, Rules, Rulesets. Active, with an empty bypass list:

- no deletion, no force push;
- a pull request with one approval, "Dismiss stale pull request approvals when new commits are
  pushed" and "Require approval of the most recent reviewable push";
- the required check `All checks passed` from GitHub Actions. "Require branches to be up to date
  before merging" stays off.

### Actions

Settings, Actions, General:

- only actions of GitHub, `zizmorcore/zizmor-action` and
  `advanced-security/maven-dependency-submission-action`, all pinned to a full commit SHA;
- approval of the first run only for contributors who are new to GitHub;
- a token that can only read, no pull requests by GitHub Actions, no self-hosted runner;
- logs and artifacts are kept for 90 days, and never for less than 30.

### Security

- On: dependency graph, Dependabot alerts, Dependabot security updates, secret scanning with push
  protection, and private vulnerability reporting.
- Off: "Automatic dependency submission", because it runs the code of unmerged pull requests with
  the right to write, and "Grouped security updates".

### People

At least two maintainers, because authors cannot approve their own pull requests. GitHub counts the
approval of everyone with write access, so only maintainers get this access. If others need it too,
the rule for the main branch also asks for a review of the code owners, and a `CODEOWNERS` file
names the maintainers.
