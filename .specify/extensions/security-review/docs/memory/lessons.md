# Lessons from the Security Reviews

Each lesson was confirmed by a trial, in the source code or in the documentation, as its last line
says. "Tested" means real builds and tools on one computer with invented tokens. The reasons are in
`specs/003-publish-sbom/research.md` and in the reports that the [index](INDEX.md) lists.

## Fixed coordinates do not decide which plugin runs

Maven also asks the repositories that a POM or a parent POM names, and asks them before Maven
Central. One of them can supply another plugin under the same coordinates, and this plugin can read
the identity token. A new local repository does not help. Settings that only name Maven Central
first do not help when Maven Central does not answer.

**Rule**: a job that can obtain an identity token gives Maven a settings file from the reviewed
commit, in place of the settings of the user and of the installation. The file has a mirror for `*`.
Maven's group filter limits a further repository, for example for a parent POM, to the groups that
the job needs. A version of the plugin on GitHub Packages is also compared with a complete list of
checksums in the checkout. Maven says nothing if the file of a filter is missing, so the job checks
that it exists. `<activeProfiles>` names the profile with these options, because Maven otherwise
ignores them without a warning.

**Evidence**: tested with Maven 3.9.0, 3.9.16 and 3.10.3 (SEC-001, SEC-007).

## Files of a build job can take effect outside of their folder

Maven takes the first `.mvn` folder that it finds in the folder in which it is started or above it.
If the checkout lies below the files of the build job, this can be theirs, with an extension or a
Java agent. On Jenkins, `unstash` on an agent writes through links in the stash, also into the
checkout or the home folder.

**Rule**: the checkout and the files of the build job lie next to each other, and only the SBOMs are
copied. The job starts Maven in the folder with the POM, and this folder has a `.mvn` folder of its
own. On Jenkins, an option of the agent refuses links in a stash.

**Evidence**: tested with real builds (SEC-002). For Jenkins, tested with its program files, not on
a running instance.

## A build job on GitLab CI can set variables in later jobs

A running job can upload a report of the type `dotenv` with its job token (`CI_JOB_TOKEN`), also if
its configuration declares none. Every later job that takes the files of this job gets the
variables, and they win over those in `.gitlab-ci.yml`. Code of the build could set `MAVEN_ARGS` in
the job that can obtain the identity token. With the same job token, it can also start another
pipeline.

**Rule**: the job that can obtain an identity token names the build job with `artifacts: false`,
fetches the archive itself, and does not run in a pipeline that a job token has started.

**Evidence**: read in the source code of GitLab (commit `a62b0fe`), not tried on a real server
(SEC-004).

## An element in a POM beats the command line

If a POM sets an option of a plugin as an element, Maven ignores the same option on the command
line. In a trial, the address in the entry of the release plugin sent the token of Maven Central to
another server. A property of the POM counts if the command line does not name the option.

**Rule**: the entries of `maven-gpg-plugin` and `central-publishing-maven-plugin` contain only a
version. That of `build-helper-maven-plugin` also contains the executions that
`specs/003-publish-sbom/contracts/ci-and-release.md` allows, and nothing else. On the command line,
the workflow names the options that decide about the key, the account and the publication. The job
`verify` checks the POM before a job with a secret starts.

**Evidence**: tested with the real release plugins and local servers (SEC-005).

## Compiling the tests runs code of their libraries

The Java compiler can run code of a library that lies on the class path, even with `-proc:none`. A
library of the tests can therefore change the classes of the plugin before Maven packs them. A
second build with `-DskipTests` still compiles the tests, makes the same change and shows no
difference.

**Rule**: the second build of a release does not compile the tests (`-Dmaven.test.skip=true`).

**Evidence**: tested with Java 17, 21 and 25 (SEC-019).

## The exit code of GnuPG does not show a revoked key

`gpg --verify` and `gpgv` end with the exit code 0 for a signature whose key has been revoked.

**Rule**: a check of a signature reads the status lines (`--status-fd`) and refuses a key that is
revoked, expired or unknown.

**Evidence**: tested with a throwaway key (SEC-012).

## Another plugin can replace the POM during the build

The Flatten Maven Plugin replaces the original model of a project and the path of its POM. The Maven
Bundle Plugin can move the folder of a project. Code that relies on them no longer recognizes the
project's own POM. A property in an active profile of `settings.xml` replaces the one of a POM too,
and Maven still names the line of the POM.

**Rule**: the place of the `artifactId` in the effective model is the project's own POM. The path
and the folder of the project come from the same place. Before the plugin trusts the place of a
property, it looks in the active profiles of `settings.xml`.

**Evidence**: tested with the two real plugins (SEC-011).

## Some protections need a test that fails without them

With the mock, the plugin refuses a wrong certificate and reports a cut connection correctly, even
if the check of the host name, its own TLS context, or the body that can be handed out only once is
missing.

**Rule**: each of these protections has a test of its own that switches the default behavior of the
JDK to the unsafe one. Two of them need a Java process that has the property from the start.

**Evidence**: tested (SEC-016).

## A list of checksums does not help if the replaced file writes it

Maven can write a list of checksums itself. It does so at the end of the build, after the goal of a
downloaded plugin has run, and it writes down a replaced file like a genuine one. An option such as
`-Dpia.skip=true` does not help, because it is code of the genuine plugin.

**Rule**: the lines of the plugin come from the file that is attached to its immutable release, and
they are in the list before the plugin runs for the first time. The command names the same version.
Maven gives no warning if it ignores the list, so a line with a wrong checksum for another plugin
first has to stop Maven. A second call with the same local repository then adds the other lines.

**Evidence**: tested with Maven 3.8.9, 3.9.0, 3.9.16 and 3.10.3 (SEC-024).

## A new container can contain a folder of the build

A folder of the host that is mounted into a new container still contains the files of earlier jobs.
Maven 3.10 loads `~/.m2/extensions.xml`, and the start script of every version runs `~/.mavenrc`.
The file of a job on GitLab CI does not show the volumes of its runner.

**Rule**: no build has access to the home folder of a job that can obtain an identity token. The
page for each platform says which setting decides about this.

**Evidence**: tested with Maven 3.9.0, 3.9.16 and 3.10.3, not on a real runner (SEC-025).

## GitHub names the pull request that has introduced a commit

For a commit, GitHub names the pull request that has introduced it, not the one that has brought it
to `main`. The result of a pull request into another branch therefore counts as merged and approved,
also after this branch has come to `main`.

**Rule**: a check of a commit asks for a pull request that was merged into `main` of this
repository, alone or as a part of a stack, and for the checks of the run that the push to `main` has
started.

**Evidence**: public data of another repository, and a script with prepared answers (SEC-027).

## A job that was skipped or cancelled has not failed

By default, GitHub skips every job after a skipped one. The usual conditions against this, such as
`!failure()` or `always()`, also start a job after one that was cancelled or has not run.

**Rule**: each job of a release, and `All checks passed`, names the result `success` of every job
that it needs. No other result counts.

**Evidence**: the documentation of GitHub, and a small program with its rules (SEC-028, SEC-035).

## A value inside the execution of a parent POM wins

Maven prefers a value that a parent POM sets inside an `<execution>` to one that the project sets at
the level of the plugin or as a property. A project's own `<enabled>false</enabled>` then has no
effect.

**Rule**: the plugin takes the project's own value from the model of Maven. An own value that
prevents a publication always counts.

**Evidence**: tested with Maven 3.9.0, 3.9.16 and 3.10.3 (SEC-033).

## Maven prints the text of a cause

Maven prints the message of the exception that is attached to the one of a plugin, also without `-e`
and `-X`. The HTTP client of the JDK repeats parts of a wrong answer in its messages, and such an
answer can contain the token.

**Rule**: a failure of the plugin contains only a text of the plugin, never another exception. A
test gives an answer that is not correct HTTP.

**Evidence**: tested with Java 17, 21 and 25 and with Maven 3.9.0, 3.9.16 and 3.10.3 (SEC-031).

## A review of merged changes needs two commits

Without an argument, the command for the review of a branch compares the current commit with `main`.
For changes that are already on `main`, this comparison is empty, and the report has no findings.

**Rule**: such a review gets `main` and the last commit before the changes, and its report names
both.

**Evidence**: tested with Git 2.43.0 (SEC-042).

## A job of its own does not isolate a tool

On a runner of GitHub, every step can use `sudo` and read tokens from the memory of the runner. One
of them manages the artifacts of the whole run and stays valid after the job. A container without a
network closes this way, but not its output: the upload follows a link that the tool leaves there.

**Rule**: install the packages of a tool first, without running their code. Then run the tool in a
container without a network, rights or variables. Refuse links in its output before anything reads
or uploads it.

**Evidence**: the container and the links were tested with Docker and Python 3.14. The tokens and
the upload come from a public analysis and from source code, not from a trial on GitHub (SEC-001 of
2027-01-01).

## A style sheet can show another command

A style sheet can hide the text of a code block and show another one in its place. The text in the
page stays correct, and so does every comparison of it.

**Rule**: a check of a page also compares its style sheets, fonts, pictures and scripts, by their
checksums.

**Evidence**: tested with Chromium 161 (SEC-002 of 2027-01-01).

## A browser and a parser read a page differently

The HTML parser of Python saw no script inside `<svg><style>`, and the browser ran it. `'self'` in a
Content Security Policy also allows the scripts of other projects on the same host.

**Rule**: allow only known elements and attributes, never a list of forbidden ones. Compare the
start of a page, with its policy, as bytes before a parser reads it. The policy names the folder of
the site.

**Evidence**: tested with Chromium 161 and Python 3.12 (SEC-003 of 2027-01-01).

## Known elements can still hide something from the parser

A list of allowed elements is not enough. The parser of Python takes the content of every `<title>`
as text, but inside of `<svg>` a browser reads elements there. In Python, `\s` also finds a vertical
tab. For HTML it is no space, so a browser ends the head there and ignores a policy that follows. A
browser also ignores an end tag without a beginning, and takes `\` in an address for `/`.

**Rule**: a check of a page refuses what a browser could read in another place or way: a `<title>`
outside of the head, an end tag that does not fit, and every space that HTML does not know. It
compares all code that a reader sees, and not only the code in the expected place. A test tries the
whole kind of an attack, and a browser shows its effect.

**Evidence**: tested with Chromium 159 and Python 3.12 and 3.13 (SEC-014 to SEC-016 of 2027-01-02).
Chromium and the check agree where 29 unusual addresses lead, or the check is stricter.
