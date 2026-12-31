# Publishing from GitHub Actions

This page is for projects that build on GitHub Actions. The complete workflow is
[examples/github-actions.yml](examples/github-actions.yml). It builds the project in one job and
publishes the SBOMs in a second one. Only the second job can get an identity token, and it runs no
code of the build.

## Set it up

1. Let the administrators of PIA register your repository and your products, see
   [Before the first publication](../README.md#before-the-first-publication).
2. Configure the plugin in your POM, as in
   [examples/project-pom.xml](examples/project-pom.xml).
3. Copy [examples/github-actions.yml](examples/github-actions.yml) into the folder
   `.github/workflows/` of your project. Adapt the names of the branches and tags, the version of
   Java and the command that builds the project. The build job hands over the files
   `target/bom.json` of all modules.
4. Copy
   [examples/publish/.mvn/publish-settings.xml](examples/publish/.mvn/publish-settings.xml) into the
   `.mvn` folder of your project, next to the POM. With these settings, Maven downloads everything
   from Maven Central. If the file is missing, the job stops.
5. Protect the main branch, the release branches and the tags in the settings of the repository. The
   publication job runs only for them (`github.ref_protected`).
6. Create the environment `pia` in the settings of the repository. Under "Deployment branches and
   tags", allow only the same names as in the workflow.

The next push to the main branch publishes the SBOMs. The log of the job shows the address, the
audience, the files and the result.

If the address and the audience do not stand in a POM, set them as variables of the environment
`pia`. No build job can read or change them there. The last step then gets both:

```yaml
env:
  PIA_ENDPOINT: ${{ vars.PIA_ENDPOINT }}
  PIA_AUDIENCE: ${{ vars.PIA_AUDIENCE }}
```

## Why the job looks like this

| Part of the job | Reason |
| --- | --- |
| A job of its own | GitHub starts a new machine for it, on which no code of the build has run |
| `id-token: write` only in this job | Every job with this right can publish for your project |
| `cache-mode: none`, no cache for Maven, a new local repository | The build could have replaced the plugin in a cache |
| The files of the build job in `runner.temp` | The build could also hand over a POM or a `.mvn` folder. The job takes only the SBOMs |
| The version of the plugin in the command | Without it, Maven could take a newer version that nobody has checked |
| Full commit SHAs of the actions | The actions run next to the token. Dependabot can update them |
| `concurrency` | The runs of one branch follow each other |

Two runs of one branch can still end in another order than they have started, for example if
somebody repeats an old one. The next run then corrects an older SBOM.

Add no trigger such as `pull_request`, `pull_request_target` or `workflow_run` to this workflow.
They would run it for code that nobody has reviewed.

## With the dedicated POM

Your POM can bring other code into the publication job:

- Maven extensions of your project and of its parent POMs,
- libraries that your POM or a parent POM adds to this plugin.

This code can take the token. The small POM
[examples/publish/pom.xml](examples/publish/pom.xml) avoids this. It has no parent, no extension and
no library. This is good practice, but not a requirement.

Copy the folder [examples/publish/](examples/publish/) with its `.mvn` folder into your project, and
adapt the paths and names of the SBOMs. Then change two things in the publication job. It runs only
for a protected tag, because the version of the product comes from the name of the tag:

```yaml
if: github.ref_protected && github.ref_type == 'tag'
```

The last step starts Maven in the folder `publish/`. Do not call it in the folder above with
`--file=publish/pom.xml` instead. Maven would then load the extensions of your project:

```yaml
- name: Publish them
  run: |
    cd publish
    mvn --batch-mode \
      --settings .mvn/publish-settings.xml --global-settings .mvn/publish-settings.xml \
      "-Dmaven.repo.local=$RUNNER_TEMP/repository" "-Dpia.productVersion=${GITHUB_REF_NAME#v}" \
      org.eclipse.csi:pia-maven-plugin:1.0.0:publish-sbom
```

The plugin compares this version with the one in each SBOM. If the name in this POM is not the one
that the SBOM states, the plugin shows both and warns each time. This is expected here, as long as
the name in the POM is the registered one.

## What the job does not prevent

- A merge to the protected main branch is enough to publish. PIA checks neither the branch nor the
  workflow, so everyone with write access to the repository can publish.
- The page [security.md](security.md) lists the other limits, and says from where Maven downloads
  the plugin.

## GitHub Enterprise Server

The example is written for GitHub.com. On GitHub Enterprise Server, change these lines:

- Remove `cache-mode: none`, which does not exist there. The job still restores no cache, because no
  step asks for one.
- Use version 3 of `actions/upload-artifact` and `actions/download-artifact`, with the full commit
  SHA. Newer versions do not work there.
- `github.ref_protected` may not count rulesets, and only rulesets protect tags. If the job is
  skipped for a protected tag, name the branches and tags in the condition instead, such as
  `startsWith(github.ref, 'refs/tags/v')`. The environment `pia` has to accept only the same names.

The administrators of PIA also have to accept your instance.
