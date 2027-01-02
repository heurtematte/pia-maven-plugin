# Quickstart: Validate the Website

**Plan**: [plan.md](plan.md) | **Commands**:
[contracts/website-commands.md](contracts/website-commands.md) | **Publication**:
[contracts/publication.md](contracts/publication.md)

This guide shows that the site works from end to end. It is written for contributors and reviewers.
The commands work as soon as the parts that they name have been implemented. Sections 1 to 3 need no
secret and no access to GitHub.

## Prerequisites

| Tool | Needed for |
| --- | --- |
| Python 3.11 or later, and Git | Everything |
| Docker or Podman | Everything that builds the site |
| Access to PyPI, the npm registry and Maven Central, or to mirrors | The first build |
| JDK 17 and Maven 3.9 or later | Section 2, the rules for the workflow |
| Chromium or Chrome | Section 3 |

All commands start in the folder of the repository.

## 1. Look at the site

```sh
python3 website/website.py serve
```

Expected, on `http://127.0.0.1:8000/pia-maven-plugin/`:

- The banner shows the logo, the formal name, the purpose and two links (Story 1).
- Every document can be reached through the menu, and the search for `audience` leads to "Options"
  (Story 2).
- The architecture page shows 6 diagrams, and their lines are easy to see in both themes.
- `no/such/page/` shows the page for an unknown address, with the menu.
- Without JavaScript, all texts and the menu are still there.

With `--rehearse-release`, the same documents stand at the root as a release and below `main/`. Each
page names its version and leads to the other one.

## 2. The checks

```sh
python3 -m unittest discover --start-directory website/tests
python3 website/website.py build --rehearse-release
python3 website/website.py check target/website/files
mvn test '-Dtest=org/eclipse/csi/pia/project/**'
```

Expected: no failure. Then make one mistake at a time. Each has to fail with a message that names
the document:

| Mistake | Found by |
| --- | --- |
| A link to a document or a section that does not exist | `build` |
| A new document in `docs/` without an entry in `menu.json` | `build` |
| A picture with an address on another host in a document | `check` |
| A changed character in an example of a finished page | `check` |
| An additional script in a finished page | `check` |
| A rule in a style sheet that hides an example and shows another text | `check` |
| `<svg><style><script>…</script></style></svg>` in a finished page | `check` |
| Another address for the link to `KEYS` in a finished page | `check` |
| Another host for Mermaid in `package-lock.json` | `build` |
| A link to a file of the machine in the output of the tool | `build` |
| The footer taken out of the theme | `check` |
| A fourth step, the right `contents: write`, or an `env` in the job `publish` | `WebsiteWorkflowRulesTest` |
| `id-token: write` in the job `build` | `WebsiteWorkflowRulesTest` |

## 3. Accessibility

```sh
python3 website/website.py accessibility
```

Expected: 0 violations on every page, in both themes, with a width of 360 and of 1280 pixels. 0
requests to other addresses and 0 cookies.

Then by hand, with the result recorded in `docs/maintaining.md`: reach everything with the keyboard,
see where the focus is, listen to one page of each kind with a screen reader, use the menu with a
width of 360 pixels, compare each diagram with its text, and look at the diagrams in both themes.

## 4. By hand on GitHub

None of this has been tried. It needs the
[settings](contracts/publication.md#settings-of-the-repository), which the owner makes.

| Try | Expected | For |
| --- | --- | --- |
| Merge a change of one sentence | It is on the site at most 10 minutes later | SC-004 |
| Merge two changes shortly after each other | The site shows the second one | FC-16 |
| Repeat the first of these runs, completely and then only its last job | Nothing is published, and the run says why | FC-15, FC-17 |
| Start a changed workflow from another branch | The environment refuses it | FR-040 |
| Let the environment accept a second branch, and start a normal run | The run fails before the build | FC-38 |
| In a fork, run a workflow with the name "Release" on a branch `main`, through a pull request | No publication starts | FC-39 |
| On a fork with its own site, let a changed tool ask for an identity token, a secret, a change of the repository, the network and the memory of the runner | Each attempt fails | SC-007, FC-32 |
| Make a `rehearsal` of a release | The site starts a run and does not change | FC-04 |
| Publish the first version | The site shows it by default, without a further step | FC-01 |
| Look at the first update pull request for the website | One for its three ecosystems, and no version is younger than 7 days | R13 |
| Ask 5 Maven users for the guide for their CI platform | At least 4 find it in under 2 minutes | SC-001 |
| After the move, open the old address | The site is gone | FC-27 |
