# Contract: The Commands for the Website

**Plan**: [plan.md](../plan.md)

One program, `website/website.py`, for contributors and for the workflows. It needs Python 3.11 or
later and Git. `serve`, `build` and `accessibility` also need Docker or Podman. All output is below
`target/website/`.

| Command | Task | Runs the tool | Needs a network |
| --- | --- | --- | --- |
| `python3 website/website.py serve` | Builds the site from the files of the working tree and shows it on `http://127.0.0.1:8000/pia-maven-plugin/` | Yes | The first time, for the tool. Maven Central, unless `--release` is given |
| `… state` | Finds the [state of the site](../data-model.md#state-of-the-site) and writes it as JSON | No | Yes |
| `… build` | Builds the site for a state | Yes | The first time |
| `… check FOLDER` | Checks finished files against a state | No | No |
| `… licenses` | Renews `third-party.json` | No | Yes |
| `… accessibility` | The automatic part of FR-030 | Yes, and a browser | The first time |

## Common rules

- Exit code 0 means success, 1 means that a rule is broken, and 2 means wrong use or a missing
  program. A result with warnings is a success.
- Each problem is one line: the version, the page or the source, and what is wrong. All problems are
  reported, not only the first one.
- No command needs a secret. `state` uses `GITHUB_TOKEN` if the workflow gives it, sends it only to
  `api.github.com`, and never prints it.
- Names and texts that come from the tool, from a page or from a package are cleaned before they are
  shown: no control characters, at most 200 characters, and never at the beginning of a line. On
  GitHub, the output of the tool stands between `::stop-commands::` with a random word and its end
  (SEC-009).
- `serve` listens only on `127.0.0.1`. If the port is in use, it ends before it builds anything,
  because a build replaces the files that another `serve` shows.

## Options

| Option | For | Meaning |
| --- | --- | --- |
| `--release VERSION` or `--release none` | `serve`, `build` | Takes this tag as the latest release, without a question to Maven Central |
| `--rehearse-release` | `serve`, `build` | Treats the current commit as if it were the release. The checks of each pull request use it, so that a mistake is found before the tag exists |
| `--state FILE` | `build`, `check` | The state that `state` has written. Without it, `check` takes the one in the `state.json` of the site, and compares its commits with Git |
| `--wait MINUTES` | `state` | How long to wait for Maven Central. Without it, `state` does not wait |
| `--without-isolation` | `serve` | Runs the tool without a container, with a warning and an empty home folder. Refused on a CI platform |
| `--browser PATH` | `accessibility` | The installed browser. Without it, the command looks for Chromium and Chrome. It downloads none |

`accessibility` also tries the policy: a script of another project on the same host, and a page
whose copy of Mermaid does not load. It proves that a page without the policy would run this script.

`accessibility` shows the files of the working tree as a release and as the main branch. It installs
Playwright with the same rules as the tool, but without a container, because Playwright starts the
browser of the machine. Its files stand in `target/website/accessibility/`, so it does not change
what `serve` shows.

## How the tool is installed

`build` uses two containers with the image in `website/Dockerfile`, which is named by its checksum
(R18):

| | First container | Second container |
| --- | --- | --- |
| Task | Installs `requirements.txt` with `--require-hashes` and `--only-binary :all:`. No package can thus run code | Starts the tool |
| Network | Yes | None |
| Can write to | The folder for the packages | The folder for the site |
| Can read | `requirements.txt` | The packages, the prepared documents and the theme |

- Both run with the number of the present user, without capabilities, without new rights, and with a
  read-only system. Temporary files and the cache of the tool are only in memory. No variable of the
  machine reaches them, and the home folder is empty.
- After the second container has ended, and before anything reads or uploads its output, `build`
  refuses every entry that is neither a normal file nor a folder. It follows no link to find out.
  The upload does follow links. A link from the tool could otherwise put a file of the machine, or
  the variables of the upload with their token, into a public artifact (SEC-001).
- The packages are installed again only if `requirements.txt` or the image has changed.
- Mermaid is downloaded by our own code. Only `https://registry.npmjs.org/` is accepted, without a
  redirect to another host, and with a limit for the size (SEC-011).

## What `check` refuses

| Check | Refused | Requirement |
| --- | --- | --- |
| Start | A page whose first bytes, up to the end of the Content Security Policy, are not the expected ones. This comes before every other check of a page | FR-019, FR-035 |
| Files | A file that is no page and is neither in `known-files.json` nor in `website/assets/`, with its checksum. A link in the file system. A search index or a site map with another form, or with a text or an address that its pages do not have. A `state.json` that differs from the state | FR-035 |
| Elements of HTML | An element or an attribute that is not in `known-files.json`, a comment, an inline script with another checksum, or an address that begins with `javascript:` or `data:`. What a browser could read in another place or way than `check`: a second `<title>` or one outside of the head, a script in a picture, an end tag that does not fit, an element that never ends, an attribute that stands twice, or a character that controls something | FR-035 |
| Examples | A code block or a piece of code inside a sentence that differs from its source, is missing, is added, or has another position. Code outside of the text, except for the code of a heading in the menu or the table of contents. A `<pre>` outside of the text, or with a text that is no example. What could hide an example: the attribute `hidden`, `<details>`, and every class that does not belong to this element, on an example, in it and on the elements around it, up to the whole page | FR-004, FR-035 |
| Addresses | A file, style, font or picture from another address, also in a style sheet. A link that leads out of the site and is neither in the source of the page nor in the theme | FR-005, FR-019, FR-035 |
| Links | A link inside the site without a target, also to a section, or with another target than in the source | FR-005 |
| Menu | A document without a page or an entry, or a page without the menu | FR-001, FR-010 |
| Parts of a page | A page without an element of the footer, the formal name, the version, the link to the other version, to the repository or to its source | FR-012, FR-016, FR-032, FR-039 |
| Licenses | A font, a script or an icon that is not in `third-party.json`, or has another version there. A license that a person still has to read is only a warning | FR-037 |

`check` compares with the repository, not with a list that `build` has written. It imports nothing
from the tool.

If a file, an inline script, an element or an attribute is unknown, `check` fails and writes the
list that would allow it to `target/website/known-files.json`. It never uses this list. A person
compares it and puts it into `website/known-files.json`.
