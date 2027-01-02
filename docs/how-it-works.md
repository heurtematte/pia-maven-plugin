# How a publication works

This page explains the publication of an SBOM to readers who do not know PIA yet. The page
[architecture.md](architecture.md) shows the same in more detail.

## The parts

| Part | What it is |
| --- | --- |
| SBOM | The list of the components that a product contains, in a file. The plugin publishes SBOMs in the format CycloneDX JSON |
| PIA | The server that receives the SBOMs. It checks which project is publishing, and passes the SBOM on to the service that analyzes it |
| CI platform | Runs the jobs of your project, for example GitHub Actions, GitLab CI or Jenkins |
| Identity token | A short text with which the CI platform vouches for your project. It is valid only for a short time |
| This plugin | Checks the SBOMs of a Maven build and sends them to PIA |

## From the build to PIA

```mermaid
flowchart TB
  build["<b>Your build</b><br/>creates the SBOM"]
  ci["<b>CI platform</b><br/>vouches for your project"]
  plugin["<b>pia-maven-plugin</b><br/>checks the SBOM and sends it"]
  pia["<b>PIA</b><br/>checks the project and the product"]
  service["<b>SBOM service</b><br/>stores and analyzes the SBOM"]

  build -->|"SBOM file"| plugin
  ci -->|"identity token"| plugin
  plugin -->|"SBOM and token"| pia
  pia -->|"accepted SBOM"| service

  classDef project fill:#1d5fa8,stroke:#8ab4e0,color:#ffffff
  classDef plugin fill:#a84a06,stroke:#e0a070,color:#ffffff
  classDef external fill:#5f6670,stroke:#a8b0ba,color:#ffffff
  class build project
  class plugin plugin
  class ci,pia,service external
```

1. **Your build creates the SBOM.** Another Maven plugin does this, see
   [create-sbom.md](create-sbom.md).
2. **The plugin checks everything first**: its options and all the SBOMs that you have selected. If
   it finds a problem, it sends nothing.
3. **The plugin gets an identity token** from the CI platform.
4. **The plugin sends the SBOM** with the token, the name of the product and its version. It never
   changes the file.
5. **PIA decides.** It checks the token, and whether the product is registered for your project.
   Then it passes the SBOM on.
6. **The log shows the result of each SBOM.** If PIA has not accepted one of them, the build fails.
   The page [troubleshooting.md](troubleshooting.md) says what to do then.

## Why you need no password

Your project has no password and no API key for PIA. The CI platform signs the identity token, and
PIA checks the signature with the public keys of the platform. There is no secret that somebody has
to store or to renew.

While the token is valid, everybody who has it can publish for your project. We therefore recommend
to publish in a job of its own, which runs no other code of the build. The page
[security.md](security.md) explains this.

## Who does what

| Who | Task | How often |
| --- | --- | --- |
| The administrators of PIA | [Register your project](../README.md#before-the-first-publication) and its products | Once, and for each new product |
| You | [Create the SBOM](create-sbom.md) in the build, and [configure this plugin](../README.md#a-first-publication) | Once |
| You | Set up the job for [GitHub Actions](github-actions.md), [GitLab CI](gitlab-ci.md), [Jenkins](jenkins.md) or [another platform](other-platforms.md) | Once |
| The CI job | Publishes the SBOM | For each version |

You can try the configuration on your own computer before you set up the job. A
[dry run](publishing.md#try-it-without-publishing) needs no token and sends nothing.
