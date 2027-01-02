# Research: Documentation Website

**Plan**: [plan.md](plan.md) | **Spec**: [spec.md](spec.md) | **Date**: 2027-01-01

This file records the decisions behind the plan, their reasons and what was rejected.

**How the trials were made**

- On 2027-01-01, on Linux with Python 3.12, outside of the repository. A throwaway script built a
  complete site with Zensical 0.1.8 from the real documents: 19 pages for each of two versions. The
  commit `93507af` took the place of a release, because no version has been released.
- A local server showed the site at `/pia-maven-plugin/`. Chromium 161 opened 11 addresses, each in
  both themes and with a width of 360 and of 1280 pixels: 44 views in 16 seconds. axe-core looked
  for violations of WCAG, levels A and AA.
- Nothing was published, and GitHub Pages is not turned on. Statements about GitHub, Maven Central
  and Dependabot come from their documentation or source code, never from a trial. The
  [quickstart](quickstart.md#4-by-hand-on-github) lists what has to be tried there.
- The trial proves that the design is possible. It does not replace the tests.

| Question | Result of the trial |
| --- | --- |
| Can Zensical build all documents without a warning? | Yes, with `--strict`. 0.2 seconds for each version |
| Do all links and anchors lead somewhere? | Yes, 0 broken ones, after the links were rewritten (R4) |
| Are the examples unchanged? | Yes: 143 code blocks and 1141 pieces of code inside sentences, all the same as their source, also those with `${{ }}` |
| Are the diagrams drawn? | Yes, all 6, in both versions |
| Requests to other addresses, cookies | 0 and 0 |
| Does the search stay in one version and send nothing? | Yes. Opening it and typing caused no request |
| Violations of WCAG found by axe-core | One kind at first: the blue of the theme on a light surface, 3.75 instead of 4.5. None after the brand color replaced it |
| A width of 360 pixels | No page is wider than the screen |
| Without JavaScript | The text and the menu are there. A diagram shows its source |
| Is the build repeatable? | Yes, two builds gave the same files |
| Can the tool run without a network and without rights? | Yes, in a container: 5 seconds to install, 1 second to build, and the same files. It saw no network, no home folder, and none of the processes of the machine. A wrong checksum was refused |
| Can `check` know every other file? | Yes. Of 42 files that are no pages, 38 come unchanged from the theme or from us. The others are the search index and the site map |
| Does a list of allowed elements work? | Yes. The pages use 43 elements, 45 attributes, no comment and no style of their own. The list refuses a page that hides a script from the parser of Python |

## Decisions

### R1. Zensical 0.1.8, and nothing of it in the repository

- **Decision**: Zensical with fixed versions of its 11 packages. Python files of the project prepare
  its input and check its output.
- **Rationale**: It is a decision of the request, and the trial shows that it meets the
  requirements. The documents stay plain Markdown, so another tool can replace it.
- **Alternatives considered**: MkDocs with Material, which its authors now only maintain. Jekyll,
  which GitHub runs by itself, but without two versions, menu areas and a search.

### R2. Two separate builds, put together into one site

- **Decision**: The default version is at the root of the site. Once a release is the default, the
  documents of the main branch are below `main/`. Each version is a build of its own. The link to
  the other version is a normal link that the build writes: to the same page if it exists there,
  otherwise to the home page.
- **Rationale**: Zensical has no function for versions. Two builds give each version its own menu
  and its own search (FR-011). The link works without JavaScript.
- **Alternatives considered**: The adapted `mike` that Zensical recommends for now. It keeps the
  site on a branch, so the workflow would need a right to write to the repository, which FR-023
  forbids. A script in the browser that fills a menu with versions adds nothing for two versions.

### R3. A folder `website/`, with our own code in Python without dependencies

- **Decision**: Everything for the site is in `website/`. Our code uses only the standard library of
  Python 3.11 or later. Only the build starts Zensical, in an environment of its own below
  `target/`.
- **Rationale**: Zensical needs Python anyway. The job that checks the site must not run the tool or
  its dependencies (FR-035), and code without dependencies guarantees that. The name `site` would be
  confused with the goal `site` of Maven and with a module of Python.
- **Alternatives considered**: Java tests for the finished site. They would put the site into the
  build of the plugin, against FR-027. Shell scripts are not suited to read HTML.

### R4. The build copies the documents and changes only links

- **Decision**: The documents are read from Git at a commit, never from the working tree, except
  with `serve`. The build rewrites relative links outside of code: to a page of the site if the
  document is there, otherwise to the file on GitHub at the tag or at the commit. It fails if the
  target does not exist. Absolute links stay as they are. `../../security/advisories/new` in
  `SECURITY.md`, which only works on GitHub, leads to this page of the repository.
- **Rationale**: 41 relative links leave `docs/`. Zensical can only see files below its own folder,
  and would report them as broken. Nothing has to change in the documents, so they stay correct on
  GitHub (FR-003).
- **Alternatives considered**: Absolute links in the documents. They would always lead to the main
  branch, against FR-005.

### R5. "Get started" comes from the README

- **Decision**: The page consists of the sections "Before the first publication" and "A first
  publication" of the README, followed by a list of the guides that the build takes from the menu.
- **Rationale**: These sections already contain the registration, the configuration and the trial
  without publishing (FR-009). There is no second text that could differ (FR-002). If the README of
  a tag lacks a section, this release cannot be the default (FR-007).
- **Alternatives considered**: A page of its own with a check that compares it with the README. This
  is more work for the same text.
- **The supported versions** are made in the same way from their section of the README, as a page of
  their own. A tag without this section has no such page, which is only a warning (R16).

### R6. Nothing is loaded from elsewhere, and the browser enforces it

- **Decision**: Every page has a Content Security Policy in a `<meta>` element. It allows only files
  in the folder of the site and the known inline scripts, each by its checksum. The folder is
  written with its host, such as `https://csi.eclipse.dev/pia-maven-plugin/`. Fonts are files of the
  site. The function of the theme that asks GitHub for the number of stars is not used.
- **Rationale**: The theme loads Google Fonts, and it loads Mermaid from `unpkg.com` if the page has
  not loaded it. In the trial, a page without our copy tried this, and the browser refused it. The
  policy thus protects readers even if a check misses something (FR-019). The short form `'self'` is
  not enough, because other projects share the host at both addresses. In the trial, it let a script
  of another project run, and the long form stopped it without a loss for the site (SEC-003).
- **Limits**: GitHub Pages cannot send the policy as a header, and a `<meta>` element only counts
  for what follows it. It therefore comes first in the head. Styles inside a page stay allowed,
  because Mermaid needs them.
- **Alternatives considered**: Only a check of the files. It cannot see what a script does in the
  browser.

### R7. Mermaid 12, only on pages with a diagram

- **Decision**: Mermaid 12.4.1. `package-lock.json` contains its version, address and checksum. The
  build downloads this one archive, compares the checksum and takes one file. It never runs `npm`.
  Only pages with a diagram load it.
- **Rationale**: The theme expects version 12. With version 13.0.0, the diagrams were drawn too, but
  in the dark theme, their lines were nearly invisible. axe-core did not notice this. The file has
  5.8 MB, 1.7 MB compressed, which is too much for pages that do not need it. Dependabot understands
  the lock file.
- **Alternatives considered**: Version 13, which is half as large, once the theme supports it.
  Diagrams drawn during the build need a browser there. Pictures in the repository would be a second
  source, against FR-002.

### R8. Logos, icon and fonts are files in the repository

- **Decision**: "Logo Mono White - Transparent Bg" on the banner. The emblem in the header, whose
  official version on white is for the dark theme. The full logo is hard to read at the size of a
  header. The banner follows the new design of the website of Eclipse CSI: a gradient from a dark to
  a light shade of the brand color, with the lines of the emblem. Montserrat from
  `@fontsource/montserrat` 6.0.2, only Latin characters, about 20 KB for each weight: Regular for
  text, Bold for emphasis, Extra Bold for titles. `website/assets/README.md` names origin and terms.
- **Rationale**: These files change very rarely. The white logo as an SVG file contains a black
  rectangle, and removing it would alter the logo (FR-014). The brand color #00588F has a contrast
  of 7.5 on white but only 2.8 on black, so links in the dark theme use the lighter tone #6DB8E8.
- **Regular instead of Light**: The brand guidelines name Light for secondary text. The first
  version of the site used it, and the owner found Regular easier to read.

### R9. The latest release comes from Maven Central and the tags

- **Decision**: The versions in `maven-metadata.xml` on `repo1.maven.org`, without a pre-release
  part, whose tag is on the main branch. The [contract](contracts/publication.md#the-latest-release)
  contains the whole table of answers.
- **Rationale**: FR-031. Maven Central is the only place where nobody can take back or invent a
  release.
- **When the run waits**: only if the tag of a higher version is on the main branch and has a GitHub
  Release, which the release workflow creates after the publication. The GitHub Release never
  decides which version is the latest. Without this condition, each `rehearsal` and each refused
  release would end in a long wait and a failure, because their tags stay forever.
- **Alternatives considered**: The name or the files of the release run, which FR-033 forbids.
  GitHub Releases alone, which FR-031 forbids.

### R10. All waiting runs keep their place

- **Decision**: One group for the whole workflow, with `queue: max` and without cancelling, as in
  `release.yml`. Each run builds the commit for which it was started, and stops early if the main
  branch is already further.
- **Rationale**: By default, GitHub keeps only one waiting run and cancels the others. Repeating an
  old run could then remove the newer one that waits: the old one finds out that it is outdated and
  publishes nothing, and the newer state would never appear (FC-15 to FC-18).
- **Limit**: GitHub lets 100 runs wait.

### R11. Four jobs, and the files pass through the check

- **Decision**: `state`, `build`, `check`, `publish`. `build` hands over its files. `check` runs on
  a new machine, reads them, and uploads the archive for GitHub Pages itself. `publish` compares the
  checksum of this archive, which GitHub has stored, with the one that `check` has reported. It also
  compares the newest commit and the list of versions. Then it runs `actions/deploy-pages`, and
  compares the archive once more.
- **Rationale**: `check` runs on a machine that the tool has never seen. The comparisons are a few
  lines of shell in the workflow, so the job with the identity token runs no file of the repository
  (FR-023, FR-036).
- **Alternatives considered**: One archive for both jobs. The tool would then write the archive that
  is published. A branch `gh-pages` needs a right to write to the repository.
- **Limit**: `deploy-pages` chooses the archive by its name. Whoever has the runtime token of the
  run can replace it after the comparison. This token is in the memory of each runner and stays
  valid after the end of a job. R18 keeps the tool away from it, and the second comparison reports a
  replacement (SEC-001).

### R12. The address comes from GitHub

- **Decision**: `state` asks the interface of GitHub Pages for the address of the site. The
  canonical links and the site map use it. All other links are relative, or begin with
  `/pia-maven-plugin/` on the page for an unknown address.
- **Rationale**: Both addresses of the specification have this path. After the move, GitHub names
  the new address, and nothing in the repository changes (FC-28).

### R13. One more update pull request in a week

- **Decision**: `dependabot.yml` gets the ecosystems `pip`, `npm` and `docker` for `website/`, in
  one common group with the name `website`, every week and after 7 days. SC-007 of specification 002
  changes from 2 to 3 (decision of the owner, 2027-01-01), and FR-014 and FR-015 name the new group.
  Major versions of Mermaid are left out, except security updates, until the theme supports them
  (R7).
- **Rationale**: GitHub can put several ecosystems into one pull request. These updates need a
  security review and a check of the accessibility (FR-036, FR-030), so they should not be mixed
  with those of Maven or of the actions.
- **Alternatives considered**: Updates once a month also give three pull requests in some weeks, and
  break FR-014 of specification 002. Updates by hand are forgotten.
- **Form**: each of the three entries needs `patterns` and the name of the group. The group has the
  schedule (documentation of GitHub, 2027-01-02).
- **Not certain**: the documentation does not say how the wait of 7 days works together with such a
  group. The first updates will show it.

### R14. Licenses of others are collected with a command

- **Decision**: `website.py licenses` downloads the packages in `package-lock.json`, compares the
  checksums and collects the license texts in `website/third-party.json`, together with those of the
  theme, its icons and the fonts. It runs nothing from these packages. Like the build, it accepts
  only the address of the npm registry, and limits the size of an archive and of its content
  (SEC-011). The check fails if a version there differs from the one in use.
- **Rationale**: The file of Mermaid contains the code of other packages. Its lock file lists 115 of
  them. The trial found a license text in all 116 archives, 45 MB in 6 seconds. One of them does not
  name its license in the lock file, and a person has to read its text.
- **Alternatives considered**: Collecting them in each build. This would download 45 MB for a page
  that hardly changes.

### R15. The accessibility check is a command of its own

- **Decision**: `website.py accessibility` opens every page in both themes and with both widths,
  with Playwright and axe-core in fixed versions. It uses a browser that is already installed and
  downloads none, because Playwright does not compare the browser with a checksum (SEC-004). It is
  not part of the pull request checks. The results of the manual part are recorded in
  `docs/maintaining.md`.
- **Rationale**: FR-030. The trial shows why the manual part is needed: axe-core found nothing wrong
  with the invisible lines of R7.

### R16. The menu comes from the main branch and also serves the release

- **Decision**: `website/menu.json` lists the documents of each area. An entry may name a document
  that exists in only one of the two versions. A document without an entry is an error. An entry
  that fits neither version is only a warning.
- **Rationale**: FR-007 takes only the text from the tag. After a document has been renamed, the old
  entry is still needed until the next release. If a leftover entry were an error, the first
  publication after a release could fail.

### R17. Tests of the rules for the workflow stay in Java

- **Decision**: `WebsiteWorkflowRulesTest` has the rules for `website.yml`, and a second new test
  runs the comparisons of `publish` with small programs in place of `gh` and `curl`, as
  `SnapshotJobTest` does. The Python code has its tests in `website/tests/`, with `unittest`, local
  servers and small Git repositories.
- **Rationale**: The check `Workflow files` already runs these rules for every workflow (FC-13,
  FC-14). Nobody who changes only Java code needs Python (FR-027).

### R18. The tool runs in a container without a network

- **Decision**: `build.py` starts two containers with the official image of Python, named by its
  checksum. The first one has a network and installs the packages. This runs none of their code. The
  second one starts the tool. It has no network, no capability and a read-only system, and sees only
  the packages, its input and its output. The same happens on the machine of a contributor.
- **Rationale**: On a runner of GitHub, every step may use `sudo` and can read tokens from the
  memory of the runner (SEC-001). On the machine of a maintainer, the tool could read keys and
  logins (SEC-004). A container closes both ways with one rule. Nobody needs a certain version of
  Python for the tool any more.
- **Limit**: The container ends at its output. A link that the tool leaves there is followed by the
  machine: in a trial, the container could not read a file, but a program outside read it through
  the link, and also its own variables. `actions/upload-artifact` follows links, according to its
  source code. `build` therefore refuses links before anything else touches the output.
- **Consequence**: Contributors who want to look at the site need Docker or Podman. Without them,
  `serve` explains the option `--without-isolation`, which gives the tool at least an empty home
  folder. The workflows never use this option.
- **Alternatives considered**: A virtual environment, as planned first. It separates packages, not
  rights. Another user on the runner without a network would work without an image, but not on macOS
  and Windows.
- **Not tried**: Podman, macOS, Windows and a runner of GitHub.

### R19. The check knows what is allowed, not what is forbidden

- **Decision**: `check` first compares the start of each page, up to the end of the policy, as
  bytes. Then it allows only known elements and attributes. Every file that is no page has to be in
  `known-files.json` or in `website/assets/`.
- **Rationale**: A browser and the parser of Python read some pages differently, so a list of
  forbidden elements is never complete (SEC-003). A style sheet can show another command than the
  one in the page (SEC-002). Both were shown in a trial.
- **Also refused**: what a browser could read in another place or way than the parser, although each
  name is known. That is a second `<title>` or one outside of the head, an end tag that does not
  fit, and a vertical tab before the policy. The same goes for code outside of the text, hidden
  parts of the text, and text next to the code of a block (SEC-014 to SEC-017 of 2027-01-02).
  Classes of the theme can hide an example too, so each element in and around one may only have its
  own classes.
- **Consequence**: A new version of the tool often changes these lists. The job in `ci.yml` offers
  the new list as an artifact, so nobody has to run an unreviewed version for it.
- **Alternatives considered**: A parser that works like a browser. It would be a dependency of the
  job that must have none (FR-035).

## Sources

- [Zensical](https://zensical.org/docs/) and the source code of its theme 0.0.47
- GitHub: [custom workflows for
  Pages](https://docs.github.com/en/pages/getting-started-with-github-pages/using-custom-workflows-with-github-pages),
  [concurrency](https://docs.github.com/en/actions/concepts/workflows-and-actions/concurrency),
  [`workflow_run`](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#workflow_run),
  [options of
  Dependabot](https://docs.github.com/en/code-security/reference/supply-chain-security/dependabot-options-reference),
  [`actions/deploy-pages`](https://github.com/actions/deploy-pages)
- [Artwork of Eclipse CSI](https://github.com/eclipse-csi/.github/tree/main/artwork/eclipse-csi) and
  the [handbook of the Eclipse
  Foundation](https://www.eclipse.org/projects/handbook/#trademarks-website)
