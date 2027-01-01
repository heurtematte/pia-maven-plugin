# Publishing from Jenkins

This page is for projects that build on Jenkins. The complete pipeline is
[examples/Jenkinsfile](examples/Jenkinsfile). It builds the project in one stage and publishes the
SBOMs in a second one, on another agent.

On Jenkins, the protection is weaker than on the other platforms. Every job of the instance can get
a token, so everyone who can change or replay a job can publish for your project, also from a branch
that nobody has reviewed. PIA cannot tell the jobs of an instance apart.

## Set it up

### As an administrator of Jenkins

1. Install the plugin "OpenID Connect Provider". Create a credential of the kind "OpenID Connect id
   token" with the ID `pia-id-token` and the audience of PIA, at the top level of the instance. Do
   not create it in a folder: PIA refuses the token of such a credential, because it has another
   issuer.
2. Set the lifetime of the tokens as short as the longest publication of the instance needs. The
   default is one hour, and the setting applies to the whole instance.
3. Provide an agent with the label `publish` on which no build runs. If this agent is a container,
   mount neither its home folder nor `~/.m2` from the host. The documentation of Jenkins shows this
   as a way to save downloads, but such a folder keeps files of the build.
4. Start this agent with the option
   `-Dhudson.FilePath.ALLOW_UNTAR_SYMLINK_RESOLUTION=false`, and use Jenkins 2.568.2 (LTS), 2.576 or
   newer. Otherwise, the build can put links into the files that it hands over, and change the
   checkout through them. Jenkins gives no warning if the option is missing. Look once at the page
   "System Information" of this agent: it has to show
   `hudson.FilePath.ALLOW_UNTAR_SYMLINK_RESOLUTION` with the value `false`.
5. Create a multibranch job for the project. Let it discover the main branch, the release branches
   and the tags. Let it discover no pull requests from the same repository, because these always run
   their own Jenkinsfile. If it discovers pull requests from forks, choose to trust nobody. Jenkins
   then uses the Jenkinsfile of the target branch.

By default, Jenkins lists a new tag but does not build it. Somebody starts this build by hand, or
the job gets build strategies for the tags and for the branches. A strategy for the tags alone is
not enough, because Jenkins then no longer builds the branches by itself.

### In the project

1. Let the administrators of PIA register the Jenkins instance and your products, see
   [Before the first publication](../README.md#before-the-first-publication).
2. Configure the plugin in your POM, as in
   [examples/project-pom.xml](examples/project-pom.xml).
3. Copy [examples/Jenkinsfile](examples/Jenkinsfile) into your project. Adapt the names of the
   branches, the labels of the agents and the command that builds the project. The build stage hands
   over the files `target/bom.json` of all modules.
4. Copy
   [examples/publish/.mvn/publish-settings.xml](examples/publish/.mvn/publish-settings.xml) into the
   `.mvn` folder of your project, next to the POM. With these settings, Maven downloads everything
   from Maven Central. If the file is missing, the job stops.
5. Protect the main branch, the release branches and the tags in the repository. Jenkins knows only
   their names, not whether they are protected.

If the address and the audience do not stand in a POM, set them in the publication stage:

```groovy
environment {
  PIA_ENDPOINT = 'https://pia.example.org'
  PIA_AUDIENCE = 'pia.example.org'
}
```

## Why the stage looks like this

| Part of the stage | Reason |
| --- | --- |
| An agent of its own | Code of the build could have replaced the plugin in the local Maven repository |
| `beforeAgent true` and the condition | The stage does not run for another branch or a pull request |
| `deleteDir()` | An agent keeps its workspace. Nothing of an older run takes effect |
| The folders `checkout` and `files` next to each other | The build could also hand over a POM or a `.mvn` folder. The stage takes only the SBOMs |
| `withCredentials` only around the call of Maven | No other step sees the token |
| Single quotes around the commands | In double quotes, Jenkins would write the token into the command line |
| A new local repository, the version of the plugin in the command | Maven takes the plugin from Maven Central, in the version that you have checked |

`disableConcurrentBuilds()` lets the runs of one branch follow each other. Two of them can still end
in another order than they have started, for example if somebody repeats an old one. The next run
then corrects an older SBOM.

## With the dedicated POM

Your POM can bring other code into the publication stage:

- Maven extensions of your project and of its parent POMs,
- libraries that your POM or a parent POM adds to this plugin.

This code can take the token. The small POM
[examples/publish/pom.xml](examples/publish/pom.xml) avoids this. It has no parent, no extension and
no library. This is good practice, but not a requirement.

Copy the folder [examples/publish/](examples/publish/) with its `.mvn` folder into your project, and
adapt the paths and names of the SBOMs. Then change two things in the publication stage. It runs
only for a tag, because the version of the product comes from the name of the tag:

```groovy
when {
  beforeAgent true
  buildingTag()
}
```

The last step starts Maven in the folder `publish/`. Do not call it in the folder above with
`--file=publish/pom.xml` instead. Maven would then load the extensions of your project:

```groovy
// Publish them.
dir('checkout/publish') {
  withCredentials([string(credentialsId: 'pia-id-token', variable: 'PIA_ID_TOKEN')]) {
    sh '''
      mvn --batch-mode \
        --settings .mvn/publish-settings.xml --global-settings .mvn/publish-settings.xml \
        "-Dmaven.repo.local=$WORKSPACE/repository" "-Dpia.productVersion=${TAG_NAME#v}" \
        org.eclipse.csi:pia-maven-plugin:1.0.0:publish-sbom
    '''
  }
}
```

The plugin compares this version with the one in each SBOM. If the name in this POM is not the one
that the SBOM states, the plugin shows both and warns each time. This is expected here, as long as
the name in the POM is the registered one.

## What the stage does not prevent

- A merge to the protected main branch is enough to publish. PIA checks neither the branch nor the
  job, so everyone with write access to the repository can publish.
- The page [security.md](security.md) lists the other limits, and says from where Maven downloads
  the plugin.
