---
description: "Task list for the feature Documentation Website"
---

# Tasks: Documentation Website

**Input**: Design documents from `/specs/004-documentation-site/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/](contracts/), [quickstart.md](quickstart.md)

**Tests**: The plan asks for tests that are written first. Each of the 45 failure cases has a task
of its own. It names the case and stands before the code that makes the test pass. The
[index](#index-of-the-failure-cases) lists all of them.

**Organization**: One phase for each user story. Story 3 has the priority P1 but comes last, because
it publishes. Before that, the footer with the legal elements (Story 4), the check of accessibility
(FR-030) and the check of the finished files (Story 5) have to exist. Everything before Phase 7
publishes nothing.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: The task can run at the same time as the tasks with this mark directly before and after
  it, below the same heading. They touch different files, and none of them needs another one. A task
  without the mark waits for the tasks before it below the same heading. Tests for one file form a
  group that begins with a marked task, and such groups can be written at the same time.
- **[US1]** to **[US5]**: The user story of the specification. Phases 1, 2 and 8 have no such label.
- **A case number** at the beginning, such as FC-10: The task is the test of this case. The exact
  situation and the expected result are in plan.md, "Failure Cases (tests requested)". The task says
  where and how the case is tested.
- **By hand**: A person does this task, on GitHub or with their own eyes, or makes a decision. An
  assistant never does it, even if a login on the computer gives it the rights. It leaves the task
  open and says who has to do it.

## Path Conventions

- All paths start in the folder of the repository. `pages.md`, `publication.md` and
  `website-commands.md` are the files in [contracts/](contracts/). R1 to R19 are the decisions in
  research.md.
- data-model.md is the only source for the rules of a field. A task cites the fields that it
  implements, such as `Exception.reason`, and does not repeat their rules. An unknown field in a
  file is always an error.
- The Python code uses only the standard library, and so do its tests. They run with `python3 -m
  unittest discover website/tests`. Tests that build the site need Docker or Podman. Without one of
  them, they fail and say so. They are never skipped.
- No test asks Maven Central, GitHub or PIA. Local servers and small Git repositories take their
  place. Their address is a parameter of a Python function, never an option or a variable of the
  environment, so nobody can lead the real command to another server.
- Every address, name and token in a test is invented.

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: The folder `website/` with the command, and the fixed versions of everything that comes
from others.

- [X] T001 Create `website/website.py` with the commands and options of website-commands.md, the
  exit codes 0, 1 and 2, and a message for a command that does not exist yet. Create
  `website/tests/test_website.py`, which tests the help, the exit codes and a wrong option
- [X] T002 [P] Create `website/Dockerfile`, which only names the official image of Python for the
  tool, with its version and its checksum for several platforms (R18)
- [X] T003 [P] Create `website/requirements.in` with Zensical 0.1.8, and `website/requirements.txt`
  with all 11 packages and the checksums of their files for Linux on x86-64 and ARM, made for the
  version of Python in the image (FR-025)
- [X] T004 [P] Create `website/package.json` and `website/package-lock.json` with Mermaid 12.4.1 and
  axe-core, each with its address and checksum (R7). Nothing is ever installed with `npm`
- [X] T005 [P] Put the colored logo, the white transparent logo and the icon of Eclipse CSI, and
  Montserrat 6.0.2 in three weights, unchanged into `website/assets/`. `website/assets/README.md`
  names origin and terms of each file (FR-014, FR-015, R8)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: The documents of one version become a site that is built in isolation and can be seen
on a local machine. The isolation comes first, so that the tool never runs with the rights of a
contributor, not even during the development.

**⚠️ CRITICAL**: No story can begin before this phase is complete.

### Tests for the foundation

- [X] T006 Create `website/tests/support.py`: small Git repositories with documents and tags, and
  local servers that answer with a given text, an error, a part of an answer or nothing
- [X] T007 [P] Create `website/tests/test_borders.py`, which reads the imports of each file in
  `website/`. Only the standard library is allowed, and only the units that the table "Units in
  `website/`" in plan.md names. `check.py` reaches `build.py` neither directly nor through another
  file
- [X] T008 [P] Create `website/tests/test_documents.py`: documents are read from the commit, not
  from the working tree, except with `serve`. Every document has its page, title and diagram as in
  data-model.md `Document.Page`, `Document.Title` and `Document.Diagram`. Two documents with the
  same page fail. A document that stands in no area or in two of them fails, and an entry that fits
  no version is a warning (R16)
- [X] T009 [P] FC-32: in `website/tests/test_isolation.py`, a small program takes the place of the
  tool in the second container. It tries the network, the processes and the memory of the machine,
  the home folder, an invented token in the environment of the caller, and a file outside of its
  folders. Each attempt fails
- [X] T010 FC-45: in `website/tests/test_isolation.py`, the same program leaves a link to an
  invented file of the machine, a link to `/proc/self/environ`, a link to a folder and a named pipe.
  The build fails, names each of them, and has read none of them
- [X] T011 FC-37: in `website/tests/test_isolation.py`, no container program is in the path. `serve`
  and `build` stop with exit code 2 and explain what to do. `--without-isolation` works only for
  `serve`, gives the tool an empty home folder and no variables, and is refused if the variable `CI`
  is set
- [X] T012 [P] FC-44: in `website/tests/test_packages.py`, a lock file with another host, a redirect
  to another host, an archive above the limit, and one that becomes too large when it is unpacked.
  Each time, the build fails and uses nothing. A wrong checksum of Mermaid or of a Python package
  fails too (FR-025)
- [X] T013 [P] FC-42: in `website/tests/test_website.py`, a file name and a text of the tool begin
  with `::`, or contain line breaks, control characters or 10,000 characters. The output shows them
  as text, as website-commands.md demands. On GitHub, the output of the tool stands between
  `::stop-commands::` and its end

### Implementation of the foundation

- [X] T014 Implement the common rules of website-commands.md in `website/website.py`: cleaned texts,
  one line for each problem, and all problems of a run
- [X] T015 [P] Implement reading in `website/documents.py`: documents at a commit or in the working
  tree, with `Document.Source`, `Document.Version`, `Document.Page`, `Document.Title` and
  `Document.Diagram`, and the menu with `Menu.title` and `Menu.documents`, all as in data-model.md
- [X] T016 [P] Create `website/menu.json` with the four areas and all documents of FR-001, divided
  as in FR-010
- [X] T017 [P] Create `website/zensical.toml`: strict build, search, menu, both themes following the
  system (FR-017), and no function that asks another server, such as the number of stars (R6)
- [X] T018 Implement the first container in `website/build.py`: install the packages with their
  checksums and without running their code, and again only if the list or the image has changed
- [X] T019 Implement the download of Mermaid in `website/build.py`: only from
  `https://registry.npmjs.org/`, without a redirect to another host, with limits for the size, and
  only the one file that is needed
- [X] T020 Implement the second container in `website/build.py`: no network, no capability, no new
  rights, a read-only system and no variable except the home folder. After its end, refuse every
  entry of the output that is no normal file or folder before anything reads it
- [X] T021 Build one version in `website/build.py`: prepare documents, menu and settings below
  `target/website/`, start the tool, and copy the result to `target/website/files`. Two builds of
  the same state give the same files
- [X] T022 Implement `serve` in `website/website.py`: documents of the working tree, only on
  `127.0.0.1`, below `/pia-maven-plugin/`, with the page for an unknown address. Until T042 exists,
  it behaves as with `--release none`

**Changed on 2027-01-02**: the menu of T016 has five areas with groups and short titles instead of
four areas, and the supported versions have a page (FR-010). The tests and the code of T015, T016,
T024 and T026 were changed with it. Two documents for beginners were added, and the text is in
Montserrat Regular instead of Light (T005). Every page names the issues as the place for questions
(FR-043), above the place of the footer of T053. T047 and T052 check this sentence too.

**Done earlier than planned**: T028, T029 and T041 of Phase 4. The tool refuses links that lead out
of its folder, so no build succeeds before the links are rewritten.

**Checkpoint**: `python3 website/website.py serve` shows every document on a local machine, still
without the design of Eclipse CSI. FC-32, FC-37, FC-42, FC-44 and FC-45 pass.

---

## Phase 3: User Story 1 - Get started from the home page (Priority: P1) 🎯 MVP

**Goal**: A reader understands what the plugin does and finds the first steps.

**Independent Test**: Start `serve` and begin on the home page. A Maven user says what the plugin is
for, and finds the steps of a first publication and the guide for their CI platform. Nothing has to
be published for this.

### Tests for User Story 1

- [X] T023 [P] [US1] In `website/tests/test_documents.py`, test "Get started": both sections of the
  README without a change of the text, then the guides in the order of the menu. A README without
  one of the sections is reported as incomplete (FR-009, R5)
- [X] T024 [P] [US1] FC-30, first part: in `website/tests/test_pages.py`, build the real documents
  and read the home page. The title and the banner contain "Eclipse PIA Maven Plugin™", the banner
  has the logo, one sentence and both links (FR-008), and an entry for each of the four areas
  follows. Without a release, this page and "Get started" say so

### Implementation for User Story 1

- [X] T025 [P] [US1] Make "Get started" in `website/documents.py` from the two sections of
  `README.md` and the list of guides, so that no text has a second source (FR-002)
- [X] T026 [P] [US1] Create the home page with the banner, the four areas and the sentence about the
  missing release in `website/theme/`
- [X] T027 [US1] Put the formal name into the title and the header of every page in `website/theme/`
  (FR-039), without a change of any document

**Checkpoint**: Story 1 works on a local machine.

---

## Phase 4: User Story 2 - Find and read every document (Priority: P1)

**Goal**: Every document of both versions can be found and read, its links lead to the right place,
and its examples are exact.

**Independent Test**: Run `build --rehearse-release` and then `check`. It compares the list of
documents with the menu, follows every link, and compares every example with its source: 0 problems.

### Tests for User Story 2: documents and versions

- [X] T028 [P] [US2] Create `website/tests/test_links.py` with one case for each row of "Links in
  the documents" in pages.md, also for links with a reference, links that contain code, and text
  inside of code that looks like a link. A target or a section that does not exist fails and names
  the document and the line
- [X] T029 [US2] FC-24: in `website/tests/test_links.py`, the absolute link to `KEYS` in the
  documents of a release stays as it is
- [X] T030 [P] [US2] In `website/tests/test_pages.py`, build the real documents in two versions.
  Every page names its version, and leads to the same page of the other version or, if there is
  none, to its home page. Every page has a link to its source and to the repository, and one to the
  documents of older releases. Pages of the main branch carry their notice (FR-012, FR-032). The
  page for an unknown address has the menu (FR-013), only pages with a diagram load Mermaid
  (FR-006), the search index of a version contains its own documents and no others (FR-011), and
  `state.json` has the fields of pages.md
- [X] T031 [US2] FC-23: in `website/tests/test_pages.py`, the tag has no "Get started" or lacks a
  document that the site needs. The main branch is the default, and the home page leads to the
  documents of this release on GitHub
- [X] T032 [US2] FC-25: in `website/tests/test_pages.py`, a notice about a revoked key stands above
  the pages of the release that it names, and not above those of another release or of the main
  branch. The text below it is the same as before. A notice that breaks a rule of data-model.md,
  "Security notice", fails

### Tests for User Story 2: the latest release

- [X] T033 [P] [US2] Create `website/tests/test_release.py` with the table "The latest release" in
  publication.md, as far as it does not need the present site: several versions, pre-release parts,
  a comparison by number (1.10.0 is higher than 1.9.0), and 404 as "no release"
- [X] T034 [US2] FC-05: in `website/tests/test_release.py`, a GitHub Release without a version on
  Maven Central, and a version whose GitHub Release was deleted. The result is the same as without
  these changes
- [X] T035 [US2] FC-06: in `website/tests/test_release.py`, `99.0.0` and `v99.0.0` are tags on a
  commit outside of the main branch. None of them is taken, also if Maven Central names this version
- [X] T036 [US2] FC-07: in `website/tests/test_release.py`, an error 500, a limit, a timeout, half
  of the list and an empty list. After 3 attempts, the command fails and writes no state
- [X] T037 [US2] FC-20: in `website/tests/test_release.py`, a repository with all tags and no GitHub
  Release. 1.0.0 is the latest release

### Tests for User Story 2: the finished pages

- [X] T038 [P] [US2] FC-09: create `website/tests/test_check_content.py`. In finished pages, change
  an address or an action in a code block, change a piece of code inside a sentence, remove an
  example, add one, and exchange two of them (FR-004). `check` names the page and the version each
  time
- [X] T039 [US2] In `website/tests/test_check_content.py`, test a link without a target, a link to a
  section that does not exist, a document without a page or an entry, and a page without the menu
  (FR-005, FR-010, FR-026)
- [X] T040 [US2] FC-43: in `website/tests/test_check_content.py`, change the target of a link to
  another site. `check` refuses the page and names the address

### Implementation for User Story 2

- [X] T041 [P] [US2] Rewrite links in `website/documents.py` as the table in pages.md says, with the
  names of sections that GitHub uses (FR-003, FR-005, R4)
- [X] T042 [P] [US2] Create `website/state.py`, which finds the latest release on Maven Central and
  the tags of the main branch, with `State of the site.commit`, `State of the site.release`, `State
  of the site.releaseCommit`, `State of the site.versions` and `State of the site.default` of
  data-model.md (FR-007, FR-031, R9)
- [X] T043 [P] [US2] Create `website/security-notices.json` as an empty list, and the notices above
  the pages in `website/theme/`, with `Security notice.date`, `Security notice.versions`, `Security
  notice.text` and `Security notice.link` of data-model.md (FR-034)
- [X] T044 [US2] Put both versions together in `website/build.py`: addresses as in pages.md, the
  options `--release`, `--rehearse-release` and `--state`, `state.json`, and Mermaid only where it
  is needed (R2)
- [X] T045 [US2] Show the version, the link to the other one, the source and the older releases on
  every page in `website/theme/`, and create the page for an unknown address
- [X] T046 [US2] Create `website/check.py` with the checks "Examples", "Links" and "Menu" of
  website-commands.md. It reads the sources from Git and nothing that `build` has written (FR-035)

**Checkpoint**: Both versions are complete on a local machine, with 0 broken links and 0 changed
examples (SC-002, SC-003).

---

## Phase 5: User Story 4 - Recognize Eclipse CSI (Priority: P2)

**Goal**: The site has the identity and the legal elements of Eclipse CSI, and everybody can read
it.

**Independent Test**: Compare the local site with the brand guidelines, on a narrow screen and in
both themes. Then run `accessibility`: 0 violations, 0 requests to other addresses, 0 cookies.

### Tests for User Story 4

- [X] T047 [P] [US4] FC-29: create `website/tests/test_check_parts.py`. Remove each element of
  FR-016, the formal name, the version and the link to the source, one at a time, from a normal
  page, from the home page and from the page for an unknown address. `check` names the page and the
  missing element
- [X] T048 [US4] FC-30, second part: in `website/tests/test_check_parts.py`, the home page that was
  really built has every element of the footer
- [X] T049 [US4] FC-31: in `website/tests/test_check_parts.py`, change a link in the footer on the
  main branch and build with an older tag. The pages of the release have the new link
- [X] T050 [P] [US4] Create `website/tests/test_licenses.py`: a font, a script or an icon that
  `website/third-party.json` does not list, another version than in the lock files, a missing
  license text, and a field that data-model.md, "Part from others", does not allow. Each one fails
  (FR-037). The command refuses other hosts and large archives, as in T012
- [X] T051 [P] [US4] Create `website/tests/test_accessibility.py` for the parts that need no
  browser: the list of pages, themes and widths, the search for an installed browser, `--browser`,
  and the message if there is none. It never downloads one (R15)

### Implementation for User Story 4

- [X] T052 [P] [US4] Create the style in `website/assets/` with the colors and fonts of the brand
  guidelines, lighter tones in the dark theme, and a usable menu from a width of 360 pixels on
  (FR-014, FR-017, FR-018, R8). Take over the correction of the contrast from the trial in
  research.md
- [X] T053 [P] [US4] Create the footer with every element of FR-016, and the commit, the release and
  the run of FR-042, in `website/theme/`
- [X] T054 [P] [US4] Create `website/licenses.py` and, with it, `website/third-party.json`, with
  `Part from others.name`, `Part from others.version`, `Part from others.license`, `Part from
  others.copyright`, `Part from others.text` and `Part from others.files` of data-model.md (R14). A
  person reads the license of the one package that does not name it. The owner has confirmed on
  2027-01-02 that the text of `khroma` 2.1.0 is the MIT license
- [X] T055 [US4] Create the pages `licenses/` and `privacy/` for both versions in
  `website/build.py`, with the facts of FR-038 and "What the browser keeps" in pages.md
- [X] T056 [US4] Add the checks "Parts of a page" and "Licenses" of website-commands.md to
  `website/check.py`
- [X] T057 [P] [US4] Create `website/accessibility.in` and `website/accessibility.txt` with
  Playwright and its checksums, and `website/accessibility.py`. It opens every page in both themes
  and with both widths, and reports violations, requests to other addresses, cookies and the content
  of the storage (FR-019, FR-030, SC-005, SC-006).
  It also opens the menu of the narrow screen, and finds exactly one logo there and in the header
- [X] T058 [US4] Run `python3 website/website.py accessibility`, correct the style or the theme in
  `website/` until it finds nothing, and look at the diagrams in both themes, because the automatic
  check does not notice invisible lines (R7)

**Checkpoint**: The site looks as it will be published. The manual part of the check is T112.

---

## Phase 6: User Story 5 - Check a change before it is merged (Priority: P2)

**Goal**: A contributor and a pull request find every mistake before the merge, also one that the
tool makes on purpose.

**Independent Test**: Make the mistakes of section 2 of [quickstart.md](quickstart.md#2-the-checks),
one at a time. Each one fails and names the document. Without a mistake, everything passes.

### Tests for User Story 5: the finished files

- [X] T059 [P] [US5] FC-10: create `website/tests/test_check_files.py`. Add a script as a file and
  inside a page, and change a known one. `check` refuses each of them
- [X] T060 [US5] FC-34: in `website/tests/test_check_files.py`, a rule in a known style sheet hides
  an example and shows another text, and a font or a picture is exchanged. `check` refuses each file
  by its checksum, although the text of the page is right. `<style>` and the attribute `style` in a
  page are refused too
- [X] T061 [US5] FC-35: in `website/tests/test_check_files.py`, a page with
  `<svg><style><script>…</script></style></svg>`, one with a comment, one with an unknown element,
  one with an unknown attribute, and one with a link that begins with `javascript:` or `data:`.
  `check` refuses all of them
- [X] T062 [US5] In `website/tests/test_check_files.py`, change one character before the end of the
  policy, put an element before it, or remove it. `check` refuses the page before any parser reads
  it (R19)
- [X] T063 [US5] FC-36: in `website/tests/test_check_files.py`, a page loads a script from another
  folder of the same host. `check` refuses it. In the command `accessibility`, a local server with
  two folders shows that the browser refuses it too
- [X] T064 [US5] In `website/tests/test_check_files.py`, test a picture of a document and an `url()`
  in a style sheet from another address (FR-019), a search index and a site map with an unknown
  field or a foreign address, and a link in the file system
- [X] T065 [P] [US5] FC-21: create `website/tests/test_exceptions.py`. A page of the latest release
  breaks a rule, and the same page of the main branch does not. The check fails and names the page
  and the version
- [X] T066 [US5] FC-22: in `website/tests/test_exceptions.py`, an exception lets this page pass, and
  the output shows it with its reason. It counts neither for another release or page, nor for the
  main branch, nor for the checks that data-model.md, "Exception", excludes. An exception that is
  not needed is a warning

### Tests for User Story 5: the pull request

- [X] T067 [P] [US5] In `src/test/java/org/eclipse/csi/pia/project/WorkflowRulesTest.java`, demand
  the job `website` in `ci.yml`: only `contents: read`, no secret, the steps of "The checks of a
  pull request" in publication.md, and its place in `All checks passed`. Show with changed copies
  that a missing job or an additional right fails

### Implementation for User Story 5

- [X] T068 [US5] Add the checks "Start", "Files", "Elements of HTML" and "Addresses" of
  website-commands.md to `website/check.py`, in this order, so that the start is compared before the
  page is parsed
- [X] T069 [US5] Create `website/known-files.json` from the site that was built and from the
  packages themselves, with `Known file.files`, `Known file.inline`, `Known file.elements` and
  `Known file.attributes` of data-model.md. If something is unknown, `check` writes the list that
  would allow it to `target/website/known-files.json`. It never accepts this list by itself
- [X] T070 [US5] Write the policy of pages.md into every page in `website/build.py` and
  `website/theme/`, with the address of the site and the checksums of `Known file.inline`. Show with
  `accessibility` that diagrams, search and the change of the theme still work. The policy must also
  stop the theme from asking `unpkg.com` for Mermaid, which it does if our own file does not load.
  Prove it in a browser by blocking our file
- [X] T071 [US5] Create `website/exceptions.json` as an empty list, and use `Exception.release`,
  `Exception.page`, `Exception.check` and `Exception.reason` of data-model.md in `website/check.py`
- [X] T072 [US5] Add the job `website` to `.github/workflows/ci.yml` and to `needs` and the
  comparison of `All checks passed`. It runs the tests, then builds and checks with the latest
  release and with `--rehearse-release`. If only the known files differ, it offers the new list as
  an artifact
- [X] T073 [US5] Explain in `CONTRIBUTING.md` how to add a document, how to look at the site, that
  this needs Docker or Podman, what the check `website` does, and that a change of Java code needs
  none of it (FR-027, FR-028)
- [X] T074 [US5] Make each mistake of section 2 of `specs/004-documentation-site/quickstart.md` that
  concerns `build` or `check`, and compare the message. Undo each one

**Checkpoint**: Phases 1 to 6 can be merged in a pull request of their own. Nothing is published,
and no workflow has a new right.

---

## Phase 7: User Story 3 - Publish each change of the documentation safely (Priority: P1)

**Goal**: Each change of the main branch and each release is on the site without a further step, and
the tool can neither publish nor get a token.

**Independent Test**: Merge a change of one sentence and see it on the site. Then let a changed
tool, on a fork with its own site, try to get an identity token and to change the repository. Each
attempt fails. Only people can do this part.

**Before the code**: Use the skill `sensitive-change`. Its threat note comes into the text of the
pull request.

### Changes of earlier specifications

- [X] T075 [P] [US3] Change FR-014, FR-015 and SC-007 in `specs/002-ci-pipeline-dependabot/spec.md`
  as "Changes of other specifications" in publication.md says, with the date and the decision of the
  owner
- [X] T076 [P] [US3] Add `website.yml` and its narrow exceptions to
  `specs/003-publish-sbom/contracts/ci-and-release.md`, as publication.md says

### Tests for User Story 3: the state

- [X] T077 [P] [US3] FC-03: create `website/tests/test_state.py`. Two runs for the same commit and
  release give the same state, except `State of the site.run` of data-model.md
- [X] T078 [US3] FC-04: in `website/tests/test_state.py`, the release workflow has ended as a
  rehearsal, as a failure or for `1.1.0-beta.1`. Its tag exists, but the default stays, and the run
  does not wait
- [X] T079 [US3] FC-08: in `website/tests/test_state.py`, a tag and its GitHub Release exist, and
  Maven Central shows the version at the third question, or never. The first run takes the new
  version, and the second one fails after the limit. The test replaces the clock and does not wait
- [X] T080 [US3] FC-19: in `website/tests/test_state.py`, the site shows 1.1.0 and the answer is
  1.0.0, or no release. The run fails and names both
- [X] T081 [US3] FC-40: in `website/tests/test_state.py`, the tag of the release on the site leads
  to another commit. The run fails and names both commits
- [X] T082 [US3] FC-38: in `website/tests/test_state.py`, the environment accepts a second branch, a
  tag or every branch, lets administrators bypass its rule, does not exist, or the answer is
  missing. The run fails before anything else and names the setting
- [X] T083 [US3] In `website/tests/test_state.py`, test the present site and the commit: 404 for
  both addresses means no site, every other error fails, an unreadable `state.json` fails, and a
  newer commit on the main branch ends the run without a failure (FR-022)
- [X] T084 [P] [US3] FC-28: create `website/tests/test_address.py`. The same state is built for an
  invented address on `github.io` and for https://csi.eclipse.dev/pia-maven-plugin. The pages differ
  only in the policy, the canonical links and the site map. Another path or `http` is refused

### Tests for User Story 3: the workflow

- [X] T085 [US3] FC-01: in
  `src/test/java/org/eclipse/csi/pia/project/WebsiteWorkflowRulesTest.java`, allow `workflow_run`
  only in `website.yml`, only for `Release`, `completed` and `main`. Refuse every trigger that
  publication.md does not name, every secret and every other token
- [X] T086 [US3] FC-39: in `WebsiteWorkflowRulesTest.java`, compare the condition of the job `state`
  with a fixed text that demands success, `workflow_dispatch`, this repository and the file
  `release.yml`. Refuse every other use of the event
- [X] T087 [US3] FC-02: in `WebsiteWorkflowRulesTest.java`, demand that `state` finds the release in
  each run, that no job goes on after a failure (FR-021), and that the artifacts have the number of
  the attempt and are kept for 7 days
- [X] T088 [US3] FC-16: in `WebsiteWorkflowRulesTest.java`, refuse a filter on paths, another group,
  `cancel-in-progress: true` and a group without `queue: max` (R10)
- [X] T089 [US3] FC-13: in `WebsiteWorkflowRulesTest.java`, add a step, a checkout, an action or a
  right to a copy of the job `publish`. Each change fails and names the job
- [X] T090 [US3] FC-14: in `WebsiteWorkflowRulesTest.java`, give `id-token: write` or `pages: write`
  to the whole workflow and to each other job. Each change fails
- [X] T091 [US3] FC-41: in `WebsiteWorkflowRulesTest.java`, add `env`, `defaults`, a container, a
  service and another input of `deploy-pages` to the job or above the jobs. Each change fails and
  names the entry. Only the version of the action may differ
- [X] T092 [P] [US3] FC-11: create
  `src/test/java/org/eclipse/csi/pia/project/WebsitePublicationTest.java`, which runs the commands
  of the first step of `publish` with small programs in place of `gh` and `curl`, as
  `SnapshotJobTest` does. With another checksum, two artifacts or none, the step fails
- [X] T093 [US3] FC-15: in `WebsitePublicationTest.java`, the list of versions on Maven Central has
  changed since `state`. The step publishes nothing, does not fail and says why
- [X] T094 [US3] FC-17: in `WebsitePublicationTest.java`, the main branch has a newer commit. The
  same result, and the message names this commit
- [X] T095 [US3] FC-18: in `WebsitePublicationTest.java`, run the steps of two runs, for a merge and
  for a release, in both orders. Only the one with the newest commit and the newest list publishes
- [X] T096 [US3] FC-33: in `WebsitePublicationTest.java`, the third step finds another checksum or
  another artifact. It fails, and the message says to turn GitHub Pages off
- [X] T097 [US3] In `WebsitePublicationTest.java`, a missing or incomplete answer and a moved tag
  fail in the first step, and a missing answer fails in the third one

### Tests for User Story 3: updates, files of a release and documents

- [X] T098 [US3] In `WorkflowRulesTest.java`, demand the ecosystems `pip`, `npm` and `docker` for
  `website/` in one group, every week, after 7 days, and the rule for major versions of Mermaid with
  `update-types` (R13)
- [X] T099 [P] [US3] Create
  `src/test/java/org/eclipse/csi/pia/project/WebsiteIsNotReleasedTest.java`: `pom.xml`,
  `release.yml` and `.github/release/` do not name the folder `website/`, and no source folder of
  Maven contains it (FR-024)
- [X] T100 [P] [US3] FC-12: create
  `src/test/java/org/eclipse/csi/pia/project/WebsiteDocumentationTest.java`. `docs/maintaining.md`
  and `.claude/skills/sensitive-change/SKILL.md` name `website.yml`, `website/` and its entries in
  `dependabot.yml` as changes that need a security review, also in an update
- [X] T101 [US3] FC-26: in `WebsiteDocumentationTest.java`, `docs/maintaining.md` lists AR-001 to
  AR-003, and the one about the domain names the rule of the handbook and says that no agreement is
  on record
- [X] T102 [US3] FC-27: in `WebsiteDocumentationTest.java`, the steps of the move in
  `docs/release.md` turn the old site off before the archiving, and demand that a maintainer opens
  the old address and records the date (FR-041)

### Implementation for User Story 3

- [X] T103 [US3] Complete `website/state.py`: the environment, the commit, the present site, waiting
  with `--wait`, and `State of the site.address` and `State of the site.run` of data-model.md (R12).
  It sends `GITHUB_TOKEN` only to `api.github.com` and never prints it
- [X] T104 [US3] Create `.github/workflows/website.yml` with the triggers, the group and the jobs
  `state`, `build` and `check` of publication.md, with pinned actions, `cache-mode: none` and time
  limits (FR-020, FR-033). If zizmor reports `workflow_run`, one exception for this line names the
  reason
- [X] T105 [US3] Add the job `publish` to `.github/workflows/website.yml`, with exactly the three
  steps of publication.md. It is the only job with a right to write or to an identity token, and it
  runs no code of the repository (FR-023, FR-036)
- [X] T106 [US3] Add the group `website` to `.github/dependabot.yml`
- [X] T107 [P] [US3] Add to `docs/maintaining.md`: the security review of changes of the website,
  the [settings](contracts/publication.md#settings-of-the-repository), what to do if a publication
  fails or the site shows something foreign, how to judge an update of the tool, the accepted risks,
  security notices, exceptions, the check of accessibility with a table for its results, and that a
  correction reaches the documents of a release only with the next one (FR-028, FR-030, FR-040)
- [X] T108 [P] [US3] Add to `docs/release.md`: the site after a release, a moved tag, the steps of
  the move, and the checks by hand of section 4 of quickstart.md (FR-041)
- [X] T109 [P] [US3] Add the website to `.claude/skills/sensitive-change/SKILL.md`, the commands and
  the folder to `CLAUDE.md`, and the tests of `website/` to `.claude/skills/verify-change/SKILL.md`
- [X] T110 [P] [US3] Say in `SECURITY.md` that a weakness of the website is reported in the same way
- [ ] T111 [US3] Run `mvn verify` and the complete tests in `website/tests/`. Record the results in
  the text of the pull request

### Before the merge, by hand

- [ ] T112 [US3] By hand, a person with a screen reader: make the manual part of section 3 of
  quickstart.md and record date, version and result in `docs/maintaining.md` (FR-030)
- [ ] T113 [US3] By hand, a maintainer who did not write the change: security review of the pull
  request, above all of `.github/workflows/website.yml` and `website/`. The author of the plan has
  reviewed it alone so far
- [ ] T114 [US3] By hand, the owner: turn on GitHub Pages and make the settings of publication.md,
  then confirm them in the table that `docs/maintaining.md` contains

### After the merge, by hand

- [ ] T115 [US3] By hand, maintainers: see the first publication, then merge a change of one
  sentence and two changes shortly after each other, and repeat an old run. Record the results in
  `docs/release.md` (FC-15 to FC-18, SC-004)
- [ ] T116 [US3] By hand, maintainers: try to publish from another branch with a changed workflow,
  with a second branch in the environment, and through a workflow "Release" in a fork. On a fork
  with its own site, attack with a changed tool. Record the results in `docs/release.md` (FC-32,
  FC-38, FC-39, FR-040, SC-007)

**Checkpoint**: The site is online and follows the main branch.

---

## Phase 8: Polish & Cross-Cutting Concerns

- [ ] T117 Add the link to the site to `README.md`, in a small pull request after T115 (FR-029)
- [ ] T118 [P] Run sections 1 to 3 of `specs/004-documentation-site/quickstart.md` once more with
  the published state, and correct the text where it differs
- [X] T119 [P] Correct `specs/004-documentation-site/plan.md` and `research.md` where the
  implementation or GitHub has shown something else, above all the points "Not tried" and "Not
  certain"
- [ ] T120 By hand, the owner: ask 5 Maven users for the guide for their CI platform and record the
  result in `specs/004-documentation-site/quickstart.md` (SC-001)
- [ ] T121 By hand, maintainers: make a `rehearsal` of a release, later the first release, and see
  that the default changes only after the second one. Record it in `docs/release.md` (FC-01, FC-04)
- [ ] T122 By hand, maintainers: look at the first update pull request for the website and record in
  `docs/maintaining.md` whether the 7 days are kept (R13)
- [ ] T123 By hand, the owner and a maintainer: at the move, follow `docs/release.md`, open the old
  address and record the date (FC-27, FR-041)

---

## Dependencies & Execution Order

### Phase Dependencies

| Phase | Needs | Why |
| --- | --- | --- |
| 1 Setup | Nothing | |
| 2 Foundational | 1 | |
| 3 US1 | 2 | |
| 4 US2 | 2. T044 and T045 change files of Phase 3 | |
| 5 US4 | 3 and 4 | The checks of the footer extend `check.py`, and the footer stands on both versions |
| 6 US5 | 5 | The list of known files is made from the finished theme. Otherwise it would change with each step |
| 7 US3 | 6 | Nothing is published unchecked |
| 8 Polish | 7 | |

Stories 1 and 2 need no other story. Story 4 could be tried with the documents of Story 1 alone.
Stories 5 and 3 build on the others, because they check and publish the whole site.

### Within Each User Story

- A test comes before its code and fails at first, for the expected reason.
- In `website/`, the order is `documents.py`, `state.py`, `build.py`, theme, `check.py`.
- In Phase 7, the rules for the workflow exist before the workflow. T076 comes first, because it is
  the text that the rules follow.
- T107, T108 and T109 make T100, T101 and T102 pass.

### Parallel Opportunities

- Phase 1: T002, T003, T004 and T005.
- Phase 2: T007 to T009, then T012 and T013. Later T015, T016 and T017.
- Phase 4: the three groups of tests at the same time, each in its own files. Then T041, T042 and
  T043.
- Phase 5: T047, T050 and T051. Then T052, T053 and T054.
- Phase 7: Python tests of the state, Java tests of the workflow and the documents.

Two runs of Maven in the same folder disturb each other. The Python tests can run next to one.

---

## Parallel Example: User Story 2

```text
T028  website/tests/test_links.py
T033  website/tests/test_release.py
T038  website/tests/test_check_content.py

T041  website/documents.py
T042  website/state.py
T043  website/security-notices.json, website/theme/
```

---

## Implementation Strategy

### MVP First

Phases 1 to 3 give a local site with the home page and "Get started". Stop there and look at it: if
the result or the tool does not convince, little is lost. The MVP is not published.

### Three Pull Requests

1. **Phases 1 to 6**: the site and its checks. It publishes nothing and gives no right. It still
   adds a tool and needs a careful review. It can be divided after each checkpoint.
2. **Phase 7**: the publication. It needs the security review of T113, and the settings of T114
   before its merge.
3. **T117**: the link in the README, once the site is online.

---

## Index of the Failure Cases

| Case | Task | Case | Task | Case | Task | Case | Task |
| --- | --- | --- | --- | --- | --- | --- | --- |
| FC-01 | T085 | FC-13 | T089 | FC-25 | T032 | FC-37 | T011 |
| FC-02 | T087 | FC-14 | T090 | FC-26 | T101 | FC-38 | T082 |
| FC-03 | T077 | FC-15 | T093 | FC-27 | T102 | FC-39 | T086 |
| FC-04 | T078 | FC-16 | T088 | FC-28 | T084 | FC-40 | T081 |
| FC-05 | T034 | FC-17 | T094 | FC-29 | T047 | FC-41 | T091 |
| FC-06 | T035 | FC-18 | T095 | FC-30 | T024, T048 | FC-42 | T013 |
| FC-07 | T036 | FC-19 | T080 | FC-31 | T049 | FC-43 | T040 |
| FC-08 | T079 | FC-20 | T037 | FC-32 | T009 | FC-44 | T012 |
| FC-09 | T038 | FC-21 | T065 | FC-33 | T096 | FC-45 | T010 |
| FC-10 | T059 | FC-22 | T066 | FC-34 | T060 |  |  |
| FC-11 | T092 | FC-23 | T031 | FC-35 | T061 |  |  |
| FC-12 | T100 | FC-24 | T029 | FC-36 | T063 |  |  |

FC-30 has two parts, because the banner and the footer belong to different stories. These cases are
also checked by hand: FC-15 to FC-18 in T115, FC-32, FC-38 and FC-39 in T116, FC-01 and FC-04 in
T121, and FC-27 in T123.

---

## Notes

- Commit after a test together with its code. Nothing is committed without a request of the user.
- Stop at a checkpoint to validate the story on its own.
- A failed test is never answered by making a rule weaker. If a document is wrong, correct it in the
  same pull request. The specification wins over the plan.
- A new version of the tool is never run on the machine of a maintainer before somebody has read
  what has changed.
- Do not add an option, a check or a page that no document asks for.

---

## Phase 9: Convergence

- [X] T124 Refuse in `website/check.py` every class that is not known for this place, inside an
  example and on each element around it in the text, because a class of the theme can hide a part of
  a command. Before the code, add a changed page for both places to
  `website/tests/test_check_content.py`. Record the correction in the report of the security review
  of 2027-01-02, per FR-004, FR-035 and SEC-016 (partial)
- [X] T125 Bring the table "What `check` refuses" in
  `specs/004-documentation-site/contracts/website-commands.md` in line with `website/check.py`: a
  link to another site belongs to "Addresses", and the rows name what is refused since the security
  review, such as a second title, a hidden element, a `<pre>` outside of the text and an end tag
  that does not fit, also for T124, per contract: What `check` refuses (partial)
- [X] T126 Correct "no JavaScript of our own" in `specs/004-documentation-site/plan.md`: name
  `website/assets/script.js`, which lets the keyboard reach a table that is wider than the screen,
  and its reason FR-018, per plan: Technical Context (contradicts)
