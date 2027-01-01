# Contract: Identity Token

**Plan**: [../plan.md](../plan.md) | **Data model**: [../data-model.md](../data-model.md)

This file says how the plugin obtains the identity token of a CI job, checks it and protects it. It
implements specification [001](../../001-secure-token-handling/spec.md) and the Principles I and IX
of the constitution. The option and its values are public API.

## The option `tokenSource`

The option says where the token comes from. It never contains the token itself.

| Value | What the plugin does |
| --- | --- |
| `request` | It asks the CI platform for a token |
| `env:NAME` | It reads the environment variable `NAME`. The name consists of letters, digits and `_`, and does not begin with a digit |
| `file:PATH` | It reads the file. A relative path starts at the folder of the POM with which Maven was started |

### Which way is used

The CI platform offers a token request if the variables `ACTIONS_ID_TOKEN_REQUEST_URL` and
`ACTIONS_ID_TOKEN_REQUEST_TOKEN` both have a value. The plugin does not look at the name of the
platform.

| `tokenSource` | Token request offered | Way | If it yields no token |
| --- | --- | --- | --- |
| Not set | Yes | Request, even if `PIA_ID_TOKEN` is set | The publication fails |
| Not set | No | Variable `PIA_ID_TOKEN` | The publication fails. The message names both causes: the job may not request a token, and the variable is missing |
| `request` | Yes | Request | The publication fails |
| `request` | No | None | The publication fails: the job may not request a token |
| `env:NAME` | Yes or no | This variable | The publication fails |
| `file:PATH` | Yes or no | This file | The publication fails |
| Empty, with an undefined property or in another form | Yes or no | None | The local checks fail |

- The plugin never tries a second way (001, FR-002).
- The local checks and the dry run look only whether the two variables of the platform have a value,
  so that the overview can name the way. They do not read the token, the token file or the variable
  that holds the token (FR-018).
- If the plugin requests the token although a variable `PIA_ID_TOKEN` exists, a publication says
  once that this variable is not used.
- All projects of a build that select SBOMs need the same value.

### A token in the place of a name

The usual mistake is `${env.PIA_ID_TOKEN}` instead of `env:PIA_ID_TOKEN`. Maven then puts the token
itself into the option. The local checks therefore refuse a value of `tokenSource` or `audience`
that contains a token at any position. The sign of a token is a run of base64url characters in front
of a dot that decodes to a JSON object.

The message does not show the value, not even in part. It says that Maven may already have printed
it, and that a token stays valid until it expires (001, FR-006). It also says what to do: if others
can read this output, delete it or limit the access to it, and tell the administrators of PIA. A
value of `tokenSource` in any other wrong form is not shown either, because it can be another
secret.

## Requesting a token

The code cites the official description of this interface:
<https://docs.github.com/en/actions/reference/security/oidc>.

| Part | Value |
| --- | --- |
| Address | `ACTIONS_ID_TOKEN_REQUEST_URL` without any change, then `&` if it contains a `?` and otherwise `?`, then `audience=` with the configured audience, percent-encoded |
| Method | `GET` with an empty body in the wrapper of R13 ([research](../research.md)), which shows when the connection is ready and whether only the proxy has answered. The request therefore contains `Content-Length: 0` |
| `Authorization` | `Bearer ` and the value of `ACTIONS_ID_TOKEN_REQUEST_TOKEN` |
| `Accept` | `application/json` |
| `User-Agent` | `pia-maven-plugin` |
| Answer | 200 with a JSON object of at most 64 KiB. The token is the text in its member `value`. The plugin ignores all other members |

One implementation serves every platform that offers this interface:

| Platform | How a job gets the right |
| --- | --- |
| GitHub.com and GitHub Enterprise Server | `permissions:` with `id-token: write`, only in the publication job |
| Gitea | The same |
| Forgejo | `enable-openid-connect: true`, only in the publication job |

- The request uses the same HTTP client, the same rules for encryption, certificates and proxies,
  and the same two time limits as the upload, see [pia-sbom-upload.md](pia-sbom-upload.md). An
  address without encryption is refused, except a loopback address with `allowHttpOnLoopback`.
- The credential goes only to this address. A redirect is not followed.
- The characters of the address and the credential are checked before the request is built, because
  the JDK repeats a wrong value in its message.

### Repeated attempts

A request for a token changes nothing, so it can be repeated. There are at most 3 attempts for each
token, with pauses of 3 and 10 seconds. The header `Retry-After` is ignored.

| Result of an attempt | Repeated |
| --- | --- |
| No connection, a lost connection, an answer that is cut off, a time limit | Yes |
| Status 429, 500, 502, 503 or 504 | Yes |
| A certificate that cannot be verified, or a proxy that asks for a login (407) which the plugin does not have, does not send or has sent in vain | No |
| Any other status, also a redirect | No |
| 200 without a token, or an answer that is too long | No |
| A token that fails the check below | No |

With the default limits, the plugin gives up after 403 seconds at the latest: three attempts of 130
seconds and the two pauses. A second call for the login at a proxy belongs to the same attempt and
shares its time limit for the connection (R16). The wrapper also refuses the repetition that the JDK
itself makes if the connection is lost before the answer.

## The check before the token is sent

The plugin checks every value, whichever way it came. It stops at the first rule that is broken and
sends nothing (001, FR-012).

1. White space and line breaks at both ends are removed. Something has to remain.
2. The value has at most 64 KiB. The plugin does not read more of a file or an answer.
3. It contains only the characters of base64url (`A` to `Z`, `a` to `z`, `0` to `9`, `-`, `_`) and
   dots.
4. It has exactly two dots. With four dots, it is an encrypted token, which PIA cannot read. The
   message says so.
5. The first and the second part each decode to exactly one JSON object, in which no member is
   repeated.
6. In the first part, `alg` is a text that is not empty and not `none`, in upper or lower case. The
   third part, the signature, is not empty and can be decoded.
7. In the second part, `aud` is a text or a list of texts that is not empty. One of them is exactly
   the configured audience.

The plugin refuses a token for no other reason (001, FR-013). The platform, the issuer, the expiry,
the algorithm and the signature are left to PIA. Only a value that has passed the check can be
handed to the code that calls PIA.

## The warning about the audience

The overview shows the address and the audience. It warns if the audience names another host than
the address (001, FR-003). An audience names a host

- if it begins with `https://`, `http://` or `//`;
- or if the part before the first `/`, `?` or `#`, without a port, is an IP address, `localhost`, or
  a name with a dot whose last part is not a number.

Every other audience, such as `urn:example:pia` or a UUID, names no host, and there is no warning.
The hosts are compared without upper and lower case, without the port and a dot at the end, and in
the ASCII form of international names. The warning never stops a publication. An audience that the
plugin has taken from the address never leads to it (003, FR-006).

## How the plugin protects the token

| Rule | Requirement |
| --- | --- |
| The plugin obtains a token only after all local checks, and only when the next step is the call to PIA | 001, FR-004 |
| Each SBOM gets a token of its own. A file or a variable is read again for each SBOM. If no connection to PIA was possible, the next attempts for the same SBOM use the same token, because no server has received it | 001, FR-005 |
| The token stays in memory and only until the call has ended. It is not written to a file, a property or the session, and not passed to another program | 001, FR-009 |
| The object that holds the token shows a fixed text when it is printed | 001, FR-007 |
| A token file is only read. The plugin does not copy, change or delete it | 001, FR-010 |
| The plugin shows nothing that it has read in a token except its audiences: three at most, cleaned and shortened | 001, FR-011 |
| The plugin stops before it obtains a token if a network trace of Java would print it. The dry run finds this too | 001, FR-008; FR-018 |
| Once a call has reached a server and failed, the plugin obtains no other token in this run | 001, FR-016 |
| The plugin never prints a command that asks the CI platform to mask the token, because this command contains the token | 001, FR-007 |

These rules cover the plugin. Other code in the same job can still reach the token, see
[publication-job.md](publication-job.md).

## Messages when there is no token to send

Every message names the way that was used, and says that this SBOM was not sent to PIA. It never
shows the credential, the token or the text of an answer. For the token service, it shows only the
host and the status.

| What was wrong | Correction in the message |
| --- | --- |
| The job may not request a token, and `PIA_ID_TOKEN` is missing | On GitHub Actions and Gitea `id-token: write`, on Forgejo `enable-openid-connect: true`, and only in the publication job, because every job with this right can publish. On other platforms, supply `PIA_ID_TOKEN` or set `tokenSource` |
| `request` is set, but the job may not request a token | The same rights, only in the publication job |
| The variable is missing or empty | GitLab CI: name it under `id_tokens` of this job. Jenkins: call Maven inside `withCredentials`. Other platforms: set it for the step that calls Maven |
| The file is missing, is no regular file, cannot be read, is empty or is too long | Create it in the same job before Maven is called, and check who may read it |
| The request address is unusable or not encrypted | The platform has to offer HTTPS. Check whether a step has changed the variable |
| The credential contains characters that a header cannot have | Check whether a step has changed the variable |
| After 3 attempts, still no complete answer or the status 429, 500, 502, 503 or 504 | Start the job again. Check the status of the platform and the proxy |
| The certificate cannot be verified | First check whether a step of the job has changed the variable `ACTIONS_ID_TOKEN_REQUEST_URL`. Add a certificate authority to the Java installation of the job only if it belongs to your own organization or to the operator of the CI platform, and get its certificate from them, never from this connection. The credential was not sent |
| The proxy asks for a login (407) | The same facts and corrections as for a call to PIA, see [messages.md](messages.md#a-proxy-that-asks-for-a-login). The credential was not sent |
| A redirect | Check the address of the platform and the proxy. The plugin has not followed it |
| 401 or 403 | Check that the job is still running and has the right to request a token. This right belongs only in the publication job |
| Another status, or 200 without a token | Tell the operators of the platform |
| The value is not a token | It names the rule: characters, number of parts, or content. The source has to hold the token alone, without quotes, `Bearer` or JSON around it |
| The token is encrypted | Ask the platform for a signed token |
| The token is not signed | Use the identity token of the platform |
| The token names no audience, or another one | It shows the expected and the actual audience. Set the audience where the token is created, or set the option to the one that PIA expects |

## The platforms

The plugin contains no list of platforms or issuers. This table is for the documentation. The
examples are in [publication-job.md](publication-job.md).

| Platform | Way | Where the audience is set | Lifetime of a token |
| --- | --- | --- | --- |
| GitHub.com, GitHub Enterprise Server, Forgejo, Gitea | Request | The plugin asks for the configured one | Set by the platform, a few minutes on GitHub.com |
| GitLab CI, any instance | Variable, named under `id_tokens` | `aud` under `id_tokens` | The time limit of the job, or 5 minutes if it has none |
| Jenkins with the plugin "OpenID Connect Provider" | Variable or file, inside `withCredentials` | In the credential, by an administrator | One hour by default, set for the whole instance |
| Any other platform | A step of the job writes a file or sets a variable | In the command or the request of this step | Depends on the platform |

The ways differ in how easily a token is disclosed by accident (001, FR-019), from the least to the
most exposed:

1. *Request*: the token exists only in the memory of the plugin. The credential for the request is
   in the environment of the job, however, and can obtain tokens for any audience.
2. *File*: only programs that know the path and may read the file see it.
3. *Variable*: every program that the job starts inherits it, and many tools print their
   environment.

None of them protects the token from other code in the same job.

## Adding another way to request a token

A platform with another request interface needs one new class and one more entry in the ordered list
of request interfaces. The option, the existing interface, the check and the code that calls PIA do
not change (constitution, Principle IX). Before that, the platform can already be used with `env:`
or `file:`.
