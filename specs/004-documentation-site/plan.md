# Implementation Plan: Documentation Website

**Branch**: `004-documentation-site` | **Date**: 2027-01-01 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/004-documentation-site/spec.md`

## Summary

The documents of the repository become a website on GitHub Pages, built with Zensical in the design
of Eclipse CSI. It shows the latest release by default, and the main branch next to it. The plugin
itself does not change.

The approach in short:

- **The documents stay as they are.** A small program reads them from Git at a commit, changes only
  their links, and gives them to the tool. "Get started" is made from two sections of the README.
- **Two builds, one site.** Zensical has no function for versions, so each version is built alone.
- **The tool is not trusted.** It runs in a job without any right, in a container without a network.
  Another job, without the tool, compares every example with its source and refuses every file and
  element that is not known. Only then a third one publishes, with three fixed steps.
- **The browser helps.** A policy in every page forbids everything that does not come from the site.
- **Each run finds out by itself what is current**, from the main branch and from Maven Central, and
  looks again directly before and after it publishes.

A complete trial with the real documents confirmed the site itself. The [research](research.md)
contains its results, the reasons and the alternatives. Nothing has been tried on GitHub yet. The
plan contains the corrections of its [security
review](../../.specify/extensions/security-review/docs/security-reviews/2027-01-01-documentation-site-plan.md).

## Technical Context

**Language/Version**: Python 3.11 or later, only its standard library, for our own code. Java 17 for
the rules for the workflow. Templates and CSS. The only JavaScript of our own is
`website/assets/script.js`, 13 lines without a library. It lets the keyboard reach a table that is
wider than the screen (FR-018).

**Primary Dependencies**: None for the plugin. For the site, each with a fixed version and a
checksum:

- Zensical 0.1.8 with 10 further Python packages,
- the official image of Python, in which the tool runs,
- Mermaid 12.4.1, one file,
- Montserrat 6.0.2, as files in the repository,
- only for the accessibility check: Playwright and axe-core, with a browser that is already
  installed.

**Storage**: None. The site is a set of files.

**Testing**: `unittest` for the Python code, with local servers in place of Maven Central and
GitHub. JUnit for the workflow, as for the others.

**Target Platform**: GitHub Pages. Current browsers, from a width of 360 pixels on. Contributors on
Linux, macOS and Windows.

**Project Type**: Static website in the repository of a Maven plugin.

**Performance Goals**: A change is visible at most 10 minutes after the merge (SC-004). The tool
needs less than a second for both versions.

**Constraints**:

- No job that runs the tool or code of the repository has a right to write or to an identity token.
- No request to another address and no cookie.
- The tool runs only in a container, without a network, a login or the home folder.
- `mvn verify` needs neither Python nor the tool.
- The same sources work at both addresses of the specification. Only the address that GitHub names
  differs in the finished files.

**Scale/Scope**: 19 pages in each of two versions, 6 diagrams, 41 links to other files, 45 failure
cases.

No point is left as NEEDS CLARIFICATION. [Open Points](#open-points) lists what people have to
decide or do.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

Checked against version 1.3.0.

| Principle | Before research | After design | How the design meets it |
| --- | --- | --- | --- |
| I. Security and Trusted Publishing | Pass | Pass, with entry 1 below | The plugin does not change. GitHub Pages demands an identity token for the job `publish`, which runs no code of the repository or of the tool (AR-002) |
| II. Maven Lifecycle Integration | Not affected | Not affected | |
| III. PIA API Contract | Pass | Pass | The site shows the documents and adds no statement about PIA |
| IV. Reliability and Predictable Behavior | Not affected | Not affected | It concerns the plugin. The site follows the same idea: a missing answer is a failure, never a guess |
| V. Maintainability and Compatibility | Pass | Pass | No runtime dependency. Nothing of the site is in the files of a release. No public API changes |
| VI. Testability and Security Verification | Pass | Pass | Each failure case gets a test, or a check by hand if only GitHub can show it. Tests use local servers and invented values |
| VII. Documentation and Transparency | Pass | Pass | The same documents, easier to find. The documents for maintainers cover the site (FR-028) |
| VIII. Continuous Integration and Maven Central Publishing | Pass | Pass, with entries 2 and 3 below | The release workflow does not change and gets no right. Pinned actions. Dependabot also covers the tool. Updates pass the same checks |
| IX. CI Platform Independence | Not affected | Not affected | |

Quality gates of the constitution:

- **Red team**: the [report](red-team-findings-2027-01-01.md) is on record, with 15 findings, all
  resolved. Its 31 failure cases are part of those [below](#failure-cases-tests-requested).
- **Security review**: the pull request needs one before it is merged, because it gives a job the
  right to an identity token. This review has not happened yet. Another person makes it.
- **Security review of this plan**: done on 2027-01-01, with 4 medium, 3 low and 6 informational
  findings. Their corrections are part of this plan, and FC-32 to FC-45 come from them. A number
  such as SEC-001 in the documents of this feature names a finding. The author of the plan made this
  review.
- **Tests and documentation** arrive in the same pull request as the site.
- **PIA**: nothing here relies on the behavior of PIA, except AR-002, which says what PIA does not
  check.

Result: the gate is passed. The entries are justified under [Complexity
Tracking](#complexity-tracking).

## Architecture

### From the documents to the site

```text
state ──► build ──► check ──► publish
  │         │         │          │
  │         │         │          └ three fixed steps, the only job with rights to publish
  │         │         └ new machine, without the tool, packs what it has checked
  │         └ runs Zensical, without any right, in a container without a network
  └ commit of main, latest release on Maven Central, address of the site
```

The [contract for the publication](contracts/publication.md) fixes the jobs, their rights and every
comparison. The [contract for the pages](contracts/pages.md) fixes addresses, links and the parts of
a page. The [commands](contracts/website-commands.md) are the same on GitHub and on the machine of a
contributor.

### Units in `website/`

| File | Task | May use |
| --- | --- | --- |
| `website.py` | Command line | All others |
| `state.py` | Maven Central, tags, present site, waiting | `documents.py`, `network.py` |
| `documents.py` | Reads documents at a commit, menu, links, "Get started", the versions of a state, notices | Git |
| `network.py` | Downloads from one fixed host, with a limit | `documents.py` |
| `build.py` | Installs the tool in one container, starts it in another one, puts both versions together | `documents.py`, `network.py`. The only one that starts the tool |
| `check.py` | Every check of finished files | `documents.py`, only to read sources |
| `licenses.py`, `accessibility.py` | The two commands for maintainers | `documents.py`, and `licenses.py` also `network.py`. Only `accessibility.py` starts a browser |

A test checks these borders, above all that `check.py` reaches neither `build.py` nor anything
outside of the standard library.

### Where a mistake is stopped

| Attack or mistake | Stopped by |
| --- | --- |
| The tool changes an example, a style sheet or a link to another site, or adds a script | `check` |
| A page hides something from `check` | The fixed start of each page, the list of allowed elements, and the policy in the browser |
| The tool wants a token, a secret, the repository or the files of a maintainer | The container. It has no network, and sees nothing of the machine |
| The files are replaced after the check | The comparison in `publish`. The one after the publication reports what the first one could not see |
| A page loads something from elsewhere | `check`, and the policy in the browser |
| Another branch could publish | The environment. `state` stops if its rule is missing |
| The tool changes a sentence | Nothing. Accepted as AR-001 |
| An old run is repeated | The comparison of the state in `publish` |

### Where each group of requirements is met

| Requirements | Met by |
| --- | --- |
| FR-001 to FR-007, FR-031, FR-032, FR-034, SC-003 | `documents.py`, `state.py` and `build.py`, checked by `check.py` |
| FR-008 to FR-013, SC-002 | Menu and theme. Every document is one click away from each page |
| FR-014 to FR-019, FR-037 to FR-039, SC-005, SC-006 | Theme, assets, the policy in the browser, `accessibility.py` |
| FR-020 to FR-025, FR-033, FR-035, FR-036, FR-042, SC-004, SC-007 | `website.yml` and the rules in `WebsiteWorkflowRulesTest` |
| FR-026, FR-027, FR-030 | The job `website` in `ci.yml`, `serve`, `accessibility.py` |
| FR-028, FR-029, FR-040, FR-041 | Documents and settings |

## Project Structure

### Documentation (this feature)

```text
specs/004-documentation-site/
├── spec.md
├── plan.md                            # This file
├── research.md                        # Decisions R1 to R19 and the results of the trial
├── data-model.md                      # State, documents and the files that maintainers edit
├── quickstart.md                      # How to validate the site
├── contracts/
│   ├── pages.md
│   ├── publication.md
│   └── website-commands.md
├── red-team-findings-2027-01-01.md
├── checklists/requirements.md
└── tasks.md                           # Made by /speckit-tasks, not by this plan
```

### Source Code (repository root)

```text
website/
├── website.py, state.py, documents.py, network.py, build.py, check.py, licenses.py
├── accessibility.py
├── menu.json, security-notices.json, exceptions.json, known-files.json, third-party.json
├── Dockerfile                              # Names the image for the tool, with its checksum
├── requirements.in, requirements.txt       # The tool, with checksums
├── accessibility.in, accessibility.txt     # Playwright, with checksums
├── package.json, package-lock.json         # Mermaid and axe-core, with checksums
├── zensical.toml                           # Settings of the tool, completed by build.py
├── theme/                                  # Banner, header, footer, notices, unknown address
├── assets/                                 # Style, logos, icon, fonts, README.md with their origin
└── tests/

.github/workflows/website.yml               # New
.github/workflows/ci.yml                    # New job `website`
.github/dependabot.yml                      # `pip`, `npm` and `docker` for website/, in one group
src/test/java/org/eclipse/csi/pia/project/
├── WorkflowRulesTest.java                  # Rules for every workflow and dependabot.yml
├── WebsiteWorkflowRulesTest.java           # Rules for website.yml
└── WebsitePublicationTest.java             # New: runs the comparisons of `publish`
docs/maintaining.md, docs/release.md, CONTRIBUTING.md, CLAUDE.md, README.md, SECURITY.md
.claude/skills/sensitive-change/            # The website in the list of sensitive changes
specs/002-ci-pipeline-dependabot/spec.md    # FR-014, FR-015, SC-007
specs/003-publish-sbom/contracts/ci-and-release.md
```

**Structure Decision**: One folder for the site, apart from the sources of the plugin. Maven does
not know it, so neither the build nor the files of a release contain it (FR-024).

## Order of the Implementation

Within each step, the tests come first. [tasks.md](tasks.md) divides the steps into tasks.

1. **Base**: the tool in its container, `documents.py`, the menu, and `serve` with one version. Then
   the home page and "Get started" (Story 1).
2. **Both versions**: `state.py` as far as the latest release, the release next to the main branch,
   links and notices. The checks of examples, links and menu (Story 2).
3. **Design**: theme, banner, footer, logos, fonts, licenses and privacy, and the command for the
   accessibility (Story 4).
4. **Check**: the known files, the policy and the exceptions. The job `website` in `ci.yml`
   (Story 5). It comes after the design, because the list of known files is made from it.
5. **Publication**: first the changes of specifications 002 and 003 and the rules in
   `WebsiteWorkflowRulesTest`, then the rest of `state.py`, `website.yml`, Dependabot and the
   documents for maintainers (Story 3).
6. **Manual part of the accessibility check**, by a person.
7. **Security review** of the pull request, by a person.
8. **After the merge**: maintainers make the checks [by hand](quickstart.md#4-by-hand-on-github). A
   small pull request then adds the link to the README (FR-029).

Steps 1 to 4 publish nothing and can be merged alone. The owner turns on GitHub Pages and makes the
settings before step 5 is merged, or the first run fails without harm.

## Failure Cases (tests requested)

The user requests tests for this feature, written first (TDD). Each case below needs its own test
task, placed before the code it tests and naming its case ID.

| Case | When | Must |
| --- | --- | --- |
| FC-01 | The first version is released, and nobody merges anything afterwards | The site shows its documents by default without a manual step. No long-lived token exists for this |
| FC-02 | The run after a release fails | It is marked as failed. Repeating it, or the next change of the main branch, publishes the release, because each run finds the latest release by itself |
| FC-03 | The job that records a release is repeated | The site ends in the same state |
| FC-04 | The release workflow ends as a rehearsal, as a failure or for a test version | The default does not change |
| FC-05 | Somebody creates a GitHub Release by hand for a tag whose release was refused or still waits, or deletes one | The default does not change |
| FC-06 | A tag `99.0.0` or `v99.0.0` exists on a commit that is not on the main branch | It is neither built nor shown |
| FC-07 | The question for the releases gets an error, a limit or only a part of the answer | The run fails, and the previous site stays. It never counts as "no release" |
| FC-08 | The tag exists, but Maven Central does not show the version yet | The run waits for a limited time. After that it fails visibly, and the previous default stays |
| FC-09 | A dependency of the tool changes an address or an action in an example | The run fails before the publication and names the page |
| FC-10 | A dependency of the tool adds a script to the pages | A check that runs no code of the tool refuses it, and nothing is published |
| FC-11 | The files are replaced after the check has passed | The publishing job notices it and publishes nothing |
| FC-12 | Dependabot proposes a new version of an action in the publishing job | The documented rules demand a security review before the merge |
| FC-13 | A pull request adds a step, a checkout, an action or a right to the publishing job | The check `Workflow files` fails and names the job |
| FC-14 | The right to an identity token is given to the whole workflow or to the job that builds the site | The check `Workflow files` fails |
| FC-15 | A publication fails, a newer release is published, and the first job is repeated | The repeated job publishes nothing and says why |
| FC-16 | A document changes, and one minute later a change of Java code only is merged | The change of the document reaches the site without a further step |
| FC-17 | GitHub Pages gives no answer, a newer state is published, and the first job is repeated | The newer state stays |
| FC-18 | A release and a merge start two runs at the same time | After both, the site shows the new commit and the new release |
| FC-19 | The latest release that is found is lower than the one on the site | The run fails and names both versions. The site stays as it is |
| FC-20 | The repository has moved with all tags but without GitHub Releases, and 1.0.0 is on Maven Central | The site shows the documents of 1.0.0 |
| FC-21 | A new version of the tool rejects a page of the latest release | The check of this pull request fails and names the page and the version |
| FC-22 | A stricter check rejects a page of the latest release | A change of the main branch can still be published, and the exception stands visibly in the repository |
| FC-23 | The tag of the latest release is older than the site and has no page "Get started" | The site still opens with the banner and "Get started", and each page names its version |
| FC-24 | The reader follows the link to `KEYS` in the documents of the latest release | They see the file on the main branch |
| FC-25 | The signing key is stolen and revoked, and no new version can be released yet | A merged pull request puts a warning above the default pages. The text below it stays unchanged |
| FC-26 | The owner turns on GitHub Pages, and no agreement of the Foundation is on record | The documentation lists the deviation with its rule. No text claims an agreement |
| FC-27 | The new site is online, but the old one is not turned off, or its repository was archived first | The move counts as unfinished until a maintainer has seen that the old site is gone |
| FC-28 | The repository moves to the organization of the project | The site works at https://csi.eclipse.dev/pia-maven-plugin without a change of its content |
| FC-29 | A change of the theme or the tool drops the footer on some pages, such as the one for an unknown address | The check of the pull request fails and names the page and the missing element |
| FC-30 | The home page opens | The title and the banner show the formal name with its symbol, and the footer has every element of FR-016 |
| FC-31 | The Foundation changes a link, and the default shows the documents of an older tag | The footer of these pages changes with the next publication, without a new release |
| FC-32 | The tool tries to reach the network, the memory or the processes of the machine, the home folder, or a token | Each attempt fails, on GitHub and on the machine of a contributor |
| FC-33 | The archive is replaced between the comparison and the publication | The run fails directly after the publication, and its message says to turn the site off |
| FC-34 | The tool changes a style sheet, so that an example looks different but its text stays the same | The check refuses the file, and nothing is published |
| FC-35 | A page contains a script in a place where the parser of the check does not see it | The check refuses the page because of an element that is not allowed |
| FC-36 | A page loads a script from another project on the same host | The check refuses it, and so does the browser |
| FC-37 | A contributor has no container program | `serve` stops and explains what to do. It does not run the tool with the rights of the contributor unless they ask for it |
| FC-38 | The environment of the site also accepts another branch, or administrators can bypass its rule | The run fails before the build and names the setting |
| FC-39 | A workflow with the name "Release" ends in a fork or in another file, or was not started by hand | No publication starts |
| FC-40 | The tag of the release on the site leads to another commit than before | The run fails and names both commits. The site stays as it is |
| FC-41 | `env`, `defaults`, a container or another input of the action is added to the publishing job or its workflow | The check `Workflow files` fails and names the entry |
| FC-42 | The name of a file or a text from the tool begins with `::`, or contains control characters | The log shows it as text. It is no command for the runner |
| FC-43 | The tool leads a link to another site to another address | The check refuses the page and names the address |
| FC-44 | The lock file names another host than the npm registry, or an archive is much too large | The build fails and uses nothing from it |
| FC-45 | The tool leaves a link to a file of the machine, or to the variables of the program that reads it, in its output | The build fails before anything reads or uploads the output, and names the link |

Where they are tested:

| Place | Cases |
| --- | --- |
| `website/tests/`, state | FC-03 to FC-08, FC-19, FC-20, FC-23, FC-38, FC-40 |
| `website/tests/`, build and check | FC-09, FC-10, FC-21 to FC-25, FC-28 to FC-32, FC-34 to FC-37, FC-42 to FC-45 |
| `WebsitePublicationTest` | FC-11, FC-15, FC-17, FC-18, FC-33 |
| `WebsiteWorkflowRulesTest`, `WorkflowRulesTest` | FC-01, FC-02, FC-13, FC-14, FC-16, FC-39, FC-41 |
| A test of the documents | FC-12, FC-26, FC-27 |
| Also by hand on GitHub | FC-01, FC-04, FC-15 to FC-18, FC-27, FC-32, FC-38, FC-39 |
| Also in a browser, with the command `accessibility` | FC-36 |

## Open Points

| Point | Who | Until |
| --- | --- | --- |
| Turn on GitHub Pages and make the [settings](contracts/publication.md#settings-of-the-repository) | Owner | Before step 5 is merged |
| Security review of the pull request | A maintainer who did not write it | Before the merge |
| Manual part of the accessibility check | A person | Before the first publication |
| SC-001 with 5 Maven users | Owner | After the first publication |
| The address https://csi.eclipse.dev/pia-maven-plugin in the organization | Owner, with the Eclipse Foundation | At the move |

Risks that the trial could not remove:

- **Zensical is young.** A new version can change the theme. Fixed versions, the checks and the
  known scripts show this in the pull request of the update.
- **No run on GitHub has been tried**, above all the order of waiting runs and a second publication
  of the same commit. On 2027-01-02, public answers of GitHub and the source code of
  `deploy-pages` 5.0.1 confirmed four points: the form of the checksum of an artifact, the path of a
  workflow in the data of a run, the commit of a tag, and that the action chooses the archive by its
  name.
- **Updates of Mermaid** depend on the theme (R7).

## Complexity Tracking

| Entry | Why it is needed | Simpler alternative, and why it was rejected |
| --- | --- | --- |
| 1. `id-token: write` and `pages: write` outside of `release.yml` | `actions/deploy-pages` demands both. FR-036 allows them for one job with fixed steps | Publishing from a branch needs no token, but the workflow would need a right to write to the repository, and FR-035 could not be met |
| 2. The trigger `workflow_run` | The only way to react to a release without a personal token and without more rights for the release workflow (FR-033) | A schedule can come late and stops after 60 days without activity. A step in the release workflow would need more rights |
| 3. A third update pull request in a week | The tool needs updates too (FR-025), with their own review. The owner agreed on 2027-01-01 | Mixing them with those of the actions hides the changes that need a security review |
| 4. Python next to Java | The tool is written for Python, and the check must not depend on it | Java would need the site in the build of the plugin, against FR-027 |
| 5. Four jobs for one site | Each border keeps something apart: the question for the state, the tool, the check, the right to publish | Two jobs would be enough for GitHub, but the tool could then change the files after the check |
| 6. A container for the tool | On its own, a job does not keep the tool away from the tokens of the runner (SEC-001), and nothing protects the machine of a contributor (SEC-004) | A virtual environment separates packages, not rights |
