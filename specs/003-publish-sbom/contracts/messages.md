# Contract: Messages

**Plan**: [../plan.md](../plan.md) | **Data model**: [../data-model.md](../data-model.md)

The log is the only place where the plugin reports. This file fixes the facts that each message
contains and what it must never contain. The wording in the samples may change, the facts may not.
Tests check the facts.

## Rules for every message

1. **Level**: `INFO` for progress and results, `WARNING` for warnings, `ERROR` for the reason of a
   failure. `DEBUG` adds steps and sizes, but never headers, bodies or parts of a token.
2. **Secrets**: The token and the credential for requesting it never appear, and the plugin shows
   nothing that it has read in a token, except its audiences. This includes `-X`, `-e` and the text
   of exceptions.
3. **Foreign exceptions**: No exception of the JDK or of a library is attached to an exception of
   the plugin. Maven prints the message of a cause even without `-e`, and such a message can contain
   a header or the content of a file. The plugin describes in its own words what happened.
4. **Text from outside** comes from a server, from an SBOM, from a token's audience or from the name
   of a file that a pattern found. It is cleaned:
   - Control characters, line breaks, invisible characters and characters that change the direction
     of writing are written as `\uXXXX`, and so are `"` and `\`. Letters of all languages stay.
   - Of two `:` or two `#` that follow each other, the second one is written in the same way, so
     that neither `::` nor `##` remains. GitHub Actions, for example, recognizes `##[` anywhere in a
     line, so Maven's `[INFO]` in front does not protect.
   - It is cut to 200 characters for a name or a request ID and 500 for an explanation or an
     address, and the cut is visible.
   - It stands in quotes, behind fixed words of the plugin.
   - Every text of a server, also an address or a request ID, is left out completely if any piece of
     12 characters of the token is in it. The comparison first undoes percent escapes and looks only
     at letters and digits.
5. **One line, one call**: Each line of output is one call of Maven's log, so that Maven puts its
   level in front of every line. The text of a failure is the message of the exception that Maven
   shows at the end. Maven puts its level in front of these lines too, except where `-e` or `-X`
   repeats them in a trace.
6. **Failures** name the step, what is wrong and what to do.

## One line for each execution of the goal

| Situation | Facts |
| --- | --- |
| The project selects SBOMs | At the end of the build, if every project succeeds, they are published. If the project asks for a dry run, they are only checked and shown |
| `skip` is on | Skipped, and where the option was set |
| Not enabled and not called directly, also if the project asks for a dry run | Not enabled, and how to enable it |
| A module without a selection of its own | It selects no SBOM itself |

If a project has failed or was not built, one line at the end of the build says that nothing is
published. This line exists only if the goal has run in at least one project that would publish. If
the goal has run nowhere, for example because a test has failed in the only project, Maven has not
loaded the plugin.

## Overview before the first token

```text
[INFO] Publishing 2 SBOMs to PIA
[INFO]   Address:  https://pia.example.org (POM org.example:my-product, line 31)
[INFO]   Audience: "pia.example.org" (environment variable PIA_AUDIENCE)
[INFO]   Token:    requested from the CI platform, a new one for each SBOM
[INFO]   1. "target/bom.json"
[INFO]      SHA-256 9f2c...e1 (complete in the real output), 48211 bytes, CycloneDX "1.6"
[INFO]      Product "my-product" (artifactId of org.example:my-product)
[INFO]      Version "1.1.0" (version of org.example:my-product)
[INFO]      Asks PIA to mark it as the latest version
[INFO]   2. "engine/target/bom.json"
[INFO]      ...
[INFO]   Left out (skipSnapshots): "tck/target/bom.json"
[INFO]      ...
[INFO]   Left out (skip, POM org.example:docs, line 12): "docs/target/bom.json"
```

| Fact | Source |
| --- | --- |
| Address and audience, each with its origin | FR-006; 001, FR-003 |
| Warning if the audience names another host than the address | 001, FR-003 |
| Way in which the token is obtained | 001, FR-016 |
| For each SBOM: path, SHA-256, size, version of CycloneDX, product name, product version, latest flag | FR-008 |
| The groupId behind a default product name | FR-008, AR-001 |
| Every ignored inherited name or version, once, with its place | FR-010 |
| Every SBOM that is left out, with the reason. For a SNAPSHOT version, also all the facts of the other SBOMs. For a skipped project, only the path | FR-004, FR-005, FR-008; Story 6, scenario 4 |
| That the list of the root project does not apply, and why | FR-014 |
| The modules that a limited build leaves out, because an SBOM of the whole product may then be incomplete. Not if the command line names only this goal | [Research](../research.md), R10 |
| Both versions, if the configured one and the one in the SBOM differ | FR-016 |
| The latest flag as a request | FR-008 |

A dry run shows the same overview and ends with:

```text
[INFO] Dry run: nothing was sent, and no token was obtained.
[INFO] Not checked: whether PIA accepts the identity, whether the products are registered,
[INFO] and whether PIA can be reached.
```

A publication that requests its token although `PIA_ID_TOKEN` exists says once that this variable is
not used. A dry run does not, because it does not look at the variable.

## Progress and result of each SBOM

```text
[INFO] Sending SBOM 1 of 2: "my-product" "1.1.0"
[INFO] Accepted by PIA: "my-product" "1.1.0" (request "0123456789abcdef"). It is not processed yet.
[INFO]   Follow the processing at "https://sbom.example.org/api/v1/bom/token/..." (not contacted)
```

The first line is written before the call, so the log of a stopped job shows which SBOM may have
been stored. After the last SBOM, or after a failure, a summary lists every selected SBOM with its
result: accepted, not published, unknown or not attempted. An SBOM that was left out is listed as
left out, with the reason. If some were accepted and the run fails, it also says that a new run
sends them again (FR-030).

## Failure of the local checks

One message contains all problems. For each one: the option or the file, the place, what is wrong,
and the correction.

```text
[ERROR] No SBOM was sent. The plugin found 2 problems before it obtained a token:
[ERROR]   1. Option skip (POM org.example:my-product, line 40): the value "yes" is not valid.
[ERROR]      Use true or false.
[ERROR]   2. "engine/target/bom.json": the SBOM states the version "1.0.0", but the project has the
[ERROR]      version "1.1.0". Publish the SBOM of this version, or set <productVersion>.
```

| Problem | Additional facts |
| --- | --- |
| Direct call, and no POM of the build names the plugin | How to configure the plugin in a POM |
| Address or audience missing | The option and the environment variable that can supply it |
| Address that cannot be used | What is wrong with it. A user name or a password in it is never repeated |
| Address that contains the path of the service | The address to use |
| Option without a value, or with an undefined property | The place. That the plugin uses neither the environment variable nor the default instead. For an on/off option, also the valid values |
| On/off option with another value | The valid values. For `snapshots`: the option `skipSnapshots` |
| Unknown element, or unknown property on the command line that starts with `pia.` | The known names |
| Text directly inside `<sboms>` or `<sbom>`, or an element twice in one `<sbom>` | To write the path into `<file>`, and one `<sbom>` for each file |
| `tokenSource` in another form | The three valid forms. Never the value |
| Time limit that is not a whole number greater than 0 | The valid values |
| Something that looks like a token in place of a name | That Maven may already have printed it, and that a token stays valid until it expires. Never the value |
| File missing, not readable, empty, or no CycloneDX JSON | The file and the kind of problem, with line and column. Never its content |
| Pattern that finds no file | The pattern, the folder in which the plugin has searched, and how to select an SBOM |
| An SBOM that states a value twice which the plugin reads, is nested too deeply or is too large for Java | The name of the value, or the limit |
| Entry without a `file` where it is required | To name the file in this entry. In a module, that an inherited one does not count |
| Pattern that leads out of the folder of the project | That only a path may do so |
| Folder below a pattern that cannot be read | The folder. An SBOM could be missing without a word |
| Name or version in the SBOM missing or different | Both values, and the option that sets the right one |
| Name or version that is empty or has characters that cannot be printed | The option or the file |
| File selected twice, or the same name and version twice | Both files, both places and the projects that select them |
| File without a project | How to set the names, include the module or correct the selection |
| Nothing selected | How to select an SBOM. In a module, how to publish from the root project |
| Different connection settings in one build | The projects, the options and their places. Never the values |
| Two versions of the plugin in one build | Both versions, and the modules that use them |
| Network trace that would print the token | The name of the trace option and how to turn it off |
| Maven works offline (only for a publication with at least one SBOM to send) | That a dry run works offline |

## Failure while a token is obtained

[identity-token.md](identity-token.md#messages-when-there-is-no-token-to-send) lists the causes and
the corrections. For a token service, the message shows only the host and the status, never the text
of the answer. Such a failure has no category from the table of FR-025. The message names the step,
and the result of the SBOM is "not published".

## Failure of a call to PIA

| Fact | When |
| --- | --- |
| The failing step, the file with its size, product name and version, category and result | Always |
| The request ID of PIA, or that an answer without one may come from another server, such as a proxy | After an answer |
| Every possible cause, none presented as certain | An answer with several causes, such as 401. For a 401, those of FR-027 |
| PIA's explanation, cleaned | If there is one |
| The SBOM may have been stored, publishing again may duplicate it, and another file under this name and version may replace it | Result unknown |
| The service behind PIA may have created the version without an SBOM and as the latest one, and publishing again does not remove this mark. Also the version of CycloneDX that the SBOM states | The service behind PIA may have refused the SBOM |
| The address of the redirect, and to check the configured one | 3xx |
| The address that received the token, and that the token stays valid until it expires | The request reached a server, or may have |
| That no server received the token | No connection to PIA, or a refusal by the proxy |
| How often the plugin has tried | No connection to PIA |
| Host and port of the proxy, never its credentials | There was no connection to PIA, and a proxy was used |
| The Java property that allows Basic authentication for HTTPS (`-Djdk.http.auth.tunneling.disabledSchemes=`) | The proxy asks for a login (407), although Maven has credentials for it |
| How to add a certificate authority to the Java installation | The identity of the server cannot be verified |
| What to do next: check each cause, and ask the administrators of PIA with the request ID | 401 |
| What to do next: correct the value that the explanation names | 422 |
| What to do next: read the explanation. The configured address may be wrong, the service behind PIA may not accept this version of CycloneDX, or a server in between may not accept the size | Any other 4xx |
| What to do next: ask the administrators of PIA, with the request ID if there is one, whether the SBOM has been stored. If an answer has no request ID, first check the configured address. To publish again, send the same file | Result unknown |
| What to do next: check the address, the network and the proxy, then start the job again | No connection to PIA |
| What to do next: enter or correct the login of the proxy in Maven's settings | The proxy asks for a login (407) |
