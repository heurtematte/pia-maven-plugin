# Data Model: Documentation Website

**Plan**: [plan.md](plan.md) | **Spec**: [spec.md](spec.md)

The site has no database. This page describes the values that the jobs pass on and the files that
maintainers edit. All files are JSON, in `website/`. An unknown field is an error.

## State of the site

What a run publishes (FR-022). The job `state` finds it, and nobody changes it afterwards.

| Field | Content | Rule |
| --- | --- | --- |
| `commit` | Commit of the main branch | 40 hexadecimal characters |
| `release` | Latest release, such as `1.0.0`, or nothing | Without a pre-release part. Its tag is on the main branch |
| `releaseCommit` | Commit of its tag | Only together with `release`. The same release on the site has the same commit |
| `versions` | Checksum of the sorted list of all versions without a pre-release part on Maven Central | SHA-256. `publish` compares it |
| `default` | `release` or `main` | `release` only if the tag contains everything that the site needs |
| `address` | Address of the site | `https`, and the path is `/pia-maven-plugin/` |
| `run` | Address of the run | In this repository |

The site contains the same values, except `versions`, in `state.json` at its root (FR-042).

A run passes through these states:

| From | To | When |
| --- | --- | --- |
| Started | Outdated | The main branch has a newer commit. Ends without a failure and says why |
| Started | Waiting | A released version is not on Maven Central yet. At most 20 minutes |
| Started, Waiting | Found | All answers are complete, and the release is not lower than the one on the site |
| Started, Waiting | Failed | An answer is missing, the release is lower, or the time is over |
| Found | Built, Checked | The jobs `build` and `check` have succeeded |
| Checked | Outdated | The commit or the versions have changed in the meantime |
| Checked | Published | GitHub Pages has confirmed it, and the archive is still the checked one |
| Checked | Published, but failed | The archive is another one after the publication. A maintainer turns the site off |
| Found, Built, Checked | Failed | Any error, also other files than the checked ones. The previous site stays |

## Document

| Field | Content |
| --- | --- |
| Source | Path in the repository. `README.md` for "Get started", and `README.md#supported-versions` for the supported versions |
| Version | `main` or `release` |
| Page | Name of the source without its folder and ending. Exceptions: `get-started`, `contributing`, `reporting` (`SECURITY.md`), `changelog` and `supported-versions` |
| Title | First heading of the source, or of the section |
| Diagram | Whether it contains a Mermaid block |

Two documents of a version never have the same page. The build fails otherwise, because
`docs/security.md` and `SECURITY.md` would collide without the exception.

## Menu (`menu.json`)

A list of areas in the order of FR-010. Each has a `title`, a `text` of one sentence and an `icon`
for the home page, and a list `documents`. The icon is the name of one from the set Lucide, which is
part of the tool. An entry of the list `documents` is one of these:

| Entry | Meaning |
| --- | --- |
| A text | The source of a document. The menu shows the title of the document |
| `title` and `document` | The same with another title in the menu |
| `title` and `documents` | A group. It contains documents, but no other group |

Every document of FR-001 stands exactly once in the menu. An entry for a document that exists in
only one version is allowed (R16).

## Security notice (`security-notices.json`)

A list, normally empty (FR-034).

| Field | Content | Rule |
| --- | --- | --- |
| `date` | Day of the notice | `YYYY-MM-DD` |
| `versions` | The releases that it concerns | At least one. Shown only if the latest release is one of them |
| `text` | One or two sentences | Plain text, at most 300 characters |
| `link` | Where to read more | An `https` address in this repository, or on `www.eclipse.org` |

A notice describes only what is public already ([SECURITY.md](../../SECURITY.md)).

## Exception (`exceptions.json`)

A list, normally empty (FR-026). `release`, `page`, `check` and `reason` are all required. An
exception counts only for this release and this page, never for the main branch, and never for the
checks of known files, elements, examples or other addresses. A link that leads to another site, and
not the one of the source, belongs to the last of them. One that is not needed any more is a
warning.

## Known file (`known-files.json`)

| Field | Content |
| --- | --- |
| `files` | For each script, style sheet, font and picture that comes from others: `path`, `sha256` and `origin` (the package and its version) |
| `inline` | The checksum of each script inside a page. The Content Security Policy is made from them |
| `elements`, `attributes` | The names that may occur in a page |

The check refuses everything else. Files in `website/assets/` are compared with the repository and
do not stand here. The search index and the site map differ in each build. They may contain only
their known fields, texts, and addresses of the site. A new version of the tool changes this list,
so a reviewer sees it.

## Part from others (`third-party.json`)

For each font, script, icon set and package: `name`, `version`, `license` (an SPDX expression),
`copyright`, `text` and `files`. The page "Third-party licenses" is made from it (FR-037). `version`
has to be the one in the lock files, and the same package can stand there with two versions. A set
of icons has the version of the theme that contains it, and `files` names it as `lucide/*`.

If no metadata names a license, it is `NOASSERTION`, as SPDX says for this case. A person reads the
text and writes the license into the file. The command keeps it as long as the text is the same.
