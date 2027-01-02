# Feature Specification: Documentation Website

**Feature Branch**: `004-documentation-site`

**Created**: 2027-01-01

**Status**: Draft

**Input**: User description: "Publish the whole documentation as a website on GitHub Pages, with the
theme and the icons of Eclipse CSI
(https://github.com/eclipse-csi/.github/tree/main/artwork/eclipse-csi), built with Zensical. The
deployment runs on main. The site has a menu and a hero banner, and gives access to the guides, to
Get started, and to the functional and technical documentation."

## User Scenarios & Testing *(mandatory)*

Today, the documentation is a folder of Markdown files. To find the right one, readers have to know
the repository. This feature makes the same documents available as a website. It neither changes the
plugin nor replaces the files, which stay the only source.

### User Story 1 - Get started from the home page (Priority: P1)

Somebody hears of the plugin and opens the site. The banner says what the plugin does and for whom.
One click leads to "Get started", which explains what has to be done before the first publication,
how to try it without publishing, and where to find the job for their CI platform.

**Why this priority**: The first page decides whether a project tries the plugin. With this story
alone, the site is already useful.

**Independent Test**: Give the address of the site to a Maven user who does not know the plugin.
They say what it is for, and find the steps of a first publication and the guide for their CI
platform.

**Acceptance Scenarios**:

1. **Given** the home page, **When** it opens, **Then** a banner shows the logo, the name of the
   plugin, its purpose in one sentence, and links to "Get started" and to the documentation.
2. **Given** the home page, **When** the reader goes on below the banner, **Then** they find an
   entry for each of the five areas: Get started, Guides, Reference, Security and Contribute.
3. **Given** "Get started", **When** the reader follows it, **Then** they learn that the project has
   to be registered in PIA first, see a configuration to copy and a trial without a token, and can
   open the guide of each documented CI platform.
4. **Given** that no version has been released, **When** the reader opens the home page or "Get
   started", **Then** the page says so.

---

### User Story 2 - Find and read every document (Priority: P1)

A user looks for an option, the meaning of a message or the job for Jenkins. A contributor looks for
the architecture or the steps of a release. Both find the document through the menu or the search,
follow its links, and copy examples that work.

**Why this priority**: The request is to publish all the documentation. A page that is missing or an
example that is wrong is worse than the files on GitHub, because readers trust the site.

**Independent Test**: Compare the list of documents with the menu, follow every link of the site,
and compare every example on the site with its source.

**Acceptance Scenarios**:

1. **Given** any page, **When** the reader uses the menu, **Then** they can reach every document of
   the site, and the menu shows where they are.
2. **Given** the name of an option or a part of a message, **When** the reader searches for it,
   **Then** the results lead to the page that explains it.
3. **Given** a document that links to another one or to one of its sections, **When** the reader
   follows the link, **Then** they stay on the site and arrive at this section.
4. **Given** a document that links to a file that is not on the site, such as the POM or a class,
   **When** the reader follows the link, **Then** they see this file in the repository.
5. **Given** an example that contains an expression such as `${{ vars.PIA_ENDPOINT }}`, **When** the
   reader copies it from the site, **Then** it is the same text as in the source.
6. **Given** the architecture page, **When** it opens, **Then** its diagrams are shown as diagrams.
7. **Given** that a version has been released, **When** the reader opens the site, **Then** they see
   the documents of the latest release, and can change to those of the main branch on every page.

---

### User Story 3 - Publish each change of the documentation safely (Priority: P1)

A maintainer merges a pull request that changes a document. Without any further step, the site shows
the change a few minutes later. The code that builds the site has no way to publish an SBOM, to
change the repository or to release a version. Only the job that publishes the finished files has a
right that could be misused (AR-002), and its steps are fixed.

**Why this priority**: A site that has to be updated by hand soon differs from the code. PIA does
not check which workflow asks for a token, so a careless publication of the site could be used to
publish SBOMs in the name of the project.

**Independent Test**: Merge a change of one sentence and see it on the site. Then let the build of
the site, from a pull request and from the main branch, try to get an identity token and to change
the repository. Each attempt fails.

**Acceptance Scenarios**:

1. **Given** a merged change of a document, **When** the publication has finished, **Then** the site
   shows the new text in the documents of the main branch.
2. **Given** a pull request, another branch or a tag without a published release, **When** its
   workflows run, **Then** the site does not change.
3. **Given** a build of the site that fails, **When** the run ends, **Then** the previous site stays
   available, and the run is marked as failed.
4. **Given** two changes that are merged shortly after each other, or an old run that is repeated,
   **When** all runs have finished, **Then** the site shows the newer state.
5. **Given** malicious code in the tool that builds the site or in one of its dependencies, **When**
   the site is built, **Then** this code can neither get an identity token nor use a secret nor
   change the repository.
6. **Given** a new release, **When** it has been published, **Then** the site shows its documents by
   default, without a further step. A test version such as `1.0.0-beta.1`, or a maintenance release
   of an older line, does not change the default.

---

### User Story 4 - Recognize Eclipse CSI (Priority: P2)

A reader sees at once that the site belongs to Eclipse CSI. It uses the logo, the icon, the colors
and the fonts of the project, and can be read easily on a phone, with a dark theme and with a screen
reader.

**Why this priority**: The identity builds trust in a tool that handles tokens. The content is
already useful without it.

**Independent Test**: Compare the site with the brand guidelines of Eclipse CSI, and check it on a
narrow screen, in both themes and with an automatic check for accessibility.

**Acceptance Scenarios**:

1. **Given** any page, **When** it opens, **Then** it shows the unchanged logo, and the browser tab
   shows the icon of Eclipse CSI.
2. **Given** the light or the dark theme, **When** the reader changes between them, **Then** the
   logo, the text, the links and the diagrams stay easy to read.
3. **Given** a screen that is 360 pixels wide, **When** the reader opens any page, **Then** the menu
   is available, and only tables, code and diagrams may scroll sideways.

---

### User Story 5 - Check a change before it is merged (Priority: P2)

A contributor changes a document or adds one. They can look at the site on their own machine, and
the pull request shows whether the site can still be built and is complete.

**Why this priority**: It keeps mistakes away from the site, but the site can start without it.

**Independent Test**: Open one correct pull request, then one for each kind of mistake: a broken
link, a link to a section that does not exist, a new document that the menu does not contain, and a
page that loads a file from another address. Only the correct one can be merged.

**Acceptance Scenarios**:

1. **Given** a documented command, **When** the contributor runs it, **Then** they see the site on
   their own machine as it would be published, without a secret or access to GitHub.
2. **Given** a pull request with a broken link, with a document that is missing in the menu or with
   a page that loads something from another address, **When** the checks run, **Then** they fail and
   name the document.
3. **Given** a contributor who changes only Java code, **When** they run the checks of the plugin,
   **Then** they need no additional tool.

### Edge Cases

- **A document is renamed or removed.** Its old address shows a page that says so and offers the
  menu and the search. The checks find the links to it that remain in the repository.
- **The main branch describes more than the latest release.** Its pages say on top that they
  describe a version that is not released yet, and lead to the documents of the latest release.
- **No version has been released.** The site shows only the documents of the main branch, and says
  that there is no release.
- **A page exists only in one of the two versions.** A reader who changes the version there arrives
  at the home page of the other one, not at an error.
- **The documents of the latest release contain a mistake.** They stay as they are until the next
  release. The correction is visible at once in the documents of the main branch. A serious mistake
  can be a reason for a new release. If it concerns security, a notice stands above them (FR-034).
- **A reader uses an older release.** The site leads to its documents in the repository.
- **The repository moves.** The current one is temporary (specification 003). The site then gets
  another address. The steps for the move include the new address and turning off the old site. Old
  links and results of search engines then lead nowhere, which is accepted.
- **The browser runs no JavaScript.** All documents can be read and reached. The search, the change
  of the theme and the drawn diagrams may be missing.
- **The tool for the site is abandoned or changes a lot.** It is young. The documents stay plain
  Markdown that GitHub shows correctly, so that another tool can replace it.
- **GitHub Pages is not available.** The documents can still be read in the repository.
- **A document contains text that the tool could interpret.** The site shows it as it is written.

## Requirements *(mandatory)*

### Functional Requirements

**Content**

- **FR-001**: The site MUST contain every document of the folder `docs/`, and `CONTRIBUTING.md`,
  `SECURITY.md` and `CHANGELOG.md`.
- **FR-002**: Every document MUST have exactly one source in the repository. Text that appears both
  in the README and on the site MUST come from one source, or a check MUST fail if the two differ.
- **FR-003**: The documents MUST stay readable on GitHub, with working links. Text that only the
  tool for the site understands MUST NOT be visible there.
- **FR-004**: The site MUST show every example and command exactly as it stands in its source.
- **FR-005**: Links between documents MUST lead to the page or section on the site, in the same
  version. Links to other files of the repository MUST lead to these files on GitHub, as they are in
  this version. Both rules concern only relative links. An absolute link, such as the one to the
  newest `KEYS`, MUST stay as it is written.
- **FR-006**: The site MUST show the diagrams of the documents as diagrams.
- **FR-007**: The site MUST contain the documents of the main branch and those of the latest
  release, and MUST show those of the latest release by default. Until the first release, it MUST
  show those of the main branch and say that no version is released. Only the text of the documents
  comes from the tag of the release. The tool, the theme, the footer and the notices MUST always
  come from the main branch. If the tag does not contain what the site needs, such as "Get started",
  the main branch stays the default, and the site leads to the documents of this release in the
  repository.
- **FR-034**: A notice about security, such as a revoked key or a known weakness, MUST be able to
  stand above the documents of the latest release without a new release. It comes from the main
  branch through a reviewed pull request. The text of the documents stays unchanged, and no other
  kind of notice is allowed there.
- **FR-031**: The latest release is the highest version without a pre-release part, such as
  `-beta.1`, that Maven Central has and whose tag `v<version>` is on the main branch. A GitHub
  Release does not count, because others can create or delete one, and it does not move with the
  tags. The run MUST fail, and the site MUST stay as it is, if an answer is missing or incomplete,
  or if the result is lower than the release on the site. If Maven Central does not show a new
  version yet, the run waits for a limited time and then fails.
- **FR-032**: Every page MUST show which version it describes and MUST offer the other one. The
  pages of the main branch MUST say that they describe a version that is not released yet. The site
  MUST lead to the documents of older releases in the repository.

**Home page and navigation**

- **FR-008**: The home page MUST begin with a banner that contains the logo, the formal name of the
  plugin, its purpose in one sentence, a link to "Get started" and a link to the documentation. It
  MAY also lead typical readers to the page where they begin.
- **FR-009**: "Get started" MUST cover the registration in PIA, the configuration of the plugin, the
  trial without publishing, and the way to the guide of each documented CI platform.
- **FR-010**: Every page MUST offer a menu with these areas, in this order. Every document MUST be
  in exactly one of them. An area MAY have groups, and an entry MAY have a shorter title than its
  document. The page itself keeps the title of the document.

  | Area | Group | Content |
  | --- | --- | --- |
  | Get started | | How a publication works, and the steps of FR-009 |
  | Guides | Publish from your CI platform | GitHub Actions, GitLab CI, Jenkins, other platforms |
  | | Set up your project | Creating an SBOM, publishing, several modules, parent POM |
  | | | Troubleshooting |
  | Reference | | Options, supported versions, changes of each version |
  | Security | | Security of a publication, reporting a weakness |
  | Contribute | | Contributing, architecture, end-to-end test |
  | | For maintainers | Maintaining, releasing |

  The supported versions are a page of their own. Its text is the section of the README (FR-002).

- **FR-011**: The site MUST offer a search over all documents of the version that the reader sees.
  The search MUST NOT send what the reader types to any server.
- **FR-012**: Every page MUST have a link to the repository and a link to its own source.
- **FR-043**: Every page MUST say where to ask a question and where to report a mistake: in the
  issues of the repository on GitHub. It MUST warn that everybody can read them, and lead to the
  private report for a weakness. The address MUST come from the POM, so that it changes with the
  move of the repository.
- **FR-013**: An address that does not exist MUST show a page of the site with the menu.

**Identity and accessibility**

- **FR-014**: The site MUST use the logo, the icon, the colors and the fonts of the [brand
  guidelines](https://github.com/eclipse-csi/.github/blob/main/artwork/eclipse-csi/brand-guidelines.md)
  of Eclipse CSI. It MUST NOT alter a logo. On a dark background, it MUST use a version of the logo
  that the project provides for this purpose. In the dark theme, text and links MAY use lighter
  tones of the brand colors. If a brand color does not meet FR-018, FR-018 comes first.
- **FR-015**: The repository MUST say where the logos and fonts come from and under which terms they
  are used.
- **FR-016**: The footer of every page MUST contain:

  - the sentence "pia-maven-plugin is an Eclipse Foundation project licensed under the Eclipse
    Public License 2.0", with a link to the license;
  - a copyright notice and an approved logo of the Eclipse Foundation or of Eclipse CSI;
  - links to the [Eclipse Foundation](https://www.eclipse.org), its
    [privacy policy](https://www.eclipse.org/legal/privacy/), its
    [terms of use](https://www.eclipse.org/legal/terms-of-use/), its
    [compliance page](https://www.eclipse.org/legal/compliance/), its
    [copyright agent](https://www.eclipse.org/legal/copyright/) and its
    [legal resources](https://www.eclipse.org/legal);
  - the sentence about the trademarks that the
    [trademark policy](https://www.eclipse.org/legal/logo-guidelines/) demands;
  - links to the pages of FR-037 and FR-038.

  The links and notices follow the
  [handbook](https://www.eclipse.org/projects/handbook/#trademarks-website), as read on 2027-01-01.
- **FR-039**: The title and the first reference to the plugin on every page MUST use its formal name
  with the symbol: "Eclipse PIA Maven Plugin™". The text of the documents does not change for this.
- **FR-037**: The site MUST have a page that lists everything in it that comes from others, such as
  fonts, scripts and icons, with the version, the copyright and the text of the license.
- **FR-038**: The site MUST have a short note about privacy. It names GitHub as the host, says that
  GitHub stores the IP address of each visitor, and names what the site keeps in the browser.
- **FR-017**: The site MUST offer a light and a dark theme, and follow the setting of the reader's
  system by default.
- **FR-018**: The site MUST meet WCAG 2.2, level AA, and MUST be usable from a width of 360 pixels
  on.
- **FR-019**: The site MUST load everything from its own address, fonts and scripts included. It
  MUST NOT set cookies or measure what its readers do.

**Publication**

- **FR-020**: Each change of the main branch and each new latest release MUST be published without a
  manual step. Nothing else MUST be able to change the site. The workflow for a release MUST NOT get
  more rights for this.
- **FR-033**: After a release, the end of the release workflow starts the publication of the site,
  with the trigger `workflow_run`. This is the only exception to the rule that forbids this trigger
  (specification 003, `contracts/ci-and-release.md`). The run MUST use the workflow of the main
  branch, MUST take no file, name or value from the other run, and MUST find the latest release by
  itself. What GitHub says about the other run MAY only decide whether this run begins. Only a
  successful release of this repository starts it, never another workflow with the same name. No
  personal token MUST be used for this.
- **FR-021**: If a build or a publication fails, the previous site MUST stay available, and the run
  MUST be marked as failed.
- **FR-022**: The state of the site is the pair of the commit of the main branch and the latest
  release. Publications MUST run one at a time. Directly before each one, both parts MUST still be
  current. Otherwise nothing is published, the run says why, and the run for the newer state MUST
  follow without a manual step. Every change of the main branch therefore starts a publication, also
  if it seems not to affect the site.
- **FR-023**: The code that builds the site MUST NOT have a secret, an identity token or a right to
  write. If the publication needs such a right, a separate job MUST have it, which only hands over
  the finished files and runs no code of the repository, of the tool or of its dependencies.
- **FR-035**: Before each publication, a job that runs neither the tool nor its dependencies MUST
  compare every example and command in the finished pages with its source, and MUST refuse every
  script, style sheet, font and picture that is not known, and every link to another site that is
  neither in the source nor in the theme. The publication MUST use exactly the files that were
  checked.
- **FR-036**: Only the publishing job MUST have the right to an identity token. It contains only the
  official actions of GitHub for this purpose and the comparisons of FR-022 and FR-035. Its steps
  and rights are fixed. A test MUST fail if a step, an action or a right of this job changes, or if
  another job or the whole workflow gets this right. The workflow for the site, its actions and its
  tool belong to the changes that need a security review before they are merged, also in an update
  by Dependabot.
- **FR-042**: The site MUST name the commit of the main branch, the latest release and the run from
  which it comes, so that everybody can compare it with the current state.
- **FR-024**: The publication of the site MUST have no access to the credentials of a release, and
  the files of a release MUST NOT contain the site or its tool.
- **FR-025**: The tool for the site and all its dependencies MUST have fixed versions, and their
  content MUST be compared with known checksums before they run. Updates MUST follow the rules of
  specification 002, FR-014 to FR-018.

**Checks and maintenance**

- **FR-026**: The checks of every pull request MUST build the site with both versions, as it would
  be published, under the rules of specification 002, FR-009 to FR-013. They MUST fail if the site
  cannot be built, if a link inside the site leads nowhere, if a document is missing in the menu, if
  a page loads something from another address, if an element of FR-016 or the name of FR-039 is
  missing on a page, or if FR-037 does not list a font, a script or an icon. The message names the
  page and its version. An exception for a page of the latest release, which nobody can correct,
  MUST stand in a file of the repository with its reason.
- **FR-027**: Contributors MUST be able to see the site on their own machine with one documented
  command. The checks of the plugin itself MUST NOT need the tool for the site.
- **FR-028**: The documentation for contributors and maintainers MUST explain how to add a document,
  how to look at the site, which settings of the repository the site needs, what to do if its
  publication fails, and what to do when the repository moves. It MUST also say that a correction
  reaches the documents of the latest release only with the next release.
- **FR-040**: Only the main branch MUST be able to publish to the environment of the site, without
  an exception. The documentation for maintainers MUST name this setting. The checks by hand MUST
  include an attempt to publish from another branch with a changed workflow.
- **FR-041**: The steps for the move of the repository MUST turn the old site off before the old
  repository is archived. The move is finished only when a maintainer has opened the old address,
  has seen that the site is gone, and has recorded this with a date.
- **FR-029**: The README MUST link to the site once it is available.
- **FR-030**: The accessibility of FR-018 MUST be checked before the first publication, and again
  before each change of the theme or of the version of the tool for the site is merged. A documented
  command MUST make the automatic part of this check, on every page and in both themes. A short
  manual part covers what it cannot decide: keyboard, focus, screen reader, a width of 360 pixels,
  and a text for each diagram. Its date, version and result MUST be recorded. It is not one of the
  checks of every pull request.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: At least 4 of 5 Maven users who do not know the plugin find the guide for their CI
  platform in under 2 minutes, starting from the home page.
- **SC-002**: 100% of the documents can be reached from the home page with at most 3 clicks.
- **SC-003**: The published site has 0 broken links between its pages, and 0 examples that differ
  from their source.
- **SC-004**: In 95% of cases, a merged change or a new release is visible on the site at most 10
  minutes later.
- **SC-005**: Opening every page causes 0 requests to other addresses and sets 0 cookies.
- **SC-006**: An automatic check for accessibility finds 0 violations of level AA on every page, in
  both themes.
- **SC-007**: The test of Story 3, which attacks the build of the site, ends with 0 identity tokens
  obtained, 0 secrets read and 0 changes to the repository.

## Assumptions

- GitHub Pages and Zensical are decisions of the request. Zensical has not reached version 1.0
  (version 0.1.8 of 2026-12-24), so the plan has to check that it can meet these requirements.
- "The whole documentation" means the documents of FR-001. The specifications in `specs/` and the
  constitution are working documents. The site links to them on GitHub but does not contain them
  (decision of the owner, 2027-01-01).
- The request asks for functional and technical documentation. "Functional" means what the plugin
  does and how to use it: Get started, Guides, Reference and Security. "Technical" means how it is
  built and maintained: Contribute. The menu names what a reader wants to do instead of these two
  words (decision of the owner, 2027-01-02).
- The site is in English, like everything in the repository.
- The documents of older releases are not on the site. They stay in the repository.
- The site is first published from the current, temporary repository, at the address that GitHub
  gives it. This address changes when the repository moves. The final address is
  https://csi.eclipse.dev/pia-maven-plugin, on a domain of the Eclipse Foundation (decisions of the
  owner, 2027-01-01). The site therefore has to work at both addresses without a change of its
  content.
- Until the move, the site looks like the final one. It has no notice that its address is temporary,
  and search engines may list it. The old address does not lead on to the new one.
- The site is a website of the Eclipse Foundation and uses the logos of Eclipse CSI, also while the
  repository belongs to a personal account (decision of the owner, 2027-01-01). The logos belong to
  the Eclipse Foundation, and its policy for trademarks applies.
- The owner of the repository turns on GitHub Pages. This is a setting, not a change of a file.
- The project now forbids an identity token and most rights to write outside of the release workflow
  (specification 003, `contracts/ci-and-release.md`). If the publication needs an exception, the
  plan justifies it, keeps it as narrow as FR-023 demands, and has it checked by a test. The change
  needs a security review before it is merged.
- The updates of the tool may add one pull request in a week. SC-007 of specification 002 allows 2.
  It is changed to 3 (decision of the owner, 2027-01-01).
- New documents can be added while this feature is in progress, such as the threat model that is
  proposed in a pull request. FR-001 and FR-010 apply to them too.
- This feature does not rewrite the documents. It changes only what the site needs, such as links,
  and adds two documents for beginners (decision of the owner, 2027-01-02).

## Accepted Risks

- **AR-001**: A compromised version of the tool for the site or of its dependencies can still change
  the text of a page, apart from what FR-035 compares. Accepted because versions are fixed, updates
  wait 7 days, and the tool has no right of its own. The maintainers are responsible and review the
  risk with every pull request. It ends when the site no longer uses a tool of others. Source: red
  team finding F-003, 2027-01-01. Decision of the owner, 2027-01-01.
- **AR-002**: The publishing job can get an identity token that PIA accepts for this project,
  because GitHub Pages demands this right and PIA checks neither the branch nor the workflow.
  Accepted because this job runs only official actions with fixed steps (FR-036). The maintainers
  are responsible and review the risk with every pull request. It ends when PIA checks the workflow
  or the branch of a token, or when GitHub Pages no longer demands this right. Source: red team
  finding F-004, 2027-01-01. Decision of the owner, 2027-01-01.
- **AR-003**: Until the repository moves, the site is not on a domain of the Eclipse Foundation,
  although its [handbook](https://www.eclipse.org/projects/handbook/#trademarks-website) demands
  this for the content of its projects. No agreement of the Foundation is on record. The maintainers
  are responsible and review the risk with every pull request. It ends when the site is at its final
  address and the old one is turned off. Source: red team finding F-011, 2027-01-01. Decision of the
  owner, 2027-01-01.

## Clarifications

### Session 2027-01-01

- Q: Does the site contain the specifications? A: No. It links to them on GitHub.
- Q: Is the site published before the repository moves? A: Yes, from the temporary repository. Its
  address changes with the move. The owner turns on GitHub Pages.
- Q: May the site use the logos of Eclipse CSI? A: Yes, it is a website of the Eclipse Foundation.
  The footer says that the plugin is a project of the Foundation, and names the license (FR-016).
- Q: Does the site say that its first address is temporary, and do search engines list it? A: It is
  a normal site from the beginning, without a notice, and search engines may list it. After the
  move, the old site is turned off and does not lead on to the new one.
- Q: Which qualities does every pull request check? A: That no page loads anything from another
  address. Accessibility is checked before the first publication and with each change of the theme
  or of the version of the tool (FR-026, FR-030).
- Q: Which versions of the documents does the site show after the first release? A: Those of the
  latest release, by default, and those of the main branch (FR-007, FR-031, FR-032).
- Q: Can the documents of the latest release be corrected on the site without a new release? A: No.
  The correction appears in those of the main branch, and by default with the next release.
- Q: How does the site learn of a new release? A: The end of the release workflow starts the
  publication, as the only exception to the rule against this trigger (FR-033).
- Q: May a warning stand above the documents of the latest release without a new release? A: Yes,
  only for security and through a reviewed pull request. This adds to the decision above (FR-034).
- Q: How far is the tool for the site trusted? A: A job without the tool checks the examples and the
  scripts before each publication (FR-035, AR-001).
- Q: May the publishing job have a right to an identity token? A: Yes, with fixed steps and only the
  official actions (FR-036, AR-002).
- Q: What is the final address? A: https://csi.eclipse.dev/pia-maven-plugin. Until the move, the
  other address is a known deviation (AR-003).
- Q: Which formal name does the site use? A: "Eclipse PIA Maven Plugin™" (FR-039).
- Q: Does the site get all legal elements? A: Yes, in the footer, on a page with the licenses of
  others and in a note about privacy, and a check finds missing ones (FR-016, FR-026, FR-037,
  FR-038).
- Q: Are the nine technical corrections of the red team applied? A: Yes, all of them (FR-005,
  FR-007, FR-014, FR-020, FR-022, FR-026, FR-030, FR-031, FR-036, FR-040 to FR-042, SC-007).
- Q: Who is responsible for the accepted risks? A: The maintainers, who review them with every pull
  request, as for the earlier risks (AR-001 to AR-003).
- Q: Are links to other sites compared with their source? A: Yes (FR-035).
- Q: May the updates of the tool add a third pull request in a week? A: Yes.

### Session 2027-01-02

- Q: How is the menu divided? A: By what the reader wants to do, in five areas with groups and short
  titles. The supported versions of the README get a page (FR-010).
- Q: Does the site get new documents? A: Yes, two: how a publication works, and how to create an
  SBOM. Like every document, they stand in `docs/` and can be read on GitHub (FR-010). A list of the
  examples is not decided.
- Q: Which weight does the normal text have? A: Montserrat Regular. The brand guidelines name Light,
  which is thin on a screen (FR-014, FR-018).
- Q: How does the home page look? A: Livelier than the first version, in the design of the website
  of Eclipse CSI that the owner named as the example. Each area has an icon and one sentence
  (FR-008).
- Q: Which title stands above the areas of the home page? A: A livelier one than "Documentation":
  "From your first SBOM to every release", and a sentence below it (FR-008).
- Q: How does the footer look? A: Like the one of the website of Eclipse CSI, with the logo of the
  Eclipse Foundation, the legal links and three icons (FR-016).
- Q: Which contact does the site name for questions? A: The issues of the repository on GitHub
  (FR-043).
