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
   a header or the content of a file. The plugin describes in its own words what happened. The goal
   and the listener also catch every error that nobody has foreseen, see [the last
   section](#an-error-that-nobody-has-foreseen).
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
| A project without a selection of its own: a module, or a root project with modules | It selects no SBOM itself |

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
| A warning for each property that starts with `pia.` in a POM or in `settings.xml` and sets no option, and for each unknown element of the plugin's configuration in a project in which the goal does not run, once for each place. The known names or, for `pia.enabled` and the like, the element to write. Never the value. Not for a skipped project | [Research](../research.md), R5 |
| Every SBOM that is left out, with the reason. For a SNAPSHOT version, also all the facts of the other SBOMs. For a skipped project, only the path | FR-004, FR-005, FR-008; Story 6, scenario 4 |
| That the list of the root project does not apply, and why | FR-014 |
| The modules that a limited build leaves out, because an SBOM of the whole product may then be incomplete. Not if the command line names only this goal | [Research](../research.md), R10 |
| Both versions, if the configured one and the one in the SBOM differ, with a warning | FR-016 |
| Both names, if the configured one and the one in the SBOM differ. With a warning, if the name in the SBOM is not the artifactId of the project to which the SBOM belongs either, or if the SBOM belongs to no project | FR-008, FR-016 |
| The latest flag as a request | FR-008 |

A dry run shows the same overview. Only the first line differs: it says that the SBOMs would be
published, not that they are. The overview then ends with:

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
and the correction. Before this message, the plugin shows the inherited names and versions that it
has ignored, and the warnings about unknown names, because either can be the cause of a problem.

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
| Address missing | The option and the environment variable that can supply it |
| Address that cannot be used | What is wrong with it. A user name or a password in it is never repeated |
| Address that contains the path of the service | The address to use |
| Option without a value, or with an undefined property | The place. That the plugin uses neither the environment variable, the host of the address nor the default instead. For an on/off option, also the valid values |
| On/off option with another value | The valid values. For `snapshots`: the option `skipSnapshots` |
| Unknown element in a project in which the goal runs, or unknown property on the command line that starts with `pia.` | The known names. For `pia.enabled` and the like, where this option can be set instead |
| Text directly inside `<sboms>` or `<sbom>`, or an element twice in one `<sbom>` | To write the path into `<file>`, and one `<sbom>` for each file |
| `tokenSource` in another form | The three valid forms. Never the value |
| Time limit that is not a whole number greater than 0 | The valid values |
| Something that looks like a token in place of a name | That Maven may already have printed it, and that a token stays valid until it expires. What to do: if others can read this output, delete it or limit the access to it, and tell the administrators of PIA. Never the value |
| File missing, not readable, empty, or no CycloneDX JSON | The file and the kind of problem, with line and column. Never its content |
| Pattern that finds no file | The pattern, the folder in which the plugin has searched, and how to select an SBOM |
| An SBOM that states a value twice which the plugin reads, is nested too deeply or is too large for Java | The name of the value, or the limit |
| Entry without a `file` where it is required | To name the file in this entry. In a module, that an inherited one does not count |
| Pattern that leads out of the folder of the project | That only a path may do so |
| Folder below a pattern that cannot be read | The folder. An SBOM could be missing without a word |
| Name or version in the SBOM missing, or different from the default one, and the project has not configured it | Both values, and the option that sets the right one |
| Name or version in the SBOM different from the one on the command line, if several SBOMs are selected | Both values. That the command line comes before the POM. To leave the option out and to set the value for each SBOM in the POM, or to select only the SBOMs that state this value |
| Name or version that is empty or has characters that cannot be printed | The option or the file |
| File selected twice, or the same name and version twice | Both files, both places and the projects that select them |
| File without a project | How to set the names, include the module or correct the selection |
| Nothing selected | How to select an SBOM. In a module, how to publish from the root project |
| Different connection settings in one build | The projects, the options and their places. Never the values |
| Two executions of the goal in one project that give different values for the same entry, or for the default file | The project, the entry and the options that differ. To use the same values in all executions, or to give each one its own list |
| Two versions of the plugin in one build | Both versions, and the modules that use them |
| Maven does not say where a name, a version or an entry of a module was written, so the plugin cannot tell whether the project's own POM sets it | The project and the option. That this happens with a POM in another notation than XML, or after another plugin has replaced the model. To give the name or the version on the command line, or to publish with a separate POM that selects the files and sets their names and versions |
| A name or a version in `settings.xml` that hides the one of the project's own POM | The profile. To remove it there, or to give the value on the command line |
| A `false` in `settings.xml` for `pia.skip`, `pia.skipSnapshots` or `pia.dryRun` that hides the value of a POM | The profile. To remove it there, or to set it to `true` |
| A project without a POM file in which the goal runs and whose model names the plugin | The project. To publish without it, or to set `skip` for it |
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
| The status of the answer or, if there is no complete answer, what happened instead | Always |
| The request ID of the answer. If there is none, or if it has another form than PIA uses, also that the answer may come from another server, such as a proxy | After an answer |
| Every possible cause, none presented as certain | An answer with several causes, such as 401. For a 401, those of FR-027 |
| PIA's explanation, cleaned | If there is one |
| The SBOM may have been stored, publishing again may duplicate it, and another file under this name and version may replace it | Result unknown |
| The service behind PIA may have created the version without an SBOM and as the latest one, and publishing again does not remove this mark. Also the version of CycloneDX that the SBOM states | The service behind PIA may have refused the SBOM |
| The address of the redirect, and to check the configured one | 3xx |
| The address that received the token, and that the token stays valid until it expires. If this is not the address of your PIA installation: tell the administrators of PIA, who can see what was uploaded for the project | The request reached a server, or may have |
| That no server received the token | No connection to PIA, a server whose identity cannot be verified, or a refusal by the proxy |
| How often the plugin has tried | No connection to PIA |
| Host and port of the proxy, never its credentials | There was no connection to PIA, and a proxy was used |
| Why the plugin has not logged in at the proxy, and what helps, see [below](#a-proxy-that-asks-for-a-login) | The proxy asks for a login (407) |
| The possible causes: the address is wrong, or another server answers in the place of PIA. The certificate has expired or is for another host. This Java installation does not know the authority that has issued it, or cannot read its trust store | The identity of the server cannot be verified |
| What to do next: check the option `endpoint` first. Add a certificate authority to the Java installation only if it belongs to your own organization or to the operator of this server, and get its certificate from them, never from this connection | The identity of the server cannot be verified |
| What to do next: check each cause, and ask the administrators of PIA with the request ID | 401 |
| What to do next: correct the value that the explanation names | 422 |
| What to do next: read the explanation. The configured address may be wrong, the service behind PIA may not accept this version of CycloneDX, or a server in between may not accept the size | Any other 4xx |
| What to do next: ask the administrators of PIA, with the request ID if there is one, whether the SBOM has been stored. If the answer has no request ID, or one in another form than PIA uses, first check the configured address. To publish again, send the same file | Result unknown |
| What to do next: check the address, the network and the proxy, then start the job again | No connection to PIA |

### A proxy that asks for a login

The message names the proxy and the methods of login that it offers, cleaned like every text from
outside. It says that no server has received the token. For the reason, it takes the first row that
fits ([research](../research.md), R16):

| Reason | What the message says | What to do next |
| --- | --- | --- |
| The plugin has sent the login, and the proxy asks again | The proxy has not accepted the login in Maven's settings | Correct the user and the password there. If they are right and the property below is not set, another plugin of this run may have used the HTTP client of the JDK before, and Java has then left out the login. The property helps |
| The proxy does not offer Basic | The plugin supports only Basic. If Maven names a user: the password was not sent | Use a proxy that offers Basic or needs no login |
| Maven names no user | Maven's settings name no user for this proxy | Enter the user and the password there. If the proxy also offers Digest or NTLM and the property is not set: set the property too |
| The property forbids Basic | The password was not sent, because this property forbids Basic | Set the property to nothing |
| The proxy also offers Digest or NTLM, and the property is not set | The password was not sent. With Basic, it would travel in readable form, and the proxy also offers a safer method, which the plugin does not support | Set the property, or use a proxy that offers only Basic or needs no login |

The property is `-Djdk.http.auth.tunneling.disabledSchemes=`, with nothing behind the equals sign.
Whenever the message names it, it also says that the password then travels to the proxy in readable
form. It names the property only where it helps.

## An error that nobody has foreseen

The goal and the listener catch every other error, also a missing class, a stack that is too deep
and a lack of memory. Without this, Maven would print the text of the error, and the summary would
be missing.

```text
[ERROR] Step "send the SBOM to PIA" failed because of an unexpected error.
[ERROR] SBOM: "target/bom.json" (48211 bytes), "my-product" "1.1.0". Result: unknown.
[ERROR] Error: java.lang.NullPointerException at <class, method, file and line>.
[ERROR] Its text is not shown, because it could contain a secret.
```

The sample is shortened. The table counts:

| Fact | When |
| --- | --- |
| The step and the class of the error. The first place in the code of this plugin that its trace contains, with class, method, file and line. That its text is not shown, because it could contain a secret | Always |
| The SBOM with its size and its result, which is the same as in the summary ([states](../data-model.md#selected-sbom)). For an unknown result, also the facts above. If a server has refused the SBOM or has redirected the request, also the fact above about the address that received the token | The plugin has begun with an SBOM |
| That no SBOM was sent, and that no token was obtained. If the plugin was reading or checking a file, also this file with its size | Before the first SBOM |
| How to give Maven more memory, for example with `MAVEN_OPTS=-Xmx2g`, how much it may use now, and the size of all SBOMs that the plugin has read so far | A lack of memory |
| To report the error to the developers of the plugin | Any other error |

The steps have these names: "read the configuration", "check the configuration and the SBOMs",
"obtain a token", "send the SBOM to PIA", "write the summary" and, if the message itself fails,
"publish the SBOMs". In this last case, the listener writes one line with the step, the class and
the place. It says that the lines above show which SBOMs PIA has accepted, and that an SBOM whose
sending has begun may have been stored.

If the plugin has begun with an SBOM, the summary follows as after any other failure. The build
fails in every case, and Maven's own work at the end of the session goes on. After a lack of memory,
the message and this work can be missing if another part of the Java process keeps the memory full,
or if the Java option `-XX:+ExitOnOutOfMemoryError` ends Maven at once.
