---
description: "Task list for the feature Publish SBOMs to PIA"
---

# Tasks: Publish SBOMs to PIA

**Input**: Design documents from `/specs/003-publish-sbom/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/](contracts/), [quickstart.md](quickstart.md)

**Specifications**: The plan implements three of them. [001](../001-secure-token-handling/spec.md)
protects the identity token, [002](../002-ci-pipeline-dependabot/spec.md) defines the checks of
every change, and this one, 003, publishes the SBOMs. The numbers of requirements, stories and
scenarios without a prefix belong to 003.

**Tests**: The plan asks for tests that are written first. Each of the 66 failure cases of the red
teams and of the 46 cases of the security review has a task of its own. It names the case and stands
before the code that makes the test pass. The [index](#index-of-the-failure-cases) lists all of
them.

**Organization**: One phase for each user story of 003. Stories 1 to 4 all have the priority P1.
Story 3 comes first among them, so that the plugin can never publish by accident, not even during
its development. The stories of 001 and 002 have no phase of their own: Phase 2 contains 002 and the
shared parts of 001. The rest of 001 is in the phases of the stories that need it, above all in
Phase 5.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: The task can run at the same time as the tasks with this mark directly before and after
  it, below the same heading. They touch different files, and none of them needs another one. A task
  without the mark waits for all tasks before it below the same heading. What a whole section, phase
  or story needs is in [Dependencies](#dependencies--execution-order).
- **[US1]** to **[US8]**: The user story of 003 to which the task belongs. Phases 1, 2 and 11 have
  no such label. If a task completes a story in the phase of another one, it keeps the label of its
  own story.
- **A case number** at the beginning, such as FC-10, 001-FC-03 or SEC-015a: The task is the test of
  this case. The exact situation and the expected result are in the tables of plan.md, "Failure
  Cases (tests requested)". The task says where and how the case is tested.
- **By hand**: A person does this task on GitHub, GitLab, Jenkins or Maven Central, or makes a
  decision. The text says who does it. An assistant never does it, even if a login on the computer
  gives it the rights. It leaves the task open and says who has to do it.

## Path Conventions

- All paths start in the folder of the repository. The complete structure is in plan.md, "Project
  Structure".
- `maven-goal.md`, `messages.md`, `identity-token.md`, `pia-sbom-upload.md`, `publication-job.md`
  and `ci-and-release.md` are the files in [contracts/](contracts/). R1 to R32 are the decisions in
  research.md.
- data-model.md is the only source for the rules of a field. A task cites the fields that it
  implements, such as `Selected SBOM.file`, and does not repeat their rules.
- **Sample build**: A small Maven project in `src/it/<name>/` with its POM, its `invoker.properties`
  and two hooks of one line each. The hooks call one class in
  `src/test/java/org/eclipse/csi/pia/samples/`. It has the name of the folder in camel case, such as
  `Fc10UndefinedSkip` for `fc-10-undefined-skip`, and `Spec001Fc07DedicatedPom` for
  `001-fc-07-dedicated-pom`. A task that creates a sample build creates all of these files, and no
  other sample uses them. A sample can contain several builds. Each one runs with `-X` unless its
  task says something else, and all its output is searched for tokens, with the one exception of
  T009 (R25).
- **Case of a release script**: One file in `.github/release/tests/cases/`. The script
  `.github/release/tests/run.sh` starts all of them.

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: One Maven module with its quality rules, and the goal `publish-sbom` as a shell that
publishes nothing.

- [X] T001 Add the unchanged text of the EPL-2.0 as `LICENSE`, and `.gitignore` with `target/`
- [X] T002 Create `pom.xml`: the coordinates `org.eclipse.csi:pia-maven-plugin:1.0.0-SNAPSHOT` with the packaging `maven-plugin`, the project information that Maven Central asks for, the dependencies of plan.md, "Technical Context", the sources JAR and the Javadoc JAR, the text of `LICENSE` in the plugin JAR and in the sources JAR, and `project.build.outputTimestamp`. From the beginning, it contains only what ci-and-release.md, "What `verify` requires", allows: no parent, module, profile or repository, and no property with another name than the listed ones. The property `version.maven` sets the version of the two Maven libraries and, in the element `<prerequisites>`, the oldest Maven that can run the plugin (R27)
- [X] T003 Add the quality rules of R28 to `pom.xml`, with the versions of plan.md, "Quality rules and tools": no compiler warning, one format, SpotBugs, and the Enforcer rules for fixed versions and for `tools.jackson.core:jackson-core` as the only runtime dependency. All of them run in `mvn verify`
- [X] T004 [P] Write `src/test/java/org/eclipse/csi/pia/project/DescriptorTest.java` with the approved interface in `src/test/resources/public-api.txt`, as in maven-goal.md: the goals `publish-sbom` and `help`, and for the first one its default phase, its 14 options, their `-D` names and their defaults. A section of its own names the environment variables. The test compares everything else in this file with the plugin descriptor, which does not contain the variables, and fails if a goal or an option has no description (002, FR-003)
- [X] T005 [P] Write `src/test/java/org/eclipse/csi/pia/project/PackageRulesTest.java`: it reads the class files in `target/classes` with `jdeps -verbose:class` and fails if a package uses another one that the table "Units" of plan.md does not allow, or if a class outside of `transport` uses `java.net.http.HttpClient`, `javax.net` or a class of `java.net` or `java.nio.channels` that opens a connection, such as `URL`, `URLConnection`, `Socket` or `SocketChannel` (R12). It also has to find a forbidden use of each kind in a class that the test compiles itself
- [X] T006 Create the goal in `src/main/java/org/eclipse/csi/pia/maven/PublishSbomMojo.java`, for parallel builds, with the default phase `deploy` and the 14 described options of maven-goal.md. The on/off options and the time limits are declared as text, and `sboms` as raw configuration (R5). The goal only logs that it publishes nothing yet. Let `maven-plugin-plugin` in `pom.xml` generate the goal `help` in the package `org.eclipse.csi.pia.maven`

**Checkpoint**: `mvn verify` succeeds and builds the three JARs. The descriptor is the approved one.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: What every story needs: a mock and real Maven builds for the tests, the checks of every
change (002, Stories 1 to 3), and the shared parts that read SBOMs, protect the token and talk to a
server (001).

**CRITICAL**: No user story can begin before this phase is complete. Only Story 8 needs less of it,
see [Dependencies](#dependencies--execution-order).

### Mock PIA and sample builds (002, FR-004)

- [X] T007 [P] Write `src/test/java/org/eclipse/csi/pia/mock/MockPiaTest.java`. It covers the tables "Request" and "Answers" of pia-sbom-upload.md, the order of the checks and every way to replace an answer in its section "Mock PIA of the tests", the count of an upload when its header arrives, a part of the address for each sample, and the token service of identity-token.md, "Requesting a token"
- [X] T008 [P] Write `src/test/java/org/eclipse/csi/pia/mock/MockProxyTest.java` for the two other ports of pia-sbom-upload.md, "Mock PIA of the tests": HTTPS with a certificate for `pia.example.org` and the hosts below it, and a proxy with its 407, its other refusals, its delay, its tunnels and its record of every request
- [X] T009 [P] Write `src/test/java/org/eclipse/csi/pia/samples/TokenSearchTest.java`. The search has to find every token, the credential of a token request and the password of a proxy, also as a piece of 16 characters, in Base64, inside an archive and in the name of a file (R25). For the password, Base64 means the form of the header `Proxy-Authorization`, together with the user. Only the settings file that gives the password to Maven is left out. In the output of a build, it passes over only the exception that research.md, "Points where a specification is not exact", names for 001, FR-007: the lines in which Maven itself prints a token from the configuration. It finds the same token in every other line, so it also notices if one of the two log levels of T014 is missing
- [X] T010 [P] Write `src/test/java/org/eclipse/csi/pia/project/SampleFoldersTest.java`. It fails if a folder of `src/it/` lacks one of its hooks, has a gap in the numbers of its builds or a build without a check, or if a sample names the version of a plugin or a library itself instead of `@version.x@` (R25; 002, FR-014)
- [X] T011 Write the mock in `src/test/java/org/eclipse/csi/pia/mock/MockPia.java` with the HTTP server of the JDK, only on `127.0.0.1`, together with the port that only counts connections in `src/test/java/org/eclipse/csi/pia/mock/ConnectionCounter.java` and the throwaway tokens in `src/test/java/org/eclipse/csi/pia/mock/Tokens.java`. Its `main` method offers the addresses of quickstart.md, section 4
- [X] T012 Write `src/test/java/org/eclipse/csi/pia/samples/TokenSearch.java`, which searches the output, the reports and the files of a sample build
- [X] T013 Write `src/test/java/org/eclipse/csi/pia/mock/Tls.java`, which creates the certificates with `keytool` of the JDK, and `src/test/java/org/eclipse/csi/pia/mock/MockProxy.java`. Let `src/test/java/org/eclipse/csi/pia/mock/MockPia.java` start both ports
- [X] T014 Add the sample builds to `mvn verify` as R25 describes, in `pom.xml`, `src/it/invoker.properties` and `src/it/settings.xml`: `maven-invoker-plugin` with `failIfNoProjects` and `streamLogsOnFailures`, the plugin that was just built, an own local repository in `target/` that is chained to that of the contributor, `-X` for every build, and ports that `build-helper-maven-plugin` reserves before. Several samples run at the same time, because each check of a pull request is stopped after 15 minutes (002, SC-002). The element `<properties>` of `maven-invoker-plugin` gives every sample four properties that protect the contributor. `altReleaseDeploymentRepository` and `altSnapshotDeploymentRepository` name a folder in the `target/` of the sample, such as `samples::file:target/deployed`, because a profile in the contributor's own settings can otherwise send the artifacts of the samples to another repository (`-Dinvoker.mergeUserSettings=true`). The log levels `org.slf4j.simpleLogger.log.org.apache.maven.shared.filtering` and `org.slf4j.simpleLogger.log.org.apache.felix` are `info`, because the Maven Resources Plugin and the Maven Bundle Plugin otherwise print every environment variable of the contributor with `-X`. In the same `pom.xml`, Surefire gives its process the two JDK properties of R25 through `argLine`, and `pluginManagement` declares the plugins that only the samples use, with the versions of plan.md, "Quality rules and tools", because Dependabot does not read the samples (ci-and-release.md, "Updates"; 002, FR-014)
- [X] T015 Write `src/test/java/org/eclipse/csi/pia/samples/Sample.java`, the base of every hook class. It starts the mock once for all samples, prepares files and answers, and gives a check the output of each build and the requests that the mock has recorded. It always calls the search of T012
- [X] T016 Create the first sample build `src/it/edge-help/`: the goal `help` of the plugin that was just built names the goal `publish-sbom` and describes all its options (002, FR-003 and FR-004)

### Checks of every change (002)

- [X] T017 [P] Write `src/test/java/org/eclipse/csi/pia/project/SupportedVersionsTest.java`: the versions of Java and Maven are the same in `.github/workflows/ci.yml`, `pom.xml` and `README.md`, and the names of the checks fit them (002, FR-005 and SC-003). The element `<prerequisites>` in `pom.xml` names the oldest of these versions of Maven (R27)
- [X] T018 [P] SEC-009a in `src/test/java/org/eclipse/csi/pia/project/WorkflowRulesTest.java`: the rule for `.github/workflows/dependency-graph.yml` accepts the workflow that ci-and-release.md, "The list of dependencies", describes. It refuses every copy with another trigger, right, secret, job, condition or variable, or with an input for the action. The test brings its own copy of the right workflow, and it also checks the real file as soon as this file exists. The file follows only in T021, when every pull request already has to pass the checks
- [X] T019 Add the other rules to `src/test/java/org/eclipse/csi/pia/project/WorkflowRulesTest.java`, each with a file that breaks it: those of ci-and-release.md, "Rules for every workflow", for all files in `.github/workflows/` (002, FR-010 to FR-013 and Story 2, scenario 4), the one of its section "The checks" for the job `All checks passed` in `.github/workflows/ci.yml`, which always runs, names every other job of this file in `needs` and accepts only the result `success` of each one (002, FR-006), and those of its section "Updates" for `.github/dependabot.yml`, among them that a rule in `ignore` always has `update-types`, except one that leaves out an exact version as the table there describes (002, FR-014 to FR-016 and FR-019). The rules for the folder `docs/examples/` and for the second group follow in T185
- [X] T020 [P] Write `.github/workflows/ci.yml` as in ci-and-release.md, "The checks": the three pairs of Java and Maven with the SHA-512 of each Maven, the job `Workflow files` with a fixed version of `zizmor` and with `WorkflowRulesTest`, the job `All checks passed`, the time limits, and reports that stay for 30 days (002, FR-001 to FR-009, SC-005 and Story 1, scenarios 1 to 6)
- [X] T022 [P] Write `.github/dependabot.yml` as in ci-and-release.md, "Updates", for Maven and for the workflows (002, FR-014 to FR-019, SC-006, SC-007 and Story 3, scenarios 1 to 3 and 7). The folder `docs/examples/` follows in T185
- [X] T023 [P] Write `README.md` with the purpose of the plugin and the supported versions of Java and Maven, `CONTRIBUTING.md` with the one command `mvn verify`, the tools that it needs (quickstart.md, "Prerequisites") and `-Dinvoker.mergeUserSettings=true` for a contributor behind a mirror (002, FR-008), `SECURITY.md` with the private way to report a weakness, who answers a report (the maintainers) and the versions that get a correction, and `CHANGELOG.md`
- [X] T024 [P] Write `docs/maintaining.md` with the complete table of ci-and-release.md, "Updates", the list "Security review of a change" of plan.md, and the list of ci-and-release.md, "Settings of the repository" (002, FR-006 and FR-020)
- [ ] T025 By hand: An administrator of the repository makes the settings that `docs/maintaining.md` lists (002, FR-006, FR-017 and FR-018). The same person begins `docs/release.md` with the last commit of `main` before the rules were active, because the setting `HISTORY_BEGINS` of `release.yml` needs it. Another maintainer reads the files of `main` at this commit, because nobody had to approve them before (plan.md, "Complexity Tracking", entry 7), and adds a date and a name to this entry
- [ ] T021 Write `.github/workflows/dependency-graph.yml` as in ci-and-release.md, "The list of dependencies", with one job, two steps and the only right `contents: write` (002, FR-017). It comes after T025, because this right is accepted only together with the active rule for `main` (R27)
- [ ] T026 By hand: A maintainer makes the checks that name Story 1 or Story 2 of 002 in the last table of ci-and-release.md, "Tests", as soon as the workflows are on `main`, and writes the results with a date and a name into `docs/release.md` (002, SC-001, SC-004, SC-005, and Story 2, scenarios 1 to 3). The checks that name Story 3 wait for Dependabot and follow in T375

### Text and JSON (`text`, `json`)

- [X] T027 [P] Write `src/test/java/org/eclipse/csi/pia/text/TextTest.java` for rule 4 of messages.md, "Rules for every message", with every kind of character that it names, the cut texts, and changed copies of a token (R18; FR-029), and for the rule "printable" of pia-sbom-upload.md, "Request" (FR-016)
- [X] T028 [P] Write `src/test/java/org/eclipse/csi/pia/json/JsonTest.java`: UTF-8 with and without a byte order mark, other encodings, 1000 and 1001 levels, a second value behind the first one, repeated members, very long texts, and a problem that names only the line and the column, never the content (R6, R7)
- [X] T029 Write `src/main/java/org/eclipse/csi/pia/text/Text.java`, which cleans, cuts and quotes text from outside, leaves out a text that contains a piece of the token, and says whether a name is printable
- [X] T030 Write `src/main/java/org/eclipse/csi/pia/json/Json.java` and `src/main/java/org/eclipse/csi/pia/json/JsonProblem.java`, the only classes that use Jackson. They catch every `JacksonException` and pass on only the line and the column

### HTTPS calls (`transport`)

- [X] T031 [P] SEC-016a in `src/test/java/org/eclipse/csi/pia/transport/HostNameCheckTest.java`: first, a client with default settings has to reach the wrong server, and the transport of the plugin has to reach the right one, `pia.example.org`, through the proxy of T013 and with the same certificate, so that only the name can be the reason for a refusal. Then the transport of the plugin has to refuse the connection to the wrong server. The test therefore names its authority in two places, in a replaced default TLS context and in `javax.net.ssl.trustStore`, and restores both at the end (R15, R25)
- [X] T032 [P] SEC-016b in `src/test/java/org/eclipse/csi/pia/transport/TlsContextTest.java`: the test replaces the default TLS context of the process and restores it at the end. The server has the right name, `pia.example.org`, and only its authority is unknown, because the check of the host name can also refuse a wrong name. First, a client with default settings has to reach this server. Then the transport of the plugin has to refuse the connection (R15, R25)
- [X] T033 [P] SEC-016c in `src/test/java/org/eclipse/csi/pia/transport/OnceBodyTest.java`: first, a client with default settings has to send the body twice. Then the transport of the plugin has to send it once. The same class covers the other rules of R13: the locked body, and a connection that is cut before, during or after the body (FR-023, SC-004)
- [X] T034 [P] Write `src/test/java/org/eclipse/csi/pia/transport/AddressTest.java`: HTTPS, plain HTTP only for a loopback address and only if it is allowed, a usable host name and port, and which hosts are loopback addresses (001, FR-014)
- [X] T035 [P] Write `src/test/java/org/eclipse/csi/pia/transport/TransportTest.java` for the settings of R12 and the limits of R14: HTTP/1.1, a new client for each call, no redirect (001, FR-015), at most 64 KiB of an answer, both time limits also for a slow server, at most 3 attempts with pauses of 3 and 10 seconds and only for the results that the caller allows, a given proxy without a login, and explicitly no proxy (FR-022, FR-023). An error that a body of the test throws in a thread of the HTTP client comes out of the transport as this error, and no other attempt follows. An exception there stays a call without a complete answer (R18)
- [X] T036 [P] Write `src/test/java/org/eclipse/csi/pia/transport/NetworkTraceTest.java` with the values of R17 that print a token and with those that stay allowed, as a system property and in the file `conf/net.properties` (001, FR-008)
- [X] T037 Write `src/main/java/org/eclipse/csi/pia/transport/Address.java` and `src/main/java/org/eclipse/csi/pia/transport/NetworkTrace.java`
- [X] T038 Write `src/main/java/org/eclipse/csi/pia/transport/OnceBody.java`, the body that is handed out only once and can be locked, and `src/main/java/org/eclipse/csi/pia/transport/LimitedBody.java`, which reads the beginning of an answer (R13)
- [X] T039 Write `src/main/java/org/eclipse/csi/pia/transport/Answer.java` (data-model.md: `Answer.bodyRequested`, `Answer.status`, `Answer.requestId`, `Answer.location`, `Answer.body`, `Answer.failure`). The field `proxyRefusal` follows in T213
- [X] T040 Write `src/main/java/org/eclipse/csi/pia/transport/ProxySetting.java` and `src/main/java/org/eclipse/csi/pia/transport/Transport.java` with the TLS context and the check of the host name of R15, the two time limits and the repeated attempts of R14. No code follows a redirect. If an exception of the HTTP client has an error as its cause, the transport throws this error and makes no other attempt (R18)

### SBOM files (`sbom`)

- [X] T041 Add the SBOMs for the tests to `src/test/resources/sbom/`: valid files in the versions 1.4, 1.5, 1.6 and 1.7 of CycloneDX, and a wrong file for each rule of R7. `src/test/java/org/eclipse/csi/pia/project/SampleSbomsTest.java` checks the valid ones with `cyclonedx-core-java`, which `pom.xml` gets as a test dependency (FR-031)
- [X] T042 Write `src/test/java/org/eclipse/csi/pia/sbom/CycloneDxReaderTest.java` for the five rules of R7: a folder, a named pipe, a link and a file that nobody may read, the encoding, the nesting, `bomFormat` and `specVersion`, any other version of CycloneDX, and repeated members. No problem quotes the content of the file (FR-011, FR-016)
- [X] T043 Write `src/main/java/org/eclipse/csi/pia/sbom/CheckedSbom.java` (data-model.md: `Selected SBOM.content`, `Selected SBOM.size`, `Selected SBOM.sha256`, `Selected SBOM.specVersion`, `Selected SBOM.statedName`, `Selected SBOM.statedVersion`) and `src/main/java/org/eclipse/csi/pia/sbom/SbomProblem.java`, which says in words of the plugin why a file is refused
- [X] T044 Write `src/main/java/org/eclipse/csi/pia/sbom/CycloneDxReader.java`. It reads a file once and makes all its checks on these bytes (R7, R8)

### Identity token (`identity`; 001, Stories 2 to 4)

- [X] T045 [P] Write `src/test/java/org/eclipse/csi/pia/identity/TokenCheckTest.java` for the seven rules of identity-token.md, "The check before the token is sent", with the kinds of values of R21. An unknown platform, another issuer and an expired token have to pass (001, FR-012, FR-013 and SC-002)
- [X] T046 [P] Write `src/test/java/org/eclipse/csi/pia/identity/TokenSourceTest.java` for every row of identity-token.md, "Which way is used" (001, FR-001 and FR-002), and for a token at any position of a value, "A token in the place of a name" (001, FR-006)
- [X] T047 [P] Write `src/test/java/org/eclipse/csi/pia/identity/VariableAndFileTokenTest.java`: white space at both ends, a variable or a file that is missing, empty or too long, a folder, a file that nobody may read, a new reading for each token, and a file that stays unchanged (001, FR-005 and FR-010)
- [X] T048 [P] Write `src/test/java/org/eclipse/csi/pia/identity/TokenRequestTest.java` for the table of the request, the three forms of the address in R20, and every row of "Repeated attempts" in identity-token.md (001, FR-003, FR-014 and FR-015)
- [X] T049 [P] Write `src/test/java/org/eclipse/csi/pia/identity/AudienceHostTest.java` for identity-token.md, "The warning about the audience" (001, FR-003)
- [X] T050 [P] Write `src/test/java/org/eclipse/csi/pia/identity/IdentityTokenTest.java`: the printed form is a fixed text, only the audiences can be shown, and the value is gone after the call (001, FR-007, FR-009 and FR-011)
- [X] T051 Write `src/main/java/org/eclipse/csi/pia/identity/IdentityToken.java` (data-model.md: `Identity token.value`, `Identity token.source`, `Identity token.audiences`), `src/main/java/org/eclipse/csi/pia/identity/TokenCheck.java`, the only class that can create such a token, and `src/main/java/org/eclipse/csi/pia/identity/TokenFailure.java`, which says which rule or step has failed
- [X] T052 Write `src/main/java/org/eclipse/csi/pia/identity/TokenSource.java` with the choice of the way and the ordered list of the request interfaces, `src/main/java/org/eclipse/csi/pia/identity/VariableToken.java` and `src/main/java/org/eclipse/csi/pia/identity/FileToken.java`
- [X] T053 Write `src/main/java/org/eclipse/csi/pia/identity/TokenRequest.java` for the interface that GitHub documents, with a link to this description in the code (R20). It uses the transport of T040
- [X] T054 Write `src/main/java/org/eclipse/csi/pia/identity/AudienceHost.java`, which finds the host in an audience and compares it with that of the address (R23)

### PIA services (`service`)

- [X] T055 [P] Write `src/test/java/org/eclipse/csi/pia/service/OutcomeTest.java` for every row of pia-sbom-upload.md, "How the plugin reads the answer" (FR-025), and for its rules about the explanation, the request ID, `polling_url`, which is never called (FR-026), and the answers after which the service behind PIA may have created the version, because the message of T216 needs this (FR-028). No result depends on the wording of a text (FR-029)
- [X] T056 [P] Write `src/test/java/org/eclipse/csi/pia/service/SbomUploadTest.java`: the exact path, header lines and set of fields of pia-sbom-upload.md, "Request", and a `bom` that decodes to the unchanged bytes (FR-020)
- [X] T057 [P] Write `src/test/java/org/eclipse/csi/pia/service/PiaClientTest.java`: the path of a service is added to the base address, and an address that already contains it is recognized (FR-007). Only a missing connection leads to another attempt, with the same token (FR-023). The client accepts only a token that has passed the check of T051
- [X] T058 [P] Write `src/test/java/org/eclipse/csi/pia/service/ReportUpload.java`, an invented second service in the test code, and `src/test/java/org/eclipse/csi/pia/service/SecondServiceTest.java`, which sends it with the same client. Neither `identity` nor `transport` knows it (plan.md, "Adding a PIA service")
- [X] T059 Write `src/main/java/org/eclipse/csi/pia/service/Outcome.java` (data-model.md: `Outcome.category`, `Outcome.result`, `Outcome.requestId`, `Outcome.followUpAddress`, `Outcome.explanation`, `Outcome.status`, `Outcome.location`, `Outcome.failure`, `Outcome.attempts`, `Outcome.proxy`). The field `proxyRefusal` follows in T214
- [X] T060 Write `src/main/java/org/eclipse/csi/pia/service/PiaService.java`, what a service has to say about its path, its body and its answer, and `src/main/java/org/eclipse/csi/pia/service/PiaClient.java`, which adds the address and the token and calls the transport. The package also offers the rules of T037 to `publish`, which may not use `transport` (plan.md, "Units")
- [X] T061 Write `src/main/java/org/eclipse/csi/pia/service/SbomUpload.java`, with links to `pia/main.py` and `pia/models.py` of PIA in the code. It encodes the SBOM piece by piece while it is sent (R8)
- [X] T062 Let `/speckit-security-review-branch` review the changes of Phases 1 and 2, correct what it finds, and keep the report in `.specify/extensions/security-review/docs/security-reviews/`

**Checkpoint**: `mvn verify` and all checks of a pull request pass. The shared parts work against
the mock. The plugin still publishes nothing.

---

## Phase 3: User Story 3 - Never publish by accident (Priority: P1)

**Goal**: The plugin knows the value and the place of each option, and it does something only where
somebody has enabled the publication or has called the goal. The skip option comes before everything
else. The plugin cannot send anything yet: a publication that would send an SBOM ends with a
failure.

**Independent Test**: Run the sample builds of this phase: ordinary builds, a build with the skip
option, builds with wrong options and a build with a failed test. The port that only counts
connections counts none. Each build in which the goal runs says in one line why nothing is
published, and each wrong option makes the build fail. Scenarios 7 and 8 follow in Phase 4, and the
dry run of scenario 9 in Phase 8, because they need the selection of an SBOM.

### Tests for User Story 3

- [X] T063 [P] [US3] Write `src/test/java/org/eclipse/csi/pia/maven/OptionsTest.java` with models of Maven: every origin of data-model.md, "Option value", the traps of R3 that concern the place of a value or an undefined property, also one behind another property, as in `https://null`, the rules of maven-goal.md, "Rules for all options", and one problem for a mistake that many modules inherit (FR-009, FR-016)
- [X] T064 [P] [US3] Write `src/test/java/org/eclipse/csi/pia/maven/EndOfBuildTest.java` for R1 and R2: eight executions at the same moment, two class loaders, a listener that another plugin puts in front, entries of another version in a form that nobody knows, and Maven's own listener, which gets every event. There is always exactly one publication or one failure (FR-015)
- [X] T065 [P] [US3] Write `src/test/java/org/eclipse/csi/pia/project/DocumentedOptionsTest.java`: `docs/options.md` contains every option, `-D` name and default of the plugin descriptor and every environment variable in `src/test/resources/public-api.txt` (R31; FR-033)
- [X] T066 [P] [US3] Create `src/it/s3-01-not-enabled/` for scenario 1: `mvn deploy` in a project that declares the plugin and in one that inherits it, without an execution and with one (FR-001, FR-005, SC-001)
- [X] T067 [P] [US3] Create `src/it/s3-02-local-builds/` for scenario 2: `mvn verify` and `mvn install` in a project that enables the publication (FR-003; 001, FR-004 and Story 1, scenario 5)
- [X] T068 [P] [US3] Create `src/it/s3-03-skip/` for scenario 3: the skip option in the POM, in a parent POM and on the command line. A wrong address, a wrong value of another option and a file that is no SBOM stay unnoticed (FR-004)
- [X] T069 [P] [US3] Create `src/it/s3-04-not-configured/` for scenario 4: a direct call in a project whose POMs do not name the plugin (FR-002)
- [X] T070 [P] [US3] Create `src/it/s3-05-failed-test/` for scenario 5: a failed test in a single project, and in a module with `--fail-at-end` and with `--fail-never` (FR-017)
- [X] T071 [P] [US3] Create `src/it/s3-06-wrong-values/` for scenario 6: a wrong value and an undefined property for each on/off option of maven-goal.md. All problems of a build appear in one message (FR-009, FR-016)
- [X] T072 [P] [US3] Create `src/it/s3-09-command-line-wins/` for scenario 9: the POM sets the skip option to `false`, and `-Dpia.skip=true` stands in the command, in `MAVEN_ARGS`, in `MAVEN_OPTS` and in `.mvn/maven.config` (FR-004). The dry run follows in T272
- [X] T073 [P] [US3] Create `src/it/edge-unknown-names/`: everything that data-model.md, "Option value", refuses as an unknown, repeated or misplaced name, also in a project that is not enabled next to one that is, and `pia.enabled` or `pia.endpoint` on the command line (R5)
- [X] T074 [P] [US3] Create `src/it/edge-option-rules/` for the parts of maven-goal.md, "Rules for all options", that no other sample shows: an empty element with and without an inherited value, an incomplete value in a build that would do nothing anyway, an element and a property of a POM next to the command line, `<skip>true</skip>` and `<enabled>false</enabled>` at the level of the plugin in a project whose parent POM sets the opposite inside an `<execution>`, and a mistake in a project that is not enabled (rules 2 to 5 and 8)
- [X] T075 [P] [US3] FC-10 in `src/it/fc-10-undefined-skip/`
- [X] T076 [P] [US3] FC-11 in `src/it/fc-11-snapshots/`. The message also names the option `skipSnapshots`
- [X] T077 [P] [US3] FC-12 in `src/it/fc-12-dry-run-yes/`, with one build for `yes` and one for `1`, in an environment that offers a token request
- [X] T078 [P] [US3] FC-13 in `src/it/fc-13-unreadable-skip/`. The proof that the three SBOMs arrive without the mistake follows in T246
- [X] T079 [P] [US3] FC-31 in `src/it/fc-31-skip-wins/`. The proof that the three SBOMs arrive without the option follows in T247
- [X] T080 [P] [US3] SEC-015a in `src/test/java/org/eclipse/csi/pia/maven/UnforeseenErrorTest.java`: in the goal, with a project that throws the error, and at the end of the build, with a console that throws it. Each error has an invented token in its text. One of them is a lack of memory, which the test catches itself (R18, R25). A sample build follows in T116

### Implementation for User Story 3

- [X] T081 [P] [US3] Write `src/main/java/org/eclipse/csi/pia/publish/OptionValue.java` (data-model.md: `Option value.name`, `Option value.value`, `Option value.origin`, `Option value.place`)
- [X] T082 [P] [US3] Write `src/main/java/org/eclipse/csi/pia/publish/Problem.java` (data-model.md: `Problem.subject`, `Problem.place`, `Problem.what`, `Problem.correction`)
- [X] T083 [US3] Write `src/main/java/org/eclipse/csi/pia/publish/SbomEntry.java` (data-model.md: `SBOM entry.file`, `SBOM entry.productName`, `SBOM entry.productVersion`, `SBOM entry.latest`, `SBOM entry.place`) and `src/main/java/org/eclipse/csi/pia/publish/ConnectionSettings.java` with the option values of the connection. The rules for these values follow in T122
- [X] T084 [US3] Write `src/main/java/org/eclipse/csi/pia/publish/ProjectSettings.java` (data-model.md: `Project settings.project`, `Project settings.folder`, `Project settings.buildFolder`, `Project settings.position`, `Project settings.directCall`, `Project settings.enabled`, `Project settings.skip`, `Project settings.skipSnapshots`, `Project settings.dryRun`, `Project settings.latest`, `Project settings.productName`, `Project settings.productVersion`, `Project settings.entries`, `Project settings.connection`, `Project settings.pluginVersion`) with the rules that say which project takes part. If the goal runs several times in one project, `skip`, `skipSnapshots` and `dryRun` are put together as data-model.md says. The entries of these executions follow in T123
- [X] T085 [US3] Write `src/main/java/org/eclipse/csi/pia/maven/Options.java`, which reads every option with its place from Maven's model, its session and the plugin descriptor (R3, R5; data-model.md: `Option value.origin`, `Option value.place`). It looks at `skip` first, refuses incomplete values, wrong on/off values and unknown names. It knows only the options in the descriptor and, inside `<sboms>`, only `<sbom>` and its four elements
- [X] T086 [US3] Write `src/main/java/org/eclipse/csi/pia/publish/Console.java`, the interface through which the plugin writes, `src/main/java/org/eclipse/csi/pia/publish/PublicationFailure.java`, which takes only a text of the plugin and never another exception (messages.md, "Rules for every message", rule 3), and `src/main/java/org/eclipse/csi/pia/publish/Publication.java` with the states `COLLECTING`, `NOTHING_TO_DO`, `REFUSED`, `BUILD_FAILED` and `CHECKING` of data-model.md, "Publication". Until T126, a publication without a problem ends with a failure that says that this version cannot send an SBOM
- [X] T087 [US3] Write `src/main/java/org/eclipse/csi/pia/maven/EndOfBuild.java`: the listener of R2 collects the entries in Maven's build order, compares the versions first if at least one execution takes part, starts the publication only if every project has succeeded, and adds a failure to the result of the session. It catches every error that nobody has foreseen, and always calls Maven's own listener (R1, R18)
- [X] T088 [US3] Let `src/main/java/org/eclipse/csi/pia/maven/PublishSbomMojo.java` write its entry into the plugin context of the project, only with types of the JDK and of Maven, and log the line of messages.md, "One line for each execution of the goal" (FR-005). The line for a project without a selection of its own follows in T261. The goal catches every error that nobody has foreseen
- [X] T089 [P] [US3] Write `docs/options.md`: every option and environment variable with its default and an example, the rules for all options, the reserved prefix `pia.`, and that skip options of other plugins, such as `maven.deploy.skip`, have no effect on the publication, although the CycloneDX Maven plugin then writes no SBOM for the module (R11; FR-004, FR-033)
- [X] T090 [P] [US3] Begin `docs/publishing.md`: how a POM enables the publication, the direct call, the two skip options, what happens if a module fails, and why a project that publishes in an earlier phase such as `verify` enables this only in a profile for CI (edge case of 003)
- [X] T091 [US3] Let `/speckit-security-review-branch` review the changes of Phase 3, correct what it finds, and keep the report in `.specify/extensions/security-review/docs/security-reviews/`

**Checkpoint**: No build can publish anything, and each one says why. Wrong options are found before
anything else happens.

---

## Phase 4: User Story 1 - Publish an existing SBOM from CI (Priority: P1)

**Goal**: A project with a single module publishes its SBOM, or a list of files that it names by
their paths. The plugin checks everything first, shows it, and then sends each file once.

**Independent Test**: Create an SBOM in one Maven run and call the goal directly in another one,
without building again. The mock receives the exact bytes of the file, once, with the expected name,
version and latest flag. A wrong file, a missing address and an SBOM of another version stop the
publication before a token is obtained.

### Tests for User Story 1

- [X] T092 [P] [US1] Write `src/test/java/org/eclipse/csi/pia/publish/ConnectionSettingsTest.java` for every rule of data-model.md, "Connection settings", and of maven-goal.md, "`endpoint` and `audience`", for a token in `audience` (identity-token.md, "A token in the place of a name"), and for the time limits (FR-006, FR-007, FR-022; 001, FR-006)
- [X] T093 [P] [US1] Write `src/test/java/org/eclipse/csi/pia/publish/SelectionTest.java` for a project with a single module: the default file, a list of paths in its order (FR-024), a path that is written with backslashes (maven-goal.md, "`sboms`"), the default and the configured values (FR-008), and each row of the rules before the first token in data-model.md, "Selected SBOM" (FR-015, FR-016). It also covers what T123 refuses for now: a project that is not `SINGLE`, a pattern, and an inherited name or version. The tasks that end one of these restrictions (T261, T262 and T298) also remove its case here
- [X] T094 [P] [US1] Write `src/test/java/org/eclipse/csi/pia/publish/ReportTest.java`: every fact of messages.md, "Overview before the first token" and "Progress and result of each SBOM", and every row of its section "Failure of the local checks", except what later tasks add to the report (T177, T216, T265, T274 and T299). Text from outside is cleaned (FR-008, FR-026, FR-029; SC-008)
- [X] T095 [P] [US1] Create `src/it/s1-01-direct-call/` for scenario 1. The address for following the processing is shown and never called. Nothing is compiled or tested (FR-002, FR-026; 001, FR-017 and Story 1, scenario 1)
- [X] T096 [P] [US1] Create `src/it/s1-02-deploy/` for scenario 2, with an SBOM of the real CycloneDX Maven plugin (002, FR-004). In another build, `maven.deploy.skip` is `true` and has no effect on the publication. This build takes a prepared SBOM, because the CycloneDX Maven plugin then writes none (FR-004, R11). More builds: the goal bound to `verify`, which fails without a token on the computer of a developer, and a refusal after the artifacts have been deployed, followed by a direct call that publishes the same file without building again (edge cases of 003)
- [X] T097 [P] [US1] Create `src/it/s1-03-defaults/` and `src/it/s1-04-configured/` for scenarios 3 and 4 (FR-008)
- [X] T098 [P] [US1] Create `src/it/s1-05-bad-files/` for scenario 5, with an invented secret in each wrong file (FR-011, FR-016; 001, Story 1, scenario 2)
- [X] T099 [P] [US1] Create `src/it/s1-06-no-address/` for scenario 6: no address, no audience, and an empty environment variable (FR-006)
- [X] T100 [P] [US1] Create `src/it/s1-07-other-product/` and `src/it/s1-09-states-nothing/` for scenarios 7 and 9, each for the name and for the version (FR-016)
- [X] T101 [P] [US1] Create `src/it/s1-08-versions/` for scenario 8 (FR-011, SC-002)
- [X] T102 [P] [US1] Create `src/it/edge-endpoints/`: an address without a path, at which the SBOM arrives (R25), the address of the upload service itself, an address with a password, a value of the POM next to `PIA_ENDPOINT` and `PIA_AUDIENCE`, and an undefined property that must not lead to the variable (FR-006, FR-007, FR-009)
- [X] T103 [P] [US1] Create `src/it/edge-list-of-paths/`: several files in one project, a path that leads out of its folder, and the same file twice (FR-012, FR-015, FR-024)
- [X] T104 [P] [US1] Create `src/it/edge-offline/`: with `--offline`, a publication fails before it obtains a token, and a dry run succeeds (edge case of 003)
- [X] T105 [P] [US1] Create `src/it/edge-goal-next-to-a-build/`: `mvn verify pia:publish-sbom` publishes without an activation, for a job that does not reach the phase `deploy` (edge case of 003)
- [X] T106 [P] [US1] Create `src/it/edge-several-problems/`: one build with several mistakes of different kinds gives one message with all of them (FR-016, SC-005)
- [X] T107 [P] [US3] Create `src/it/s3-07-snapshot/` and `src/it/s3-08-snapshot-project/` for scenarios 7 and 8 of Story 3 (FR-004, FR-005, SC-001)
- [X] T108 [P] [US1] FC-01 in `src/it/fc-01-revision/`
- [X] T109 [P] [US1] FC-02 in `src/it/fc-02-second-differs/`
- [X] T110 [P] [US1] FC-03 in `src/it/fc-03-next-version/`
- [X] T111 [P] [US1] FC-04 in `src/it/fc-04-configured-version/`
- [X] T112 [P] [US1] FC-38 in `src/it/fc-38-latest-mark/`, and in `src/test/java/org/eclipse/csi/pia/project/DocumentedTextsTest.java`, which looks for a required text on the page that has to contain it, here `docs/publishing.md`
- [X] T113 [P] [US1] FC-40 in `src/it/fc-40-other-flag/`
- [X] T114 [P] [US1] 001-FC-11 in `src/it/001-fc-11-audience-names-another-host/` (001, Story 4, scenario 4)
- [X] T115 [P] [US1] 001-FC-12 in `src/it/001-fc-12-parent-changes-the-address/`. Its first builds put both versions of the parent POM into the repository of the samples, because a project whose parent POM lies in the same checkout cannot select an SBOM until T261
- [X] T116 [P] [US1] SEC-015a, second part, in `src/it/sec-015a-empty-library/`: an empty library takes the place of `jackson-core` in the plugin, so the first look into an SBOM ends with an error that nobody has foreseen (R25)
- [X] T117 [P] [US1] SEC-015c in `src/it/sec-015c-too-large/`: a hook creates an SBOM of 300 MB, and Maven runs with little memory
- [X] T118 [P] [US1] SEC-022a in `src/it/sec-022a-unknown-property/`: a property in the POM, in a parent POM and in an active profile of `settings.xml`. The parent POM comes from the repository of the samples, as in T115. The unknown element in another project of the build follows in T259
- [X] T119 [P] [US1] SEC-022b in `src/it/sec-022b-other-name/`
- [X] T120 [P] [US1] SEC-022c in `src/it/sec-022c-name-on-the-command-line/`

### Implementation for User Story 1

- [X] T121 [P] [US1] Write `src/main/java/org/eclipse/csi/pia/publish/SelectedSbom.java` (data-model.md: `Selected SBOM.file`, `Selected SBOM.selectedBy`, `Selected SBOM.owner`, `Selected SBOM.productName`, `Selected SBOM.productVersion`, `Selected SBOM.latest`, `Selected SBOM.state`). It takes the content and the stated values from the type of T043
- [X] T122 [P] [US1] Implement the rules of the connection in `src/main/java/org/eclipse/csi/pia/publish/ConnectionSettings.java` (data-model.md: `Connection settings.endpoint`, `Connection settings.audience`, `Connection settings.connectTimeoutSeconds`, `Connection settings.answerTimeoutSeconds`, `Connection settings.allowHttpOnLoopback`). The environment comes in as option values with the origin `ENVIRONMENT`. Refuse a token in `audience` with the rule of T052 and without showing the value, because the overview shows the audience (R22)
- [X] T123 [US1] Write `src/main/java/org/eclipse/csi/pia/publish/Selection.java`, which turns the entries of a project into selected SBOMs with their final name, version and latest flag, applies the rules before the first token, also those against a double selection and those for several executions in one project, and collects all problems (FR-008, FR-015, FR-016; data-model.md: `SBOM entry.file`, `Selected SBOM.owner`, `Selected SBOM.productName`, `Selected SBOM.productVersion`, `Selected SBOM.latest`). For now, only a project with the position `SINGLE` can select SBOMs, and `position` is `SINGLE` only if Maven knows no other project, also none that this build leaves out, its POM names no module, no parent POM lies in the same checkout, and no `pom.xml` in the folders above names it as a module (R4). A pattern is refused until T262, and a name or a version with the origin `INHERITED` until T298. One with the origin `UNKNOWN` is refused in the finished plugin too (data-model.md, "Option value")
- [X] T124 [US3] Add `skipSnapshots` to `src/main/java/org/eclipse/csi/pia/publish/Selection.java`: the SBOM is checked and then left out. The package `maven` says which version is a SNAPSHOT version (FR-004; data-model.md: `Selected SBOM.state`)
- [X] T125 [US1] Write `src/main/java/org/eclipse/csi/pia/publish/Report.java` with the overview, which names the groupId behind a default name (FR-008), the message of the local checks, the lines before and after each upload, and the message for an SBOM that does not fit into the memory of Maven, with its size and how to give Maven more (messages.md, for the last one its section "An error that nobody has foreseen"; R8)
- [X] T126 [US1] Add the states `SHOWN`, `SENDING`, `DONE` and `STOPPED` to `src/main/java/org/eclipse/csi/pia/publish/Publication.java`. For each SBOM: obtain a token, check it, send the SBOM, read the answer, forget the token and the content (FR-019). The first SBOM that is not accepted ends the publication (FR-024). Before the first token, it also checks the network traces, through the package `service` (001, FR-008). From here on, `dryRun` ends a publication after the overview
- [X] T127 [US1] Let `src/main/java/org/eclipse/csi/pia/maven/EndOfBuild.java` hand over what only Maven and the process know: the environment variables, whether Maven works offline, what a SNAPSHOT version is, the source of the token, the client for PIA and, until T261, the position of each project by the rule of T123 and its two folders (R4). For now, the way of the token is the one without `tokenSource`, and a publication with this option ends with a failure until T175
- [X] T128 [P] [US1] Write `docs/examples/project-pom.xml`, the POM of a project that publishes in a separate job (maven-goal.md, "Examples"), and let `src/it/s1-01-direct-call/` use this file
- [X] T129 [P] [US1] Extend `docs/publishing.md`: choosing files by their paths, the names as they are registered in PIA, versions, SNAPSHOT versions, the latest flag of a maintenance release and why publishing again cannot correct a wrong mark, how to make the publication the last step, what can still fail after it and how a separate job avoids this (maven-goal.md, "When something happens"; R1), a job that does not reach the phase `deploy`, a publication that fails after the deployment, and the supported versions of CycloneDX (FR-033)
- [X] T130 [P] [US1] Extend `README.md`: how to install the plugin, its goal and default phase, a first publication, and who registers the project, the repositories that publish for it (on Jenkins, the instance) and its products in PIA before it (FR-033)
- [X] T131 [US1] Let `/speckit-security-review-branch` review the changes of Phase 4, correct what it finds, and keep the report in `.specify/extensions/security-review/docs/security-reviews/`

**Checkpoint**: A project with a single module publishes its SBOMs with the token that the CI
platform offers or that stands in `PIA_ID_TOKEN`. Everything that is wrong at home is found before a
token is obtained.

---

## Phase 5: User Story 2 - Authenticate from any CI platform (Priority: P1)

**Goal**: The plugin takes the identity token from the request interface of the platform, from a
variable or from a file, and says what to correct if there is none. The documentation contains a
complete publication job for GitHub Actions, GitLab CI, Jenkins and a platform that the plugin does
not know. Each of these examples is a real file that the tests use.

**Independent Test**: Run the commands of the four documented jobs against the mock, then publish
with values that are no token, with a token for another audience, and with identities that the mock
refuses. Only the first four publications are accepted. No output contains a token or the credential
of a token request.

### Tests for User Story 2: the plugin

- [X] T132 [P] [US2] Write `src/test/java/org/eclipse/csi/pia/identity/TokenFailureTest.java` for every row of identity-token.md, "Messages when there is no token to send", except the one about a proxy that asks for a login, which follows in T188. No message contains a token, a credential, the text of an answer or more than three audiences of a token (identity-token.md, "How the plugin protects the token"; 001, FR-011, FR-016 and SC-006)
- [X] T133 [P] [US2] Create `src/it/s2-01-token-request/` for scenario 1 with two SBOMs: each upload has a token of its own, requested directly before it and for the configured audience (001, FR-003, FR-005 and Story 1, scenario 3)
- [X] T134 [P] [US2] Create `src/it/s2-02-variable-and-file/` for scenario 2: `PIA_ID_TOKEN`, `env:NAME` and `file:PATH` in the POM and on the command line. The file is read before each upload and stays unchanged (001, FR-001, FR-010, SC-007 and Story 3, scenarios 1 and 2)
- [X] T135 [P] [US2] Create `src/it/s2-03-wrong-token/` for scenario 3: a password, an encrypted token, an unsigned one and one for another audience (001, FR-012, SC-002 and Story 4, scenarios 1 and 2)
- [X] T136 [P] [US2] Create `src/it/s2-04-refused-identity/` for scenario 4: an expired token, and one from a platform that the mock does not accept. Both are sent, and the message lists all causes of FR-027 (FR-021; 001, FR-013 and Story 4, scenario 3)
- [X] T137 [P] [US2] Create `src/it/s2-05-no-token/` for scenario 5: a job that may not request a token, and a variable and a file that are missing or empty. No other way is tried (001, FR-002, FR-016, Story 1, scenario 4, and Story 3, scenario 4)
- [X] T138 [P] [US2] Create `src/it/s2-06-detailed-logs/` for scenario 6: a success and a failure with `-X` and `-e`, and the same with an ordinary log (FR-031, SC-009; 001, FR-007, SC-001 and Story 2, scenario 1). Only the log with `-X` also contains the steps and the sizes that the plugin writes at the level `DEBUG` (messages.md, "Rules for every message", rule 1)
- [X] T139 [P] [US2] Create `src/it/001-s2-02-network-trace/`, with a publication and with a dry run (001, FR-008 and Story 2, scenario 2)
- [X] T140 [P] [US2] Create `src/it/001-s2-03-no-encryption/`: plain HTTP to another host than a loopback address, and to a loopback address without `allowHttpOnLoopback`, for PIA and for the token service (001, FR-014 and Story 2, scenario 3)
- [X] T141 [P] [US2] Create `src/it/001-s2-06-nothing-left-behind/`: an extension of the sample looks for the token after the publication, in the files, the properties and the session (001, FR-009 and Story 2, scenario 6)
- [X] T142 [P] [US2] Create `src/it/001-s3-03-any-instance/`: the same configuration with the tokens of three issuers (001, Story 3, scenario 3)
- [X] T143 [P] [US2] Create `src/it/edge-token-service/`: the token service answers slowly, not at all, with 503 and then a token, with 403, or with a redirect. The message shows only its host and the status (001, FR-015 and edge case)
- [X] T144 [P] [US2] Create `src/it/edge-token-sources/`: several ways at the same time, the line about an unused `PIA_ID_TOKEN`, a token with several audiences, a line break at its end, and one supplied token for two SBOMs (edge cases of 001)
- [X] T145 [P] [US2] SEC-018a, first part, in `src/it/sec-018a-token-in-an-option/`: a token in `tokenSource` and in `audience` (001, FR-006 and Story 3, scenario 5). The second part follows in T211

### Tests for User Story 2: the documented jobs

These tests follow publication-job.md, "How the examples are tested". Each rule also refuses a wrong
version of the example, and each sample that shows a protection also runs once without it.

- [X] T146 [US2] Write `src/test/java/org/eclipse/csi/pia/project/Examples.java`, which reads the settings and the commands out of the files in `docs/examples/`, also between the quotes of the `sh` steps in the `Jenkinsfile`
- [X] T147 [US2] 001-FC-01 in `src/test/java/org/eclipse/csi/pia/project/PublicationJobRulesTest.java`: rule J1 for each example
- [X] T148 [US2] 001-FC-02 in `src/test/java/org/eclipse/csi/pia/project/PublicationJobRulesTest.java`: rule J5 for each example
- [X] T149 [US2] 001-FC-04 in `src/test/java/org/eclipse/csi/pia/project/PublicationJobRulesTest.java`: a clean checkout, new folders and a token that is obtained in the same run, for each example
- [X] T150 [US2] 001-FC-05 in `src/test/java/org/eclipse/csi/pia/project/PublicationJobRulesTest.java`: the publication job depends on the success of the build job in each example
- [X] T151 [US2] 001-FC-08 in `src/test/java/org/eclipse/csi/pia/project/PublicationJobRulesTest.java`: rule J7 for each example
- [X] T152 [US2] Add the rules J2, J4, J6, J8 to J10 and J12 and the settings of publication-job.md, "Rules for each platform", to `src/test/java/org/eclipse/csi/pia/project/PublicationJobRulesTest.java` (001, FR-018 and edge case on pull requests)
- [X] T153 [US2] SEC-003a in `src/test/java/org/eclipse/csi/pia/project/GitLabExampleTest.java`: the example inside a pipeline with a global `before_script` and a global `MAVEN_OPTS`. The wrong version has no `inherit`
- [X] T154 [US2] SEC-004a in `src/test/java/org/eclipse/csi/pia/project/GitLabExampleTest.java`. The wrong version has no `artifacts: false`. The same case is also tried by hand in T186
- [X] T155 [US2] 001-FC-06 in `src/test/java/org/eclipse/csi/pia/project/DocumentedTextsTest.java`, for the page of each platform
- [X] T156 [US2] 001-FC-10 in `src/test/java/org/eclipse/csi/pia/project/DocumentedTextsTest.java`, for `docs/end-to-end-test.md` and `docs/security.md`, and for the audience in `docs/examples/end-to-end.yml`
- [X] T157 [US2] 001-FC-15 in `src/test/java/org/eclipse/csi/pia/project/DocumentedTextsTest.java`, for `docs/jenkins.md`
- [X] T158 [US2] 001-FC-16 in `src/test/java/org/eclipse/csi/pia/project/DocumentedTextsTest.java`, for `docs/jenkins.md`
- [X] T159 [US2] 001-FC-17 in `src/test/java/org/eclipse/csi/pia/project/DocumentedTextsTest.java`, for `docs/jenkins.md`
- [X] T160 [US2] SEC-021b in `src/test/java/org/eclipse/csi/pia/project/DocumentedTextsTest.java` for the text, and in `src/test/java/org/eclipse/csi/pia/project/PublicationJobRulesTest.java` for the settings that let the runs follow each other
- [X] T161 [US2] Add the other texts of publication-job.md, "What the documentation says next to the examples", that concern the pages of this phase to `src/test/java/org/eclipse/csi/pia/project/DocumentedTextsTest.java` (001, FR-019). The same class checks what publication-job.md, "The files", says about the pages: each page links to the examples that it explains and does not repeat them, and the page of each platform says that a project that publishes with its own POM copies `docs/examples/publish/.mvn/publish-settings.xml` into its own `.mvn` folder
- [X] T162 [US2] 001-FC-09 in `src/test/java/org/eclipse/csi/pia/project/ForeignCodeTest.java`, with a parent POM that brings an extension (001, SC-004)
- [X] T163 [US2] SEC-020a in `src/test/java/org/eclipse/csi/pia/project/ForeignCodeTest.java`, with a parent POM that adds a library to the plugin
- [X] T164 [P] [US2] 001-FC-03 in `src/test/java/org/eclipse/csi/pia/project/CopyCommandsTest.java`: the copy commands of each example run on the hostile folder that publication-job.md describes
- [X] T165 [P] [US2] SEC-004b in `src/test/java/org/eclipse/csi/pia/project/GitLabDownloadTest.java`, with a small server that plays GitLab
- [X] T166 [P] [US2] SEC-010a in `src/test/java/org/eclipse/csi/pia/project/TokenFileTest.java`, with the commands of `docs/examples/other-platform.sh` in a simple shell
- [X] T167 [P] [US2] SEC-020b in `src/test/java/org/eclipse/csi/pia/project/ExampleVersionsTest.java`, with an invented version of the plugin for each of the two results
- [X] T168 [US2] Create `src/it/setup-repositories/`, which fills two folders that play repositories for the samples of the documented jobs. The first one plays Maven Central. It contains the plugin that was just built, packed again under a version without `-SNAPSHOT`, because Maven takes no SNAPSHOT version from Maven Central. It also contains the library and the POMs that the plugin needs, the parent POMs of T171, and an extension that leaves a trace, compiled for Java 8 (R25). T169, T170 and T173 need this extension for their builds without the protection. The second folder contains another plugin under the same coordinates
- [X] T169 [P] [US2] 001-FC-07 in `src/it/001-fc-07-dedicated-pom/`, with the files in `docs/examples/publish/`
- [X] T170 [P] [US2] FC-25 in `src/it/fc-25-files-of-the-build-job/`: the commands and folders of each example, followed by the real goal, with `docs/examples/project-pom.xml` for one SBOM and with the dedicated POM for the SBOMs of several modules (001, Story 1, scenario 6)
- [X] T171 [P] [US2] SEC-001a in `src/it/sec-001a-other-plugin-in-a-repository/`. The parent POMs lie in the folder of T168 that plays Maven Central, because a project whose parent POM lies in the same checkout cannot select an SBOM until T261
- [X] T172 [P] [US2] SEC-001b in `src/it/sec-001b-maven-central-does-not-answer/`. Here, the parent POM lies in the checkout, because Maven cannot load it from a repository that does not answer. The restriction of T123 does not matter, because the plugin that was just built never runs in this sample
- [X] T173 [P] [US2] SEC-002a in `src/it/sec-002a-mvn-folder-of-the-build/`
- [X] T174 [P] [US2] SEC-021a in `src/it/sec-021a-other-version-than-the-tag/`

### Implementation for User Story 2

- [X] T175 [US2] Add the option `tokenSource` to `src/main/java/org/eclipse/csi/pia/maven/Options.java`, `src/main/java/org/eclipse/csi/pia/publish/ConnectionSettings.java` and `src/main/java/org/eclipse/csi/pia/maven/EndOfBuild.java` (data-model.md: `Connection settings.tokenSource`). Refuse a token in the place of a name without showing the value (FR-019; 001, FR-006)
- [X] T176 [US2] Write the messages of identity-token.md, "Messages when there is no token to send", in `src/main/java/org/eclipse/csi/pia/identity/TokenFailure.java`. The one about a proxy that asks for a login follows in T214
- [X] T177 [US2] Add to `src/main/java/org/eclipse/csi/pia/publish/Report.java` and `src/main/java/org/eclipse/csi/pia/publish/Publication.java` the way of the token in the overview, the line about an unused `PIA_ID_TOKEN`, the failure of a token, and the message for a 401 with all causes of FR-027. At the level `DEBUG`, the publication also writes its steps and the sizes (messages.md, "Rules for every message", rule 1)
- [X] T178 [P] [US2] Write `docs/examples/publish/pom.xml` and `docs/examples/publish/.mvn/publish-settings.xml` as in publication-job.md, "Dedicated POM" and "Where Maven downloads from"
- [X] T179 [P] [US2] Write `docs/examples/github-actions.yml` and `docs/github-actions.md` as in publication-job.md, "GitHub Actions", also with what changes on GitHub Enterprise Server
- [X] T180 [P] [US2] Write `docs/examples/gitlab-ci.yml` and `docs/gitlab-ci.md` as in publication-job.md, "GitLab CI", without the address of an instance, and with the version of GitLab that a private project needs
- [X] T181 [P] [US2] Write `docs/examples/Jenkinsfile` and `docs/jenkins.md` as in publication-job.md, "Jenkins"
- [X] T182 [P] [US2] Write `docs/examples/other-platform.sh` and `docs/other-platforms.md` as in publication-job.md, "A platform that the plugin does not know". The page also contains the table of identity-token.md, "The platforms", and says how a job gets the right to request a token on each platform that offers this (identity-token.md, "Requesting a token"). It explains the difference between the platforms that the plugin supports and those that a PIA installation accepts (FR-033)
- [X] T183 [P] [US2] Write `docs/examples/end-to-end.yml` and `docs/end-to-end-test.md`, the optional test against a test PIA with an audience of its own (FR-032)
- [X] T184 [P] [US2] Write `docs/security.md`: which code can reach the token, the three ways to get a token ranked by exposure, publishing from the main build, from where a job takes the plugin, also through a mirror of Maven Central (publication-job.md, "Where Maven downloads from"), where to set the environment variables, what "accepted" does not mean, and safe debug logs. The page warns about `-X` in a complete build, because other plugins then print every environment variable, also one with a token (research.md, "Points where a specification is not exact"; FR-033; 001, FR-019)
- [X] T185 [US2] Add `docs/examples/` to `.github/dependabot.yml`, with the second group for major versions that ci-and-release.md, "Updates", describes, and the rules for both to `src/test/java/org/eclipse/csi/pia/project/WorkflowRulesTest.java`. Let the job `Workflow files` in `.github/workflows/ci.yml` check the examples for GitHub Actions too
- [ ] T186 [US2] By hand: A maintainer runs `docs/examples/gitlab-ci.yml` on a private GitLab project that exists only for this trial, as plan.md, "Open Points", describes, also with a build job that uploads a report of the type `dotenv` (SEC-004a). One more run leaves out `artifacts: false`. The variables have to arrive there, because the trial otherwise proves nothing. The result replaces the sentence in R24 of `specs/003-publish-sbom/research.md` that this was not tried
- [X] T187 [US2] Let `/speckit-security-review-branch` review the changes of Phase 5, correct what it finds, and keep the report in `.specify/extensions/security-review/docs/security-reviews/`

**Checkpoint**: The documented jobs publish on every platform that can supply a token. No output
contains a secret.

---

## Phase 6: User Story 4 - Know what a failed publication has done (Priority: P1)

**Goal**: After every failure, the message names the step, says whether the SBOM may have been
stored, and says what to do next. The plugin logs in at a proxy where this is safe.

**Independent Test**: The mock gives each answer of the table in FR-025, answers too late, drops the
connection and cannot be reached. Each time, the plugin reports the category and the result of the
table, and the mock receives the SBOM at most once.

### Tests for User Story 4

- [X] T188 [P] [US4] Write `src/test/java/org/eclipse/csi/pia/publish/FailureMessagesTest.java` for every row of messages.md, "Failure of a call to PIA", "A proxy that asks for a login" and "An error that nobody has foreseen", and for the summary with every state of an SBOM (FR-026 to FR-030, SC-008). The rows about a proxy are also tested for one in front of the token service (identity-token.md, "Messages when there is no token to send")
- [X] T189 [P] [US4] Write `src/test/java/org/eclipse/csi/pia/transport/ProxyLoginTest.java` for every row of the first table in R16, with a right, a wrong and no login and each form of the property, and for the header `Proxy-Authenticate` as pia-sbom-upload.md, "How the plugin reads the answer", describes it. No request to the proxy contains the token. A 407 that comes after the client has asked for the body is the answer of a server (the same section of pia-sbom-upload.md): without a proxy, through a proxy and after a login there, the server gets one upload, no other call follows, and `Answer.proxyRefusal` stays empty. The JDK reads the property only once (R16), and another unit test can have used its client before. Therefore `pom.xml` gives the property with an empty value to the process of all unit tests, through `argLine` as in T014. The test first creates an empty body as in R16, so that the JDK reads this value, and then removes or changes the property for each row
- [X] T190 [P] [US4] Write `src/test/java/org/eclipse/csi/pia/maven/MavenProxyTest.java`: `nonProxyHosts`, an encrypted password, a proxy only for one kind of address, no proxy for a loopback address, and no proxy at all in place of the one that the Java process names (R16). The same class shows that the plugin does not touch the property of the JDK if Maven names a user for neither of the two proxies, or in a dry run. For this, the test first creates an empty body as in R16, so that the JDK has read the property before the test changes it. It then removes the property and records every write to it, because the plugin itself removes the property again after its use. At the end, it restores the property for the other tests of this process
- [X] T191 [P] [US4] Create `src/it/s4-01-no-answer/` for scenario 1: an answer that comes too late, and a connection that is cut during and after the body (FR-023, FR-025, SC-004)
- [X] T192 [P] [US4] Create `src/it/s4-02-server-error/` for scenario 2, with 500 and 502
- [X] T193 [P] [US4] Create `src/it/s4-03-unreachable/` for scenario 3 with two SBOMs: three attempts for the first one with one token, and nothing for the second one (FR-022 to FR-024)
- [X] T194 [P] [US4] Create `src/it/s4-04-invalid-request/` for scenario 4
- [X] T195 [P] [US4] Create `src/it/s4-05-redirect/` for scenario 5 (001, FR-015 and Story 2, scenarios 4 and 5)
- [X] T196 [P] [US4] Create `src/it/s4-06-login-page/` for scenario 6
- [X] T197 [P] [US4] Create `src/it/s4-07-hostile-text/` for scenario 7, with commands of CI platforms, a changed copy of the token and a hostile request ID (FR-029). One more build gets an answer with a header whose name HTTP does not allow, because it contains such a command and the token. The JDK repeats this name in the text of its exception, and Maven prints the text of a cause even without `-e`. The result is "unknown" (FR-025), and the output contains neither the command nor the token, also not in lower case, because the HTTP server of the JDK changes the name (messages.md, "Rules for every message", rule 3)
- [X] T198 [P] [US4] Create `src/it/s4-08-stopped-job/` for scenario 8: the Maven process of the sample is ended while the mock holds back the second answer
- [X] T199 [P] [US4] Create `src/it/edge-rows-of-the-answers/`, with one build for each row of the table in FR-025 that no other sample of this phase shows (SC-003)
- [X] T200 [P] [US4] Create `src/it/edge-early-413/`: a server refuses a very large SBOM before it has read it, and the message shows the size (edge case of 003)
- [X] T201 [P] [US4] FC-35 in `src/it/fc-35-lost-answer/`
- [X] T202 [P] [US4] FC-36 in `src/it/fc-36-other-file-same-version/`, and in `src/test/java/org/eclipse/csi/pia/project/DocumentedTextsTest.java` for `docs/publishing.md`
- [X] T203 [P] [US4] FC-37 in `src/it/fc-37-run-again/`, with a list of three paths
- [X] T204 [P] [US4] FC-39 in `src/it/fc-39-service-behind-pia-refuses/`
- [X] T205 [P] [US4] 001-FC-13 in `src/it/001-fc-13-wrong-server/` (001, FR-016 and Story 2, scenario 7)
- [X] T206 [P] [US4] 001-FC-14 in `src/it/001-fc-14-wrong-server-never-answers/`
- [X] T207 [P] [US4] SEC-006a in `src/it/sec-006a-proxy-offers-digest/`, with one build for each combination of methods
- [X] T208 [P] [US4] SEC-006b in `src/it/sec-006b-proxy-offers-basic/`
- [X] T209 [P] [US4] SEC-006c in `src/it/sec-006c-basic-allowed/`
- [X] T210 [P] [US4] SEC-015b in `src/test/java/org/eclipse/csi/pia/publish/UnforeseenErrorTest.java`: the source of the tokens and the console throw the error, also after the answer has been read. One error is a lack of memory, for which the plugin keeps a reserve (R18, R25)
- [X] T211 [P] [US4] SEC-018a, second part, in `src/it/sec-018a-wrong-server/`: a server that is not PIA has received the request
- [X] T212 [P] [US4] SEC-023a in `src/it/sec-023a-unknown-certificate/`, for a certificate of another host and for one of an unknown authority (001, FR-014 and Story 2, scenario 3)

### Implementation for User Story 4

- [X] T213 [US4] Write `src/main/java/org/eclipse/csi/pia/transport/ProxyLogin.java`, which reads the methods that a proxy offers, decides by the first table in R16 and prepares the property of the JDK. Add the second call with a new body to `src/main/java/org/eclipse/csi/pia/transport/Transport.java`, and the refusal to `src/main/java/org/eclipse/csi/pia/transport/Answer.java` (data-model.md: `Answer.proxyRefusal`). Both apply only to a 407 for which the client has not asked for the body (data-model.md: `Answer.bodyRequested`)
- [X] T214 [US4] Add the refusal of a proxy to `src/main/java/org/eclipse/csi/pia/service/Outcome.java` (data-model.md: `Outcome.proxyRefusal`) and to `src/main/java/org/eclipse/csi/pia/identity/TokenFailure.java`, so that the message of identity-token.md about a proxy that asks for a login has the same facts as the one for a call to PIA
- [X] T215 [US4] Write `src/main/java/org/eclipse/csi/pia/maven/MavenProxy.java`, which asks Maven's repository session for the proxy of each address, and use it in `src/main/java/org/eclipse/csi/pia/maven/EndOfBuild.java` for PIA and for the token service (data-model.md: `Connection settings.proxy`). Directly before the first token is obtained, and never in a dry run, `EndOfBuild.java` also lets the class of T213 prepare the property of the JDK, once for both proxies (R16)
- [X] T216 [US4] Add to `src/main/java/org/eclipse/csi/pia/publish/Report.java` the message for every failure of a call, for a proxy and for an error that nobody has foreseen, and the summary with the result of each selected SBOM (FR-026 to FR-030; data-model.md: `Selected SBOM.state`)
- [X] T217 [US4] Complete `src/main/java/org/eclipse/csi/pia/publish/Publication.java`: the names of the steps, the state of each SBOM after an error that nobody has foreseen, and the reserve of 1 MB that is given back before the message is written (R18). If this message fails too, `src/main/java/org/eclipse/csi/pia/maven/EndOfBuild.java` writes the one line that messages.md describes
- [X] T218 [P] [US4] Write `docs/troubleshooting.md`: every row of the table in FR-025, the messages about a token, a proxy and a certificate, the CI events that PIA refuses, safe debug logs, and what to do after a token was exposed or sent to a wrong server (FR-033)
- [X] T219 [P] [US4] Add the proxy to `docs/options.md`: where it is set, which methods of login work, and the property of the JDK with its risk (R16). In a publication job, the proxy stands in the settings file of the job, which replaces the settings of the user (publication-job.md, "Where Maven downloads from")
- [X] T220 [P] [US4] Add publishing again to `docs/publishing.md`: only the file of the release, how to compare the checksum, and what an unknown result means (FR-033)
- [X] T221 [US4] Let `/speckit-security-review-branch` review the changes of Phase 6, correct what it finds, and keep the report in `.specify/extensions/security-review/docs/security-reviews/`

**Checkpoint**: The plugin is usable for projects with a single module. This is the MVP.

---

## Phase 7: User Story 5 - Publish the right SBOMs of a multi-module project (Priority: P2)

**Goal**: The root project selects SBOMs by their paths or by a pattern, and a module can select its
own. The plugin publishes these and no others, each one once, and only if the whole build has
succeeded.

**Independent Test**: In a project with several modules and the real CycloneDX Maven plugin, select
SBOMs by path, by pattern and in the POM of a module. Build it normally, in parallel, with a failing
module and with an SBOM that the mock refuses. The mock never receives an SBOM that was not
selected, and never the same one twice in a build.

### Tests for User Story 5

- [X] T222 [P] [US5] Write `src/test/java/org/eclipse/csi/pia/sbom/FilePatternTest.java` for R9, with random patterns and paths that are compared with Maven's scanner (FR-012). Take the scanner that comes with `maven-core`, and add no `plexus-utils` to `pom.xml`: a newer version would take the class `Xpp3Dom` away from the main code
- [X] T223 [P] [US5] Write `src/test/java/org/eclipse/csi/pia/maven/RootProjectTest.java` with the layouts of R4 and with POM files that another plugin has replaced or moved (R3)
- [X] T224 [P] [US5] Extend `src/test/java/org/eclipse/csi/pia/publish/SelectionTest.java` with the rules about patterns and with several projects: the lists of the root project and of the modules, their order (FR-024), the owner of each file, also for build folders inside each other and for a file without an owner (R10), and what a module does not inherit (FR-013)
- [X] T225 [P] [US5] Create `src/it/s5-01-root-list/` for scenario 1, with the real CycloneDX Maven plugin (002, FR-004). Each module says in one line that it selects no SBOM itself (FR-005)
- [X] T226 [P] [US5] Create `src/it/s5-02-pattern/` for scenario 2
- [X] T227 [P] [US5] Create `src/it/s5-03-name-of-the-root/` for scenario 3, with the product name in the list of the root project, also with a latest flag that the module inherits as an option but not from an entry (FR-008, FR-013). In one more build, the entry in this list has no name, and the module sets one in its own POM without selecting anything. The SBOM is published under the artifactId of the module (maven-goal.md, "`sboms`")
- [X] T228 [P] [US5] Create `src/it/s5-04-nothing-selected/` for scenario 4, without a selection and with a pattern that finds nothing. In the first case, the root project and each module say in one line that they select no SBOM themselves (FR-005)
- [X] T229 [P] [US5] Create `src/it/s5-05-one-missing/` and `src/it/s5-06-twice/` for scenarios 5 and 6 (FR-015, FR-016)
- [X] T230 [P] [US5] Create `src/it/s5-07-module-fails/` for scenario 7, with `--fail-at-end` and `--fail-never` (FR-017)
- [X] T231 [P] [US5] Create `src/it/s5-08-parallel/` for scenario 8, with `-T` and one slow module (FR-015, FR-024)
- [X] T232 [P] [US5] Create `src/it/s5-09-second-refused/` for scenario 9 (FR-030)
- [X] T233 [P] [US5] Create `src/it/s5-10-module-alone/` and `src/it/s5-11-module-inherits/` for scenarios 10 and 11, each in the folder of the module and with `-pl` (FR-014)
- [X] T234 [P] [US5] Create `src/it/s5-12-module-skips/` for scenario 12, also with a skipped module that is left out of this build, and with a path to an SBOM that the skipped module has not produced (FR-004; data-model.md, "Selected SBOM")
- [X] T235 [P] [US5] Create `src/it/s5-13-not-in-the-build/` for scenario 13 (FR-008)
- [X] T236 [P] [US5] Create `src/it/s5-14-single/`, `src/it/s5-14-any-depth/` and `src/it/s5-14-root-without-sbom/` for scenario 14 (FR-012, SC-002)
- [X] T237 [P] [US5] Create `src/it/s5-15-one-snapshot/` for scenario 15
- [X] T238 [P] [US5] Create `src/it/edge-two-class-loaders/` and `src/it/edge-two-versions/`: one publication if a module gives the plugin another dependency, and none if two modules use different versions of the plugin. With the skip option on the command line, this second build succeeds (R1, R2)
- [X] T239 [P] [US5] Create `src/it/edge-several-executions/`: the goal runs twice in one project, once with the same values and once with different ones (FR-015)
- [X] T240 [P] [US5] Create `src/it/edge-later-step-fails/` and `src/it/edge-other-listener/`: a later step of the last module fails, and another plugin puts its own listener in front (R1)
- [X] T241 [P] [US5] Create `src/it/edge-limited-build/` with `-pl`, `-am`, `-N` and `-rf`. A warning names the modules that are left out (FR-014, R10)
- [X] T242 [P] [US5] Create `src/it/edge-layouts/`: an aggregator in a folder next to its modules, one inside another one, and a checkout inside the build folder of another project (R4)
- [X] T243 [P] [US5] Create `src/it/edge-shared-build-folder/`: two projects share a build folder, so the file belongs to neither of them (FR-008)
- [X] T244 [P] [US5] Create `src/it/edge-different-settings/`: the modules that select an SBOM have different addresses, audiences or time limits (FR-006). Next to them, a module without the goal has a wrong value of `skip` (rule 8 of maven-goal.md)
- [X] T245 [P] [US5] Create `src/it/edge-hostile-file-name/` and `src/it/edge-links/`: a file name with a command of a CI platform, a link to a folder, and one file under two names (FR-015, FR-029)
- [X] T246 [P] [US5] FC-13, second part, in `src/it/fc-13-unreadable-skip/`: a build without the mistake, in which the three SBOMs arrive
- [X] T247 [P] [US5] FC-31, second part, in `src/it/fc-31-skip-wins/`: a build without the option, in which the three SBOMs arrive
- [X] T248 [P] [US5] FC-14 in `src/it/fc-14-profile-module/`, with one build for the first run and one for a repeated one
- [X] T249 [P] [US5] FC-15 in `src/it/fc-15-no-module/`, also with a configured name and version
- [X] T250 [P] [US5] FC-16 in `src/it/fc-16-one-of-three/`
- [X] T251 [P] [US5] FC-18 in `src/it/fc-18-wrong-place/`
- [X] T252 [P] [US5] FC-32 in `src/it/fc-32-two-repositories/`, and in `src/test/java/org/eclipse/csi/pia/project/DocumentedTextsTest.java` for `docs/publishing.md`
- [X] T253 [P] [US5] FC-33 in `src/it/fc-33-api-engine/`
- [X] T254 [P] [US5] FC-34 in `src/it/fc-34-other-name/`, with `${revision}` and the real Flatten Maven Plugin in both repositories (R25)
- [X] T255 [P] [US5] SEC-011b in `src/it/sec-011b-flatten-module-selects/`, with the product name in the list of the root project
- [X] T256 [P] [US5] SEC-011c in `src/it/sec-011c-module-alone/`, also with the property in the name of the module
- [X] T257 [P] [US5] SEC-011e in `src/it/sec-011e-bundle-plugin/`, with the real Maven Bundle Plugin
- [X] T258 [P] [US5] SEC-011g in `src/test/java/org/eclipse/csi/pia/maven/UnknownPlaceTest.java`, with a model of Maven without places and with one that was replaced. The same class covers a project without a POM file (R25; data-model.md, "Project settings")
- [X] T259 [P] [US5] SEC-022a, second part, in `src/it/sec-022a-element-in-another-project/`: an unknown element in a module in which the goal does not run

### Implementation for User Story 5

- [X] T260 [P] [US5] Write `src/main/java/org/eclipse/csi/pia/sbom/FilePattern.java`, which finds files in the notation of Maven, in a fixed order and without following links to folders (R9)
- [X] T261 [P] [US5] Write `src/main/java/org/eclipse/csi/pia/maven/RootProject.java`, which finds the root project, the position of each project and its real folders (R3, R4; data-model.md: `Project settings.position`, `Project settings.folder`, `Project settings.buildFolder`). It replaces the temporary rule of T123 for the position `SINGLE`. With the position, `src/main/java/org/eclipse/csi/pia/maven/PublishSbomMojo.java` writes the line for a project without a selection of its own (messages.md, "One line for each execution of the goal"; FR-005). The tests of Phase 4 count the refusals that end with "not supported yet" (`problems` in `src/test/java/org/eclipse/csi/pia/samples/Sample.java`, `SEVERAL` in `src/test/java/org/eclipse/csi/pia/maven/BuildRulesTest.java`). T175, T261, T262 and T298 each remove what they end, and the last of them removes the counting
- [X] T262 [US5] Extend `src/main/java/org/eclipse/csi/pia/publish/Selection.java` with patterns, the lists of the root project and of the modules, the owner of each file, the fixed order, and the rules against a double selection by patterns and by several projects (data-model.md: `SBOM entry.file`, `Selected SBOM.selectedBy`, `Selected SBOM.owner`). In an entry of a module, it drops each name, version and latest flag that the module only inherits (FR-013). Everywhere else, an inherited name or version stays refused until T298
- [X] T263 [US5] Let `src/main/java/org/eclipse/csi/pia/maven/Options.java` and `src/main/java/org/eclipse/csi/pia/maven/EndOfBuild.java` read `skip` and `skipSnapshots`, and look for unknown names, in every project that Maven knows, also in one that this build leaves out (data-model.md: `Project settings.skip`, `Project settings.skipSnapshots`)
- [X] T264 [US5] Compare the connection settings and the values of several executions in `src/main/java/org/eclipse/csi/pia/publish/Publication.java`, and let `src/main/java/org/eclipse/csi/pia/maven/EndOfBuild.java` find the modules that a limited build leaves out, also with `-N`, unless the command line names only this goal (FR-006, FR-015, R10)
- [X] T265 [US5] Add to `src/main/java/org/eclipse/csi/pia/publish/Report.java` why the list of the root project does not apply, the modules that are left out and each SBOM that is left out because of `skip` (FR-005, FR-014)
- [X] T266 [P] [US5] Write `docs/multi-module.md`: a list, a pattern or the POM of a module, which options count for the SBOM of a module that the root project selects, to which project an SBOM belongs (maven-goal.md, "`sboms`"), the example of maven-goal.md, "Other names in a project with several modules", limited builds, a module that is started alone, also one that then counts as a root project (research.md, "Points where a specification is not exact", FR-014), and a parent POM that is itself a module. The page says that a pattern cannot tell that an SBOM is missing (FR-033)
- [X] T267 [P] [US5] Add to `docs/publishing.md` that each product name has to be unique among all repositories of a project in PIA, and how a second repository sets another one (AR-001 of 003; FR-033)

**Checkpoint**: A project with several modules publishes exactly the SBOMs that it has selected,
from its build and from a separate job.

---

## Phase 8: User Story 6 - Check everything without publishing (Priority: P2)

**Goal**: A dry run on the computer of a developer makes every local check and shows what a
publication would send. It needs no activation, no token and no network.

**Independent Test**: Without a network, start a dry run in a correct project and in one project for
each kind of input error. It finds the same errors as a publication, and nothing connects to the
mock.

### Tests for User Story 6

- [X] T268 [P] [US6] Create `src/it/s6-01-dry-run/` for scenario 1: without an activation, with `--offline`, and with a token file and a proxy that do not exist (FR-018, SC-001; 001, SC-003)
- [X] T269 [P] [US6] Create `src/it/s6-02-same-errors/` for scenario 2: one project for each kind of input error, once as a dry run and once as a publication, with the same message (SC-005)
- [X] T270 [P] [US6] Create `src/it/s6-03-not-checked/` and `src/it/s6-04-snapshot/` for scenarios 3 and 4
- [X] T271 [P] [US6] Create `src/it/edge-partly-enabled-dry-run/`: a build that enables only some of its projects shows only the SBOMs that these select, among them that of a module that is not enabled, and one project that asks for a dry run makes the whole publication one (data-model.md, "Project settings" and "Publication")
- [X] T272 [P] [US6] FC-30 in `src/it/fc-30-dry-run-wins/` (Story 3, scenario 9), in an environment that offers a token request

### Implementation for User Story 6

- [X] T273 [US6] Complete the dry run in `src/main/java/org/eclipse/csi/pia/publish/Publication.java`: it needs neither an activation nor a direct call, shows the versions that would be left out, and never looks at the token, its file or its variable (FR-018; data-model.md: `Project settings.dryRun`)
- [X] T274 [US6] Add the first line and the end of a dry run to `src/main/java/org/eclipse/csi/pia/publish/Report.java`, with what it has not checked (messages.md, "Overview before the first token")
- [X] T275 [P] [US6] Add the dry run to `docs/publishing.md`: when it helps, how to compare the names with those in PIA, and what it cannot find (FR-033)
- [X] T276 [P] [US6] Add to `docs/options.md` how `dryRun` works together with `enabled`, `skip` and the command line

**Checkpoint**: A dry run finds every mistake that a publication would find before it obtains a
token.

---

## Phase 9: User Story 7 - Offer the publication through a parent POM (Priority: P2)

**Goal**: A parent POM contains the complete configuration, and its projects change only the version
of their parent. A name that is meant for another project never reaches PIA. The SBOM of a staged
release is published when the release has become public.

**Independent Test**: A parent POM runs the CycloneDX Maven plugin in its release profile and
enables the publication in a profile that an environment variable activates. One project only
inherits from it, another one sets its own product name. Without the variable, or with the value
`false`, neither of them publishes. With `true`, the first one publishes with the inherited values,
and the second one with its own name.

### Tests for User Story 7

T284 and T290 to T296 follow publication-job.md, "How the examples are tested". Each rule also
refuses a wrong version of the example, and each sample that shows a protection also runs once
without it.

- [X] T277 [US7] Create `src/it/setup-parent/`, which puts `docs/examples/parent-pom.xml` and the parent POMs of the other samples into the repository of the samples. The documented jobs never ask this repository, so `src/it/setup-parent/` also completes the two folders of T168. The one that plays Maven Central gets the parent POM of T284 and, for T290, T292, T293 and T295, the released SBOMs and the plugin that copies them, with all libraries and POMs that it needs (publication-job.md, "The later jobs for a staged release"). The second one gets the parent POMs of T294 and T295, and the SBOM of the abandoned attempt in T295. Each of the two setup folders only adds files, so it does not matter which one runs first
- [X] T278 [P] [US7] Create `src/it/s7-01-parent-adds-the-plugin/` and `src/it/s7-04-not-loaded/` for scenarios 1 and 4: the build stays as it was, and Maven does not load the plugin (SC-007)
- [X] T279 [P] [US7] Create `src/it/s7-02-one-setting/` and `src/it/s7-03-own-values/` for scenarios 2 and 3 (FR-010). In one more build of the second sample, the parent POM sets its values inside an `<execution>`, and the project sets its name, its address and its list at the level of the plugin
- [X] T280 [P] [US7] Create `src/it/s7-05-ignored-name/` for scenario 5. The log names the place of the ignored name
- [X] T281 [P] [US7] Create `src/it/s7-06-profile/` for scenario 6, with several modules and the real CycloneDX Maven plugin in a release profile of the parent POM (FR-031)
- [X] T282 [P] [US7] Create `src/it/s7-07-staged-release/` for scenario 7
- [X] T283 [P] [US7] Create `src/it/s7-08-separate-job/` for scenario 8: a job that has only the POMs and the SBOMs, without an activation. No other goal runs
- [X] T284 [P] [US7] Create `src/it/s7-11-only-the-sboms/` for scenario 11: the commands of each documented job in a project with several modules and this parent POM
- [X] T285 [P] [US7] FC-17 in `src/it/fc-17-whole-product/`
- [X] T286 [P] [US7] FC-29 in `src/it/fc-29-variable-values/`, with the real `docs/examples/parent-pom.xml` and the values `true`, `false`, `0`, `no` and none (scenario 9)
- [X] T287 [P] [US7] SEC-011a in `src/it/sec-011a-flatten/`, with the real Flatten Maven Plugin
- [X] T288 [P] [US7] SEC-011d in `src/it/sec-011d-own-property/`, also for the version
- [X] T289 [P] [US7] SEC-011f in `src/it/sec-011f-settings-and-own-pom/`, also with an element in the project's own POM, which avoids the problem
- [X] T290 [P] [US7] FC-41 in `src/it/fc-41-staged-twice/`, with the commands of `docs/examples/staged-release.yml` (scenario 10)
- [X] T291 [P] [US7] FC-42 in `src/test/java/org/eclipse/csi/pia/project/StagedReleaseTest.java`
- [X] T292 [P] [US7] FC-43 in `src/it/fc-43-another-agent/`
- [X] T293 [P] [US7] FC-44 in `src/it/fc-44-copy-fails/` for the copies from the repository, and in `src/test/java/org/eclipse/csi/pia/project/CopyCommandsTest.java` for the copy commands of all examples (rule J11)
- [X] T294 [P] [US7] SEC-001c in `src/it/sec-001c-parent-in-the-same-repository/`, with the files in `docs/examples/company/`. In another build, the filter file is missing, and the job stops before it calls Maven
- [X] T295 [P] [US7] SEC-001d in `src/it/sec-001d-abandoned-attempt/`
- [X] T296 [US7] Add the rules of publication-job.md for `docs/examples/staged-release.yml`, `docs/examples/staged-settings.xml` and `docs/examples/company/` to `src/test/java/org/eclipse/csi/pia/project/PublicationJobRulesTest.java`, and the texts about staged releases, about the group filter and, for `docs/parent-pom.md`, about publishing from the main build to `src/test/java/org/eclipse/csi/pia/project/DocumentedTextsTest.java`

### Implementation for User Story 7

- [X] T297 [US7] Let `src/main/java/org/eclipse/csi/pia/maven/Options.java` find a product name and a version that the project's own POM sets as a property or at the level of the plugin, also behind an inherited element or an inherited `<execution>`, and refuse a value in `settings.xml` that hides them (R3; data-model.md: `Project settings.productName`, `Project settings.productVersion`)
- [X] T298 [US7] Let `src/main/java/org/eclipse/csi/pia/publish/Selection.java` ignore an inherited name or version instead of refusing it: a value counts only with the origin `OWN_POM` or `COMMAND_LINE`, and one of an unknown place still stops the publication (FR-010; data-model.md: `SBOM entry.productName`, `SBOM entry.productVersion`, `Selected SBOM.productName`, `Selected SBOM.productVersion`)
- [X] T299 [US7] Add every ignored name and version with its place to `src/main/java/org/eclipse/csi/pia/publish/Report.java`, in the overview and before the message of the local checks
- [X] T300 [P] [US7] Write `docs/examples/parent-pom.xml` and `docs/parent-pom.md` as in publication-job.md, "Parent POM": one configuration for a build and a direct call, the pattern for projects with and without modules, and why the profile asks for the value `true` (FR-033). Next to the profile, the page says that it publishes from the main build, which exposes the token to all the code that the build runs, and links to the recommended separate job (001, FR-019)
- [X] T301 [P] [US7] Write `docs/examples/company/publish-settings.xml` and `docs/examples/company/groupId-company.txt` as in publication-job.md, "Where Maven downloads from" and "The group filter", and explain them in `docs/security.md`
- [X] T302 [P] [US7] Write `docs/examples/staged-release.yml` and `docs/examples/staged-settings.xml` as in publication-job.md, "The later jobs for a staged release", and explain staged releases in `docs/publishing.md` (FR-033). Let the job `Workflow files` in `.github/workflows/ci.yml` check `docs/examples/staged-release.yml` too
- [X] T303 [US7] Let `/speckit-security-review-branch` review the changes of Phases 7 to 9, correct what it finds, and keep the report in `.specify/extensions/security-review/docs/security-reviews/`

**Checkpoint**: A prepared parent POM is enough. Its projects publish without a setting of their
own, and all other builds stay as they are.

---

## Phase 10: User Story 8 - Release the plugin through Maven Central (Priority: P3)

**Goal**: A maintainer starts a release, and another one authorizes it. The workflow publishes only
files that were built from the checked commit in a job without credentials, and reports a success
only if the version is really available. If wanted, it stores the same files on GitHub Packages.

**Independent Test**: `bash .github/release/tests/run.sh` shows every case with prepared answers of
GitHub, a throwaway key and local servers. On GitHub, a test version goes to GitHub Packages only
and is used in a sample project. A release from a pull request, a run on a tag and an authorization
by the person who has started the release are refused.

### Tests for User Story 8

T328, T329 and T343 follow publication-job.md, "How the examples are tested". Each rule also
refuses a wrong version of the example, and each sample that shows a protection also runs once
without it.

- [X] T304 [US8] Write `.github/release/tests/run.sh`, which runs every file in `.github/release/tests/cases/` and fails if there is none, and the helpers in `.github/release/tests/lib/`: a throwaway key, prepared answers of GitHub, and local servers in place of Maven Central and GitHub Packages, with the behavior that ci-and-release.md, "Tests", and the tasks T310 to T342 name. Each case gets three new, empty folders as `HOME`, `GNUPGHOME` and `GH_CONFIG_DIR`, and neither `GH_TOKEN` nor `GITHUB_TOKEN` of the caller, so that it fails without a prepared answer and cannot use the login or the key ring of the person who starts it (quickstart.md, section 5). After each case, `run.sh` searches the output and the summary for each line of the key that is not empty, its passphrase and every token, also in the Base64 form of a login, and fails if it finds one (FR-037). It passes over only the lines that begin with `::add-mask::`, because GitHub reads this command and does not print its value. The search also has to find each of them in a prepared text
- [X] T305 [US8] FC-19 in `src/test/java/org/eclipse/csi/pia/project/ReleaseWorkflowRulesTest.java`: no job except `release` has a secret, apart from the comparisons with an empty text in `check`, and `build` and `verify` have no right except to read (scenario 8)
- [X] T306 [US8] FC-22 in `src/test/java/org/eclipse/csi/pia/project/ReleaseWorkflowRulesTest.java`: no job restores or saves a cache (scenario 8)
- [X] T307 [US8] FC-23 in `src/test/java/org/eclipse/csi/pia/project/ReleaseWorkflowRulesTest.java`: this is also true for a repeated run, and every artifact is taken by its number
- [X] T308 [US8] Add the other rules for `.github/workflows/release.yml` in ci-and-release.md, "Tests", to `src/test/java/org/eclipse/csi/pia/project/ReleaseWorkflowRulesTest.java`, each with a wrong version of the file, among them one that gives the four secrets to the whole job `release` (FR-034, FR-036, FR-037; scenario 3). One more rule: the step that uploads to Maven Central has exactly the name that `.github/release/central.sh` looks for in other runs (ci-and-release.md, "What `release` does")
- [X] T309 [P] [US8] SEC-013a in `src/test/java/org/eclipse/csi/pia/project/ReleaseDocumentationTest.java`: `docs/release.md` asks to delete the environment `release` of the old repository and lists this check. The same class looks for every other topic of ci-and-release.md, "`docs/release.md`" (FR-040). The check itself is a part of T358 and T374
- [X] T310 [P] [US8] FC-05 in `.github/release/tests/cases/fc-05-not-merged.sh` (scenario 7), also with a tag on the merge commit of an approved pull request into another branch that has come to `main` since, once without and once with a successful run of the push to `main`, and with a commit whose checks have passed only in a pull request. The result of an upper part of a stack on `main` is accepted
- [X] T311 [P] [US8] FC-06 in `.github/release/tests/cases/fc-06-branch-in-the-environment.sh`, for the settings of the environment that refuse such a run. The run itself is tried in T358
- [X] T312 [P] [US8] FC-07 in `.github/release/tests/cases/fc-07-moved-tag.sh`
- [X] T313 [P] [US8] FC-08 in `.github/release/tests/cases/fc-08-files-of-a-first-run.sh`, also with an upload of this version under another name, which is removed, and with uploads of other artifacts in the same namespace, one of them with the same version number, which are still there at the end. The list has more than one page. A published `1.0.0-rc.1` and an upload of another artifact with the version 1.0.0 that is being published do not stop the release of 1.0.0
- [X] T314 [P] [US8] FC-09 in `.github/release/tests/cases/fc-09-unknown-status.sh`, also with a tag that was moved to another commit with the same POM before the version is completed, with a published upload whose name contains no commit or that is no longer in the list, and with a second run that has the target `github-packages` and no token of Maven Central
- [X] T315 [P] [US8] FC-20 in `.github/release/tests/cases/fc-20-changed-file.sh`
- [X] T316 [P] [US8] FC-21 in `.github/release/tests/cases/fc-21-upload-fails.sh`
- [X] T317 [P] [US8] FC-24 in `.github/release/tests/cases/fc-24-additional-files.sh`
- [X] T318 [P] [US8] FC-26 in `.github/release/tests/cases/fc-26-missing-file.sh`
- [X] T319 [P] [US8] FC-27 in `.github/release/tests/cases/fc-27-tag-in-the-environment.sh`, for the settings that refuse a run on a tag (scenario 12). The run itself is tried in T358, and after a publication whose result never came back in T361
- [X] T320 [P] [US8] FC-28 in `.github/release/tests/cases/fc-28-release-branch.sh`
- [X] T321 [P] [US8] FC-45 in `.github/release/tests/cases/fc-45-complete-github-packages.sh` (scenario 10)
- [X] T322 [P] [US8] FC-46 in `.github/release/tests/cases/fc-46-some-files-stored.sh`, also with an answer that the script of T351 does not know while it compares the stored files: it stores nothing and reports "unknown" (R30). In one more run, a stored file has other content: the job stores nothing, stops and names this file (FR-043)
- [X] T323 [P] [US8] FC-47 in `.github/release/tests/cases/fc-47-lost-answer-of-the-last-file.sh`
- [X] T324 [P] [US8] FC-48 in `.github/release/tests/cases/fc-48-test-version-given-up.sh`
- [X] T325 [P] [US8] FC-49 in `.github/release/tests/cases/fc-49-number-used.sh`, also with failed jobs of a run that are repeated after another run has used the number. What GitHub itself refuses is tried in T361
- [X] T326 [P] [US8] SEC-005a in `.github/release/tests/cases/sec-005a-options-of-release-plugins.sh`, with every wrong POM that ci-and-release.md, "Tests", names for this case
- [X] T327 [P] [US8] SEC-005b in `.github/release/tests/cases/sec-005b-no-fixed-version.sh`
- [X] T328 [P] [US8] SEC-007a in `src/it/sec-007a-extension-on-github-packages/`, with the files in `docs/examples/github-packages/`
- [X] T329 [P] [US8] SEC-007b in `src/it/sec-007b-replaced-plugin/`, with a list of checksums that is right, one that names another version, and none. One more build begins with only the two lines of the plugin, as in step 3 of publication-job.md, "The list of checksums". The replaced plugin runs in none of these builds. The check with `maven-help-plugin` in step 2 stops and names the wrong checksum, and it goes on if the list has another name. The task adds `maven-help-plugin`, its libraries and their POMs to the folder of `src/it/setup-repositories/` that plays Maven Central
- [X] T330 [P] [US8] SEC-008a in `.github/release/tests/cases/sec-008a-rules-switched-off.sh`, also with incomplete rules and with rules that come from two rule sets
- [X] T331 [P] [US8] SEC-008b in `.github/release/tests/cases/sec-008b-direct-push.sh`, with a commit below the tag, one after it, and a merge that somebody has changed. In further runs, the commit below the tag lies below an earlier version that is only on GitHub Packages, directly after the commit in `HISTORY_BEGINS`, or behind more than 300 newer commits. The summary names it, or says in the last of these runs that there are older commits that it has not looked at. In every run, it says where the list begins, and it never shows the message of a commit
- [X] T332 [P] [US8] SEC-008c in `.github/release/tests/cases/sec-008c-tag-moved-before-record.sh`
- [X] T333 [P] [US8] SEC-012a in `.github/release/tests/cases/sec-012a-revoked-key.sh`, also with an expired, an extended and an unknown key and with two signatures in one file. The tagged commit and the commit with which the run has started still contain the older `KEYS`. The jobs `record` and `packages` are also repeated after the revocation, without `release`, and refuse the signature
- [X] T334 [P] [US8] SEC-012b in `.github/release/tests/cases/sec-012b-version-without-github-release.sh`
- [X] T335 [P] [US8] SEC-019a in `.github/release/tests/cases/sec-019a-library-changes-the-jar.sh`, once while the tests run and once while they are compiled
- [X] T336 [P] [US8] Write `.github/release/tests/cases/s8-01-complete-release.sh` for scenario 1 and `.github/release/tests/cases/s8-09-both-targets.sh` for scenario 9 (SC-010, SC-011)
- [X] T337 [P] [US8] Write `.github/release/tests/cases/s8-02-incomplete-release.sh` for scenario 2: a missing file, a missing signature, missing project information, a JAR without the text of the license, and a plugin JAR without the right descriptor (FR-035)
- [X] T338 [P] [US8] Write `.github/release/tests/cases/s8-04-unknown-status.sh` for scenario 4 (FR-036)
- [X] T339 [P] [US8] Write `.github/release/tests/cases/s8-05-build-again.sh` for scenario 5: two builds of one commit in different folders give the same three JARs (FR-038)
- [X] T340 [P] [US8] Write `.github/release/tests/cases/s8-06-no-namespace.sh` for scenario 6, with one run for each row of the last table in ci-and-release.md, "Results" (FR-041)
- [X] T341 [P] [US8] Write `.github/release/tests/cases/s8-11-github-packages-only.sh` for scenario 11 (FR-043)
- [X] T342 [P] [US8] Write `.github/release/tests/cases/edge-refusals-of-check.sh` for every other refusal of ci-and-release.md, "What `check` requires", and of step 1 of "What `release` does", among them an authorization by the person who has started or repeated the run or by somebody who is not a maintainer, and failed jobs that such a person repeats (FR-034), `.github/release/tests/cases/edge-decisions.sh` for every row of the decision table in "What `check` requires", each with the target and the result in the summary, and `.github/release/tests/cases/edge-other-refusals.sh` for a Maven with another SHA-512, an uploaded package that differs from the packed one or contains another version, and a GitHub Release that is not immutable
- [X] T343 [US8] Add the rules for `docs/examples/github-packages/` to `src/test/java/org/eclipse/csi/pia/project/PublicationJobRulesTest.java`, among them that Maven Central stands first, the text about a replaced version to `src/test/java/org/eclipse/csi/pia/project/DocumentedTextsTest.java`, and the version in the paths of `docs/examples/github-packages/checksums.sha1` to `src/test/java/org/eclipse/csi/pia/project/ExampleVersionsTest.java`

### Implementation for User Story 8

- [X] T344 [US8] Add the versions of `maven-gpg-plugin` and `central-publishing-maven-plugin` and the two executions `attach-finished` and `attach-signatures` of `build-helper-maven-plugin`, with the phase `none`, to `pom.xml`. Nothing else in the POM decides about a release
- [X] T345 [US8] Write `.github/release/check-pom.py` for the rules about the POM in ci-and-release.md, "What `verify` requires". It accepts only what a short list allows
- [X] T346 [P] [US8] Write `.github/release/check-files.sh` for the content of the JARs and the comparison of their checksums, `.github/release/second-build.sh` for the second build and the summary that ci-and-release.md, "What `verify` requires", describes (FR-038, FR-040), and `.github/release/install-maven.sh`, which compares the SHA-512 of Maven
- [X] T347 [P] [US8] Write `.github/release/check-signatures.sh` for step 4 of ci-and-release.md, "What `release` does", with the newest `KEYS` of `main`
- [X] T348 [P] [US8] Write `.github/release/check-source.sh` for items 1 to 6 and the two lists of ci-and-release.md, "What `check` requires", and `.github/release/check-authorization.sh` for step 1 of "What `release` does", except the repeated decision, for which `release.yml` calls the script of T349 once more
- [X] T349 [P] [US8] Write `.github/release/plan.sh` for the decision table of ci-and-release.md, "What `check` requires", also for the job `release`, which makes this decision once more (step 1 of "What `release` does"). In `check`, the script also writes the target and the result into the summary of the run
- [X] T350 [P] [US8] Write `.github/release/central.sh` for ci-and-release.md, "What `release` does": steps 6 to 10, with the documented Publisher API, and the text below the steps about a run for `github-packages` with and without the token of Maven Central, and about a version that is only completed. For such a version, the script takes the 24 files from Maven Central. If it has no immutable GitHub Release, the script first compares the commit in the name of its published upload with that of the tag (FR-035). Also write `.github/release/settings.xml` with the server ID `central-portal`, the names of the variables and no value
- [X] T351 [P] [US8] Write `.github/release/github-packages.sh` for ci-and-release.md, "GitHub Packages" (FR-042, FR-043). The script treats every answer that it does not know as "unknown" and stops (R30)
- [X] T352 [P] [US8] Write `.github/release/record.sh` for ci-and-release.md, "The GitHub Release"
- [X] T353 [US8] Write `.github/workflows/release.yml` with the inputs, the six jobs, their rights, the calls of Maven and the time limits of ci-and-release.md, "The release workflow" (FR-034 to FR-037, FR-041 to FR-043)
- [X] T354 [US8] Let the job `Workflow files` in `.github/workflows/ci.yml` run `.github/release/check-pom.py` on `pom.xml` and `.github/release/tests/run.sh`
- [X] T355 [P] [US8] Complete `docs/release.md` with every topic of ci-and-release.md, "`docs/release.md`", and with the table of the manual checks (FR-038 to FR-040). Who keeps the signing key is decided only in T359, so this entry stays open until then
- [X] T356 [P] [US8] Write `docs/examples/github-packages/publish-settings.xml`, `docs/examples/github-packages/groupId-github.txt` and `docs/examples/github-packages/checksums.sha1` as in publication-job.md, "Where Maven downloads from" and "The list of checksums". Explain in `docs/security.md` how to use a version from GitHub Packages, how to check the signature of the plugin with the newest `KEYS` of `main` and what it does not cover, that only the status `GOODSIG` counts, because `gpg --verify` ends with the exit code 0 for a revoked or expired key too, and why Maven Central is the recommended source (FR-033)
- [X] T357 [US8] Let `/speckit-security-review-branch` review the changes of Phase 10, correct what it finds, and keep the report in `.specify/extensions/security-review/docs/security-reviews/`

### Settings and first releases

These tasks need people with rights on GitHub and on Maven Central, and the official repository of
the project (plan.md, "Open Points"). No test and no other story waits for them.

- [ ] T358 [US8] By hand: This task and those up to T363 begin only when the project has moved to its official repository. At least two maintainers need one of the two roles of `MAINTAINER_ROLES` there, `admin` or `maintain`, because otherwise nobody can authorize the run of T360. If the project needs a test version before the move, its owner first adds the role `write` in `.github/workflows/release.yml`, until the move (plan.md, "Open Points"). After the move, an administrator first goes through the steps for a move in `docs/release.md`, and confirms that the old repository, if it still exists, has no environment `release` any more (SEC-013a). A maintainer repeats the checks of T026. An administrator then makes the settings for releases that `docs/release.md` lists, without the secrets: the environment `release`, the two rules for tags, and immutable releases (FR-034, FR-035). While the environment still has no secret, the administrator and another maintainer make these checks of the last table in ci-and-release.md, "Tests", and write the results with a date and a name into `docs/release.md`: FC-06, FC-27 for the first start and again after a refusal, and SEC-008. The trial on a tag uses one that is no version, because nobody can delete a tag `v*`. T359 begins only when all three have the expected result
- [ ] T359 [US8] By hand: The maintainers choose the person who keeps the signing key, and write the name into `docs/release.md`. This person creates the key as the page says, stores the revocation certificate offline, adds the public key as `KEYS` and its fingerprint to `docs/security.md` in one pull request (FR-033), and enters `GPG_PRIVATE_KEY` and `GPG_PASSPHRASE` in the environment `release`. Directly afterwards, this person deletes the exported copy of the subkey and notes this with a date and a name in `docs/release.md` (SEC-012)
- [ ] T360 [US8] By hand: Two maintainers publish a test version such as `1.0.0-beta.1` on GitHub Packages only, and use it in a sample project with the files in `docs/examples/github-packages/` (FR-043; Independent Test of Story 8)
- [ ] T361 [US8] By hand: A maintainer makes every check of the last table in ci-and-release.md, "Tests", that concerns a release or an example on its CI platform and that T358 has not made, and writes the results with a date and a name into `docs/release.md` (FC-27 after a publication whose result never came back, FC-49, SEC-004a). An example ends at the download until Maven Central has the version that it names, so T374 repeats its check with the first version there
- [ ] T362 [US8] By hand: The maintainers ask the Eclipse Foundation for access to the namespace `org.eclipse.csi` at Maven Central, which `CENTRAL_NAMESPACE` in `.github/workflows/release.yml` names. As `docs/release.md` says, the account has a second factor and, if possible, access only to the namespace of the plugin, and its token has an end date (SEC-012). The maintainers enter the two parts of the token in the environment `release`, and write into `docs/release.md` who can sign in, where the account can publish and when the token expires (FR-040, FR-041)
- [ ] T363 [US8] By hand: Two maintainers start the workflow with the target `rehearsal` and the tag of a new version such as `1.0.0-beta.2`, because `check` stops for the version of T360, which is already on GitHub Packages. After this run has ended, a person with the account at Maven Central uploads the same version without a signature on the web page and removes it after the refusal. During the run, step 6 of ci-and-release.md, "What `release` does", could remove this upload. Both results go into `docs/release.md` (Independent Test of Story 8, SC-010)

**Checkpoint**: Test versions reach GitHub Packages through the workflow. As soon as the project has
access to the namespace, a release needs no change of the code.

---

## Phase 11: Polish & Cross-Cutting Concerns

**Purpose**: What concerns several stories. The diagrams need only Phases 2 to 9 and can be drawn
before Phase 10, as plan.md orders them. Everything here except T374 comes before the first release
on Maven Central.

- [X] T364 [P] Write `src/test/java/org/eclipse/csi/pia/project/ArchitectureDocumentationTest.java`: `docs/architecture.md` contains the six diagrams of FR-044. Each one has a title and a key, every element shows its type and its task, and every arrow has a text (R32, SC-012)
- [X] T365 [P] Write `src/test/java/org/eclipse/csi/pia/project/DocumentationLinksTest.java`: every link between the pages, the examples and the sources leads to something, `README.md` links to every page in `docs/`, and each topic of FR-033 has its page
- [X] T366 Write `docs/architecture.md` with the six diagrams of FR-044 in Mermaid (R32), the units of plan.md, and how to add a PIA service, an SBOM format and a token interface
- [X] T367 Read `README.md` and every page in `docs/` against FR-045 and SC-012, and correct each name that is not invented and each statement that fits only one instance of a platform or one PIA installation
- [X] T368 [P] Enter the test of each case in the column "Test" of `specs/003-publish-sbom/red-team-findings-2026-12-28.md`, `specs/003-publish-sbom/red-team-findings-2026-12-29.md` and `specs/001-secure-token-handling/red-team-findings-2026-12-28.md`, as the [index](#index-of-the-failure-cases) names it
- [X] T369 [P] Compare `specs/003-publish-sbom/contracts/pia-sbom-upload.md` and the contract baseline in `.specify/memory/constitution.md` with the current code of PIA. If they differ, correct the contract, the mock and the plugin in one pull request, and amend the baseline as the section "Governance" of the constitution asks (FR-040)
- [ ] T370 [P] Measure the checks of the last pull requests. If they come close to 15 minutes, raise the number of samples that `maven-invoker-plugin` in `pom.xml` runs at the same time (002, SC-002)
- [X] T371 Go through sections 1 to 5 of `specs/003-publish-sbom/quickstart.md`, section 2 with all three pairs of Java and Maven, section 5 without the run on GitHub, which is a part of T363, and correct what does not work as written
- [X] T372 Let `/speckit-security-review-audit` review the complete code before the first release on Maven Central, correct what it finds, and keep the report in `.specify/extensions/security-review/docs/security-reviews/`
- [x] T373 By hand: The owner decides the points of plan.md, "Open Points". Decided on 2026-12-30. The answers also stand in the accepted risks of `specs/001-secure-token-handling/spec.md` and `specs/003-publish-sbom/spec.md`, and in the record of the missing red team for 002 in `specs/003-publish-sbom/plan.md`, "Constitution Check". T023 and T024 take them over into `SECURITY.md` and `docs/maintaining.md`
- [ ] T375 By hand: A maintainer makes the checks that name Story 3 of 002 in the last table of ci-and-release.md, "Tests", and writes the results with a date and a name into `docs/release.md` (002, Story 3, scenarios 4 to 6). They can begin directly after T026. They wait for the weekly run of Dependabot and for an alert, so no other task waits for them. After a move of the repository, the maintainer repeats them
- [ ] T374 By hand: If the project has moved to another repository since T358, the maintainers first go through the steps for a move in `docs/release.md`, repeat the checks by hand in the new repository, those of T358 before the first secret is entered there, and confirm that the old one, if it still exists, has no environment `release` any more (SEC-013a). As soon as the project has access to the namespace, two maintainers release a test version such as `1.0.0-rc.1` on Maven Central, as `docs/release.md` says (Story 8, scenario 1), and a maintainer repeats the checks of T361 that have ended at the download. After that, and before version 1.0.0, a person who does not know the plugin follows the documentation for one CI platform and publishes the SBOM of a registered project in under 30 minutes, without a script, a password or an API key (SC-006; 001, SC-005). The results go into `docs/release.md`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: Needs nothing.
- **Foundational (Phase 2)**: Needs Phase 1 and blocks Stories 1 to 7. Its sections about the mock,
  the checks of 002, and `text` and `json` do not need each other. After them, `transport` comes
  before `identity`, and `identity` before `service`. The section about SBOM files needs only
  `json`.
- **User stories (Phases 3 to 10)**: See below.
- **Polish (Phase 11)**: T364 and T366 need Phases 2 to 9. T365 and T367 need all pages. T375 needs
  only T026 and can begin directly after it. All tasks of this phase except T374 come before the
  first release on Maven Central.

### User Story Dependencies

| Story | Needs | Why |
| --- | --- | --- |
| US3 (P1) | Phase 2 | The options, the activation and the end of the build are the base of every other story |
| US1 (P1) | US3 | It publishes at the end of the build, and only where US3 allows it |
| US2 (P1) | US1 | It needs a publication that can present a token |
| US4 (P1) | US1 | It needs an upload that can fail |
| US5 (P2) | US1, US4 | Several SBOMs need the summary of US4 |
| US6 (P2) | US1, US2 and US5 | The dry run shows what they select. Only T269 and T271 need US5, and only T268 and T269 need US2, for the option `tokenSource` |
| US7 (P2) | US5, and US2 for the documented jobs | Its parent POM serves projects with several modules |
| US8 (P3) | Phase 1, the first two sections of Phase 2, and US2 for the example with GitHub Packages and for `docs/security.md` (T328, T329, T343, T356, T359). T358 needs T357, because its checks start `release.yml`, and the move to the official repository. T360 needs the MVP, and T361 also US7, because it tries every example on its CI platform | The workflow and its scripts do not use the code of the plugin |

Three rules of T123 are stricter than the finished plugin until a later task removes them. They keep
every checkpoint safe:

- Until T261, only a project with the position `SINGLE` can select SBOMs. A module that is started
  alone, for example with `-pl`, does not have it, and neither does a project whose parent POM lies
  in the same checkout.
- Until T262, a pattern is refused.
- Until T298, a name or a version that the project does not set itself is refused, not only
  ignored. In an entry of a module, however, T262 already drops what the module only inherits.

### Within Each User Story

- The tests of a phase come first, and they fail before the code exists. A test that passes at once
  proves nothing: it needs a wrong version, or a run without the protection.
- After them come the data, the rules, the messages, the connection to Maven and the documentation,
  in this order.
- A pull request can take a test and its code out of the two lists together. It always contains the
  test, the code and the page of the documentation for one behavior.
- `mvn verify` passes at the end of each phase. A test that belongs to a later phase does not exist
  before. If a unit test names every rule, row or fact of a document, it covers those that the code
  of its phase has. The later tasks that add the others also bring their tests.
- Some messages exist in a first form when a test of an early phase looks for them: the list of all
  problems with T086 (T071), and the step, the class and the place of an error that nobody has
  foreseen with T087 and T088 (T080 and T116). T125, T216 and T217 complete them.
- The tasks for a security review name what plan.md, "Constitution Check", asks for. A pull request
  that touches one of the listed parts needs its review before it is merged, so the review of a
  phase can consist of several. Without an argument, `/speckit-security-review-branch` compares the
  current commit with `main`. This is right on the branch of a pull request. For changes that are
  already on `main`, this comparison is empty, and the report then has no findings. In this case,
  the command gets two arguments, first `main` and then the last commit before these changes. The
  report names both commits by their full SHA. A task for a review is done when its reports together
  cover every change of its phases. If a review finds a weakness in a version that others can
  already download, `docs/maintaining.md`, "Answer a report of a weakness", applies.

### Parallel Opportunities

- Tasks with the mark [P] that follow each other below the same heading can run at the same time,
  above all the sample builds. No two of them share a file.
- In Phase 2, one person can write the mock, a second one the checks of 002, and a third one `text`,
  `json` and the shared parts. The code that handles the token (`transport`, `identity`, `service`)
  is merged only after T025, when the rule for `main` asks for an approval.
- After US1, US2 and US4 can run at the same time. After US2 and US5, so can US6 and US7. Tasks of
  two such stories that change the same file still follow each other: `Report.java`,
  `Publication.java`, `EndOfBuild.java`, `TokenFailure.java`, `DocumentedTextsTest.java` or
  `docs/publishing.md`.
- US8 can begin after the first two sections of Phase 2, next to all other stories. The same rule
  holds for the files that it shares with them, above all `pom.xml`, `ci.yml` and
  `docs/security.md`.

---

## Parallel Example: User Story 3

```text
T066  src/it/s3-01-not-enabled/
T068  src/it/s3-03-skip/
T075  src/it/fc-10-undefined-skip/
T063  OptionsTest.java
T081  OptionValue.java and T082 Problem.java, after the tests
```

## Parallel Example: User Story 1

```text
T092  ConnectionSettingsTest.java
T093  SelectionTest.java
T095  src/it/s1-01-direct-call/
T109  src/it/fc-02-second-differs/
T119  src/it/sec-022b-other-name/
```

## Parallel Example: User Story 2

```text
T133  src/it/s2-01-token-request/
T134  src/it/s2-02-variable-and-file/
T179  Example and page for GitHub Actions, T180 for GitLab CI, T181 for Jenkins and T182 for any other platform, after the code
```

## Parallel Example: User Story 4

```text
T189  ProxyLoginTest.java
T191  src/it/s4-01-no-answer/
T195  src/it/s4-05-redirect/
T201  src/it/fc-35-lost-answer/
T218  docs/troubleshooting.md, T219 docs/options.md and T220 docs/publishing.md, after the code
```

## Parallel Example: User Story 5

```text
T222  FilePatternTest.java
T223  RootProjectTest.java
T231  src/it/s5-08-parallel/
T250  src/it/fc-16-one-of-three/
T260  FilePattern.java and T261 RootProject.java, after the tests
```

## Parallel Example: User Story 6

```text
T268  src/it/s6-01-dry-run/
T269  src/it/s6-02-same-errors/
T272  src/it/fc-30-dry-run-wins/
```

## Parallel Example: User Story 7

```text
T281  src/it/s7-06-profile/
T285  src/it/fc-17-whole-product/
T286  src/it/fc-29-variable-values/
T300  docs/examples/parent-pom.xml, T301 docs/examples/company/ and T302 docs/examples/staged-release.yml, after the code
```

## Parallel Example: User Story 8

```text
T310  fc-05-not-merged.sh
T315  fc-20-changed-file.sh
T321  fc-45-complete-github-packages.sh
T348  check-source.sh, T349 plan.sh and T352 record.sh, after the tests
```

---

## Implementation Strategy

### MVP First

The MVP is more than one story, because an upload that nobody asked for cannot be taken back, and
one without a message about its result leads to duplicates:

1. Phases 1 and 2: the project, its checks and the shared parts.
2. Phase 3 (US3): the plugin cannot publish by accident.
3. Phase 4 (US1): it publishes the SBOMs of a project with a single module.
4. Phase 5 (US2): documented jobs for every CI platform.
5. Phase 6 (US4): a message for every failure.
6. **Stop and validate**: section 4 of quickstart.md against the mock.

### Incremental Delivery

1. The MVP helps projects with a single module.
2. Phase 7 (US5) adds projects with several modules.
3. Phase 8 (US6) completes the dry run.
4. Phase 9 (US7) lets a parent POM offer the publication to many projects.
5. Phase 10 (US8) adds the release workflow. If its scripts and settings are ready earlier, a test
   version can go to GitHub Packages after any checkpoint from the MVP on. A release contains
   everything that is on `main` when its version is set. At this moment, each of US5, US6 and US7 is
   either complete there or not begun, and every change there has had its security review.
6. Phase 11 completes what the first version on Maven Central needs, and ends with this version.

### Parallel Team Strategy

With three developers:

1. All of them complete Phases 1 and 2, one section each.
2. One of them continues with US3 and US1. A second one begins US8. The third one prepares the tests
   of US2.
3. After US1, two of them take US2 and US4. The one with US4 continues with US5. After US2 and US5,
   two of them take US6 and US7.

---

## Index of the Failure Cases

SEC-015a, SEC-018a and SEC-022a have two parts, because they concern code of two phases. FC-13 and
FC-31 get a second build later, which proves that the three SBOMs arrive without the mistake. FC-06,
FC-27, FC-49, SEC-004a and SEC-013a are also checked by hand in T186, T358, T361 or T374.

| Case | Task | Case | Task | Case | Task | Case | Task |
| --- | --- | --- | --- | --- | --- | --- | --- |
| FC-01 | T108 | FC-29 | T286 | 001-FC-08 | T151 | SEC-009a | T018 |
| FC-02 | T109 | FC-30 | T272 | 001-FC-09 | T162 | SEC-010a | T166 |
| FC-03 | T110 | FC-31 | T079, T247 | 001-FC-10 | T156 | SEC-011a | T287 |
| FC-04 | T111 | FC-32 | T252 | 001-FC-11 | T114 | SEC-011b | T255 |
| FC-05 | T310 | FC-33 | T253 | 001-FC-12 | T115 | SEC-011c | T256 |
| FC-06 | T311 | FC-34 | T254 | 001-FC-13 | T205 | SEC-011d | T288 |
| FC-07 | T312 | FC-35 | T201 | 001-FC-14 | T206 | SEC-011e | T257 |
| FC-08 | T313 | FC-36 | T202 | 001-FC-15 | T157 | SEC-011f | T289 |
| FC-09 | T314 | FC-37 | T203 | 001-FC-16 | T158 | SEC-011g | T258 |
| FC-10 | T075 | FC-38 | T112 | 001-FC-17 | T159 | SEC-012a | T333 |
| FC-11 | T076 | FC-39 | T204 | SEC-001a | T171 | SEC-012b | T334 |
| FC-12 | T077 | FC-40 | T113 | SEC-001b | T172 | SEC-013a | T309 |
| FC-13 | T078, T246 | FC-41 | T290 | SEC-001c | T294 | SEC-015a | T080, T116 |
| FC-14 | T248 | FC-42 | T291 | SEC-001d | T295 | SEC-015b | T210 |
| FC-15 | T249 | FC-43 | T292 | SEC-002a | T173 | SEC-015c | T117 |
| FC-16 | T250 | FC-44 | T293 | SEC-003a | T153 | SEC-016a | T031 |
| FC-17 | T285 | FC-45 | T321 | SEC-004a | T154 | SEC-016b | T032 |
| FC-18 | T251 | FC-46 | T322 | SEC-004b | T165 | SEC-016c | T033 |
| FC-19 | T305 | FC-47 | T323 | SEC-005a | T326 | SEC-018a | T145, T211 |
| FC-20 | T315 | FC-48 | T324 | SEC-005b | T327 | SEC-019a | T335 |
| FC-21 | T316 | FC-49 | T325 | SEC-006a | T207 | SEC-020a | T163 |
| FC-22 | T306 | 001-FC-01 | T147 | SEC-006b | T208 | SEC-020b | T167 |
| FC-23 | T307 | 001-FC-02 | T148 | SEC-006c | T209 | SEC-021a | T174 |
| FC-24 | T317 | 001-FC-03 | T164 | SEC-007a | T328 | SEC-021b | T160 |
| FC-25 | T170 | 001-FC-04 | T149 | SEC-007b | T329 | SEC-022a | T118, T259 |
| FC-26 | T318 | 001-FC-05 | T150 | SEC-008a | T330 | SEC-022b | T119 |
| FC-27 | T319 | 001-FC-06 | T155 | SEC-008b | T331 | SEC-022c | T120 |
| FC-28 | T320 | 001-FC-07 | T169 | SEC-008c | T332 | SEC-023a | T212 |

---

## Notes

- Commit after each task, or after a test together with its code. Every commit on `main` comes
  through a pull request that has passed all checks that exist at this point. From T025 on, another
  maintainer has also approved it (plan.md, "Complexity Tracking", entry 7).
- Stop at a checkpoint to validate the story on its own.
- If a test shows that a document is wrong, correct the document in the same pull request. The
  specifications win over the plan, and the code of PIA over all of them.
- Do not add an option, a message or a rule that no document asks for.
- The documentation and the examples use only invented names (FR-045).
