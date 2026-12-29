# Contract: Checks, Dependency Updates and Releases

**Plan**: [../plan.md](../plan.md) | **Requirements**:
[002](../../002-ci-pipeline-dependabot/spec.md) and Story 8 of [003](../spec.md)

This file says what contributors and maintainers see and use: the names of the checks, the settings
of the repository, the inputs of the release workflow and what it answers. A requirement number
without a prefix belongs to 003.

## Files

| File | Purpose |
| --- | --- |
| `.github/workflows/ci.yml` | Checks every pull request and every change on the main branch |
| `.github/workflows/dependency-graph.yml` | Reports the complete list of Maven dependencies to GitHub, only from the main branch |
| `.github/workflows/release.yml` | Releases a version. The only workflow that knows the namespace and the credentials of Maven Central |
| `.github/release/` | The scripts that `release.yml` calls, and Maven settings without any value of a credential |
| `.github/dependabot.yml` | Weekly updates |
| `KEYS` | The public keys that sign the releases |

## Rules for every workflow

- Every action is pinned to a full commit SHA, with its version in a comment.
- `permissions: {}` for the workflow. Each job names the rights that it needs and says why.
- `cache-mode: none`: nothing restores or saves a cache. No job takes an artifact of another run
  (002, FR-012).
- `actions/checkout` with `persist-credentials: false`. Every job has a time limit.
- `pull_request_target`, `workflow_run` and `issue_comment` do not occur.
- A workflow with the trigger `pull_request` has no secret, no `id-token` and no right to write.

## The checks (`ci.yml`)

Triggers: `pull_request`, and `push` to `main`. There is no filter on paths, because a check that
does not run would block the pull request. A new commit in a pull request stops the run of the
previous one. On the main branch, every commit keeps its own run.

| Name of the check | What it does | Time limit |
| --- | --- | --- |
| `Java 17, Maven 3.9.0` | `mvn --batch-mode --show-version verify` | 15 minutes |
| `Java 21, Maven 3.9.16` | The same | 15 minutes |
| `Java 25, Maven 3.10.3` | The same | 15 minutes |
| `Workflow files` | Checks the workflows, the examples for GitHub Actions, `dependabot.yml` and the release scripts | 15 minutes |
| `All checks passed` | Succeeds only if every other job has succeeded | 5 minutes |

- `All checks passed` is the only check that the branch rule requires. Its name stays the same when
  a version of Java or Maven changes. It always runs and compares the list of results exactly,
  because GitHub counts a skipped check as passed.
- One failed combination does not stop the others.
- Maven comes from Maven Central in exactly this version. The workflow contains its SHA-512 and
  compares it.
- `mvn verify` contains everything that a contributor can run at home (002, FR-008): unit tests,
  sample builds, compiler warnings, format, SpotBugs, fixed versions, the plugin descriptor, the
  borders between the packages, the documented examples. It needs no secret and no access to GitHub.
- The reports of the unit tests, the reports of the sample builds and their complete logs are kept
  for 30 days, also after a failure. The log of a failed check names the test or the rule. For a
  failed sample build, it also contains the complete log of this build (`streamLogsOnFailures`).
- `Workflow files` runs `zizmor` with the strictest rules, and a small rule of our own that refuses
  every right to write, `id-token` and every secret in a workflow for pull requests. It then runs
  the tests of the release scripts, with a throwaway key and local servers.

A contributor behind a mirror or a proxy adds `-Dinvoker.mergeUserSettings=true`, so that the sample
builds use the contributor's own Maven settings.

## Updates (`dependabot.yml`)

- Once a week, for Maven and for GitHub Actions.
- A version is proposed when it is 7 days old. Security updates do not wait.
- Minor and patch versions come in one pull request for each of the two. Each major version comes
  alone.
- `org.apache.maven:*` is ignored for version updates, always with `update-types`. A rule with
  `versions` or with a name alone would also hold back security updates.
- The versions that the sample projects use are declared in the main POM, because Dependabot does
  not read the samples. A plugin stands in `pluginManagement`. A library that only samples use is a
  real dependency with the scope `test`, because Dependabot can leave out an entry that stands only
  in `dependencyManagement`.
- For GitHub Actions, it reads the workflows and `docs/examples/`, so that the examples get the same
  updates. It reads neither the container image nor the Maven plugins in these examples. A
  maintainer renews them before each release. A second group for major versions, with
  `group-by: dependency-name`, gives each action one pull request for both folders (002, FR-015).

`docs/maintaining.md` explains the following to maintainers (002, FR-020):

| Task | Steps |
| --- | --- |
| Leave one update out of a group | Add the exact version to `ignore` in `dependabot.yml`, with the reason as a comment. Or write `@dependabot ignore <name> minor version`, which also holds back security fixes in this range |
| Raise the oldest version of Maven | Change the property `version.maven`, the entry of the oldest version in `ci.yml` with its checksum, the documentation and the changelog. Then decide on the version number of the release |
| Add a version of Java or a line of Maven | Add an entry to the list in `ci.yml` and to the documentation |
| Handle an alert for a library of Maven | It is not delivered with the plugin. Dismiss the alert with this reason, or raise the version |
| Judge an update | Passing checks do not prove that an update is harmless. GitHub raises no alert for a pinned action, only `zizmor` reports it. GitHub raises none for a build plugin either, only the weekly updates cover it. An update of an action in `release.yml` needs a security review |
| Merge | A text such as `[skip ci]` in the message prevents the checks on the main branch |
| Review a change of the checks | A pull request that changes a workflow, a rule or a test is judged by its own version of them. Review these changes first |
| Handle an alert for an indirect library | Dependabot cannot always propose a fix. Then set the fixed version by hand in the main POM |
| Keep room for updates | Dependabot proposes no new version while 5 of its pull requests are open. Merge or close some of them first. Security updates have a limit of their own |
| Follow PIA | When a release of PIA changes its API or its threat model, compare the contract baseline with it. If they differ, change the constitution, the contract and the mock |

## Settings of the repository

An administrator makes these settings once and checks them after every move of the repository. They
are not part of the code, so `docs/maintaining.md` contains this list.

**Rule for the main branch** (Settings, Rules, Rulesets). Active, with an empty bypass list:

- no deletion, no force push;
- a pull request with one approval, "Dismiss stale pull request approvals when new commits are
  pushed" and "Require approval of the most recent reviewable push";
- the required check `All checks passed` from GitHub Actions. "Require branches to be up to date
  before merging" stays off.

**Actions** (Settings, Actions, General):

- only actions of GitHub, `zizmorcore/zizmor-action` and
  `advanced-security/maven-dependency-submission-action`, all pinned to a full commit SHA.
  `zizmor-action` gets a fixed version of `zizmor` in its input `version`;
- approval of the first run only for contributors who are new to GitHub;
- a token that can only read, no pull requests by GitHub Actions, no self-hosted runner;
- logs and artifacts are kept for 90 days, and never for less than 30.

**Security**: dependency graph, Dependabot alerts, Dependabot security updates, secret scanning with
push protection, and private vulnerability reporting are on. "Automatic dependency submission" is
off, because it runs the code of unmerged pull requests with the right to write. "Grouped security
updates" is off.

**People**: at least two maintainers, because authors cannot approve their own pull requests. GitHub
counts the approval of everyone with write access, so only maintainers get this access (002,
FR-006). If others need it too, the rule for the main branch also asks for a review of the code
owners, and a `CODEOWNERS` file names the maintainers.

## The release workflow (`release.yml`)

### Starting it

A maintainer first merges a pull request that sets the version, waits for its checks, and puts a tag
such as `v1.0.0` on the merge commit. The only trigger is `workflow_dispatch`, on the branch `main`,
with two inputs:

| Input | Values |
| --- | --- |
| `tag` | The tag to release |
| `target` | `maven-central`, `maven-central-and-github-packages`, `github-packages` (only a test version, such as `1.0.0-beta.1`), or `rehearsal` |

A rehearsal uploads the version to Maven Central, waits for the validation, removes the upload and
publishes nothing.

Only one release runs at a time. Others wait and are not cancelled (`queue: max`). A run that waits
for its authorization also blocks the next one.

"Maintainer" means a person with one of the roles in `MAINTAINER_ROLES`, by default `admin` and
`maintain`.

### Jobs

| Job | Runs | Rights | Secrets | Task |
| --- | --- | --- | --- | --- |
| `check` | Always | Read contents, pull requests, actions, packages | None | Checks who starts what, and decides what to do |
| `build` | For a new version | Read contents | None | `mvn verify` on the commit. Hands over three JARs and their SHA-256 |
| `verify` | After `build` | Read contents | None | Checks the content of the JARs and of the POM, builds a second time and compares. Writes the summary for the person who authorizes |
| `release` | After `verify`, or after `check` if a version is only completed | Read contents, actions, packages | The four of the environment | Signs, uploads, publishes, waits |
| `record` | After `release`, not for a rehearsal | Write contents | None | Creates the GitHub Release |
| `packages` | After `record`, if wanted | Read contents, write packages | None | Stores the files on GitHub Packages |

Every job takes the scripts from the main branch, never from the tagged commit. What it builds,
signs or publishes comes from the commit that `check` has found. It reads the tag again only to make
sure that it has not moved.

### What `check` requires

1. The run is on `main`. The person who started it and the person who repeated it are maintainers.
2. The environment `release` has the settings below, and none of the four secrets is visible outside
   of it. For each name, the job gets only the result of a comparison with an empty text, never a
   value.
3. The tag exists and is protected against changes and deletion. It is `v` and the version of the
   POM, such as `v1.0.0`. This version follows Semantic Versioning and is no SNAPSHOT version.
4. The commit is in `main` and is the one that GitHub created when it merged a pull request. A
   maintainer other than the author has approved the last commit of this pull request.
5. The checks of 002 have passed for this commit. For a version that is only completed, the
   signature of the release key takes the place of these checks and of the approval in item 4.
   GitHub deletes old results, and the person who approved can have left the project since.

If GitHub gives no usable answer to one of these questions, the job stops.

It then decides:

| On Maven Central | Files on GitHub Packages | GitHub Release | Result |
| --- | --- | --- | --- |
| Yes | Any | Any | With the target `maven-central-and-github-packages`: take the files from Maven Central, create the GitHub Release if it is missing, and complete GitHub Packages. With `maven-central`, if there is no immutable GitHub Release: take the files from Maven Central and only create the GitHub Release. Otherwise stop: already published |
| No | Some or all | Any | Stop. If the GitHub Release says that Maven Central has published it: it is not visible there yet, start again later. If all files are there: already published on GitHub Packages. Otherwise, only "Re-run failed jobs" of the run that created the GitHub Release can complete a test version. The message names this run. If this is no longer possible, take a new number |
| No | None | Yes | Stop: the number is used. If the GitHub Release says that Maven Central has published it: it is not visible there yet, start again later. Otherwise, the same advice as in the row above |
| No | None | No | New version |
| No answer to one of the three | | | Stop |

It adds a changing query parameter to every request to Maven Central, because the servers in front
of it keep the answer "not there" for more than 12 minutes. A version without a pre-release part is
refused for `github-packages`.

### What `verify` requires

- The three JARs have the right names. Both the plugin JAR and the sources JAR contain the text of
  the license. The plugin JAR contains the descriptor with the right coordinates and the goal.
- The POM contains the project information that Maven Central asks for, with the EPL-2.0 as the
  license. It has no parent, module, profile, build extension, repository or
  `distributionManagement`, and the three release plugins have no dependency of their own. Anything
  of this kind could bring foreign code next to the signing key.
- A second build of the same commit gives the same files. If not, the summary says so, and the
  person who authorizes decides (FR-038).

The summary shows the version, the commit, the checksums, the result of the second build, and the
question whether the contract baseline has been compared with the current PIA (FR-040).

### What `release` does

1. It checks the settings of the environment and the tag again. It refuses an authorization by
   somebody who has started or repeated the run, or who is not a maintainer. "Re-run failed jobs"
   does not repeat `check`, so this step also checks that the person who repeated the run is a
   maintainer. For a new version, it makes the decision of `check` once more, and stops if another
   run has used the number in the meantime. The message asks for a new run.
2. It creates an empty folder outside of every checkout with the POM of the commit and the three
   JARs. It compares the JARs with the checksums from `build`, and stops if one is missing or
   differs, or if there is any other file.
3. It signs the four files. Only this step receives the signing key.
4. It checks the four signatures with `KEYS`, and compares the POM with that of the commit again. It
   packs the files for Maven Central without an upload and checks the package: 24 files, the four
   files with a signature and four checksums each.
5. It hands the 24 files over to the later jobs, before anything is published.
6. It asks Maven Central about earlier attempts. It stops if the version is published or being
   published, or if there is no answer. It removes every other upload of this version.
7. The official plugin uploads the files under a name that contains the version, the run and the
   commit, and waits for the validation. The step then checks the package that was really uploaded,
   and that the upload contains only this version.
8. It checks once more that the tag has not moved, asks once for the publication and never repeats
   this request.
9. It waits until Maven Central states that the version is published, for one hour at most.
10. In every case, it finally removes the uploads of this run that are not published and not being
    published.

Steps 7 to 10 do not run for `github-packages`. Step 6 runs there if the environment has the token
of Maven Central, because an earlier run may have uploaded the same version (FR-036). A missing
access to the namespace does not stop it there, but a token that Maven Central refuses does. Without
the token or this access, the job instead looks for other runs with this tag in their name
(`run-name`). It stops if one of them has reached step 7 in any attempt, or if GitHub gives no
answer. The message asks for a token with this access or, if there is none any more, for a new
number. Steps 8 and 9 do not run for `rehearsal`.

If a version is only completed, the job does this instead of the steps 2 to 10: it takes the 24
files from Maven Central, checks them like those of a new version, and hands them over. It neither
builds nor signs.

If such a version has no immutable GitHub Release, the job first reads the name of its published
upload at Maven Central. It stops if this name contains another commit than that of the tag, or if
it cannot be read, because somebody may have moved the tag since the first run (FR-035, FC-09). The
message names both commits. The version can be completed when the tag points to the right commit
again.

Maven runs only single goals here, never a phase, with these pinned plugins:
`build-helper-maven-plugin` (tells Maven which finished files belong to the project),
`maven-gpg-plugin` and `central-publishing-maven-plugin`. The time limit of the job is 180 minutes,
more than all its waits together. No step uses the option `-X`, because the official plugin then
prints its credential.

### The GitHub Release (`record`)

- Every version gets one, with the tag, the commit and an attached file. The file contains the
  commit, the address of the run, the checksums of the four files and their signatures, and whether
  Maven Central has published the version. The request to GitHub names the tag, but no target
  commit, because GitHub can refuse one if a workflow in `main` has changed since.
- It is immutable: nobody can change its attached files or its tag, and GitHub accepts no other
  release for this tag, even after the release has been deleted. The text of the page can still
  change, so `check` reads only the attached file.
- Nobody deletes the immutable GitHub Release of a version. Without it, `check` does not know that
  the number is used (FR-043), and a version on Maven Central can no longer be completed.
- The job checks that the GitHub Release is immutable, also if it existed already. If it is not, the
  job stops and names the setting. A maintainer then turns it on, deletes this GitHub Release and
  starts a new run.
- A version that goes only to GitHub Packages is recorded before its first file is stored there. A
  version that goes to Maven Central is recorded when Maven Central has published it.
- If the version already has one, the job compares the checksums in the attached file with those of
  its own files. It stops if one differs, because another run has then used the number. Otherwise it
  leaves the GitHub Release as it is and goes on. This is the usual case when only GitHub Packages
  is completed.
- With the target `github-packages`, the job stops if it is repeated without `release` and the
  version still has no GitHub Release, because another run can have sent the version to Maven
  Central since. Nothing has been stored yet, so the message asks for a new run.

### GitHub Packages (`packages`)

- The job compares the files that exist and stops if one differs, before it changes anything.
- It stores each missing file with a request of its own: first a file, then its signature and
  checksums. The POM comes last, so that nobody can use an incomplete version by accident.
- It reads all 24 files again and reports success only if all are identical.
- The right to write comes from the token of the run. The token is never sent to another host.

### Results

The two targets are reported separately. Each step ends in one of three ways:

| Result | Meaning | What a maintainer does |
| --- | --- | --- |
| Done | Maven Central states that the version is published, or GitHub Packages has all files | Nothing |
| Stopped | The message names the reason, and whether anything was sent | Correct the reason. Then "Re-run failed jobs" or a new run. If the reason lies in the tagged commit, take a new number, because the tag is protected |
| Unknown | It could not be found out whether the version is published | For Maven Central: start the workflow again later with the same tag. It first finds out. Take no new number before that. For GitHub Packages: "Re-run failed jobs" |

If the answer to an upload was lost and Maven Central then lists no upload, the result is "unknown",
not "nothing there". A test version that is not on Maven Central and already has a GitHub Release
can only be completed with "Re-run failed jobs" of the run that created this GitHub Release. A new
run stops, and so does "Re-run all jobs" of this run. "Re-run failed jobs" then begins with `check`
too, so only a new number is left.

Without access to the namespace (FR-041), a run for Maven Central and a rehearsal still do
everything up to step 5. Without the signing key, every run for a new version does everything up to
step 2. The run then stops with one of these reasons, and nothing has been sent to Maven Central:

| Missing | The message says |
| --- | --- |
| Signing key | The environment has no `GPG_PRIVATE_KEY` or no `GPG_PASSPHRASE`. Nothing was signed or published |
| Token of Maven Central | The environment has no `CENTRAL_SONATYPE_TOKEN_USERNAME` or no `CENTRAL_SONATYPE_TOKEN_PASSWORD` |
| Valid token | Maven Central refuses the credentials |
| Access to the namespace | The account has no access to the namespace, and where the documentation explains how to get it |

The name of the namespace is a setting of its own in `release.yml`, `CENTRAL_NAMESPACE`. The Eclipse
Foundation can have registered `org.eclipse.csi` or its parent `org.eclipse`.

### Settings for releases

**Environment `release`**:

- "Required reviewers": the maintainers, at least two people;
- "Prevent self-review": on. "Allow administrators to bypass configured protection rules": off;
- "Deployment branches and tags": "Selected branches and tags" with one rule, the branch `main`. The
  choice "Protected branches only" is not used, because it accepts every branch if no branch has a
  protection rule;
- secrets: `GPG_PRIVATE_KEY`, `GPG_PASSPHRASE`, `CENTRAL_SONATYPE_TOKEN_USERNAME`,
  `CENTRAL_SONATYPE_TOKEN_PASSWORD`. No repository or organization secret has one of these names.

**Tags** `v*`, two rules, because an exception always counts for a whole rule:

- no change and no deletion, with an empty bypass list;
- creation only by maintainers.

**Releases**: "Enable release immutability" is on. Nobody deletes the immutable GitHub Release of a
version.

GitHub's own setting against self-review only looks at the person who started the first attempt. The
job `release` therefore checks the authorization itself.

## `docs/release.md`

It contains, so that any authorized maintainer can release (FR-040):

- the settings above, and how the project gets the access to the namespace;
- the signing key: who keeps the main key, how the subkey is exported, where the public key is
  published, and what happens when it expires;
- before a release: the comparison of the contract baseline with the current PIA, the container
  image and the Maven plugins in `docs/examples/`, the choice of the number (FR-039), and the
  migration notes for a new major version;
- how to start and authorize a release, and what to do for each message;
- how to build a release again and compare it, with the known exceptions: the same main version of
  Java, new files that everybody can read (umask 002 or 022), and the signatures;
- the manual checks below, each with its date and a name;
- a move of the repository: push all tags to the new one, make all settings again, and never use an
  old number.

## Tests

| What | How | Cases |
| --- | --- | --- |
| `ci.yml`, `dependency-graph.yml`, `dependabot.yml` | `zizmor`, the rule of our own, and a unit test that compares the versions in `ci.yml` with the POM and the documentation | 002, Stories 1 to 3 |
| `release.yml` | Rules for the text of the file: the only trigger, the tag in the name of each run, no cache, no secret outside of the environment except in the comparisons of `check`, key and token never in the same step, only the named goals and no phase in `release`, rights to write only in `record` and `packages`. Wrong versions of the file have to fail | FC-19, FC-22, FC-23 |
| Checks before the credentials | The script with prepared answers of GitHub, also with wrong settings of the environment and with an authorization by the person who started or repeated the run | FC-05, FC-07, FC-28, and the settings for FC-06 and FC-27 |
| Finished files | A changed, a missing and an additional file. Maven is not called | FC-20, FC-24, FC-26 |
| Maven Central | The real plugins and a local server. It loses answers, repeats an upload, lists an upload late, refuses, and hides a published version for a while. In one case, the tag moves to another commit with the same POM before the version is completed. In another one, a run with `github-packages` and without the token follows an unknown result | FC-07, FC-08, FC-09, FC-21 |
| GitHub Packages | A local server that stores each file once, and stops after some files. The failed jobs of a run are also repeated after another run has used the number | FC-45, FC-46, FC-47, FC-48, FC-49 |

Some things only GitHub can show. A maintainer checks them by hand after the first setup, after a
move of the repository and after a change of the settings:

| Check | Case |
| --- | --- |
| Start a changed `release.yml` on a branch: it cannot reach the environment, and nobody can authorize it | FC-06 |
| Start it on a tag: the same, also again after a refusal, and after a publication whose result never came back | FC-27 |
| Create a GitHub Release for a tag that is no version, delete it, and try to use the tag again: GitHub refuses it | FC-49 |
| A pull request from a fork reads no secret, gets no identity token and changes nothing. A file that it leaves in a cache does not reach the next build of `main` | 002, SC-004 |
| A pull request with a failed check or without an approval cannot be merged. Dependabot opens the pull requests that the Independent Test of Story 3 expects | 002, Stories 1 and 3 |
| Authorize a release that you have started yourself: it is refused | FR-034 |
| Publish a test version on GitHub Packages only, and use it in a sample project | Story 8 |
| Each example for a CI platform runs there, for a branch and for a tag, and publishes nothing from another branch. On GitHub Actions, its protected environment refuses other branches too | [publication-job.md](publication-job.md) |

Two parts of Story 8 need the real Maven Central: the rehearsal of a complete version, and an upload
without a signature, which a person with the account makes on the web page and then removes.

One check needs a person who does not know the plugin. Before version 1.0.0, this person follows the
documentation for one CI platform and publishes the SBOM of a project that is already registered in
PIA, in under 30 minutes and without a script, a password or an API key (SC-006; 001, SC-005).
