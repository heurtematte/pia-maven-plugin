# Contract: The Pages

**Plan**: [plan.md](../plan.md)

## Addresses

| Situation | `/pia-maven-plugin/` | `/pia-maven-plugin/main/` |
| --- | --- | --- |
| No release | Main branch, "No version has been released yet" | Does not exist |
| The latest release has what the site needs | Latest release | Main branch |
| Its tag lacks something | Main branch, with a link to the documents of this release on GitHub | Does not exist |

- A document has the address `NAME/`, such as `options/`. The [data
  model](../data-model.md#document) names the exceptions. An address does not change while the
  source keeps its name.
- Each version also has `licenses/` and `privacy/`, whose text comes from the main branch. The
  footer leads to them, and they are not in the menu.
- `404.html` shows the menu of the default version. `state.json` names the state.
- A tag has what the site needs if the README contains both sections of "Get started", and if
  `docs/`, `CONTRIBUTING.md`, `SECURITY.md` and `CHANGELOG.md` exist.

## Parts of every page

| Part | Content |
| --- | --- |
| Title | Title of the document, not the shorter one of the menu, and "Eclipse PIA Maven Plugin™" |
| Header | Logo, formal name, search, theme, link to the repository |
| Notice | On pages of the main branch: that they describe a version that is not released yet, with a link to the latest release, or that there is no release. On pages of the release: a [security notice](../data-model.md#security-notice-security-noticesjson), if there is one |
| Menu | The areas and groups of FR-010, and the place of this page |
| Version | The version that the page describes, a link to the same page of the other one, and a link to the documents of older releases |
| Text | The document, with changed links and nothing else |
| Source | A link to the source at the tag or the commit |
| Contact | The sentence of FR-043, with links to the issues and to the page `reporting/` |
| Footer | The elements of FR-016, and the commit, the release and the run of FR-042 |

The home page has the banner of FR-008 in place of the text, and below it an entry for each area,
with its icon, its sentence and its documents. The banner also names where typical readers begin.
The menu stands above the banner, at the same place as on every other page.

## Links in the documents

| Link in the source | Link on the site |
| --- | --- |
| `#section` | The same |
| To a document of the site, with or without a section | To its page in the same version |
| To the section "Supported versions" of the README | To the page `supported-versions/`, if this version has one |
| To another file or folder of the repository | To `blob` or `tree` on GitHub, at the tag or at the commit |
| `../../NAME` above the repository, which GitHub understands | To `NAME` of the repository on GitHub |
| An absolute address | The same |
| To a file that does not exist | The build fails |

Nothing inside of code is a link. The sections have the same names as on GitHub.

## Content Security Policy

```text
default-src 'none'; script-src SITE 'sha256-…' …; style-src SITE 'unsafe-inline';
img-src SITE data:; font-src SITE; connect-src SITE; worker-src SITE blob:;
base-uri 'none'; form-action 'none'
```

`SITE` is the address of the site from the [state](../data-model.md#state-of-the-site), with its
folder and a slash at the end. With `serve`, it is the local address. `'self'` is not used, because
other projects share the host (SEC-003).

The policy stands in one line, directly after the character set. Only spaces may differ before it.
Everything up to its end is the same on every page of a build. The checksums are those of the inline
scripts in `known-files.json`.

## What the browser keeps

Only the chosen theme, in the local storage, for each version. No cookie. The note about privacy
says this, and that GitHub stores the IP address of each visitor (FR-038). A new version of the tool
can change what is kept, so the accessibility check also lists the content of the storage.
