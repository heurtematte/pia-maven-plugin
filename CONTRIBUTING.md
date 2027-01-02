# Contributing

## What you need

| Tool | Needed for |
| --- | --- |
| JDK 17, 21 or 25 | Everything |
| Maven, from 3.9.0 on | Everything |
| `curl`, and a simple shell such as dash or the one of BusyBox | The tests of the documented CI jobs |
| Access to Maven Central or to a mirror of it | The first build |
| Python 3.11 or later, Git, and Docker or Podman | Only the [website](#the-website) |
| Linux with Bash, Python 3, Git, GnuPG, `gh`, `jq`, `zip` and `unzip` | Only the tests of the release |

You need no secret, no access to GitHub and no PIA installation.

## Check a change

```sh
mvn verify
```

This one command runs everything that a pull request has to pass, except a check of the workflow
files that needs GitHub, the [tests of the release](#test-the-release) and the check of the
[website](#the-website):

- the unit tests;
- the sample builds in `src/it/`, which run a real Maven with the plugin that was just built,
  against a mock of PIA;
- the rules for the code: no compiler warning, one format, no known kind of mistake, fixed versions
  of all plugins and libraries, only approved runtime dependencies.

If only the format is wrong, this command corrects it:

```sh
mvn spotless:apply
```

Behind a mirror or a proxy, let the sample builds use your own Maven settings too:

```sh
mvn verify -Dinvoker.mergeUserSettings=true
```

The log of a failed build names the test or the rule. These files say more:

| Files | Content |
| --- | --- |
| `target/surefire-reports/` | The reports of the unit tests |
| `target/invoker-reports/` | The reports of the sample builds |
| `target/it/<sample>/build.log` | The complete log of a sample build |

To run only some of the sample builds, name their folders. Always add `setup-*`, because these two
folders prepare files that other samples need:

```sh
mvn verify -DskipTests -Dinvoker.test='setup-*,edge-*'
```

In the checks of a pull request, two jobs share the sample builds. If the name of a new folder
begins in another way than those of the existing ones, add it to one of the two lists in
[ci.yml](.github/workflows/ci.yml). A test fails as long as it belongs to none.

### Test the release

The scripts in `.github/release/` publish a version. If you change one of them, `release.yml` or the
part of `pom.xml` that belongs to the release, run their tests too:

```sh
bash .github/release/tests/run.sh
```

They run the steps of the workflow with a throwaway key against a server on your computer. They
publish nothing, and use neither your keys nor your login at GitHub.

### The website

The documentation is also a website. It shows `docs/`, this page, the changelog, the security policy
and parts of the README. Its programs are in `website/`. A change of Java code needs none of them.

This command shows the files of your working tree on
`http://127.0.0.1:8000/pia-maven-plugin/`:

```sh
python3 website/website.py serve --release none
```

It needs Docker or Podman, because the tool that builds the pages runs in a container without a
network. The first start downloads the tool. After a change, start the command again.

To add a document:

1. Create it in `docs/`, with one title in the first line.
2. Add it to an area in [menu.json](website/menu.json). `title` gives it a shorter name in the menu.
3. Link to other documents by their file names, as on GitHub. The website changes these links to the
   addresses of its pages. A link that leads nowhere fails.

Before a pull request, check the website as if your last commit were a release. These two commands
see only what you have committed:

```sh
python3 website/website.py build --rehearse-release
python3 website/website.py check target/website/files
```

If you change a program in `website/`, run its tests too. If you change the look of the pages, the
second command opens every page in an installed Chromium or Chrome and looks for barriers:

```sh
python3 -m unittest discover --start-directory website/tests
python3 website/website.py accessibility
```

`check` accepts only files, elements and scripts that it knows. If it finds another one, it writes
the list that would allow it to `target/website/known-files.json`. Find out where the new entry
comes from before you copy it to [known-files.json](website/known-files.json).

## The checks of a pull request

| Check | What it does |
| --- | --- |
| `Java …, Maven …, part …` | `mvn verify` with this pair of versions. Two jobs share the work |
| `Workflow files` | Checks the workflows, the settings of Dependabot and the POM |
| `Test of the release, …` | Runs the tests of the release. Two jobs share them |
| `Website` | Tests the programs of the website, builds it twice and checks it. It publishes nothing |
| `All checks passed` | Succeeds only if every other check has succeeded |

GitHub keeps the reports and the logs of the sample builds for 30 days. You find them on the page of
the run, under "Artifacts".

## What belongs to a change

- The tests and the documentation come in the same pull request as the behavior.
- An entry in [CHANGELOG.md](CHANGELOG.md), if users notice the change.
- A change of a goal, an option, a default or an environment variable also changes
  `src/test/resources/public-api.txt`, so that the reviewers see it.
- The change follows the [constitution](.specify/memory/constitution.md) of the project and the
  specifications in `specs/`.

If you have found a weakness, do not open a pull request or an issue. [SECURITY.md](SECURITY.md)
says how to report it.
