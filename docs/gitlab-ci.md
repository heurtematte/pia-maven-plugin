# Publishing from GitLab CI

This page is for projects that build on GitLab CI, on any instance. The complete configuration is
[examples/gitlab-ci.yml](examples/gitlab-ci.yml). It builds the project in one job and publishes the
SBOMs in a second one. Only the second job gets an identity token, and it runs no code of the build.

## Set it up

1. Let the administrators of PIA register your project and your products, see
   [Before the first publication](../README.md#before-the-first-publication).
2. Configure the plugin in your POM, as in
   [examples/project-pom.xml](examples/project-pom.xml).
3. Copy both jobs of [examples/gitlab-ci.yml](examples/gitlab-ci.yml) into your `.gitlab-ci.yml`.
   Adapt the image, the tags of the runners, the audience under `aud` and the command that builds
   the project. The build job hands over the files `target/bom.json` of all modules.
4. Copy
   [examples/publish/.mvn/publish-settings.xml](examples/publish/.mvn/publish-settings.xml) into the
   `.mvn` folder of your project, next to the POM. With these settings, Maven downloads everything
   from Maven Central. If the file is missing, the job stops.
5. Protect the main branch, the release branches and the tags in the settings of the project. The
   publication job runs only for them.
6. Change these settings of the project:

| Setting | Value | Reason |
| --- | --- | --- |
| Prevent outdated deployment jobs | On | An older pipeline then does not publish after a newer one |
| Minimum role to use pipeline variables | `no_one_allowed` | Otherwise, whoever starts a pipeline can send the token to another address, for example with `PIA_ENDPOINT` |

If the address and the audience do not stand in a POM, set `PIA_ENDPOINT` and `PIA_AUDIENCE` as
variables in the settings of the project, never in a build job.

### The runner

The job needs a runner that starts a new container or a new machine for each job. In its
configuration, `volumes` must name neither the home folder nor `~/.m2`. Such a folder keeps files of
the build, and Maven could load them next to the token. The configuration of the job does not show
this setting, so ask the administrator of the runner.

### The version of GitLab

In a private project, the job needs GitLab 18.3 or newer. An older version does not let the job read
the list of the jobs, and the job stops. Do not use `artifacts: true` as a way around it, because
the build job could then set variables of the publication job.

## Why the job looks like this

| Part of the job | Reason |
| --- | --- |
| `id_tokens` only in this job | Every job with a token for PIA can publish for your project |
| `artifacts: false` | GitLab would otherwise unpack the files of the build job over the checkout, and hand over variables that the build has chosen |
| The commands that download the files | They fetch the files of the job `build` of the same pipeline, with the token that GitLab gives to every job. No access token is stored |
| Only `target/bom.json` is copied | The build could also hand over a POM or a `.mvn` folder |
| `inherit` | A global `before_script` would otherwise run next to the token, and a global `MAVEN_OPTS` could name another local repository |
| `cache: []`, a new local repository | The build could have replaced the plugin in a cache |
| The version of the plugin in the command | Without it, Maven could take a newer version that nobody has checked |
| The digest of the image | The image runs next to the token |
| `timeout: 10 minutes` | The time limit of the job is also the lifetime of the token |

If you rename the build job, change its name also in the commands. The name can have only letters,
digits, `-` and `_`. The build job cannot use `parallel`, because GitLab then adds a number to its
name. The job also stops if 100 newer jobs of the pipeline have already succeeded.

`resource_group` lets the runs of one branch follow each other. Two of them can still end in another
order than they have started. The next run then corrects an older SBOM.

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
rules:
  - if: $CI_PIPELINE_SOURCE == "pipeline"
    when: never
  - if: $CI_COMMIT_REF_PROTECTED == "true" && $CI_COMMIT_TAG
```

The last commands start Maven in the folder `publish/`. Do not call it in the folder above with
`--file=publish/pom.xml` instead. Maven would then load the extensions of your project:

```yaml
# 3. Publish them.
- |
  cd "$CI_PROJECT_DIR/publish"
  mvn --batch-mode \
    --settings .mvn/publish-settings.xml --global-settings .mvn/publish-settings.xml \
    "-Dmaven.repo.local=$work/repository" "-Dpia.productVersion=${CI_COMMIT_TAG#v}" \
    org.eclipse.csi:pia-maven-plugin:1.0.0:publish-sbom
```

The plugin compares this version with the one in each SBOM. If the name in this POM is not the one
that the SBOM states, the plugin shows both and warns each time. This is expected here, as long as
the name in the POM is the registered one.

## What the job does not prevent

- A merge to the protected main branch is enough to publish. PIA checks neither the branch nor the
  job, so everyone with write access to the repository can publish.
- A file that your pipeline includes from another project can add a job that gets a token. Name such
  a file by its full commit SHA, and a remote file with `integrity`.
- A schedule or an access token with the scope `api` can start a pipeline on a protected branch, so
  whoever controls one can publish. Give an access token the smallest scope and the shortest life.
  The variables of such a pipeline replace those in the settings of the project, such as
  `PIA_ENDPOINT`. The value `no_one_allowed` in the table above prevents this.
- The page [security.md](security.md) lists the other limits, and says from where Maven downloads
  the plugin.
