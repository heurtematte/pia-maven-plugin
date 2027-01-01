# Data Model: Publish SBOMs to PIA

**Plan**: [plan.md](plan.md) | **Spec**: [spec.md](spec.md) | **Date**: 2026-12-29

The plugin stores nothing. All the data below lives in memory during one Maven run. The names are
those of the documentation and of the code. Only the package `maven` knows the types of Maven, and
it translates them into this model.

## Overview

| Entity | Belongs to | How many | Task |
| --- | --- | --- | --- |
| Publication | One Maven run | At most one | Collects the settings, checks, sends and reports |
| Project settings | Publication | One for each project that runs the goal | What one project contributes |
| Option value | Project settings, SBOM entry | One for each option | A configured value with the place where it was set |
| Connection settings | Publication | One | Address, audience, source of the token, time limits, proxy |
| SBOM entry | Project settings | Any number | One `<sbom>` of the configuration, before any file is read |
| Selected SBOM | SBOM entry | One for a path, any number for a pattern | One file to publish, with the values that PIA receives |
| Problem | Publication | Any number | One finding of the local checks |
| Identity token | Selected SBOM | At most one | The secret that PIA checks |
| Answer | One call | One | What a server answered, or how far the call got |
| Outcome | Selected SBOM | At most one | Category and result of FR-025 |

## Option value

| Field | Content |
| --- | --- |
| `name` | Name of the option, as in the POM |
| `value` | Text after Maven has replaced the properties, or none |
| `origin` | `COMMAND_LINE`, `OWN_POM`, `INHERITED`, `UNKNOWN`, `ENVIRONMENT` or `DEFAULT` |
| `place` | For a POM, its coordinates and the line. For `settings.xml`, the ID of the profile. For the environment, the name of the variable |

| Origin | Meaning |
| --- | --- |
| `COMMAND_LINE` | A `-D` property that was given to Maven, also through `.mvn/maven.config` or `MAVEN_ARGS`, or to its Java process, for example through `MAVEN_OPTS`. The plugin looks at the user properties of the session first and then at its system properties |
| `OWN_POM` | The POM in which the `artifactId` of the project is written, with its active profiles. No project can inherit this element, so this place stays right even if another plugin has replaced the original model or the POM file of the project ([research.md](research.md), R3) |
| `INHERITED` | Another POM, an active profile of `settings.xml`, or a place that Maven does not name although it names that of the `artifactId`. The plugin looks in `settings.xml` first, because Maven can name the line of a POM for a value from there |
| `UNKNOWN` | Neither the value nor the `artifactId` of the project has a place in Maven's model |
| `ENVIRONMENT` | `PIA_ENDPOINT` or `PIA_AUDIENCE` |
| `DEFAULT` | The default of the plugin. For an audience that nobody has set, the host of the address |

Rules:

- An option that is present in the POM or on the command line but has no complete value is a
  problem: the value is empty, or a property in it is not defined (FR-009). An ignored name or
  version is exempt (FR-010).
- The origin `UNKNOWN` is a problem only where the origin decides: for the product name or the
  version of a selected SBOM that the command line does not give, and in a `MODULE` for an entry of
  the list or its `file`.
- A product name or a version in `settings.xml` is a problem if the project's own POM sets the
  property `pia.productName` or `pia.productVersion` too, because Maven then no longer tells the
  project's own value. It is not one if the command line, or an element in the project's own POM,
  decides.
- The same is true if `settings.xml` sets `pia.skip`, `pia.skipSnapshots` or `pia.dryRun` to `false`
  and any POM sets this property too. Otherwise, a profile could turn off without a word what a POM
  turns on. It is no problem if the command line says `true`.
- An element of the configuration, or a property on the command line that starts with `pia.`, is a
  problem if no goal of the plugin knows it. In other places, an unknown name leads only to a
  warning, once for each place: a property that starts with `pia.` in a POM or in an active profile
  of `settings.xml`, and an element in a project in which the goal does not run. The plugin looks at
  every project that Maven knows, except skipped ones. `pia.enabled`, `pia.endpoint`, `pia.audience`
  and `pia.sboms` set no option either. On the command line, they are refused like an unknown name.
  In the other places, they lead to a warning that names the element to write.
- Inside `<sboms>`, only `<sbom>` is known, and inside `<sbom>` only `<file>`, `<productName>`,
  `<productVersion>` and `<latest>`. Every other element there counts as unknown, also one with the
  name of an option, such as `<skip>`. Otherwise, an SBOM that somebody wants to hold back would be
  published.
- Text directly inside `<sboms>` or `<sbom>`, and an element that occurs twice in one `<sbom>`, are
  problems too. Maven does not notice them, because the list is raw configuration. The plugin cannot
  see a text that stands next to another element, because Maven's model does not contain it.
- On/off options accept exactly `true` and `false` (FR-016). Another value, or an incomplete one, is
  a problem, with one exception: no project of the build would take part, whether the value stands
  for `true` or for `false`.
- For `skip`, `skipSnapshots` and `dryRun`, `true` on the command line wins over any POM (FR-004). A
  value there that is neither `true` nor `false` is a problem too, except for a project whose
  configuration turns the option on anyway.
- For a skipped project, the plugin looks at no other option (FR-004).
- The other rules, for incomplete values, unknown names, the list and the connection settings, apply
  as soon as one project of the build takes part. They then apply to every project in which the goal
  runs and which is not skipped, also to one that is not enabled. A missing address, however, is a
  problem only for the projects that take part and select an SBOM or, if there is none, for all that
  take part.

## Project settings

| Field | Content |
| --- | --- |
| `project` | groupId, artifactId, version |
| `folder`, `buildFolder` | Folder of the project and its build folder, as real paths. The folder is the one of its own POM, see `OWN_POM`, and the build folder the one of Maven's effective model |
| `position` | `SINGLE`, `ROOT` or `MODULE`, see below |
| `directCall` | Whether the command line names the goal, alone or next to a build as in `mvn verify pia:publish-sbom` |
| `enabled`, `skip`, `skipSnapshots`, `dryRun` | On/off options |
| `latest`, `productName`, `productVersion` | Values for all SBOMs that this project selects |
| `entries` | The SBOM entries, in their order |
| `connection` | Connection settings, with their origins |
| `pluginVersion` | Version of the plugin that ran the goal |

`position` follows from the rule for the root project ([research.md](research.md), R4):

| Position | Meaning | Its list |
| --- | --- | --- |
| `SINGLE` | The root project, if its POM, with its active profiles, names no module | Applies. The default is the JSON file of the CycloneDX Maven plugin |
| `ROOT` | The root project, if its POM names modules, also if this build leaves them out (`-N`, `-pl .`) | Applies. No default |
| `MODULE` | Every other project, also a module that is built alone in its own folder | Only entries whose file is written in its own POM. No default |

Rules:

- A project takes part in the publication if `skip` is off and if the goal was called directly or is
  enabled.
- After a direct call, only the projects whose model names the plugin take part. If there is none,
  the publication fails (FR-002).
- A dry run needs neither the call nor the activation (FR-018). In a build that enables only some of
  its projects, however, only these take part in the dry run too, because it shows what the
  publication would send. After a direct call, `enabled` does not count, as in a publication.
- If Maven's model does not name the POM in which the `artifactId` of a project is written, or if
  this is not an existing file, the POM file and the folder count that Maven itself has for the
  project.
- A project without a POM file, such as one that an extension has built in memory, owns no SBOM and
  selects none. It is a problem only if the goal runs there, the project is not skipped, and its
  model names the plugin.
- An execution of the goal hands over only types of the JDK and of Maven, because one build can
  contain the classes of the plugin twice ([research.md](research.md), R2).
- If the goal runs several times for a project, `enabled` counts for each execution, and a direct
  call only for those that the command line starts. The entries of the executions that take part are
  put together. An entry from the same place counts once, and so does the default file (FR-015).
  Different connection settings, or different values for the same entry, are a problem, as between
  two projects (FR-006). `skip`, `skipSnapshots` and `dryRun` are on if one of the executions turns
  them on.
- For a project in which the goal does not run, the plugin uses only the values of `skip` and
  `skipSnapshots`, because both apply to the SBOMs of that project (FR-004). It reads them in the
  project's model: in the configuration of the plugin and of its executions, also in
  `pluginManagement`, and in the properties `pia.skip` and `pia.skipSnapshots`. This includes
  projects that Maven knows but has left out of this build. In the same model, the plugin looks for
  names that it does not know, and warns about them (see [Option value](#option-value)).

## SBOM entry

| Field | Content |
| --- | --- |
| `file` | Path or pattern. A text with `*` or `?` is a pattern |
| `productName`, `productVersion` | Option values, or none |
| `latest` | Option value, or none |
| `place` | POM, line and column of the entry. Messages show the POM and the line |

Rules:

- `productName` and `productVersion` count only with the origin `OWN_POM`. With the origin
  `INHERITED`, they are ignored and named in the log (FR-010). The option `productName` or
  `productVersion` then counts, if the project's own POM sets it, as an element or as the property
  `pia.productName` or `pia.productVersion`. Otherwise, the default counts. The origin `UNKNOWN` is
  a problem, see [Option value](#option-value).
- In a `MODULE`, an entry needs a `file` with the origin `OWN_POM`. All its other fields with
  another origin are dropped (FR-013). An entry in the module's own POM without a `file` of its own
  is a problem.
- In a `SINGLE` project, an entry without `file` means the default file (FR-012).
- A path may lead out of the folder of the project. A pattern may not (FR-012).

## Connection settings

| Field | Rules |
| --- | --- |
| `endpoint` | Required. POM first, then `PIA_ENDPOINT`. HTTPS. HTTP only for a loopback address and with `allowHttpOnLoopback`. A usable host name and port. No user name, password, query or fragment. Must not contain the path of the upload service (FR-007) |
| `audience` | POM first, then `PIA_AUDIENCE`, then the host of a valid `endpoint` in lower case, without the port and a dot at the end |
| `tokenSource` | How the token is obtained, see [contracts/identity-token.md](contracts/identity-token.md) |
| `connectTimeoutSeconds`, `answerTimeoutSeconds` | Whole numbers greater than 0 |
| `allowHttpOnLoopback` | On/off option, only for tests |
| `proxy` | For each address, the one that Maven's settings name for it, never from the plugin's configuration. None for a loopback address. The proxy gets its login only after it has asked for it, and only with a method that the plugin may use ([research.md](research.md), R16) |

All projects that select an SBOM must have the same connection settings. Otherwise the publication
fails and names the projects, the options and their places, but not the values (FR-006).

## Selected SBOM

| Field | Content |
| --- | --- |
| `file` | Real path, and the path that is shown, relative to the root project |
| `content`, `size`, `sha256` | The bytes that were checked, their number and their checksum. The plugin reads the size of the file before its content, so that a message can name it if the content does not fit into the memory. The bytes stay in memory until they have been sent |
| `specVersion` | Version of CycloneDX that the file states |
| `statedName`, `statedVersion` | Name and version of the main component in the file, or none |
| `selectedBy` | Entry and project that select it |
| `owner` | Project to which it belongs, or none |
| `productName`, `productVersion` | Final values with their origin |
| `latest` | Final value. `true` if nothing sets it |
| `state` | See below |

**Owner** (FR-008): the module, if the module selects the file in its own POM. The project itself,
if a `SINGLE` project gives the path. Otherwise the project of the build with the deepest build
folder that contains the file. A file outside of every build folder, or in a build folder that two
projects share, has no owner.

**Product name and version**: first the command line, then the entry, then the element of the
selecting project, then its property `pia.productName` or `pia.productVersion`, also from an active
profile of its own POM, and finally the artifactId and the version of the owner. The entry, the
element and the property count only with the origin `OWN_POM`. An inherited value is passed over
whatever it contains. An own value that is incomplete is a problem and is not passed over. Without
an owner, the name and the version both have to be configured.

**Rules before the first token** (FR-015, FR-016):

| Rule | If it is broken |
| --- | --- |
| Every path and every pattern finds at least one file | Problem |
| Every folder below a pattern can be read | Problem |
| No real path is selected twice | Problem with both places |
| No two SBOMs have the same product name and version | Problem with both files |
| The file is a regular file that can be read, of at most about 2 GB | Problem |
| The file is one JSON object in UTF-8, at most 1000 levels deep. It identifies itself as CycloneDX and states its version | Problem. Nothing from the file is quoted |
| None of the values that the plugin reads occurs twice | Problem |
| The stated name and version equal the default ones | Problem, unless the project has configured the value |
| A stated version equals the configured one | Warning. Problem if the version comes from the command line and several SBOMs are selected |
| A stated name equals the configured one | Both are shown, with a warning if the stated name is not the artifactId of the owner either, or if there is no owner. Problem if the name comes from the command line and several SBOMs are selected |
| Name and version are not empty and printable | Problem |

"Several SBOMs" also counts the selected ones that are left out. None of these rules applies to an
SBOM that is left out because of `skip`. A path without a file is left out too, if a file at this
place would be left out because of `skip` (FR-004).

**States**:

| From | To | When |
| --- | --- | --- |
| `FOUND` | `LEFT_OUT` | The skip option of its project is on (the file is not read), or its version is a SNAPSHOT version and `skipSnapshots` is on (the file is checked) |
| `FOUND` | `READY` | All local checks have succeeded |
| `READY` | `NOT_PUBLISHED` | No token could be obtained, or the token was refused by the check before sending, or an error that nobody has foreseen came while the token for this SBOM was obtained or checked |
| `READY` | `BEING_SENT` | The token has passed the check. The log says so before the call (FR-025) |
| `BEING_SENT` | `ACCEPTED`, `NOT_PUBLISHED` or `UNKNOWN` | The call has ended. If an error that nobody has foreseen comes before the answer has been read, the result is `UNKNOWN`. If it comes later, the answer decides |
| `READY` | `NOT_ATTEMPTED` | An earlier SBOM was not accepted, or an error that nobody has foreseen stopped the publication before the turn of this SBOM |

- An SBOM is left out because of `skip` if the option is on in the project that owns it or, for a
  file without an owner, in the project with the deepest folder that contains it (FR-004).
- An SBOM is left out as a SNAPSHOT version if its final product version is one, by Maven's own
  definition, and `skipSnapshots` is on in the project that selects it, in the one that owns it or,
  for a file without an owner, in the project with the deepest folder that contains it.

## Identity token

| Field | Content |
| --- | --- |
| `value` | The token. It is never shown, stored or passed on |
| `source` | Which way was used, for messages |
| `audiences` | The only part of the token that the plugin itself shows |

| From | To | When |
| --- | --- | --- |
| `OBTAINED` | `REFUSED` | It is not a token, or not for the configured audience |
| `OBTAINED` | `SENT` | It has passed the check, and the call to PIA begins |
| `REFUSED`, `SENT` | `FORGOTTEN` | The call has ended |

A token belongs to one SBOM. If no connection could be established, the next attempts for this SBOM
use the same token, because it has not reached any server. The details are in
[contracts/identity-token.md](contracts/identity-token.md).

## Answer and outcome

An answer has these fields:

| Field | Content |
| --- | --- |
| `bodyRequested` | Whether the HTTP client ever asked for the body of the request. If not, nothing was sent, and the body is locked. This also tells a 407 of a proxy from a 407 of a server |
| `status`, `requestId`, `location` | From the header of a complete answer, or none |
| `proxyRefusal` | Only after the 407 of a proxy: the methods of login that it offers, why the plugin has stopped ([research.md](research.md), R16), whether Maven names a user, and whether the property of the JDK is set. Never the user or the password |
| `body` | At most 64 KiB, and whether it was cut |
| `failure` | If there is no complete answer: what happened, in words of the plugin |

The outcome is derived from it with the table of FR-025, see
[contracts/pia-sbom-upload.md](contracts/pia-sbom-upload.md):

| Field | Content |
| --- | --- |
| `category` | `SUCCESS`, `AUTHENTICATION_OR_AUTHORIZATION`, `INVALID_REQUEST`, `REFUSAL`, `REDIRECT`, `SERVER_ERROR`, `UNEXPECTED_ANSWER` or `TRANSPORT_ERROR`. None if no token could be obtained, or after an error that nobody has foreseen |
| `result` | `ACCEPTED`, `NOT_PUBLISHED` or `UNKNOWN` |
| `requestId` | Request ID of the answer, or none, and whether it has the form that PIA uses |
| `followUpAddress` | Address for following the processing, only shown |
| `explanation` | Cleaned text of the server, or none |
| `status`, `location`, `failure`, `proxyRefusal` | From the answer, cleaned for the message |
| `attempts` | How often the plugin has tried |
| `proxy` | Host and port of the proxy if one was used and there was no connection to PIA, or none |

## Problem

| Field | Content |
| --- | --- |
| `subject` | Option or file |
| `place` | POM and line, profile of `settings.xml`, environment variable, or command line |
| `what` | What is wrong, without quoting a refused file or a value that looks like a token |
| `correction` | What to change |

All problems are collected and reported together (FR-016). A problem that many modules inherit is
reported once, with the place where it is written.

## Publication

| From | To | When |
| --- | --- | --- |
| `COLLECTING` | `NOTHING_TO_DO` | No project takes part, and the next row does not apply. The build goes on |
| `COLLECTING` | `REFUSED` | A direct call that is not skipped, and no project names the plugin (FR-002). The build fails, and no token was obtained |
| `COLLECTING` | `BUILD_FAILED` | A project has failed or was not built. Nothing is checked or sent |
| `COLLECTING` | `CHECKING` | Every project has succeeded, and at least one takes part |
| `CHECKING` | `REFUSED` | There is at least one problem, or nothing is selected. The build fails, and no token was obtained |
| `CHECKING` | `SHOWN` | Dry run, or every selected SBOM is left out |
| `CHECKING` | `SENDING` | Everything is in order. The overview has been shown |
| `SENDING` | `DONE` | Every SBOM was accepted |
| `SENDING` | `STOPPED` | One SBOM was not accepted. The build fails |

- `COLLECTING` lasts as long as the build. Everything else happens in one thread after the last
  project ([research.md](research.md), R1).
- The order of the SBOMs is fixed before the first one is sent: the list of the root project, then
  the lists of the modules in Maven's build order. Inside a list, it is the order of the entries,
  and inside a pattern the alphabetical order (FR-024).
- If one project in which the goal runs and which is not skipped asks for a dry run, the whole
  publication is a dry run.
- If at least one project takes part, the version of the plugin has to be the same in all project
  settings, also in those of a skipped project. The plugin compares the versions before it reads the
  other values ([research.md](research.md), R2).
- If a build leaves out modules of the root project, `CHECKING` warns and names them. It does not do
  so if the command line names only this goal, because the SBOMs then come from an earlier build. It
  also recognizes the option `-N`, which hides the modules from the list of projects.
- An error that nobody has foreseen leads from `CHECKING` to `REFUSED` and from `SENDING` to
  `STOPPED`. In a project, during `COLLECTING`, it makes the goal fail, and with it the project.
- `STOPPED` and `DONE` end with the state of every selected SBOM (FR-030).
