# Publishing from another platform

The plugin works on every CI platform that can give an identity token to a job. It contains no list
of platforms. This page shows which way fits, and how a job on a platform that the plugin does not
know publishes the SBOMs.

There are complete examples for [GitHub Actions](github-actions.md), [GitLab CI](gitlab-ci.md) and
[Jenkins](jenkins.md).

## Platforms that the plugin supports, and those that PIA accepts

These are two different things. The plugin can take the token of any platform. The installation of
PIA decides which platforms, instances and projects it accepts. Ask its administrators before you
set up the job. If PIA does not know your platform, it answers with the status 401, and no setting
of the plugin can change this.

## How the plugin gets the token

| Platform | Way | Where the audience is set | Lifetime of a token |
| --- | --- | --- | --- |
| GitHub.com, GitHub Enterprise Server, Forgejo, Gitea | The plugin requests it | The plugin asks for the configured one | Set by the platform, a few minutes on GitHub.com |
| GitLab CI, any instance | Variable, named under `id_tokens` | `aud` under `id_tokens` | The time limit of the job, or 5 minutes if it has none |
| Jenkins with the plugin "OpenID Connect Provider" | Variable or file, inside `withCredentials` | In the credential, by an administrator | One hour by default, set for the whole instance |
| Any other platform | A step of the job writes a file or sets a variable | In the command or the request of this step | Depends on the platform |

A job can request a token only if it has the right to do so. Give this right only to the publication
job, because every job that has it can publish for your project:

| Platform | How a job gets the right |
| --- | --- |
| GitHub.com and GitHub Enterprise Server | `permissions:` with `id-token: write` |
| Gitea | The same |
| Forgejo | `enable-openid-connect: true` |

On Forgejo and Gitea, the workflow is similar to the one for
[GitHub Actions](github-actions.md). Not every setting of that example exists there.

On every other platform, the option [`tokenSource`](options.md#tokensource) names the variable or
the file that holds the token.

## A platform that the plugin does not know

The commands of the publication job are in
[examples/other-platform.sh](examples/other-platform.sh). Copy them into the configuration of your
job. They are not a script that you have to maintain: the publication itself is the one call of
Maven at the end.

1. Let the administrators of PIA register your project and your products, see
   [Before the first publication](../README.md#before-the-first-publication).
2. Configure the plugin in your POM, as in
   [examples/project-pom.xml](examples/project-pom.xml).
3. Copy
   [examples/publish/.mvn/publish-settings.xml](examples/publish/.mvn/publish-settings.xml) into the
   `.mvn` folder of your project, next to the POM. With these settings, Maven downloads everything
   from Maven Central. If the file is missing, the job stops.
4. Create a job for the publication that follows these rules:
   - It starts only after the build job has succeeded, and runs on a new machine or in a new
     container. No build has access to its home folder.
   - It runs only for the main branch, the release branches and the tags, never for a pull request.
     If the platform does not know whether a branch is protected, name the branches, and protect
     them in the repository.
   - Only this job can get an identity token.
   - The platform checks out the reviewed commit. The files of the build job lie in another folder
     next to the checkout.
   - It takes over no cache and no variable from the build job.
   - The job has a time limit. Images and other tools that it uses are named by their digest or
     commit.
   - The runs of one branch follow each other, if the platform can do this. Two runs can still end
     in another order than they have started. The next run then corrects an older SBOM.
5. Copy the commands into one step of this job, so that they run in one shell. Replace
   `get-id-token` by the command of your platform. It writes a token for the audience of PIA to its
   standard output, with the shortest lifetime that is possible. Any other output would end up in
   the file too.

If the address and the audience do not stand in a POM, set `PIA_ENDPOINT` and `PIA_AUDIENCE` in the
configuration of the publication job, never in the build job.

The step writes the token into a new folder that only the user of the job can read, and deletes this
folder at the end, also after a failure or a signal. Nothing can delete it if the platform kills the
job. If your platform has a folder that it removes with the job, let the variable `TMPDIR` name it.

## With the dedicated POM

Your POM can bring other code into the publication job:

- Maven extensions of your project and of its parent POMs,
- libraries that your POM or a parent POM adds to this plugin.

This code can take the token. The small POM
[examples/publish/pom.xml](examples/publish/pom.xml) avoids this. It has no parent, no extension and
no library. This is good practice, but not a requirement.

Copy the folder [examples/publish/](examples/publish/) with its `.mvn` folder into your project, and
adapt the paths and names of the SBOMs. The job then runs only for a protected tag, because the
version of the product comes from the name of the tag, here in the variable `version`, without a
prefix such as `v`.

The last commands start Maven in the folder `publish/`. Do not call it in the folder above with
`--file=publish/pom.xml` instead. Maven would then load the extensions of your project:

```shell
# 2. Publish them. Replace get-id-token by the command of your platform. It writes a token for the
#    audience of PIA to its standard output, with the shortest lifetime that is possible.
cd "$checkout/publish"
get-id-token --audience pia.example.org > "$work/token"
mvn --batch-mode \
  --settings .mvn/publish-settings.xml --global-settings .mvn/publish-settings.xml \
  "-Dmaven.repo.local=$work/repository" "-Dpia.tokenSource=file:$work/token" \
  "-Dpia.productVersion=$version" \
  org.eclipse.csi:pia-maven-plugin:1.0.0:publish-sbom
```

The plugin compares this version with the one in each SBOM. If the name in this POM is not the one
that the SBOM states, the plugin shows both and warns each time. This is expected here, as long as
the name in the POM is the registered one.

## What the job does not prevent

- A merge to the protected main branch is enough to publish. PIA checks neither the branch nor the
  job, so everyone with write access to the repository can publish.
- The page [security.md](security.md) lists the other limits, and says from where Maven downloads
  the plugin.
