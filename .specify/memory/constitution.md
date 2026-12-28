# PIA Maven Plugin Constitution

The PIA Maven Plugin connects Maven builds to the Eclipse Foundation Project Identity Authority
(PIA). Its first use case is publishing existing CycloneDX SBOMs from CI with OIDC trusted
publishing, without custom upload scripts. It is designed to work from any CI platform that can
issue OIDC tokens to its jobs and with any PIA installation, and to accommodate services that PIA
adds later.

The key words MUST, MUST NOT, SHOULD and MAY are used as defined in RFC 2119. A deviation from a
SHOULD requires a written justification in the plan or pull request.

## Core Principles

### I. Security and Trusted Publishing

- The plugin MUST authenticate to PIA only with an OIDC identity token issued to the CI job.
- The trusted publishing flow MUST NOT require long-lived API keys, CI access tokens or credentials
  for the services behind PIA.
- Tokens MUST carry the audience expected by the target PIA installation. When the plugin requests a
  token, it MUST request that audience. When the CI configuration supplies the token, the audience
  is set there, and the documentation MUST say so.
- Before sending a token, the plugin MUST check that it has the form of a signed JWT and that its
  audience includes the configured one. Otherwise it MUST NOT send it. This keeps other secrets, and
  tokens meant for other services, from being disclosed to PIA. It is not a verification of the
  token, which remains PIA's task.
- The plugin MUST obtain tokens as late as practical, hold them only in memory, and never write them
  to disk. It MAY read a token file that the CI platform or its configuration provides.
- The plugin MUST NOT accept a token as a parameter value, because Maven prints those values in
  debug output. A parameter MAY name the environment variable or file that holds the token.
- Identity tokens, and any credential used to request them, MUST NOT appear in logs (including
  debug output), exceptions, Maven output or reports.
- Identity tokens MUST be sent only to the configured PIA endpoint. A credential used to request a
  token MUST be sent only to the CI platform's token service.
- The PIA endpoint MUST be set explicitly, in the plugin configuration or in a documented
  environment variable, and MUST NOT come from SBOM content or a server response. The plugin
  configuration MUST take precedence over the variable, so that a project that sets its endpoint in
  its POM keeps control of where its tokens go. Before it obtains a token, the plugin MUST show the
  endpoint and which of the two it came from.
- Communication with PIA and with a CI platform's token service MUST use HTTPS with certificate
  validation. Plain HTTP MUST require an explicit opt-in and be limited to loopback addresses for
  local testing.
- The plugin MUST NOT follow redirects on requests that carry a credential.
- Token verification, workload matching, event restrictions and authorization belong to PIA. The
  plugin MUST NOT reimplement them, or present environment variables, Maven coordinates or
  unverified token claims as proof of identity.
- The plugin MUST NOT bypass PIA or fall back to direct access to a service behind it.
- If identity acquisition or authorization fails, the plugin MUST NOT publish.

Rationale: PIA has no replay protection, so a leaked token is usable until it expires.

### II. Maven Lifecycle Integration

- Functionality MUST be exposed as standard Maven goals with documented lifecycle semantics.
  Publication MUST NOT require custom shell scripts.
- Publication MUST be activated explicitly in the consuming project's POM, directly or through an
  inherited parent or profile.
- The plugin MUST publish an existing SBOM file. It MUST NOT generate, enrich or rewrite SBOMs;
  projects remain free to choose how they produce them.
- Integration with the CycloneDX Maven plugin MUST work through its output files. Adoption in a
  parent POM that already runs that plugin, such as the EE4J parent used by Jakarta EE projects,
  MUST need only the addition of this plugin and its configuration.
- The default publication phase MUST be documented and MUST come after SBOM generation in the
  supported setups. Consumers MUST be able to bind the goal to another phase.
- The publication goal MUST also be able to run on its own against a previously generated SBOM, so
  that a project can publish from a small job separate from its build.
- An ordinary local build MUST NOT upload anything.
- In a multi-module build, only explicitly selected SBOMs MUST be published, each at most once per
  build. Module-level SBOMs MUST NOT be published by default.
- All selected SBOMs and their configuration MUST be validated before the first upload. Nothing MUST
  be uploaded if a required SBOM is missing or an earlier part of the build has failed.
- When several SBOMs are published and one fails, the plugin MUST report which were accepted, which
  failed, and which were not attempted. It MUST NOT claim atomicity that PIA does not provide.
- The plugin MUST provide its own skip option and document how it interacts with standard Maven
  skip properties.

Rationale: projects adopt the plugin only if it fits their existing build, and an upload cannot be
undone through PIA.

### III. PIA API Contract

- The current PIA implementation is the authoritative contract. Endpoints, authentication
  mechanisms, payload fields and token claims MUST NOT be invented or assumed.
- The plugin MUST work with any PIA installation. The Eclipse Foundation's endpoint and audience
  MUST NOT be built-in defaults; they belong in the configuration of the projects, or of the CI
  environments, that use its installation.
- Every service integration MUST cite the PIA endpoint that it calls. It need not repeat the PIA
  version: the contract baseline records the one that was last checked. Users MUST NOT have to
  specify a PIA version, because it depends on the installation that they call.
- Product name and version MUST be configurable, with documented defaults derived from Maven project
  metadata. Documentation MUST state that the product name has to match a product registered in PIA.
- The plugin MUST expose the "latest version" flag, because PIA treats uploads as latest unless told
  otherwise.
- The plugin MUST respect PIA's authorization scope, which is the project that PIA resolves from the
  token (an Eclipse Foundation project in the current implementation). It MUST NOT suggest that a
  repository can publish to arbitrary products.
- Authentication or authorization rejections, request validation errors, backend errors and
  transport errors MUST be reported as distinct categories. Where PIA uses one status for several
  causes, the plugin MUST report the ambiguity and MUST NOT guess. For a rejected token, the
  reported causes MUST include a CI platform or instance that the installation does not accept.
- Program logic MUST NOT depend on the wording of PIA error messages.
- A successful response MUST be reported as "accepted", never as "processed".
- The plugin MUST NOT send an identity token to a URL returned by PIA, including the polling URL.
- Shared concerns (identity, transport, error handling) MUST be generic. Service-specific payloads
  and rules MUST stay in the service that needs them. Support for a future PIA service MUST NOT be
  added before PIA implements it. CI platforms follow Principle IX instead.

Rationale: a client that guesses at its server's behavior breaks silently when the server changes.

### IV. Reliability and Predictable Behavior

- Connection and request timeouts MUST be bounded, configurable and documented.
- Automatic retries MUST be bounded and limited to failures where the upload request provably did
  not reach PIA, or to token acquisition.
- Authentication, authorization and validation failures MUST NOT be retried automatically.
- A timeout or lost connection after sending, a 500 or a 502 MUST be treated as an unknown outcome.
  The error MUST warn that the SBOM may have been stored and that a retry may duplicate it.
- Error messages MUST name the failing step and a corrective action, and include PIA's request ID
  when available. Remote response content MUST be sanitized and truncated before display.
- Publication failures MUST fail the build by default. Any lenient mode MUST be opt-in, documented,
  and still report the failure visibly.
- A dry-run mode MUST validate local configuration and SBOM files without contacting PIA,
  requesting a token or exposing credentials.

Rationale: PIA states that retrying after certain server errors is unsafe, and it offers no
idempotency mechanism.

### V. Maintainability and Compatibility

- The project MUST follow Maven plugin conventions and established Java practices.
- Maven integration, token acquisition, service handling and PIA communication MUST be separate
  units that can be tested independently.
- Runtime dependencies MUST be kept to a minimum. Each new one MUST be justified in its plan or pull
  request.
- Supported Java and Maven versions MUST be documented.
- The project MUST use Semantic Versioning. Goal names, parameters, user properties, documented
  environment variables, defaults and default phase bindings are public API; an incompatible change
  to them requires a MAJOR version.
- Every parameter MUST be described in the plugin descriptor and the generated documentation.

Rationale: configuration inherited through a parent POM reaches many projects that did not choose
the change themselves.

### VI. Testability and Security Verification

- Automated tests MUST cover every way of obtaining a token, payload construction, configuration
  validation and HTTP error handling.
- Token tests MUST cover the documented GitHub Actions, GitLab CI and Jenkins setups, and a platform
  that the plugin does not know.
- Tests MUST cover missing, expired and rejected tokens, values that are not tokens, and tokens for
  another audience, without real CI credentials.
- Tests MUST cover missing and malformed SBOMs, timeouts, redirects and backend failures.
- Integration tests MUST run real single-module and multi-module Maven builds against a mock PIA
  server, including a build that uses the CycloneDX Maven plugin.
- Tests MUST verify that no identity token or token-request credential appears in output, including
  with Maven debug logging and on failure paths.
- The mock PIA server MUST reflect the documented contract baseline and MUST be updated with it.
- An optional end-to-end test, using an authorized GitHub Actions workflow and a test PIA
  environment, MUST be documented.

Rationale: security rules that are not tested regress unnoticed.

### VII. Documentation and Transparency

- Documentation MUST cover installation, configuration, goals and lifecycle binding, including
  integration into an existing parent POM.
- Complete examples MUST be provided for GitHub Actions (`id-token: write` and otherwise least
  privilege), GitLab CI, Jenkins, and a platform that the plugin does not know. They MUST NOT depend
  on a particular instance of a platform.
- Documentation MUST distinguish the CI platforms that the plugin supports from those that a PIA
  installation accepts.
- Documentation MUST explain that the workload and product have to be registered in PIA before the
  first publication, and who performs that registration.
- Documentation MUST describe the trust boundary and the limits of CI OIDC. In particular, it MUST
  state that any code running in a job that can obtain a token can publish as that project, and
  that an accepted upload is not an attested SBOM.
- A troubleshooting guide MUST cover the restrictions PIA places on CI events, the error categories,
  and safe use of debug logging.
- Breaking changes MUST be documented with migration instructions.

Rationale: most trusted publishing failures come from registration or CI configuration, which the
plugin cannot fix for the user.

### VIII. Continuous Integration and Maven Central Publishing

- The project MUST maintain a complete GitHub Actions CI/CD pipeline.
- Every pull request MUST build the plugin and run unit tests, integration tests and code quality
  checks.
- CI MUST validate the plugin descriptor, test representative single-module and multi-module
  projects, and verify the supported Java and Maven versions.
- CI tests MUST use a mock PIA server. They MUST NOT need production PIA credentials or perform
  production uploads. A test against a real PIA MUST run in a separately authorized workflow.
- Actions MUST be pinned to a full commit SHA. Builds SHOULD be reproducible; known exceptions MUST
  be documented.
- Dependabot MUST be enabled for security updates, and for version updates of Maven dependencies,
  build plugins and GitHub Actions. Security updates alone are not enough, because GitHub raises no
  alert for an action pinned to a commit SHA. Dependabot's pull requests MUST meet the same
  requirements as any other, including a maintainer's approval.
- Releases MUST go through the Maven Central Publisher Portal with the official
  `central-publishing-maven-plugin`.
- Release artifacts MUST include the plugin JAR, POM, sources JAR, Javadoc JAR, signatures and the
  metadata Maven Central requires. CI MUST validate them before publication.
- Releases MUST be published only by an explicitly authorized release workflow that uses a protected
  environment and least-privilege permissions. Pull requests and ordinary CI builds MUST NOT publish
  releases.
- Release workflows MUST treat validation, publication and publication status as distinct steps.
- Publishing credentials and signing keys MUST NOT be committed or exposed in logs.
- The release process MUST be documented so that any authorized maintainer can reproduce it.

Rationale: the plugin runs inside other projects' builds, so a compromised release would reach all
of them.

### IX. CI Platform Independence

- The plugin MUST work on any CI platform whose jobs can obtain an OIDC identity token for the
  audience PIA expects, on hosted and self-managed instances alike.
- GitHub Actions, GitLab CI and Jenkins MUST be supported on any instance. gitlab.com,
  gitlab.eclipse.org and any other GitLab instance MUST work in the same way.
- A platform MUST be supported whether or not PIA accepts it yet. The plugin MUST NOT contain a list
  of accepted platforms, instances or issuers, and MUST NOT refuse a token because of its issuer.
  Acceptance is PIA's decision.
- The plugin MUST distinguish platforms by how they deliver tokens, not by name or address. It MUST
  support both ways:
  - the CI configuration supplies the token in an environment variable or a file;
  - the plugin requests the token from a service that the platform provides to its jobs, as on
    GitHub Actions.
- The first way MUST work on a platform that the plugin does not know, without a new plugin release.
  Obtaining the token there may take a step in the CI configuration.
- Token requests MUST follow the platform's official documentation, which the code MUST cite.
  Platforms that share a request mechanism MUST share its implementation.
- Adding a request mechanism MUST NOT require changes to the existing ones, to service handling or
  to PIA communication.
- Automatic detection MUST only decide how to obtain the token, and explicit configuration MUST take
  precedence over it. If the chosen way yields no token, the plugin MUST fail and MUST NOT try
  another.
- Principle I applies to every platform. Where a platform cannot provide a suitable token, the
  plugin MUST NOT offer a weaker credential instead.

Rationale: which platforms are accepted is PIA's decision, and it can change. A plugin that does not
depend on it can be used as soon as PIA accepts a platform.

## Scope and PIA Contract Baseline

### In scope

The plugin covers Maven-to-PIA integration: obtaining the CI identity token, validating local input,
calling PIA services and reporting the outcome. SBOM publication is the first service. Every CI
platform covered by Principle IX is in scope; GitHub Actions, GitLab CI and Jenkins are the first to
be documented and tested.

### Out of scope

The following require an approved specification, and an amendment where they contradict a principle:

- Reimplementing PIA authorization logic
- Managing Dependency-Track API keys, or credentials for any other service behind PIA
- Registering workloads or changing PIA authorization records
- Generating or transforming SBOMs
- Running an identity provider

### Contract baseline

This baseline records PIA at commit `bf859c0` (latest release 0.10.0). If it differs from the
current PIA implementation, PIA prevails and this section MUST be amended. The version tells
maintainers which PIA changes to check: PIA is still at 0.x, and the format of its response has
already changed while the path stayed `/v1/`.

| Topic | PIA behavior |
| --- | --- |
| SBOM upload | `POST /v1/upload/sbom`, JSON body, `Authorization: Bearer <OIDC token>` |
| Required fields | `product_name`, `product_version` (non-empty, printable); `bom` (base64-encoded CycloneDX JSON) |
| Optional field | `is_latest` (boolean, default `true`) |
| Audience | Set per installation; default `pia.eclipse.org` |
| Accepted issuers | GitHub Actions, `https://gitlab.eclipse.org`, and registered `https://ci.eclipse.org/<name>/oidc` Jenkins instances |
| Accepted GitHub events | `push`, `workflow_dispatch`, `release`, `schedule` |
| Accepted GitLab pipeline sources | `push`, `web`, `schedule`, `api` |
| 200 | Accepted by Dependency-Track; the body contains `polling_url` |
| 401 | Token, issuer, workload or claims rejected, or no matching product in the EF project |
| 422 | Missing `Authorization` header, or invalid request body |
| 500 | Unexpected error; the SBOM may already be stored, so a retry is not safe |
| 502 | PIA's upload request to Dependency-Track failed |
| Other non-2xx | Dependency-Track status and body, relayed verbatim (a relayed status can match one above) |
| Correlation | `X-Request-ID` response header |

Accepted issuers and events are PIA policy, not limits of the plugin, which MUST NOT enforce its
own copy of these lists. Publishing from a platform or instance that is not listed, such as
gitlab.com, succeeds only once the target PIA installation accepts it.

## Development Workflow and Quality Gates

- Features MUST follow the Spec Kit flow: specification, plan, tasks, implementation. Each plan MUST
  include a Constitution Check covering every principle it affects.
- A specification that matches a red-team trigger category MUST have a findings report on record
  before planning, or a recorded skip reason as the gate allows.
- A change affecting authentication, authorization, credentials, endpoint handling or release
  workflows MUST receive a security review before merge.
- A change that relies on PIA behavior MUST be checked against the current PIA implementation, not
  only against the baseline above.
- A pull request MUST pass all required CI checks and be approved by a maintainer before merge.
- New behavior MUST arrive with its tests and documentation in the same pull request.

## Governance

- This constitution takes precedence over other project practices. Where they conflict, the
  constitution applies until it is amended.
- **Amendments** MUST be proposed by pull request with a rationale and an impact assessment covering
  existing specifications and users, and MUST be approved by a project maintainer. An amendment that
  weakens Principle I also requires a security review.
- **Versioning** follows Semantic Versioning: MAJOR for removing or incompatibly redefining a
  principle or governance rule, MINOR for a new principle or section or materially expanded guidance,
  PATCH for clarifications. This version is independent of the plugin's release version.
- **Compliance** MUST be verified in every plan and pull request review. An exception MUST be
  recorded in the plan with its justification and the simpler alternative that was rejected. No
  exception may permit exposing credentials or bypassing PIA.
- The contract baseline MUST be reviewed before each plugin release and whenever PIA publishes a
  release that affects its API or threat model.

**Version**: 1.3.0 | **Ratified**: 2026-12-27 | **Last Amended**: 2026-12-28
