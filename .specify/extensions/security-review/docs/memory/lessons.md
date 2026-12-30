# Lessons from the Security Reviews

Each lesson was confirmed by a trial or in the source code, as its last line says. "Tested" means
real builds on one computer with invented tokens. The reasons are in
`specs/003-publish-sbom/research.md`.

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
