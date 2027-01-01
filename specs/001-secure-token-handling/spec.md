# Feature Specification: Secure Handling of the CI Identity Token

**Feature Branch**: `001-secure-token-handling`

**Created**: 2026-12-27

**Status**: Draft

**Input**: User description: "What would be the best way to secure the token?"

## User Scenarios & Testing *(mandatory)*

To publish to PIA, a CI job presents an identity token that proves which project it belongs to.
Anyone who obtains that token can publish in the project's name until it expires, because PIA
accepts the same token any number of times during its lifetime. This feature defines how the plugin
obtains, uses and protects the token, and which CI setup it recommends.

### User Story 1 - Publish from a small job that alone can get the token (Priority: P1)

A maintainer splits the CI pipeline in two. The first job builds and tests the project and produces
the SBOM. The second job calls only the publication, with the project's existing POM: the plugin
checks the configuration and the SBOM, asks the CI platform for a token, sends it to PIA and forgets
it. The build and the tests never run where a token is available. Only the Maven extensions that the
project uses, and the libraries that a POM adds to this plugin, still run in the second job
(AR-001).

**Why this priority**: Any code running in a job that can get a token can publish for the project,
and the plugin cannot prevent that. Separating the publication is therefore the most effective
protection. PIA's threat model gives the same advice to projects that publish from GitLab (§1.13).

**Independent Test**: On GitHub Actions, run the publication job alone against a test PIA that has
its own audience, with an SBOM produced by another job. The publication succeeds, the build job
cannot get a token, and the token is requested only after the local checks.

**Acceptance Scenarios**:

1. **Given** an SBOM produced by an earlier job and a publication job that may request a token,
   **When** the publication runs on its own, **Then** it succeeds without compiling or testing the
   project and without any stored password or API key.
2. **Given** a missing or invalid SBOM, **When** the publication runs, **Then** it fails before any
   token is requested.
3. **Given** two SBOMs to publish, **When** the publication runs, **Then** each call to PIA uses its
   own token, requested just before that call and for the configured audience only.
4. **Given** a job that may not request a token, **When** the publication runs, **Then** nothing is
   sent, the build fails, and the message says how to allow the request, in the publication job
   only.
5. **Given** an ordinary local build, a dry run or a skipped publication, **When** it runs, **Then**
   no token is requested or read.
6. **Given** a build that has altered its workspace, its cache or its local Maven repository,
   **When** the publication runs, **Then** it uses nothing from the build except the SBOM.

---

### User Story 2 - Keep the token secret whatever happens (Priority: P1)

A maintainer investigates a failed publication, turns on the most detailed logs and shares them in a
public issue. Neither the token nor the credential used to request it can be found in the logs, the
error messages or the files that the build leaves behind.

**Why this priority**: The logs of open source projects are often public, and a token found there
can be used until it expires.

**Independent Test**: Run successful and failing publications with a recognizable test token and the
most detailed logs, then search for that token in everything the build produced.

**Acceptance Scenarios**:

1. **Given** the most detailed Maven logs, **When** a publication succeeds, or fails for any
   documented reason, **Then** neither the token nor the credential used to request it appears in
   the output, the reports or the files produced.
2. **Given** a network trace that would print the token, **When** the publication starts, **Then**
   it stops before it obtains a token and explains how to disable the trace.
3. **Given** a PIA address without encryption, or a server whose identity cannot be verified,
   **When** the publication runs, **Then** no token is sent.
4. **Given** a PIA address that redirects elsewhere, **When** the plugin calls it, **Then** the
   token is not sent to the new address and the message reports the redirect.
5. **Given** a response from PIA that contains another address, **When** the plugin reports it,
   **Then** it does not send the token there.
6. **Given** a token that the plugin requested itself, **When** the publication has ended, **Then**
   no other part of the build can find that token in anything the plugin left behind.
7. **Given** a call that has reached a server and failed, **When** the plugin reports it, **Then**
   it obtains no other token in that run, and the message names the address that received the token
   and says that the token stays valid until it expires.

---

### User Story 3 - Supply a token on any other platform (Priority: P2)

On GitLab, Jenkins or a platform that the plugin does not know, the CI configuration provides the
token. The maintainer tells the plugin where to find it, by naming a file or an environment
variable. The token itself never appears in the project's configuration.

**Why this priority**: Many projects build on GitLab or Jenkins, and most platforms deliver tokens
this way. It comes second because it relies on the same separate publication as Story 1.

**Independent Test**: With no support specific to the platform, publish once with the token in a
file and once with the token in a variable. The mock PIA receives it both times.

**Acceptance Scenarios**:

1. **Given** a configuration that names a token file, **When** the publication runs, **Then** the
   file is read just before each call and is left unchanged.
2. **Given** a token in the environment variable that the configuration names, or in the default
   variable if it names no source, **When** the publication runs, **Then** it succeeds in the same
   way.
3. **Given** the same GitLab CI configuration on gitlab.com, gitlab.eclipse.org and another
   instance, **When** the publication runs, **Then** the plugin behaves identically on each of them.
4. **Given** a named file or variable that is missing or empty, **When** the publication runs,
   **Then** nothing is sent, the message gives the expected name, and no other source is tried.
5. **Given** a configuration that contains the token instead of a name, **When** the publication
   runs, **Then** it fails without repeating the token and warns that the token may already be
   exposed.

---

### User Story 4 - Stop a wrong token before it leaves the build (Priority: P2)

A maintainer points the plugin at the wrong variable, which holds a deployment password or a token
meant for another service. The plugin notices and sends nothing.

**Why this priority**: The plugin accepts a token from any source, so a simple configuration mistake
could otherwise hand another secret to PIA.

**Independent Test**: Publish once with a password-like value and once with a token for another
audience. The mock PIA receives no request.

**Acceptance Scenarios**:

1. **Given** a value that is not an identity token, **When** the publication runs, **Then** no
   request is sent and the message shows no part of the value.
2. **Given** a token issued for another audience, **When** the publication runs, **Then** no request
   is sent, and the message gives the expected and the actual audience and nothing else from the
   token.
3. **Given** a token for the right audience from a platform that PIA does not accept, **When** the
   publication runs, **Then** the token is sent and PIA's rejection is reported.
4. **Given** an audience that names another host than the PIA address, **When** the publication
   runs, **Then** the plugin shows both and warns before it obtains a token.

---

### Edge Cases

- **The token expires before the call.** A requested token is new for each call, and a token file is
  read again each time. A variable cannot be renewed: PIA rejects the expired token, and the message
  lists expiry as a possible cause.
- **Several SBOMs are published with one supplied token.** The same token is presented each time,
  which PIA accepts today. If PIA starts refusing tokens that were already used (PIA issue #9),
  these projects will need one token per SBOM.
- **Several sources are available.** The source chosen in the configuration is used, even if the job
  could also request a token.
- **The token has several audiences.** It is accepted if PIA's audience is one of them. The
  documentation recommends a token for PIA alone, because each service that receives a shared token
  could use it with the others.
- **The file or variable ends with a line break or spaces.** They are ignored.
- **The platform's token service is slow or unavailable.** The plugin retries a limited number of
  times, then fails without calling PIA.
- **The pipeline runs for a pull request or an unprotected branch.** The documented examples do not
  publish, because this code may not have been reviewed.
- **Other code in the same job looks for the token.** The plugin cannot prevent this. Only a
  separate publication can (FR-018).

## Requirements *(mandatory)*

### Functional Requirements

**Obtaining the token**

- **FR-001**: The plugin MUST be able to obtain a token in three ways: by requesting it from the CI
  platform, by reading a file, or by reading an environment variable.
- **FR-002**: The plugin MUST use the way chosen in the configuration. If none is chosen, it MUST
  request the token when the platform offers this to the job, and otherwise read a documented
  default variable. If the way used yields no token, the plugin MUST fail and MUST NOT try another.
- **FR-003**: The plugin MUST request a token for the configured audience only. Before it obtains a
  token, it MUST show the configured PIA address and audience, and MUST warn when the audience names
  another host than the address.
- **FR-004**: The plugin MUST obtain a token only when every local check has passed and a call to
  PIA is about to be made. Ordinary local builds, such as `mvn verify` or `mvn install`, dry runs
  and skipped publications MUST NOT obtain one.
- **FR-005**: The plugin MUST obtain the token again for each call to PIA, so that a token it
  requests is never used twice.
- **FR-006**: The configuration MUST hold only the name of the file or variable, never the token. If
  the plugin finds a token in place of a name, it MUST stop, MUST NOT repeat the value, and MUST
  warn that Maven may already have printed it.

**Keeping the token secret**

- **FR-007**: The token and the credential used to request it MUST NOT appear in build output at any
  level of detail, in error messages, in reports or in files.
- **FR-008**: If a network trace that would print the token is enabled, the plugin MUST stop before
  it obtains a token and MUST explain how to disable the trace.
- **FR-009**: The plugin MUST keep a token only for the call it was obtained for. It MUST NOT write
  it to disk, pass it to another program, or leave it where other parts of the build can read it.
- **FR-010**: The plugin MUST only read a token file. It MUST NOT copy, change or delete it.
- **FR-011**: Messages MAY show the audience of a token but MUST NOT show anything else it contains,
  because tokens can hold personal data such as an email address.

**Sending the token**

- **FR-012**: Before each call, the plugin MUST check that the value has the form of an identity
  token and that the configured audience is one of its audiences. Otherwise it MUST NOT send
  anything.
- **FR-013**: The plugin MUST NOT refuse a token for any other reason, such as its platform, its
  issuer or its expiry. That decision belongs to PIA.
- **FR-014**: The token MUST be sent only to the configured PIA address, and the credential used to
  request it only to the CI platform's token service. Both connections MUST be encrypted and MUST
  verify the server's identity. The only exception is an explicit opt-in for a test server on the
  same machine.
- **FR-015**: The plugin MUST NOT follow a redirect on these connections, or send a token to an
  address that PIA returns.

**Failing safely**

- **FR-016**: If a token cannot be obtained or fails the check, the plugin MUST NOT publish
  anything. The message MUST say which way was used, what was wrong and how to correct it. If the
  job may not request a token, the message MUST say that this permission belongs only in the
  publication job. Once a call has reached a server and failed, the plugin MUST NOT obtain another
  token in that run, and the message MUST name the address that received the token and say that the
  token stays valid until it expires.

**Limiting who can reach the token**

- **FR-017**: The publication MUST be able to run on its own, on an SBOM produced earlier, without
  compiling or testing the project.
- **FR-018**: The documentation MUST recommend a dedicated publication job that calls the
  publication goal directly, with an example for GitHub Actions, GitLab CI, Jenkins and a platform
  that the plugin does not know. In each of these examples:
  - the publication MUST run where no build code has written or is running: it shares no agent,
    workspace, local Maven repository or cache with the build, and takes only the SBOM from it, as
    data;
  - the project's existing POM MUST be used, with a fixed version of this plugin;
  - the publication MUST run only from the protected main branch, protected release branches and
    protected tags;
  - the token MUST live as briefly as the platform allows;
  - on Jenkins, a Jenkinsfile from an unreviewed pull request MUST NOT run.
- **FR-019**: The documentation MUST also:
  - rank the three ways of obtaining a token by exposure;
  - state that publishing from the main build is possible but exposes the token to all the code that
    the build runs;
  - present a small dedicated POM without a parent as a good practice, not as a requirement: placed
    where Maven does not load the project's `.mvn/extensions.xml`, it keeps the extensions of the
    project and its parents, and the libraries that they add to this plugin, away from the token;
  - say that a merge to the protected main branch is enough to publish;
  - ask for a separate audience for every test server;
  - state the limits listed under Assumptions and Accepted Risks, next to the examples they concern.

### Key Entities

- **Identity token**: a short-lived proof, issued by the CI platform to a job, of which project the
  job belongs to. Whoever holds it can use it until it expires.
- **Audience**: the identifier of the service a token is meant for. PIA installations that keep
  PIA's default share the same audience, and a token sent to one of them is then valid at the
  others.
- **Token source**: the way the plugin gets the token. From least to most exposed to accidental
  disclosure: requested by the plugin, read from a file, read from an environment variable. None of
  them protects the token from other code in the same job.
- **Request credential**: what some platforms give a job so that it can ask for tokens. It is more
  sensitive than a token, because it can obtain tokens for any audience.
- **PIA installation**: the address that the project has configured, with its audience. If the
  project has configured no audience, 003, FR-006 says which one counts.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: With the most detailed logs, for successful publications and for every documented
  failure, the token and the credential used to request it are found 0 times in the output, reports
  and files of the build.
- **SC-002**: 100% of the values that are not a token for the configured audience are stopped before
  PIA receives a request.
- **SC-003**: Ordinary local builds, dry runs, skipped publications and publications stopped by a
  local check obtain 0 tokens.
- **SC-004**: In every documented example of a dedicated publication job (FR-018), 0 goals of other
  plugins and 0 tests run where the token can be obtained. Besides Maven, this plugin and the pinned
  CI steps of the example, only the extensions and libraries covered by AR-001 run there. On
  Jenkins, other jobs can also get a token (AR-002).
- **SC-005**: A maintainer whose project is already registered in PIA can set up a secure
  publication from an example in under 30 minutes, without creating or storing a password or API
  key.
- **SC-006**: For 100% of the documented token failures, the message gives the cause and the
  correction without more detailed logs.
- **SC-007**: The publication succeeds on a platform that the plugin does not know, with 0 changes
  to the plugin.

## Assumptions

- Separating the publication from the build is recommended, not enforced. A project may publish at
  the end of its main build and accept the extra exposure.
- The constitution (Principle I) allows the plugin to read a token file that the CI platform or its
  configuration provides. A file is preferred to a variable, because every program that the job
  starts inherits its variables.
- The plugin cannot protect a token from other code in the same job, or from someone who can read
  the memory of the build. Such code includes Maven extensions that the project declares, inherits
  from a parent POM or lists in `.mvn/extensions.xml`, and libraries that the project or a parent
  POM adds to this plugin.
- The build still decides what the SBOM contains. A separate publication protects the token, not the
  content of the SBOM.
- PIA checks neither the branch nor the workflow that asks for a token. Everyone with write access
  to the repository can therefore publish.
- On Jenkins, PIA accepts only tokens issued by the whole instance. Every job on the instance, and
  everyone who can change one, can therefore publish for the project. A credential limited to a
  folder is refused.
- PIA accepts a token any number of times until it expires. Preventing this is PIA's task (PIA issue
  #9).
- The CI platform sets the token's lifetime: a few minutes on GitHub Actions, the job's timeout on
  GitLab CI (5 minutes if none is set), and one hour by default on Jenkins.
- The default variable name follows PIA's documentation, which uses `PIA_ID_TOKEN` for GitLab CI.
- The plugin does not run a platform's own command to get a token. Where a platform offers only a
  command, a step in the CI configuration runs it and supplies the result.
- The choice of SBOMs, the data sent with them and the handling of PIA's answers belong to a
  separate specification for SBOM publication. Here, "call to PIA" means any call that presents the
  token.
- The project is registered in PIA, and the CI platform can issue a token for PIA's audience.

## Accepted Risks

- **AR-001**: Maven extensions that the project declares, inherits from a parent POM or lists in
  `.mvn/extensions.xml` run in the publication job and can take the token. This includes plugins
  marked as extensions, even if none of their goals is called. The same applies to libraries that
  the project or a parent POM adds to this plugin as a `<dependency>`. Accepted because projects
  will most likely publish with their existing POM. A profile that the job does not activate adds
  neither an extension nor a library. The dedicated POM described in FR-019 avoids the risk; it is
  documented as a good practice only.
  Sources: red team finding F-002, 2026-12-28; for the libraries, finding SEC-020 of the security
  review of the plan, 2026-12-29.
  Responsible: the maintainers of the plugin, who review it with every pull request (decision of the
  owner, 2026-12-30). The risk ends when the dedicated POM becomes a requirement, or when Maven can
  run a goal without the extensions and the libraries that a project adds.
- **AR-002**: On Jenkins, every job on the instance can get a token and publish for the project.
  Accepted until PIA accepts tokens limited to a folder. The documentation states this next to the
  Jenkins example (FR-019). Source: red team finding F-004, 2026-12-28.
  Responsible: the maintainers of the plugin, who review it with every pull request (decision of the
  owner, 2026-12-30).
