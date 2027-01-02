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
- `website.yml`, the folder `website/` or its entries in `dependabot.yml`, because a job of this
  workflow can get an identity token, and the site shows commands that users copy,
- in `pom.xml`, the runtime dependency or the entries of the three release plugins
  `maven-gpg-plugin`, `central-publishing-maven-plugin` and `build-helper-maven-plugin`.

This is also true for the weekly pull requests of Dependabot if they contain one of these changes.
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
one pull request for Maven and one for GitHub Actions. Each major version comes alone. Everything
for the [website](#website) comes in a third one. Security updates do not wait.

### Judge an update

Passing checks do not prove that an update is harmless. Read what has changed.

- GitHub raises no alert for a pinned action. Only `zizmor`, in the check `Workflow files`, reports
  it.
- GitHub raises no alert for a build plugin either. Only the weekly updates cover it.
- These updates need a [security review](#security-review-of-a-change), also if they are a part of
  the weekly pull request: an action in `release.yml`, `dependency-graph.yml` or `docs/examples/`,
  one of the three release plugins, the runtime dependency, an action in `website.yml`, and
  everything in the group `website`. How to read the last one is described
  [below](#judge-an-update-of-the-website).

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

## Website

The workflow [website.yml](../.github/workflows/website.yml) publishes the documentation after each
change of the main branch and after each release. Nobody starts it. The
[contract](../specs/004-documentation-site/contracts/publication.md) explains each job and why it is
built in this way. [CONTRIBUTING.md](../CONTRIBUTING.md#the-website) says how to see and check the
site on your own machine.

The site shows the documents of the latest release first, and those of the main branch below
`main/`. A correction therefore reaches the documents of a release only with the next release. Until
then, it stands only in those of the main branch.

### If a publication fails

The previous site stays online. Open the run and read the message:

| Message | What to do |
| --- | --- |
| "Nothing was published", as a notice, or "Nothing to publish" | Nothing. The main branch or Maven Central has something newer, and the run for it publishes the site |
| "Nothing was published", as an error | The message names the reason. Correct it. Choose "Re-run failed jobs", within 7 days. After that, or if the message names the environment or a version, choose "Re-run all jobs" |
| "The environment github-pages" | Compare the environment with [the settings](#settings-of-the-website) |
| "Maven Central does not show version" | The version was not there after 20 minutes. Choose "Re-run all jobs" when Maven Central shows it |
| "Somebody has moved the tag", or "no longer leads to" | See [A tag that somebody has moved](release.md#a-tag-that-somebody-has-moved) |
| "The site shows version", and a lower one or none was found | Nobody can take a version back from Maven Central. Find out whether its tag is still on the main branch |
| "The present site" | The site does not answer, or its `state.json` cannot be read. Try again later. If it stays like this, turn GitHub Pages off and on again. The next run then begins without a site |
| A line that begins with the version and the name of a page | `check` has found something in this page. Correct the document or the program in a pull request |
| "Result unknown" | See [below](#if-the-site-shows-something-foreign), step 2, and compare the archive by hand |
| "Turn GitHub Pages off now" | See [below](#if-the-site-shows-something-foreign) |

If a release has ended with a failure after Maven Central has published the version, no run starts
for the site. The next change of the main branch brings this version to the site, and so does
"Re-run all jobs" of the last run.

### If the site shows something foreign

These steps also apply if a version of the tool turns out to be malicious.

1. Turn GitHub Pages off in the settings. This needs no run and no review.
2. Open the run that `state.json` on the site or the message names. Keep its log and its artifacts.
   The job `Publish the checked files` has compared the archive `github-pages-…` with the checksum
   that the job `Check the files` has reported.
3. Put the last good version of the tool into
   [requirements.txt](../website/requirements.txt) through a reviewed pull request.
4. Turn GitHub Pages on again directly before the merge, and look at the site after its run. Nobody
   has tried whether GitHub shows the old files again in between.
5. Report it as [SECURITY.md](../SECURITY.md) says.

### Judge an update of the website

Dependabot proposes the tool, Mermaid and the container image in one pull request. It needs a
[security review](#security-review-of-a-change) before anybody runs it on their own machine.

1. Read the changes of each package between the two versions, above all of `zensical`.
2. If the check `Website` fails because of unknown files, take its artifact `known-files`. Compare
   it with [known-files.json](../website/known-files.json), and find the origin of each new entry in
   the package. Only then put it into the repository.
3. If a page of the latest release fails, its documents cannot change any more. An entry in
   [exceptions.json](../website/exceptions.json) allows one page of one release, with a reason. It
   never allows an unknown file, another example or another address, also not for a link. Remove it
   when `check` says that nobody needs it any more.
4. Run `python3 website/website.py licenses`, and read the license of each new part.
5. Repeat the [check of the accessibility](#check-the-accessibility).

A new major version of Mermaid is not proposed, because the theme has to support it first. Its
security updates still come.

Dependabot waits until a version is 7 days old. Keep this rule when you make a list of packages by
hand, unless it is a security update. The first lines of `requirements.txt` and `accessibility.txt`
name the command. Add `--exclude-newer "7 days"` to it.

### Warn the readers

A notice in [security-notices.json](../website/security-notices.json) stands above every page of the
releases that it names, for example after a key was stolen. It needs a date, the versions, a short
text and a link. It changes nothing else, and it describes only what is
[public already](#answer-a-report-of-a-weakness). Remove it when it no longer applies.

### Check the accessibility

Before the first publication, and before each change of the theme or of the version of the tool is
merged:

1. Run `python3 website/website.py accessibility`. It opens every page in both themes and in two
   widths.
2. Reach everything with the keyboard, and see where the focus is.
3. Then listen to one page of each kind with a screen reader.
4. Use the menu with a width of 360 pixels.
5. Look at each diagram in both themes, and compare it with the text next to it.

Write the result into this table:

| Date | Version of the tool | Screen reader and browser | Result and name |
| --- | --- | --- | --- |
| | | | |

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
| AR-001 of the website: the tool could change the text of a page | [Specification 004](../specs/004-documentation-site/spec.md#accepted-risks) |
| AR-002 of the website: the publishing job can get an identity token that PIA accepts | The same |
| AR-003 of the website: until the repository moves, the site is not on a domain of the Eclipse Foundation, although its [handbook](https://www.eclipse.org/projects/handbook/#trademarks-website) demands this. No agreement of the Foundation is on record | The same |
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

### Settings of the website

`website.yml` checks the second and the third line at the beginning of each run. Without these
settings, every run fails.

- Settings, Pages: the source of the site is "GitHub Actions".
- Settings, Environments, `github-pages`: "Selected branches and tags" with one rule, the branch
  `main`.
- The same page: "Allow administrators to bypass configured protection rules" is off.
- The same page: It has no secret and no variable.
- Settings, Pages: "Enforce HTTPS" is on.

| Repository | All five settings confirmed, date and name |
| --- | --- |
| | |

### People

At least two maintainers, because authors cannot approve their own pull requests. GitHub counts the
approval of everyone with write access, so only maintainers get this access. If others need it too,
the rule for the main branch also asks for a review of the code owners, and a `CODEOWNERS` file
names the maintainers.
