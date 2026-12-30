# Contract: SBOM Upload to PIA

**Plan**: [../plan.md](../plan.md) | **Checked against**: PIA commit `bf859c0`, on 2026-12-29

PIA's implementation is the authority (constitution, Principle III). This file describes what the
plugin sends and how it reads the answer. The mock PIA of the tests follows it. The files of PIA
that define the contract are `pia/main.py` (`authenticate`, `upload_sbom`), `pia/models.py`
(`PiaUploadPayload`, `PiaUploadResponse`) and `pia/dependencytrack.py`.

## Request

```http
POST {endpoint}/v1/upload/sbom HTTP/1.1
Authorization: Bearer <identity token>
Content-Type: application/json
Accept: application/json
User-Agent: pia-maven-plugin

{"product_name":"my-product","product_version":"1.1.0","is_latest":true,"bom":"<base64>"}
```

| Field | Rule in PIA | What the plugin does |
| --- | --- | --- |
| `Authorization` | Has to start with `Bearer `, with this spelling | Sends exactly this form |
| `Content-Type` | Without a JSON type, PIA does not read the body as JSON and answers 422 | Always `application/json` |
| `product_name` | Text, not empty, printable | Checks the same rule before it obtains a token |
| `product_version` | Text, not empty, printable | The same |
| `bom` | Text. PIA does not look inside and passes it on | Base64 (RFC 4648, section 4, with padding, one line) of the checked bytes |
| `is_latest` | `true` or `false`, no text or number. Default `true` | Always sends it |

- "Printable" is the rule of Python's `str.isprintable()`: no control, format, surrogate, private
  use or unassigned character, and no separator except the ordinary space. A character that only a
  newer version of Unicode knows is left to PIA.
- The plugin sends no other field and no other header with information about the build (FR-020). The
  `User-Agent` has no version, neither of the plugin nor of Java or Maven.
- PIA ignores unknown fields without an error, so a misspelled `is_latest` would not be noticed. The
  tests compare the exact set of fields.
- PIA sets no limit for the size of the body. A server in front of it may have one.

## Answers

| Status | PIA's reason | Body |
| --- | --- | --- |
| 200 | Dependency-Track accepted the SBOM for processing | `{"polling_url": "<http or https address>"}` |
| 401 | Header, token, issuer, workload or claims refused, or no product with this name in the project | `{"detail": "<text>"}`. No `WWW-Authenticate` header |
| 422 | No `Authorization` header, no valid JSON, or a field that breaks a rule | `{"detail": [{"type", "loc", "msg"}, ...]}`, some entries also with `ctx` |
| 502 | The upload request from PIA to Dependency-Track failed | `{"detail": "<text>"}` |
| 500 | Unexpected error, for example an unreadable success answer of Dependency-Track | Plain text |
| Any other than 2xx | Dependency-Track refused the SBOM. PIA passes on its status and body, also a 400, 401, 403 or 404. If the configured address has a wrong path, PIA itself answers 404 | As sent by Dependency-Track, or `{"detail": "Not Found"}` |

Every answer of PIA has the header `X-Request-ID` with 16 hexadecimal digits, which PIA creates
itself. An answer without it comes from another server, such as a proxy. A value in another form can
come from such a server too. The message shows it and says so.

## How the plugin reads the answer

This is the table of FR-025, in the order in which the plugin applies it. The status decides, never
the wording (constitution, Principle III).

| What the plugin sees | Category | Result |
| --- | --- | --- |
| No connection to PIA, a server whose identity cannot be verified, or a refusal by the proxy | Transport error | Not published |
| No complete answer, and the sending may have begun | Transport error | Unknown |
| 200, and the body is a JSON object whose `polling_url` is an `http` or `https` address | Success | Accepted |
| 401 | Authentication or authorization | Not published |
| 422 | Invalid request | Not published |
| Any other 4xx | Refusal by PIA, the service behind it or a server in between | Not published |
| 3xx | Redirect | Not published |
| 500, 502 or any other 5xx | Server error | Unknown |
| Anything else: 200 with another body, another 2xx, a status outside the known ranges | Unexpected answer | Unknown |

- The plugin knows for certain that nothing was sent only if the HTTP client never asked for the
  body of the request. In every other case without a complete answer, the result is "unknown", also
  if the connection was cut during the TLS handshake or if the answer is not correct HTTP.
- If a proxy asks for a login before there is a connection to PIA (407), the JDK returns this status
  like an answer. The plugin recognizes it because the client has not asked for the body and, once
  the plugin has locked the body, can no longer do so (R13): nothing was sent, and no server has
  received the token. A 407 after that is the answer of a server, and the plugin treats it like any
  other 4xx. Any other refusal of a proxy, such as 403 or 502, looks like a missing connection, and
  the plugin treats it like one.
- The first request of an attempt never contains a login for the proxy. If the proxy answers 407,
  the plugin reads every method of login that this proxy offers. The methods can stand in one
  `Proxy-Authenticate` header or in several, in upper or lower case. Only a comma outside of quotes
  separates two parts of a header (RFC 9110, section 11.6.1). Inside of quotes, a backslash protects
  the next character. A part is a method if its first word stands alone or has a blank and something
  other than `=` behind it. Otherwise, it is a parameter. If the rules of R16 allow it, the plugin
  makes the call once more, with the login from Maven's settings and a new body. The body of the
  first call stays locked. Both calls are one attempt and share the time limit for the connection.
  In every other case, the plugin sends no password.
- For a 401, the message lists all causes of FR-027. If the cause was the service behind PIA, this
  service may have created the version (FR-028). The same warning belongs to every other 4xx and to
  every 5xx, but not to a 422 whose `detail` is a list, because PIA itself has then refused the
  request.
- The plugin reads at most 64 KiB of an answer. For a 200, a longer body makes the answer
  unexpected. For every other status, only the explanation is shortened.
- The explanation comes from the body. If the body is a JSON object whose member `detail` is a text,
  it is this text, followed by the entries of a list `errors`, as in an answer of Dependency-Track.
  If `detail` is a list, as in a 422 of PIA, it is `loc` and `msg` of each entry. Every other body
  is shown from its beginning.
- `polling_url` is shown and never called. The token is never sent there.
- PIA reads the complete body first. A server in front of it may answer earlier, for example with
  a 413. The plugin accepts such an answer. Over TLS, it can be lost when the server closes the
  connection. The result is then "unknown", and the message gives the size of the SBOM.

## What is never repeated

| Situation | Repeated |
| --- | --- |
| No connection to PIA: name not found, connection refused, any refusal by the proxy except 407, time limit for the connection | Yes. At most 3 attempts in all, with pauses of 3 and 10 seconds |
| The identity of the server cannot be verified, or the proxy asks for a login (407) which the plugin does not have, does not send or has sent in vain | No. A new attempt would give the same result |
| The sending may have begun | No |
| Any answer, also 429 or 503 with `Retry-After` | No |
| An error that nobody has foreseen has stopped the call | No. The result is "unknown" |

The next attempts for the same SBOM use the same token, because no server has received it. After the
last failure, no other SBOM of the run is sent and no other token is obtained (FR-024; 001, FR-016).

## Connection

These settings are shared by every PIA service and by the token request, see
[research](../research.md), R12 to R17:

- HTTP/1.1, a new client for each call, and no redirect;
- the certificates that the Java installation trusts, and an explicit check of the host name;
- the proxy from Maven's settings, or explicitly none. A loopback address never uses a proxy;
- the two time limits of the [goal](maven-goal.md#connecttimeoutseconds-and-answertimeoutseconds),
  enforced by the plugin itself;
- a body that can be handed out only once.

## Mock PIA of the tests

The mock implements the first two tables above, with the order of checks of PIA. A trial with a copy
of the structure of PIA's endpoint and FastAPI 0.170.1 (PIA pins 0.165.2) showed this order:

1. A body that is not JSON: 422, whatever the header contains.
2. No `Authorization` header: 422, together with all the fields that break a rule.
3. A header without `Bearer `, a token that is not a JWT, another audience, an expired token, or an
   unknown workload: 401, even if a field also breaks a rule.
4. A field that breaks a rule, or no JSON `Content-Type`: 422.
5. A product that is not registered: 401.
6. Otherwise 200, with a `polling_url` on an address that fails the test if it is ever contacted.

It counts an upload when its headers arrive, so that an upload that breaks off is not overlooked. A
second port only counts connections. It is used where the plugin must not connect at all. Two more
ports are needed for a server whose identity cannot be verified and for a refusal by the proxy:

- One gives the same answers over HTTPS. The tests create its certificate with `keytool` of the JDK,
  for `pia.example.org` and the hosts below it. A test trusts this certificate or not, and calls the
  right host or another one.
- The other one plays a proxy. For each host, a test says with which header lines its 407 offers
  methods such as Basic, Digest, NTLM and Negotiate, which login is right, how long it waits, and
  whether it refuses with another status, such as 403. It records every request byte by byte. Every
  tunnel ends at the port with HTTPS, whatever host the client names.

Each test can replace the answer: any status, header and body, a delay, a cut connection before,
during or after the body, a redirect, an endless or very large body.

The mock is updated together with the contract baseline of the constitution.
