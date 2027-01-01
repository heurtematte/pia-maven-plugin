# Threat model

This page says what can be attacked when a project publishes its SBOMs with this plugin, what
protects it, which test proves the protection, and what stays possible. It is for the maintainers,
and for everyone who has to judge whether the plugin is safe enough for a project.

If you only want to set up a safe publication, read [security.md](security.md). To report a weakness
that is missing here, follow [SECURITY.md](../SECURITY.md) and not this page, because everybody can
read it.

## What has to be protected

| What | Why |
| --- | --- |
| The identity token | Whoever has it can publish for the project until it expires. PIA accepts it any number of times |
| The credential for a token request | It can obtain tokens, for any audience, while the job runs |
| The login of a proxy | It opens the network of a company |
| The SBOM and its product name and version | A wrong SBOM hides a vulnerable component, or replaces the right SBOM |
| The result that the log shows | A false "accepted" means that nobody notices a missing SBOM |
| The plugin that projects download | It runs next to their tokens |
| The signing key and the token of Maven Central | Whoever has both can release a version in the name of this project |

## Who could attack

| Who | What they already control |
| --- | --- |
| Code of a build | Every plugin, test and tool that runs in the build job, and so the SBOM |
| The author of a parent POM, or the owner of a repository that a POM names | Maven extensions, libraries and options that a project inherits |
| The author of a pull request that nobody has merged | The code that the checks of this pull request run |
| Somebody with write access to a repository | Branches, tags and what is merged, within the rules of the repository |
| Somebody in the network, or a wrong server | The connection, a proxy or the answer |
| A reader of logs and reports | Everything that a job prints or stores |

These are trusted, and the plugin does not protect against them: the CI platform with its token
service, the PIA installation, the computer that runs the job, Java, Maven, and Maven Central. The
plugin trusts only their decisions. It cleans every text that it receives from a server.

## The borders

Each dashed frame is a place with a trust of its own. An attack has to cross a border, so each
arrow between two frames has a protection in the tables below.

```mermaid
---
title: Trust borders of a publication in a job of its own
config:
  flowchart:
    wrappingWidth: 320
    subGraphTitleMargin:
      top: 4
      bottom: 12
---
flowchart TB
  subgraph untrusted ["Build job [Foreign code]"]
    build["<b>Build of the project</b><br/>[Maven, with all its plugins and tests]<br/><br/>Writes the SBOMs"]
  end
  subgraph origin ["Project [Its writers decide]"]
    source[("<b>Source repository</b><br/>[Git]<br/><br/>Contains the POM and the<br/>steps of the jobs")]
  end
  subgraph sources ["Repositories [Supply code]"]
    repositories[("<b>Maven repositories</b><br/>[Maven Central and others]<br/><br/>Contain the plugin, parent<br/>POMs and extensions")]
  end
  subgraph job ["Publication job [Sensitive]"]
    plugin["<b>pia-maven-plugin</b><br/>[Direct call of the goal]<br/><br/>Holds the token in memory<br/>for one call"]
  end
  subgraph platform ["CI platform [Trusted]"]
    tokens["<b>Token service</b><br/>[Part of the CI platform]<br/><br/>Issues identity tokens"]
  end
  subgraph service ["PIA [Trusted]"]
    pia["<b>PIA installation</b><br/>[External software system]<br/><br/>Decides who may<br/>publish what"]
  end
  readers(["<b>Readers of the log</b><br/>[Person]<br/><br/>Can be everybody"])

  build -->|"passes only SBOM files to<br/>(TM-09, TM-13 to TM-16)"| plugin
  source -->|"decides the steps<br/>and options of<br/>(TM-02, TM-12)"| plugin
  repositories -->|"supply the code of<br/>(TM-10, TM-11)"| plugin
  tokens -->|"gives a token to<br/>(TM-04 to TM-08)"| plugin
  plugin -->|"sends the token and the SBOMs to<br/>(TM-02 to TM-05, TM-17)"| pia
  plugin -->|"shows the result to<br/>(TM-01, TM-16, TM-17)"| readers

  classDef person fill:#1f3a5f,stroke:#8aa4c4,color:#ffffff
  classDef project fill:#1d5fa8,stroke:#8ab4e0,color:#ffffff
  classDef plugin fill:#a84a06,stroke:#e0a070,color:#ffffff
  classDef external fill:#5f6670,stroke:#a8b0ba,color:#ffffff
  class readers person
  class build,source project
  class plugin plugin
  class repositories,tokens,pia external
  style untrusted fill:none,stroke:#b3261e,stroke-width:2px,stroke-dasharray:6 4
  style origin fill:none,stroke:#b3261e,stroke-width:2px,stroke-dasharray:6 4
  style sources fill:none,stroke:#b3261e,stroke-width:2px,stroke-dasharray:6 4
  style job fill:none,stroke:#a84a06,stroke-width:2px,stroke-dasharray:6 4
  style platform fill:none,stroke:#7a828c,stroke-width:2px,stroke-dasharray:6 4
  style service fill:none,stroke:#7a828c,stroke-width:2px,stroke-dasharray:6 4
```

**Key**: a rounded box is a person, a box is a program or a service, a cylinder contains data. A
dashed frame is a place with a trust of its own: red for what other people can supply or change,
orange for the job that can get a token, gray for what is trusted. Dark blue: people. Blue: parts of
the project. Orange: the plugin. Gray: other systems. The numbers name the threats below.

## Threats

The column "Proof" names the test that fails if the protection is missing: a class in
`src/test/java/`, or a case in `.github/release/tests/cases/`. The last column says what the
protection does not prevent.

### The identity token

| Threat | Protection | Proof | What is left |
| --- | --- | --- | --- |
| **TM-01** A log, a report or an exception shows the token or the credential for a request | The plugin never prints them, at any level of detail. It hides the text of an unexpected error, and stops before it obtains a token if a network trace of Java would print it. The configuration names only the place of the token | `S206DetailedLogs`, `Spec001S202NetworkTrace`, `UnforeseenErrorTest`, `Sec018aTokenInAnOption`, `TokenSearchTest` | Other plugins can print the environment with `-X`. Maven itself prints a token that somebody writes into an option. The plugin then stops and says so |
| **TM-02** A changed address or variable leads the token to another server | The address comes only from the configuration or from `PIA_ENDPOINT`, never from an SBOM or an answer. The plugin shows it with its origin before it obtains a token, and warns if the audience names another host. If nobody has set an audience, it sends only a token for the host of this address, which an installation with another audience refuses | `Spec001Fc12ParentChangesTheAddress`, `Spec001Fc11AudienceNamesAnotherHost`, `EdgeAudienceFromEndpoint`, `EdgeEndpoints` | Whoever can change the address in the POM, in a parent POM or in `PIA_ENDPOINT` gets a token. Nobody has to review a new parent POM in the project that uses it. The log shows the new address, but the plugin does not stop. A project that sets [its own address](parent-pom.md#what-a-project-can-change) or uses the [dedicated POM](security.md#the-dedicated-pom) does not take over the one of a parent POM. After the first refusal the plugin sends no second token, as `Spec001Fc13WrongServer` shows |
| **TM-03** A server redirects the request with the token | The plugin never follows a redirect | `S405Redirect`, `TransportTest` | Nothing known |
| **TM-04** Somebody in the network reads or changes the connection | HTTPS with a check of the certificate and the host name. HTTP needs an option and works only on the same machine | `Sec023aUnknownCertificate`, `HostNameCheckTest`, `Spec001S203NoEncryption`, `AddressTest` | Every certificate authority that the Java installation trusts can issue a certificate, also one that a company has added |
| **TM-05** Another secret, or a token for another service, goes to PIA | The plugin sends only a value in the form of a signed token whose audience contains the expected one | `TokenCheckTest`, `S203WrongToken` | The plugin does not verify the signature. This is the task of PIA. It also accepts a token with several audiences. Each service that receives such a token could publish with it, so use [a token for PIA alone](security.md#the-three-ways-to-get-a-token) |
| **TM-06** The token stays behind in a file, a property or a variable | The plugin obtains a token for each call when its turn comes, and keeps it only in memory. The documented commands delete a token file that they create | `Spec001S206NothingLeftBehind`, `S201TokenRequest`, `PiaClientTest`, `TokenFileTest` | Whoever can read the memory of Maven can read the token |
| **TM-07** A proxy or somebody in front of it learns the login of the proxy | The plugin sends the login only after the proxy has asked for it. If the proxy also offers a safer method, the plugin does not send the password in readable form | `Sec006aProxyOffersDigest`, `Sec006bProxyOffersBasic`, `Sec006cBasicAllowed`, `ProxyLoginTest` | If a proxy offers only `Basic`, the password travels in readable form. This is also true if somebody [allows `Basic`](options.md#allow-the-method-basic) next to a safer method. Nothing protects the list of methods that a proxy offers. So whoever can change the traffic to the proxy can remove the safer methods from it and read the password |
| **TM-08** Without a token, the plugin uses a weaker way | There is none. The plugin does not publish, and tries no second source | `S205NoToken`, `S204RefusedIdentity` | Nothing known |

### The publication job

| Threat | Protection | Proof | What is left |
| --- | --- | --- | --- |
| **TM-09** Code of the build takes the token | The documented jobs publish in a job of their own, which takes only SBOM files from the build and no variable, cache or other file | `PublicationJobRulesTest`, `S711OnlyTheSboms`, `Fc25FilesOfTheBuildJob`, `Sec002aMvnFolderOfTheBuild`, `GitLabExampleTest` | On two platforms, this also depends on settings that the job cannot check. Jenkins needs [an agent of its own](jenkins.md#as-an-administrator-of-jenkins), without a folder of the build and with the option against links. GitLab needs [a runner](gitlab-ci.md#the-runner) that starts a new container or machine for each job, without a folder of the build. A project may also publish from its main build. Then [all the code of the build](security.md#who-can-reach-the-token) can take the token |
| **TM-10** An extension or a library that a POM brings takes the token | The [dedicated POM](security.md#the-dedicated-pom) brings none | `Spec001Fc07DedicatedPom`, `ForeignCodeTest` | The dedicated POM is not a requirement. This is the accepted risk [AR-001](../specs/001-secure-token-handling/spec.md#accepted-risks) of the protection of the token |
| **TM-11** A repository supplies another plugin under the same name and version | The settings of the documented jobs lead Maven to Maven Central for everything, or limit another repository to named groups. A list of checksums protects a version from GitHub Packages | `Sec001aOtherPluginInARepository`, `Sec001bMavenCentralDoesNotAnswer`, `Sec001cParentInTheSameRepository`, `Sec007bReplacedPlugin` | Maven does not check the [signature of the plugin](security.md#the-signature-of-the-plugin) |
| **TM-12** A change that nobody has reviewed publishes | The documented jobs publish only from the main branch, a release branch or a tag, and not from a pull request. On GitHub and GitLab, the branch or the tag also has to be protected | `PublicationJobRulesTest` | PIA checks neither the branch nor the workflow, so everyone with write access can publish. On Jenkins, every job of the instance can. This is the accepted risk [AR-002](../specs/001-secure-token-handling/spec.md#accepted-risks) |

### The SBOM and the result

| Threat | Protection | Proof | What is left |
| --- | --- | --- | --- |
| **TM-13** A wrong SBOM is published, or one for another product | The plugin sends the file unchanged and shows its SHA-256. It compares the name and the version in the SBOM with those of the project | `SbomUploadTest`, `S107OtherProduct`, `Fc36OtherFileSameVersion` | Code of the build can write a false SBOM, and nobody [attests its content](security.md#what-accepted-does-not-mean). Two repositories with the same product name replace each other's SBOM, which is the accepted risk [AR-001](../specs/003-publish-sbom/spec.md#accepted-risks) of the publication |
| **TM-14** A build publishes although nobody wants it | In a build, the publication is off until a POM enables it. A value that is neither `true` nor `false` stops the plugin | `S301NotEnabled`, `S302LocalBuilds`, `S306WrongValues` | A direct call of the goal publishes if a POM configures the plugin |
| **TM-15** An SBOM or a file name stops the job or leads to another file | The plugin limits how deeply an SBOM may be nested, accepts only a regular file or a link to one, and follows no link to a folder when it looks for a pattern | `CycloneDxReaderTest`, `JsonTest`, `FilePatternTest`, `EdgeLinks`, `Sec015cTooLarge` | A link can lead to a file outside of the project. The plugin sends this file if it is a CycloneDX SBOM. A file that does not fit into the memory of Maven ends the build. Nothing is sent then |
| **TM-16** A text from a server, an SBOM or a file name imitates a log line or a command of the CI platform | The plugin shortens and cleans each of these texts before it shows them | `S407HostileText`, `EdgeHostileFileName`, `TextTest` | The words of the text remain and can still mislead a reader |
| **TM-17** A lost or foreign answer counts as a success, or an SBOM is sent twice | Only the documented answer of PIA counts as accepted. Without a complete answer, the result is `unknown`. The plugin never repeats an upload that it has begun to send | `S401NoAnswer`, `S406LoginPage`, `Fc35LostAnswer`, `OnceBodyTest`, `OutcomeTest` | Somebody has to find out what became of an SBOM with the result `unknown` |

### The repository of the plugin

| Threat | Protection | Proof | What is left |
| --- | --- | --- | --- |
| **TM-18** The code of a pull request misuses the rights of the checks | The checks can only read and have no secret. No workflow uses a cache or a trigger that gives a pull request more rights | `WorkflowRulesTest` | The code of a pull request runs on a computer of GitHub that is deleted afterwards |
| **TM-19** An action, a build plugin or a library is replaced or contains malicious code | Every action is pinned to a commit, and every Maven to its checksum. The plugin has one runtime dependency. Regular updates wait 7 days | `WorkflowRulesTest`, `sec-019a-library-changes-the-jar` | Passing checks do not prove that an update is harmless. The maintainers have to [judge each one](maintaining.md#judge-an-update) |
| **TM-20** The right to store a SNAPSHOT version is misused | In the workflow of the checks, only one job can write packages. It runs no code of the project, starts Maven in an empty folder, and stores only the files of the newest commit of `main` that the checks have tested. Two jobs build these files, and it stores nothing if they differ | `SnapshotJobTest`, `WorkflowRulesTest` | GitHub has no right for SNAPSHOT versions alone, so this job could store any version of the plugin. Only its fixed steps and the signature of the releases limit this. Everyone who can merge can publish a SNAPSHOT version. It has no signature, so it does [not belong in a job with a real token](security.md#a-snapshot-version-for-a-trial) |

### The release

| Threat | Protection | Proof | What is left |
| --- | --- | --- | --- |
| **TM-21** A commit that nobody has reviewed is released | The workflow accepts only a commit that came to `main` through a pull request and passed the checks. It stops if the rules for `main` are switched off, and its summary names every commit without an approval | `fc-05-not-merged`, `fc-28-release-branch`, `sec-008a-rules-switched-off`, `sec-008b-direct-push` | The person who authorizes the release has to read this list |
| **TM-22** Somebody moves the tag of a release | The workflow publishes only files from the commit that it has checked | `fc-07-moved-tag`, `sec-008c-tag-moved-before-record` | Nothing known |
| **TM-23** Code of the build reaches the signing key or the token of Maven Central | Only one job has them. It builds nothing, executes nothing that comes with the files, and refuses a POM with other options | `ReleaseWorkflowRulesTest`, `sec-005a-options-of-release-plugins`, `fc-24-additional-files` | The scripts and the three release plugins that run next to the key. A change of them needs a [security review](maintaining.md#security-review-of-a-change) |
| **TM-24** A file changes between the build and the publication | The workflow compares checksums before and after it signs, and never builds a missing file again. A second build shows whether the first one was changed | `fc-20-changed-file`, `fc-26-missing-file`, `sec-019a-library-changes-the-jar` | Code that changes both builds in the same way |
| **TM-25** One person alone publishes a release | A second maintainer has to authorize each release. The workflow stops if the settings of the environment would allow less | `fc-06-branch-in-the-environment`, `fc-27-tag-in-the-environment`, `edge-refusals-of-check` | GitHub enforces the authorization, not this project. An administrator can change the [settings](release.md#settings-for-releases) |
| **TM-26** Somebody steals the signing key or the token of Maven Central | A revoked key no longer counts. The summary of each release names the versions that this project has not recorded | `sec-012a-revoked-key`, `sec-012b-version-without-github-release` | Maven Central never removes a version. [release.md](release.md#a-stolen-or-lost-key) says what to do |
| **TM-27** Other files come under the number of an earlier version | The workflow uses a number only once, also if GitHub Packages has lost the version | `fc-49-number-used`, `fc-46-some-files-stored` | Does not apply to a SNAPSHOT version |
| **TM-28** The right to create a GitHub Release is misused | In the workflow of the release, only the job `record` can write into the repository. It builds nothing and runs only scripts of `main`. It creates a GitHub Release only for files with a valid signature of this project, and only if the tag still points to the released commit | `ReleaseWorkflowRulesTest`, `sec-012a-revoked-key`, `sec-008c-tag-moved-before-record` | GitHub has no smaller right for this. So an action or a script of this job could also push another branch, delete a GitHub Release or change the text of its page. The rules for [`main`](maintaining.md#settings-of-the-repository) and for the [tags](release.md#settings-for-releases) still hold, and nobody can change the attached files |

## Keep this page right

- A change that adds a border, a source of a token, a receiver of a token or a job with more rights
  adds its threat here in the same pull request.
- A threat keeps its number. The number of a removed threat is not used again. `ThreatModelTest`
  contains the last number and the removed ones, so that no threat disappears by mistake.
- Each threat names at least one test. `ThreatModelTest` checks that these tests exist, and that a
  sample build belongs to each check of one. It does not check whether they prove the protection.
  This is for the reviewer.
- Never describe a weakness here that has no correction yet.
  [SECURITY.md](../SECURITY.md) says how to report it.
- The [accepted risks](maintaining.md#accepted-risks) stay where they are. This page only links to
  them.
