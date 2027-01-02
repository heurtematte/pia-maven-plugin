# Contract: Checks, Dependency Updates and Releases

**Plan**: [../plan.md](../plan.md) | **Requirements**:
[002](../../002-ci-pipeline-dependabot/spec.md) and Story 8 of [003](../spec.md)

This file says what contributors and maintainers see and use: the names of the checks, the settings
of the repository, the inputs of the release workflow and what it answers. A requirement number
without a prefix belongs to 003.

## Files

| File | Purpose |
| --- | --- |
| `.github/workflows/ci.yml` | Checks every pull request and every change on the main branch. Stores the SNAPSHOT version of the main branch |
| `.github/workflows/dependency-graph.yml` | Reports the complete list of Maven dependencies to GitHub, only from the main branch |
| `.github/workflows/release.yml` | Releases a version. The only workflow that knows the namespace and the credentials of Maven Central |
| `.github/workflows/website.yml` | Publishes the website with the documentation, only from the main branch. The [contract of specification 004](../../004-documentation-site/contracts/publication.md) describes it |
| `.github/release/` | The scripts that `release.yml` calls, and Maven settings without any value of a credential |
| `SECURITY.md` | How to report a weakness, and which versions get a correction |
| `.github/dependabot.yml` | Weekly updates |
| `KEYS` | The public keys that sign the releases |

## Rules for every workflow

- Every action is pinned to a full commit SHA, with its version in a comment.
- `permissions: {}` for the workflow. Each job names the rights that it needs and says why.
- `cache-mode: none`: nothing restores or saves a cache. No job takes an artifact of another run
  (002, FR-012).
- `actions/checkout` with `persist-credentials: false`. Every job has a time limit.
- `pull_request_target`, `workflow_run` and `issue_comment` do not occur. The only exception is
  `workflow_run` in `website.yml`, for the end of `release.yml` on the main branch (004, FR-033).
- No command contains an expression such as `${{ inputs.tag }}`, because its value would become a
  part of the script. A step gets such a value as a variable. A workflow with commands sets
  `shell: bash` under `defaults`. Without it, GitHub goes on after a command that has failed inside
  a pipe. The output of a script is only taken with an assignment on a line of its own, such as
  `commit=$(script)`. In `echo "commit=$(script)"` or `export commit=$(script)`, Bash goes on even
  if the script has failed.
- Outside of `release.yml`, no workflow has a secret, `id-token` or a right to write. The only
  exceptions are the right `contents: write` in `dependency-graph.yml`, the right `packages: write`
  of the job `snapshot` in `ci.yml`, and the rights `pages: write` and `id-token: write` of the job
  `publish` in `website.yml`, whose steps are fixed (004, FR-036).

## The checks (`ci.yml`)

Triggers: `pull_request`, and `push` to `main`. There is no filter on paths, because a check that
does not run would block the pull request. A new commit in a pull request stops the run of the
previous one. On the main branch, every commit keeps its own run.

| Name of the check | What it does | Time limit |
| --- | --- | --- |
| `Java 17, Maven 3.9.0, part 1` and `part 2` | `mvn --batch-mode --show-version verify`, divided into two jobs | 15 minutes |
| `Java 21, Maven 3.9.16, part 1` and `part 2` | The same | 15 minutes |
| `Java 25, Maven 3.10.3, part 1` and `part 2` | The same | 15 minutes |
| `Workflow files` | Checks the workflows, the examples for GitHub Actions, `dependabot.yml` and the POM | 15 minutes |
| `Test of the release, edge s8` and `fc sec` | Runs the tests of the release scripts, divided into two jobs | 15 minutes |
| `Website` | Tests the programs of the website, builds it as it would be published, and checks it ([specification 004](../../004-documentation-site/contracts/publication.md#the-checks-of-a-pull-request)) | 15 minutes |
| `All checks passed` | Succeeds only if every other job has succeeded | 5 minutes |

- `All checks passed` is the only check that the branch rule requires. Its name stays the same when
  a version of Java or Maven changes. It always runs and compares the list of results exactly,
  because GitHub counts a skipped check as passed.
- One failed combination does not stop the others.
- Part 1 runs the unit tests, SpotBugs and some of the sample builds. Part 2 runs the other sample
  builds. A test compares the two lists with the folders in `src/it/`, and the names in the jobs for
  the release with its cases. Each sample and each case has to belong to exactly one job, apart from
  the samples `setup-*`, which both parts need. This test also runs in `Workflow files`, because
  part 1 cannot notice that it leaves out the unit tests.
- Maven comes from Maven Central in exactly this version. The workflow contains its SHA-512 and
  compares it.
- `mvn verify` contains everything that a contributor can run at home (002, FR-008): unit tests,
  sample builds, compiler warnings, format, SpotBugs, fixed versions, the plugin descriptor, the
  borders between the packages, the documented examples. It needs no secret and no access to GitHub.
- The reports of the unit tests, the reports of the sample builds and their complete logs are kept
  for 30 days, also after a failure. The log of a failed check names the test or the rule. For a
  failed sample build, it also contains the complete log of this build (`streamLogsOnFailures`).
- `Workflow files` runs `zizmor` with its strictest rules (`persona: auditor`). Every finding, and
  every file that it cannot read, makes the check fail. The action therefore gets
  `advanced-security: false` and `strict-collection: true`, because its defaults let the check pass
  in both cases. The only accepted finding is `secrets-outside-env`, for the comparisons of
  [`check`](#what-check-requires) in `release.yml`: a comment in their line switches it off and
  gives the reason. The job names each example for GitHub Actions as an input of its own, because
  `zizmor` does not find workflows in `docs/examples/` by itself. The job also runs a small rule of
  our own. This rule refuses every right to write, `id-token` and every secret in every file of
  `.github/workflows/` except `release.yml`. The only exceptions are `dependency-graph.yml`, which
  has to look exactly as [below](#the-list-of-dependencies-dependency-graphyml), the job
  [`snapshot`](#the-snapshot-version-snapshot), whose steps and rights are fixed, and the job
  `publish` in `website.yml`, which has to look exactly as in `WebsiteWorkflowRulesTest`.
- The same job checks the POM with the script of [`verify`](#what-verify-requires). If only a
  release found a wrong entry, its number would be lost, because the protected tag exists by then.
- The tests of the release scripts use a throwaway key and local servers.

A contributor behind a mirror or a proxy adds `-Dinvoker.mergeUserSettings=true`, so that the sample
builds use the contributor's own Maven settings.

### The SNAPSHOT version (`snapshot`)

The last job of `ci.yml` stores the version of the main branch on GitHub Packages (002, FR-021).
It is no check: `All checks passed` does not wait for it, and its failure changes nothing for a
merge.

- It runs only after a push to `main`, and only if every check has succeeded.
- Its only right is `packages: write`. The token is the one that GitHub creates for the run, and
  only the last step has it. There is no secret and no environment.
- It has no checkout. Both parts of the check with Java 21 keep the POM and the three JARs that they
  have built and tested, and the job takes these files from the same run. It stops if a file of one
  part differs from that of the other, or is missing. Maven starts in an empty folder and calls only
  the goal `deploy-file` of the Maven Deploy Plugin, in a fixed version. So neither the POM nor a
  plugin or test of the project runs next to the token.
- It stores nothing if the version has no `-SNAPSHOT`. Unsigned files would otherwise take the
  number of a release.
- Directly before the upload, it asks GitHub for the newest commit of `main`, and stores nothing if
  this is another one. A slow or repeated run can thus not replace a newer version. If the checks of
  the newest commit fail, the last version that was stored stays the newest one.
- If the upload fails or gets no answer, the job fails. "Re-run failed jobs" stores the files again
  under a new time. Maven uses the newest complete set.
- It has a time limit of 5 minutes.

## The list of dependencies (`dependency-graph.yml`)

The only trigger is a push to `main`. The only right is `contents: write`, because GitHub accepts
the list of dependencies with no smaller one. The workflow has one job with two steps, the checkout
and the action, and a time limit of 15 minutes. It has no second job, no condition, no variable and
no input for the action, because each of them could run other code next to this right. A
`concurrency` group lets only one run work at a time, as the rules of `zizmor` ask. GitHub cancels a
waiting run when a newer one arrives. This is enough, because only the newest list counts.

The action `advanced-security/maven-dependency-submission-action` starts Maven and the plugin
`depgraph-maven-plugin`, and passes the token with this right on to them. A compromised version of
one of them could delete GitHub Releases, create one for a tag that is not released yet, change the
text of a release page or push another branch. The rules for `main` and for the tags still hold. An
update of this action therefore needs a security review.

## Updates (`dependabot.yml`)

- Once a week, for Maven and for GitHub Actions.
- A version is proposed when it is 7 days old. Security updates do not wait.
- Minor and patch versions come in one pull request for each of the two. Each major version comes
  alone.
- The tool for the website, its Mermaid and its container image come in one more pull request, with
  a group over the ecosystems `pip`, `npm` and `docker` (002, FR-015; 004, R13).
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
| Take over a new version of a supported line of Maven | Dependabot does not propose it. Before each release at the latest, replace the entry of this line in `ci.yml` together with its checksum, and the version in the documentation. The same applies to the Maven of `release.yml` |
| Handle an alert for a library of Maven | It is not delivered with the plugin. Dismiss the alert with this reason, or raise the version |
| Judge an update | Passing checks do not prove that an update is harmless. GitHub raises no alert for a pinned action, only `zizmor` reports it. GitHub raises none for a build plugin either, only the weekly updates cover it. These updates need a security review, also if they are a part of the weekly pull request: an action in `release.yml`, `dependency-graph.yml` or `docs/examples/`, one of the three release plugins, and the runtime dependency |
| Decide whether a change needs a security review | The page contains the complete list "Security review of a change" of the [plan](../plan.md#constitution-check). Some of these changes never come with an update, such as those of `KEYS`, of the release scripts and of the packages `json` and `text` |
| Approve a pull request | Check that it follows the constitution. If it relies on the behavior of PIA, compare it with the current code of PIA, not only with the contract. Check that it corrects every diagram in `docs/architecture.md` that it makes wrong, and that it adds an entry to `CHANGELOG.md` if users notice the change |
| Merge | A text such as `[skip ci]` in the message prevents the checks on the main branch |
| Review a change of the checks | A pull request that changes a workflow, a rule or a test is judged by its own version of them. Review these changes first |
| Handle an alert for an indirect library | Dependabot cannot always propose a fix. Then set the fixed version by hand in the main POM |
| Keep room for updates | Dependabot proposes no new version while 5 of its pull requests are open. Merge or close some of them first. Security updates have a limit of their own |
| Review the accepted risks | The maintainers are responsible for them. Whoever approves a pull request also checks whether the change makes one of these risks larger, and whether the event that ends one has happened. The entry is then corrected. The page lists all four and where they stand: AR-001 and AR-002 of 001, AR-001 of 003, and the missing red team for 002 |
| Answer a report of a weakness | The maintainers answer it. GitHub shows a private report only to administrators and, in an organization, to its security managers. It tells them about a new one only if they watch the repository, at least for "Security alerts". One of them adds the other maintainers to the report. Only the newest version gets a correction, because a release comes only from `main`. Release the corrected version, publish an advisory on GitHub that names the bad versions, and add a note to the page of each of them. A weakness that the project finds itself in a published version goes the same way: an administrator describes it in a draft advisory, which is private, and the report of the review names it only when the corrected version is available. Maven Central never removes a version |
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

A maintainer first merges a pull request into `main` that sets the version, waits for the checks
that this merge starts on `main`, and puts a tag such as `v1.0.0` on the merge commit. The only
trigger is `workflow_dispatch`, on the branch `main`, with two inputs:

| Input | Values |
| --- | --- |
| `tag` | The tag to release |
| `target` | `maven-central`, `maven-central-and-github-packages`, `github-packages` (only a test version, such as `1.0.0-beta.1`), or `rehearsal` |

A rehearsal uploads the version to Maven Central, waits for the validation, removes the upload and
publishes nothing.

Only one release runs at a time. Others wait and are not cancelled (`queue: max`). A run that waits
for its authorization also blocks the next one.

"Maintainer" means a person with one of the roles in `MAINTAINER_ROLES`, by default `admin` and
`maintain`. In the repository of a personal account, only its owner has one of them. Everybody else
who can push has the role `write`, so nobody could authorize a release there.

### Jobs

| Job | Runs | Rights | Secrets | Time limit | Task |
| --- | --- | --- | --- | --- | --- |
| `check` | Always | Read contents, pull requests, actions, packages | None | 15 minutes | Checks who starts what, and decides what to do |
| `build` | For a new version | Read contents | None | 30 minutes | `mvn verify` on the commit. Hands over three JARs and their SHA-256 |
| `verify` | After `build` | Read contents | None | 15 minutes | Checks the content of the JARs and of the POM, builds a second time and compares. Writes the summary for the person who authorizes |
| `release` | After `verify`, or after `check` if a version is only completed | Read contents, actions, packages | The four of the environment | 180 minutes | Signs, uploads, publishes, waits |
| `record` | After `release`, not for a rehearsal | Write contents | None | 15 minutes | Creates the GitHub Release |
| `packages` | After `record`, if wanted | Read contents, write packages | None | 15 minutes | Stores the files on GitHub Packages |

All jobs that call Maven use the same fixed pair, `Java 21, Maven 3.9.16`, which is also one of the
checks in `ci.yml`. `docs/release.md` names it for a person who builds a release again.

Every job takes the scripts from the main branch, never from the tagged commit. What it builds,
signs or publishes comes from the commit that `check` has found. It reads the tag again only to make
sure that it has not moved.

If a version is only completed, `build` and `verify` are skipped. By default, GitHub then skips
every later job too. `release`, `record` and `packages` therefore have a condition of their own,
which replaces this default. It begins with `!cancelled()`, so that a cancelled run ends, and it
names the result `success`: `release` needs it from `check` and, for a new version, also from
`verify`, `record` needs it from `release`, and `packages` from `record`. No other result counts.
GitHub cancels a job that reaches its time limit, for example, and its result is then `cancelled`,
not `failure`.

`KEYS` comes from the newest commit of `main`, also if a run has waited for its authorization or is
repeated. GitHub keeps the commit with which a run has started. An older `KEYS` does not show that a
key has been revoked since, or that its end date has been extended. `record` and `packages` check
the four signatures with the newest `KEYS` too, as in step 4 of `release`, because "Re-run failed
jobs" can repeat them without `release`.

The files go from job to job as an artifact. The job that stores it hands over the number of the
artifact as an output, and `build` also the checksums of the three JARs. A later job takes the
artifact by this number, never by its name. Whoever has the token with which a job of this run
stores artifacts can replace an artifact under its name, together with everything in it. The new one
always has another number.

### What `check` requires

1. The run is on `main`. The person who started it and the person who repeated it are maintainers.
2. The environment `release` has the settings below, and none of the four secrets is visible outside
   of it. For each name, the job gets only the result of a comparison with an empty text, never a
   value.
3. The tag exists and is protected against changes and deletion. It is `v` and the version of the
   POM, such as `v1.0.0`. This version follows Semantic Versioning and is no SNAPSHOT version.
4. The commit is in `main`, and GitHub names it as the result of a pull request that was merged into
   `main` of this repository, alone or as a part of a stack whose base is `main`. A maintainer other
   than the author has approved the last commit of this pull request. The result of a pull request
   into another branch does not count, even if this branch has come to `main` since, because the
   approval for `main` can have seen other files. The message then names this branch. For an upper
   part of a stack, GitHub names the branch below as `base` and `main` as `stack.base`.
5. The checks of 002 have passed for this commit, in the run that its push to `main` has started. A
   run of a pull request does not count. For a version that is only completed, the signature of the
   release key takes the place of these checks and of the approval in item 4. GitHub deletes old
   results, and the person who approved can have left the project since.
6. The rules for `main` are active, with everything that the [settings](#settings-of-the-repository)
   name: no deletion, no force push, a pull request with an approval, the two settings about later
   pushes, and the required check from GitHub Actions. This is also needed to complete a version,
   because every job takes its scripts from `main`. Everyone who can read the repository can ask
   GitHub for these rules. GitHub shows who may bypass a rule only to somebody who can change this
   rule. The job cannot see it, so this stays a check by hand.

If GitHub gives no usable answer to one of these questions, the job stops.

It also writes two lists into the summary of the run. The run does not stop for them, because nobody
can undo what they show. The person who authorizes the release reads them and decides. The lists
contain:

- every commit that did not come through a pull request with the approval of item 4, and every one
  that contains something else than this pull request, for example a merge that somebody has made by
  hand and changed. The list ends with the commit of `main` with which the run has started. This
  commit can be newer than the tag, and the scripts that run next to the signing key come from it.
  The list begins after the nearest tag below this commit whose version is on Maven Central and has
  an immutable GitHub Release. A version that is only on GitHub Packages does not count, because the
  list for `1.0.0` would then leave out the commits below `1.0.0-beta.1`. If there is no such tag,
  the list begins after the commit in the setting `HISTORY_BEGINS` of `release.yml`, or with the
  first commit of `main` if this setting is empty. The job looks at the newest 300 commits at most,
  because GitHub can limit the token of a run to 1,000 requests in an hour. The summary says where
  the list begins, and whether there are older commits that it has not looked at;
- every version on Maven Central that has no immutable GitHub Release, because this workflow has
  then not completed it, or somebody else has published it. If Maven Central does not know the
  plugin yet (404), this list is empty. The run stops if any other answer is missing, because the
  lists would then be incomplete.

The summary is a page that decides about a release, so it shows no text that somebody else has
written. For a commit, it shows a link with the short SHA and the reason, never the message of the
commit. In the name of a version, it replaces every character that is not a letter, a digit, `.`,
`-`, `_` or `+`.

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

The job also writes the target and the result from this table into the summary. The person who
authorizes thus sees whether the run publishes a version on Maven Central for ever, stores a test
version on GitHub Packages, only completes a version, or is a rehearsal that publishes nothing.

### What `verify` requires

- The three JARs have the right names. Both the plugin JAR and the sources JAR contain the text of
  the license. The plugin JAR contains the descriptor with the right coordinates and the goal.
- The POM contains the project information that Maven Central asks for, with the EPL-2.0 as the only
  license, and the packaging `maven-plugin`. It has no parent, module, profile, repository, build
  extension, `reporting` or `distributionManagement`. No plugin has the element `<extensions>`,
  because Maven loads such a plugin in `release` too, even if none of its goals is called. The three
  release plugins have no dependency of their own. Anything of this kind could bring foreign code
  next to the signing key.
- The POM names a fixed version for each of the three release plugins. The entries of
  `maven-gpg-plugin` and `central-publishing-maven-plugin` contain nothing else. That of
  `build-helper-maven-plugin` contains only executions of the goal `reserve-network-port`, for the
  sample builds, and the two executions `attach-finished` and `attach-signatures` of the goal
  `attach-artifact`, with exactly the files that the release expects.
- No property of the POM has the name that an option of the goals in `release.yml` has on the
  command line, such as `centralBaseUrl`, `waitForPublishCompletion` or `gpg.executable`. In a POM,
  an element beats the command line, and a property counts if the command line does not name the
  option. Either could send the token of Maven Central to another address, publish the version
  before the last checks, or start another program next to the signing key.
- No value in the POM takes a variable of the environment, such as `${env.MAVEN_GPG_KEY}`. Maven
  prints the name of the project, for example, and the signing key would then be in the log.
- For these rules, the script reads the XML and accepts only what a short list allows: UTF-8 without
  a `DOCTYPE`, one namespace, the entries of the three plugins, and the properties
  `maven.compiler.release`, `project.build.sourceEncoding`, `project.build.outputTimestamp` and
  those whose names begin with `version.`, `it.`, `mock.` or `invoker.`. No plugin takes its name
  from a property. A search for forbidden names would overlook a name that is written in another
  way, and an option that a new version of a plugin brings. A property with another name needs a
  change of this list, which is then reviewed.
- A second build of the same commit gives the same files. It neither compiles nor runs the unit
  tests, and leaves out the sample builds (`-Dmaven.test.skip=true -Dinvoker.skip=true`). It
  therefore also shows a library of the tests that has changed a JAR in the first build.
  `-DskipTests` is not enough: Maven then still compiles the tests, and the Java compiler can run
  code of their libraries, even with `-proc:none`. A change by a build plugin stays invisible. If
  the files differ, the summary says so, and the person who authorizes decides (FR-038).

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
4. It checks the four signatures with the newest `KEYS` of `main`, and refuses one whose key is
   revoked, expired or unknown there. For this, `gpg --import` reads `KEYS` into a new, empty home
   folder, and `gpg --verify` checks each file there. GnuPG prints several status lines for one
   signature. A signature counts only if the exit code is 0, exactly one of these lines is
   `GOODSIG`, `EXPSIG`, `EXPKEYSIG`, `REVKEYSIG`, `BADSIG` or `ERRSIG`, and this one is `GOODSIG`.
   The exit code alone proves nothing, because it is 0 even for a revoked key. Neither does the line
   `VALIDSIG`. It compares the POM with that of the commit again. It packs the files for Maven
   Central without an upload and checks the package: 24 files, the four files with a signature and
   four checksums each.
5. It hands the 24 files over to the later jobs, before anything is published.
6. It asks Maven Central about earlier attempts, and reads every page of the list. An upload belongs
   to this version if Maven Central names the component
   `pkg:maven/org.eclipse.csi/pia-maven-plugin@<version>` for it, also if somebody has made it by
   hand under another name, or if its name begins with the coordinates of the plugin and this
   version. The whole version has to be the same: an upload of `1.0.0-rc.1` does not belong to
   `1.0.0`. The step stops if this version is published or being published, or if there is no
   answer. It removes every other upload that belongs to this version. It never removes one of
   another project, although the account can also see those in the same namespace.
7. The official plugin uploads the files under a name that begins with the coordinates and the
   version and also contains the run and the commit, and waits for the validation. The step then
   checks the package that was really uploaded, and that the upload contains only this version.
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
builds nor signs. A version whose key has been revoked is not completed. If the key has only
expired, the version can be completed as soon as `KEYS` in `main` contains the key with a later
date.

If such a version has no immutable GitHub Release, the job first looks for its published upload at
Maven Central, as in step 6, and reads its name. It stops if this name contains another commit than
that of the tag or none at all, or if it cannot be read, because somebody may have moved the tag
since the first run (FR-035, FC-09). The message names the commit of the tag and the one in the
name, if there is one. The version can be completed when the tag points to the right commit again.
This is possible for about 90 days only, because Maven Central then removes the upload from its
list. After that, the job always stops here.

Maven runs only single goals here, never a phase, with these pinned plugins:
`build-helper-maven-plugin` (tells Maven which finished files belong to the project),
`maven-gpg-plugin` and `central-publishing-maven-plugin`. The option with the list of these files
has no name for the command line. The list therefore stands in the POM, in two executions that the
workflow calls by their ID: `attach-finished` for the three JARs and `attach-signatures` for the
four signatures. Both have the phase `none`, so that no ordinary build runs them.

On the command line, the workflow names the options that decide about the key, the account and the
publication, also if one repeats the default: `gpg.signer=bc`, `gpg.bestPractices=true`,
`centralBaseUrl=https://central.sonatype.com`, `publishingServerId=central-portal`,
`autoPublish=false`, `waitForPublishCompletion=false` and `waitUntil=validated`. The ID of the
server is not `central`, because Maven also uses this ID for the repository from which it downloads,
and could then send the token there. `.github/release/settings.xml` names the same ID. The call that
only packs also has `skipUpload=true`, and the one that uploads has `deploymentName`. All other
options keep their default, because `verify` accepts none of them in the POM. The rule for workflow
files compares the three calls of Maven in this job word for word.

The time limit of the job is 180 minutes, more than all its waits together. No step uses the option
`-X`, because the official plugin then prints its credential. The scripts give a login to `curl`
only through standard input. Before the first call, they register its Base64 form with
`::add-mask::`, as GitHub asks for each changed form of a secret. This form stands on one line,
because GitHub would print a second one. The command goes to standard error, because another script
can read the standard output.

### The GitHub Release (`record`)

- Every version gets one, with the tag, the commit and an attached file. The job creates it as a
  draft, attaches the file and only then publishes it, because nobody can change its files after
  that. A draft does not count as the GitHub Release of a version. The file contains the commit, the
  address of the run, the SHA-256 checksums of the four files and their signatures, and whether
  Maven Central has published the version. It also contains the SHA-1 checksums of the JAR and the
  POM, as the two lines that a project needs in its [list of
  checksums](publication-job.md#the-list-of-checksums) (SEC-007). The request to GitHub names the
  tag, but no target commit, because GitHub can refuse one if a workflow in `main` has changed
  since.
- Directly before the job creates it, it compares the tag with the released commit once more,
  because up to an hour can have passed since step 8, and the GitHub Release then fixes the tag. If
  the tag points to another commit, the job creates nothing. Its message names both commits, says
  whether Maven Central has published the version, and asks for a new run when the tag points to the
  right commit again. No new number is needed. If the version already has its immutable GitHub
  Release, there is nothing to compare, because GitHub protects the tag of such a release.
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

The name under which Maven Central knows the namespace is a setting of its own in `release.yml`,
`CENTRAL_NAMESPACE`. It is `org.eclipse.csi`.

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
  published, and what happens before it expires: a maintainer extends it and renews both
  `GPG_PRIVATE_KEY` and `KEYS`. A key that is only replaced by another one is not revoked and stays
  in `KEYS`, because older versions can still need it. The exported copy of the subkey is deleted as
  soon as the key is in the environment, because a signature proves the origin only if no other copy
  exists;
- a stolen or lost key, or a stolen token: a revocation certificate that is kept offline, how to
  revoke the key and the token, how to put the revoked key into `KEYS` on `main` at once, how to
  replace the secrets, and how the users are told. A version that was signed with this key can then
  no longer be completed;
- the account at Maven Central: who can sign in, a second factor, access only to the namespace of
  the plugin if possible, and when its token expires and is renewed;
- before a release: the comparison of the contract baseline with the current PIA, the accepted
  risks, as with every pull request, the newest version of each supported line of Maven in `ci.yml`
  and `release.yml`, the container image, the Maven plugins and the version of this plugin in
  `docs/examples/`, the choice of the number (FR-039), and the migration notes for a new major
  version;
- the first release: the commit in `HISTORY_BEGINS`, after which the list of commits without an
  approved pull request begins. It is the last commit before the rules for `main` were active. After
  a move that is no transfer by GitHub, it is the last commit from the old repository, because the
  new one does not know the old pull requests;
- how to start and authorize a release, and what to do for each message. After the approval of the
  pull request of a release, nobody pushes to it again, because `check` asks for an approval of its
  last commit;
- after a release: a pull request sets the next version in `pom.xml`, with the ending `-SNAPSHOT`;
- a tag that somebody has moved: an administrator switches the rule for tags off, lets the tag point
  to the commit that the message names, and switches the rule on again;
- a version on Maven Central that no maintainer has released: the token counts as stolen, see above,
  and the users are told;
- how to build a release again and compare it, with the versions of Java and Maven of `release.yml`
  and with the known exceptions: the same main version of Java, new files that everybody can read
  (umask 002 or 022), and the signatures;
- the manual checks below, each with its date and a name;
- a move of the repository: push all tags to the new one, make all settings again, and never use an
  old number. A pull request enters the new address wherever the old one stands, above all in
  `pom.xml` and in `docs/examples/github-packages/`, takes the role `write` out of
  `MAINTAINER_ROLES` if the owner has added it, and sets `HISTORY_BEGINS` as described for the first
  release. The secrets come last, after the checks below that need none. Before the first release
  from the new one, delete the environment `release` of the old one, which also deletes its secrets,
  and archive the old one. If GitHub itself transfers the repository, there is no old one, and these
  two steps are not needed.

## Tests

| What | How | Cases |
| --- | --- | --- |
| `ci.yml`, `dependency-graph.yml`, `dependabot.yml` | `zizmor`, the rule of our own, a rule for the job `All checks passed`, and a unit test that compares the versions in `ci.yml` with the POM and the documentation. Wrong versions of `dependency-graph.yml` have to fail, and so does a new workflow with a right to write, and an `All checks passed` that leaves out another job in `needs`, does not always run, or accepts a cancelled job, a skipped one or an empty list | 002, Stories 1 to 3; SEC-009a |
| `release.yml` | Rules for the text of the file: the only trigger, the tag in the name of each run, no cache, no secret outside of the environment except in the comparisons of `check`, no secret in the `env` of the workflow or of a whole job, the signing key only in the step that signs, key and token never in the same step, only the named goals and no phase in `release`, exactly the options of this contract on the command line, every artifact taken by its number, rights to write only in `record` and `packages`, and the conditions of these two jobs, of `release` and of the steps that do not run for every target. Wrong versions of the file have to fail, among them one in which `release` accepts a skipped or cancelled `verify` for a new version, and one in which `packages` accepts a skipped `record` | FC-19, FC-22, FC-23 |
| Checks before the credentials | The script with prepared answers of GitHub, also with wrong settings of the environment, with an authorization by the person who started or repeated the run, with rules for `main` that are incomplete or come from two rule sets, with a direct push and a changed merge below the tag, with a direct push after the tag, with a tag on the merge commit of a pull request into another branch that has come to `main` since, once without and once with a successful run of the push to `main`, with a commit whose checks have passed only in a pull request, and with a foreign version on Maven Central. The result of an upper part of a stack on `main` is accepted | FC-05, FC-07, FC-28, the settings for FC-06 and FC-27, SEC-008a, SEC-008b, SEC-012b |
| Finished files | A changed, a missing and an additional file. Maven is not called. A JAR without the text of the license, and a plugin JAR without the right descriptor | FC-20, FC-24, FC-26; Story 8, scenario 2 |
| POM and second build | The script of `verify` with wrong POMs: a parent, a module, a profile, a repository for libraries and one for plugins, a build extension, `reporting`, `distributionManagement`, a release plugin with another address, with `autoPublish`, with a library of its own or without a version, an execution of `attach-artifact` that names another file, the properties `centralBaseUrl`, `autoPublish` and `gpg.executable`, a project name with `${env.MAVEN_GPG_KEY}`, another plugin with `<extensions>`, and a forbidden name that is written in another way. A small project in which a library of the tests changes the JAR, once while the tests run and once while they are compiled | SEC-005a, SEC-005b, SEC-019a |
| Signatures | Files that were signed with a throwaway key, before this key was revoked. The tagged commit, and the commit with which the run has started, still contain the older `KEYS`. Also a key that has expired, one that was extended, an unknown one, and a file with two signatures. The failed jobs of a run are also repeated after the revocation | SEC-012a |
| Maven Central | The real plugins and a local server. It loses answers, repeats an upload, lists an upload late, refuses, and hides a published version for a while. Its list has more than one page. It also contains an upload of this version under a name that somebody has chosen by hand, which is gone at the end, and uploads of other artifacts, one of them with the same version number, which are still there. A published `1.0.0-rc.1` and an upload of another artifact with the version 1.0.0 that is being published do not stop the release of 1.0.0. In one case, the tag moves to another commit with the same POM before the version is completed. In two more, the name of the published upload contains no commit, or the upload is no longer in the list. The job stops in all three. In another one, a run with `github-packages` and without the token follows an unknown result. In a third one, the tag moves before `record` | FC-07, FC-08, FC-09, FC-21, SEC-008c |
| GitHub Packages | A local server that stores each file once, and stops after some files. The failed jobs of a run are also repeated after another run has used the number. In one run, a stored file has other content: the job stores nothing, stops and names this file | FC-45, FC-46, FC-47, FC-48, FC-49; FR-043 |

Some things only a real platform can show. A maintainer checks them by hand after the first setup,
after a move of the repository and after a change of the settings. The checks for FC-06, for SEC-008
and for FC-27, except the one after a publication, need no secret. After the first setup and after a
move, they come before the first secret is entered, because they show whether a foreign run can
reach it:

| Check | Case |
| --- | --- |
| Start a changed `release.yml` on a branch: it cannot reach the environment, and nobody can authorize it | FC-06 |
| Start it on a tag: the same, also again after a refusal, and after a publication whose result never came back | FC-27 |
| Create a GitHub Release for a tag that is no version, delete it, and try to use the tag again: GitHub refuses it | FC-49 |
| A pull request from a fork reads no secret, gets no identity token and changes nothing. A file that it leaves in a cache does not reach the next build of `main` | 002, Story 2, SC-004 |
| A pull request with a failed check or without an approval cannot be merged. For each kind of defect in the Independent Test of Story 1, the pull request shows the failed check, and the log of this check names the test or the rule | 002, Story 1, SC-001, SC-005 |
| Dependabot opens the pull requests that the Independent Test of Story 3 expects | 002, Story 3, scenarios 5 and 6 |
| In a repository that exists only for this trial, with the same `dependabot.yml` and the same settings, an old version of a library with a known weakness gets its pull request without waiting for the weekly update | 002, Story 3, scenario 4 |
| Authorize a release that you have started yourself: it is refused | FR-034 |
| Start a release for a tag that does not exist: `check` fails, every later job is skipped, and nobody is asked for an authorization | FR-035 |
| The bypass lists of the rule for `main` and of the rule against a change or a deletion of tags are empty, also those of rules that an organization sets. The rule for the creation of tags exempts only maintainers | SEC-008 |
| After a move: the old repository has no environment `release` any more | SEC-013a |
| Publish a test version on GitHub Packages only, and use it in a sample project with the documented files for GitHub Packages. With one wrong digit in their list of checksums, the job stops | Story 8, SEC-007 |
| Each example for a CI platform runs there, for a branch and for a tag, and publishes nothing from another branch. On GitHub Actions, its protected environment refuses other branches too. On Jenkins, the page "System Information" of the agent of the publication stage shows the option against links in a stash with the value `false` | [publication-job.md](publication-job.md) |
| On a private GitLab project without a paid plan, the example finds and downloads the files of the build job. A build job uploads a report of the type `dotenv` that it does not declare, and the publication job does not get its variables. Without `artifacts: false`, it gets them | SEC-004a, [publication-job.md](publication-job.md) |

No check sends the SBOM of a sample project to a PIA installation in production (constitution,
Principle VIII). The sample keeps the invented address of the examples. The expected result is then
"not published": the job has obtained a token, and no server answers at this address. With the test
installation of `docs/end-to-end-test.md`, the expected result is "accepted".

Two parts of Story 8 need the real Maven Central: the rehearsal of a complete version, and an upload
without a signature, which a person with the account makes on the web page and then removes.

One check needs a person who does not know the plugin. Before version 1.0.0, this person follows the
documentation for one CI platform and publishes the SBOM of a project that is already registered in
PIA, in under 30 minutes and without a script, a password or an API key (SC-006; 001, SC-005).
