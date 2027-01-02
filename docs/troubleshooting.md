# Troubleshooting

This page explains the messages of a failed publication. Each message already names the step, the
reason and what to do next. If this is not enough, search this page for the words of the message.

## Find the reason

The message begins with the failed step:

| Step | What has happened | Where to read on |
| --- | --- | --- |
| None, but a list of problems | The plugin has found a mistake before it obtained a token. Nothing was sent | [options.md](options.md) describes each option |
| `obtain a token` | There is no token for this SBOM, so it was not sent | [No token](#no-token) |
| `send the SBOM to PIA` | PIA did not accept the SBOM, or no complete answer has arrived | [No success at PIA](#no-success-at-pia) |

At the end, the log shows the result of each SBOM:

| Result | Meaning |
| --- | --- |
| `accepted` | PIA has accepted the SBOM. A new run sends it again |
| `not published` | PIA has not stored the SBOM. You can publish it again once the reason is corrected |
| `unknown` | PIA may have stored the SBOM. Read [Publish again](publishing.md#publish-again) before you start the job again |
| `not attempted` | The plugin has stopped before this SBOM |
| `left out` | The option [`skipSnapshots`](options.md#skipsnapshots) has left it out |

If the build fails before the plugin starts, for example because a download was refused, see
[From where the job takes the plugin](security.md#from-where-the-job-takes-the-plugin).

## No success at PIA

The message names a category. The status alone does not say who has answered, because PIA hands on
the answers of the service behind it, and a proxy can answer too. If the message says that the
answer may come from another server, check the option `endpoint` first.

| Category | Status | Result | What to do |
| --- | --- | --- | --- |
| "authentication or authorization" | 401 | Not published | See [Refused with 401](#refused-with-401) |
| "invalid request" | 422 | Not published | Correct the value that the explanation of the server names |
| "refusal by PIA, the service behind it or a server in between" | Any other 4xx | Not published | Read the explanation. The address may be wrong, a server in between may not accept the size, or the service behind PIA may not accept this version of CycloneDX |
| "redirect" | 3xx | Not published | Correct the option `endpoint`. The plugin follows no redirect, because the other server would get the token |
| "server error" | 5xx | Unknown | Ask the administrators of PIA whether the SBOM has been stored |
| "unexpected answer" | 200 with another content, or any other status | Unknown | Usually another server answers, such as a login page. Check the option `endpoint` first |
| "transport error" | None, or 407 | Depends on the moment | See [No complete answer](#no-complete-answer) |

If the service behind PIA has refused an SBOM, it may have created the version all the same, without
an SBOM and marked as the latest one. Publishing again does not remove this mark. Ask the
administrators of PIA to correct it.

### Refused with 401

PIA uses this status for several reasons. The plugin lists them all, because it cannot know which
one it was. Often the explanation of the server helps. Check them in this order:

1. **The product name.** It has to be registered for your project under exactly this name. The
   message shows the name that was sent.
2. **The repository or the Jenkins instance.** It has to be registered for your project.
3. **The audience.** It has to be the one that the installation expects. If nobody has set one, the
   plugin uses the host of the address. Set the option `audience` if PIA expects another one.
4. **The event** that has started the job, see below.
5. **The platform and the instance.** The installation decides which ones it accepts.
6. **The time.** On many platforms, a token is valid only for a few minutes. Obtain it in the
   publication job itself, directly before the publication.
7. **PIA itself.** It may not reach the token service of your platform, or the service behind it has
   refused the SBOM. Only the administrators can see this. Give them the request ID.

### CI events that PIA refuses

PIA accepts a token only if certain events have started the job. In its version 0.10.0, these are:

| Platform | Accepted |
| --- | --- |
| GitHub Actions | `push`, `workflow_dispatch`, `release` and `schedule` |
| GitLab CI | `push`, `web`, `schedule` and `api` |

A job that was started in another way gets the status 401. This applies above all to pull requests
and merge requests, and to a workflow or a pipeline that another one has started. Publish after the
merge instead. The plugin does not check this itself, because each installation of PIA decides it
and a later version may accept other events.

### No complete answer

| Message | Result | What to do |
| --- | --- | --- |
| "there was no connection" or "there was no connection within the time limit" | Not published | The plugin has tried three times. Check the address, the network and the [proxy](options.md#a-proxy). Then start the job again |
| "the identity of the server cannot be verified" | Not published | See [The certificate](#the-certificate) |
| "the proxy asks for a login" | Not published | See [The proxy](#the-proxy) |
| "the connection was lost before the answer was complete" | Unknown | Ask the administrators of PIA whether the SBOM has been stored |
| "there was no complete answer within the time limit" | Unknown | The same. If this happens often, raise [`answerTimeoutSeconds`](options.md#connecttimeoutseconds-and-answertimeoutseconds) |

The plugin repeats only an attempt that has not reached a server. It never sends an SBOM twice by
itself, because it could then be stored twice.

If the job itself was stopped, for example by a time limit of the CI platform, the summary can be
missing. An SBOM after the words `Sending SBOM` without a result then counts as unknown.

## No token

| Message | What to do |
| --- | --- |
| "the CI platform offers no request for a token to this job" or "this job may not request a token" | Give the publication job the right to request a token. On GitHub Actions and Gitea, this is `id-token: write`, on Forgejo `enable-openid-connect: true`. GitHub does not give this right to a workflow for a pull request from a fork |
| "it is missing or empty" | GitLab CI: name the variable under `id_tokens` of this job. Jenkins: call Maven inside `withCredentials`. Other platforms: set the variable for the step that calls Maven |
| "it does not exist", "it is no regular file", "it cannot be read" or "it is empty" | Create the file in the same job before Maven is called, and check who may read it |
| "the address in it cannot be used" or "its value contains characters that an HTTP header cannot have" | A step of the job has probably changed a variable of the platform. Only the platform sets the variables that begin with `ACTIONS_ID_TOKEN_REQUEST` |
| "it has given no usable answer" | The token service has a problem, also after three attempts. Start the job again |
| "it refuses the request" | The job has ended or has no right to request a token |
| "it answers with a redirect, which the plugin has not followed" or "it has sent no token" | Check the proxy. Otherwise, tell the operators of the CI platform |
| "the value is longer than 64 KiB, so it is not a token" or "the value is not a token" | The variable or the file has to hold the token alone, without quotes, `Bearer` or JSON around it |
| "the token is encrypted, and PIA cannot read it" or "the token is not signed" | Use the signed identity token of the platform |
| "the token names no audience" or "the token names another audience" | Set the audience of PIA where the token is created, or set the option `audience` to the one that PIA expects. Without the option, the plugin expects the host of the address |

The page of each platform shows the complete job: [GitHub Actions](github-actions.md),
[GitLab CI](gitlab-ci.md), [Jenkins](jenkins.md) and [any other platform](other-platforms.md).

## The certificate

The plugin sends a token only to a server whose certificate is valid. If this check fails for PIA or
for the token service, the token or the credential has not left the job.

1. Check the address first. For PIA, this is the option `endpoint`. For the token service, check
   whether a step of the job has changed the variable `ACTIONS_ID_TOKEN_REQUEST_URL`.
2. Check whether the certificate has expired, or is for another host.
3. Check whether the Java installation of the job knows the authority that has issued the
   certificate. An old installation, or a network that opens encrypted connections, can be the
   reason.

Add a certificate authority to the Java installation only if it belongs to your own organization or
to the operator of the server. Get its certificate from them, never from the failed connection:
somebody who stands between the job and the server could have put it there. There is no option that
turns this check off.

## The proxy

The plugin uses the proxy in Maven's settings, see [A proxy](options.md#a-proxy). If the proxy asks
for a login that it does not get, the message shows the methods that the proxy offers and one of
these reasons. No server has received a token or an SBOM.

| Message | What to do |
| --- | --- |
| "Maven's settings name no user for this proxy." | Enter the user and the password there |
| "It has not accepted the login in Maven's settings." | Correct the user and the password there |
| "The plugin supports only the method Basic" | Use a proxy that offers Basic or needs no login |
| "forbids the method Basic." or "The password was not sent. With Basic, it would travel in readable form" | Read [Allow the method Basic](options.md#allow-the-method-basic) before you decide |

## Safe debug logs

The plugin prints neither the token nor the credential for a token request, also with `-X`. Other
code can do so:

- Use `-X` only in a publication job of its own. In a complete build, other plugins print every
  environment variable, also one with a token.
- Do not switch on a network trace of Java, for example with `-Djdk.httpclient.HttpClient.log`. The
  plugin stops if such a trace would print the token.
- Do not print the environment or the token in a step of the job, also not encoded. The platform
  hides only the exact text of a secret, if at all.
- Read a debug log before you show it to others. It contains paths, names of hosts and the
  properties of the build.

## A token was exposed

This has happened if a token stands in a log, a file or a POM that others can read. It has also
happened if the message says that an address has received the token, and this address is not the one
of your PIA installation. Nobody can take a token back: PIA accepts it any number of times until it
expires.

1. If others can read this output, delete it or limit the access to it.
2. Tell the administrators of PIA at once, also if the token has expired in the meantime. They can
   see what was uploaded for your project. Give them the time and the job.
3. Find out how the token got there. The usual reason is `${env.PIA_ID_TOKEN}` in the option
   [`tokenSource`](options.md#tokensource) in place of `env:PIA_ID_TOKEN`.
4. If a wrong server has received it, correct the option `endpoint` or the variable `PIA_ENDPOINT`,
   and find out who has set it. Do not start the job again before the address is right, because it
   would send the next token there.

If the credential for a token request was exposed, somebody could obtain tokens with it as long as
the job was running. Stop the job, and then do the same.

## Ask a question

Ask questions about the plugin in the [issues](../../../issues) of this repository. Look first
whether somebody has asked the same. Name the version of the plugin, the CI platform and the lines
of the message.

Everybody can read the issues. Never write an identity token, a password or a key there, and read
the lines of a log before you copy them.

The administrators of your PIA installation answer questions about the registration of your project
and its products.

## Report a mistake in the plugin

If the message says that an unexpected error has occurred, report it in the
[issues](../../../issues) with the lines of the message. They contain the kind of the error and its
place in the code, but not its text, because this text could contain a secret. Do not describe a
weakness in a public report, see [SECURITY.md](../SECURITY.md).
