# Contract: The Publication of the Website

**Plan**: [plan.md](../plan.md)

This contract adds to [ci-and-release.md](../../003-publish-sbom/contracts/ci-and-release.md) of
specification 003. All general rules there stay valid, such as `permissions: {}`, pinned actions,
time limits and no expression inside a command.

## The workflow `website.yml`

Triggers, and nothing else:

- `push` to `main`, without a filter on paths (FR-022);
- `workflow_run` of `Release`, type `completed`, branch `main` (FR-033). The first job only runs if
  the other run had the conclusion `success`, was started with `workflow_dispatch`, belongs to this
  repository, and comes from the file `.github/workflows/release.yml`. GitHub finds a workflow by
  its name, and a fork can use the same one (SEC-006). These values decide only whether the job
  runs. Nothing else of the event is read.

One group `website` for the whole workflow, `cancel-in-progress: false`, `queue: max` (R10).

| Job | Task | Rights | Runs |
| --- | --- | --- | --- |
| `state` | Checks the environment, and finds the state, or ends because it is outdated | `contents: read`, `pages: read`, `actions: read` | `website.py state --wait 20` |
| `build` | Builds both versions | `contents: read` | `website.py build`, which starts the tool in a container without a network |
| `check` | Checks the files on a new machine and uploads the archive for GitHub Pages | `contents: read` | `website.py check`, without the tool |
| `publish` | Compares and publishes | `contents: read`, `actions: read`, `pages: write`, `id-token: write`, environment `github-pages` | Only the three steps below |

- Each job checks out the commit of the state, without keeping the login of Git. `publish` checks
  out nothing.
- `check` takes the files of `build` by the number of the artifact, and packs them itself. Its
  outputs are the name and the checksum of its own artifact.
- The names of both artifacts contain the number of the attempt. They are kept for 7 days, so that a
  failed job can be repeated.
- An artifact never comes from another run, and there is no cache.

## The job `publish`

Exactly three steps, in this order:

1. **Stop if something has changed.** Commands in the workflow itself, with `gh` and `curl`:

   | Comparison | If it differs |
   | --- | --- |
   | The newest commit of `main` is the one of the state | Publishes nothing, ends without a failure, and says which commit is newer |
   | The checksum of the list of versions on Maven Central is the one of the state | The same, for the release |
   | The tag of the release still has its commit | Fails |
   | The run has exactly one artifact with the name from `check`, and GitHub has stored the same checksum | Fails |
   | An answer is missing or incomplete | Fails |

2. **`actions/deploy-pages`**, with the name of the artifact and no other input, only if step 1
   found everything unchanged.
3. **Stop if the archive was replaced.** After step 2, also if it has failed, the same comparison of
   the artifact once more, with its number. If it differs, the run fails, and the message says to
   turn the site off ([below](#if-the-site-shows-something-foreign)). The action chooses the archive
   by its name, so this cannot be prevented here, only reported (SEC-001).

`WebsiteWorkflowRulesTest` compares the whole job, and everything above the jobs in the file, with a
fixed text, as for `dependency-graph.yml`. Only the version of the action may differ. An additional
`env`, `defaults`, container or input therefore fails too (SEC-008). It also refuses `pages: write`
and `id-token` in every other job and for the whole workflow. `WorkflowRulesTest` refuses them in
every other file, and `workflow_run` in every other file or with another workflow, type or branch.
The message names the job. The commands, the actions and the outputs of the other jobs are fixed
too.

## The latest release

`state` asks for the list of versions on Maven Central, the tags on the main branch, and
`state.json` of the present site. A version with a pre-release part never counts.

| Maven Central | Further condition | Result |
| --- | --- | --- |
| Has versions whose tags are on the main branch | | The highest one of these |
| Has versions, but none with a tag on the main branch | | Fails: tags are missing, for example after a move |
| Answers that it does not know the plugin (404) | The site shows no release | No release |
| Any other answer, a limit, a timeout, an unreadable or empty list | After 3 attempts | Fails |

After that:

- **Lower than on the site, or none although the site shows one**: fails, and names both versions.
- **The same release with another commit**: fails, and names both. Somebody has moved the tag.
  `docs/release.md` says how to put it back (SEC-007).
- **The site**: 404 for `state.json` and for the home page means that there is no site yet. Any
  other error fails.
- **Waiting**: a higher version has its tag on the main branch and a GitHub Release, but is not on
  Maven Central yet. After a release, `state` asks again once a minute for at most 20 minutes, and
  then fails. After a `push`, it does not wait and takes the highest version that is there.
- A GitHub Release never decides which release is the latest (R9).

**Known limit**: if a release workflow fails after Maven Central has published the version, no run
starts for it. The next change of the main branch publishes the site with this release, and so does
repeating the last run.

## The environment

Before anything else, `state` reads the settings of the environment `github-pages`. The run fails if
it accepts anything but the branch `main`, or if administrators can bypass its rules (SEC-005).
`release.yml` checks its own environment in the same way. A workflow cannot list the secrets of an
environment. That no job uses one is a rule in `WorkflowRulesTest`.

A changed workflow on another branch does not make this check. The check finds the missing rule with
the next normal run.

## If the site shows something foreign

These steps come into `docs/maintaining.md` (SEC-013). They also apply if a version of the tool
turns out to be malicious:

1. Turn GitHub Pages off in the settings. This needs no run and no review.
2. Open the run that `state.json` or the log names, and keep its log and its artifacts.
3. Put the last good version of the tool into `requirements.txt` through a reviewed pull request.
4. Turn GitHub Pages on again directly before the merge, and look at the site after its run. Whether
   GitHub shows the old files again in between has not been tried.
5. Report it as [SECURITY.md](../../../SECURITY.md) says.

## Changes that need a security review

`website.yml`, the whole folder `website/`, and its entries in `dependabot.yml` come into the list
in `docs/maintaining.md` and into the skill `sensitive-change`. An update is read before it runs on
the machine of a maintainer.

## The checks of a pull request

`ci.yml` gets the job `website`, which `All checks passed` needs. Its only right is `contents:
read`. It runs the tests of `website/tests/`, and builds and checks the site twice: with the latest
release, and with `--rehearse-release`. It does not ask for the present site, and publishes nothing.
If only the list of known files is out of date, it fails and offers the new list as an artifact. A
reviewer reads the difference.

## Changes of other specifications

| Where | Change |
| --- | --- |
| 002, FR-014 and FR-015 | The updates also cover the tool for the website, in one pull request of their own |
| 002, SC-007 | At most 3 update pull requests instead of 2 |
| 003, `contracts/ci-and-release.md` | `website.yml` in the list of files. The exceptions for `workflow_run`, and for `pages: write` and `id-token: write` in the job `publish` |

## Settings of the repository

| Setting | Value |
| --- | --- |
| Pages, source | "GitHub Actions" |
| Environment `github-pages`, branches and tags | "Selected branches and tags" with one rule, the branch `main` (FR-040) |
| Environment `github-pages`, "Allow administrators to bypass configured protection rules" | Off |
| Environment `github-pages`, secrets and variables | None |
| Pages, "Enforce HTTPS" | On |

## The move of the repository

These steps come into [release.md](../../../docs/release.md#move-the-repository):

1. Make the settings above in the new repository. The organization gives the address
   https://csi.eclipse.dev/pia-maven-plugin.
2. Turn GitHub Pages off in the old repository, before it is archived.
3. Open the old address. The move is finished only when a maintainer has seen that the site is gone,
   and has recorded this with a date (FR-041).
