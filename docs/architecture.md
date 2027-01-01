# Architecture

This page shows how a publication works, where the plugin belongs in a build, and how the plugin is
divided. Its diagrams follow the [C4 model](https://c4model.com). They begin with the surroundings
and then go into more detail. They apply to every CI platform.

| Question | Diagram |
| --- | --- |
| Who exchanges what with whom? | [System context](#system-context) |
| What does a build need for a publication? | [Containers](#containers) |
| What happens, and in which order? | [A publication step by step](#a-publication-step-by-step) |
| Which code can reach the identity token? | [Deployment](#deployment) |
| How is the plugin divided? | [Components](#components) |

A change that makes one of these diagrams wrong also corrects it.

## System context

```mermaid
---
title: System context diagram of a Maven build that publishes its SBOMs
config:
  flowchart:
    wrappingWidth: 320
    subGraphTitleMargin:
      top: 4
      bottom: 12
---
flowchart TB
  maintainer(["<b>Maintainer</b><br/>[Person]<br/><br/>Configures the publication<br/>and releases the product"])
  admin(["<b>PIA administrator</b><br/>[Person]<br/><br/>Decides which projects<br/>may publish which products"])
  ci["<b>CI platform</b><br/>[External software system]<br/><br/>Runs the jobs, and vouches<br/>for the project with a<br/>short-lived identity token"]
  build["<b>Maven build</b><br/>[Software system]<br/><br/>Builds a product and<br/>publishes its SBOMs<br/>with pia-maven-plugin"]
  pia["<b>PIA installation</b><br/>[External software system]<br/><br/>Checks which project is<br/>publishing, and accepts only<br/>its registered products"]
  service["<b>SBOM service</b><br/>[External software system]<br/><br/>Stores and analyzes<br/>the SBOMs"]

  maintainer -->|"starts a job on"| ci
  maintainer -->|"writes the POM of"| build
  maintainer -->|"names the repository<br/>and the products to"| admin
  ci -->|"gives an identity token to<br/>[OpenID Connect]"| build
  ci -->|"gives the public keys that<br/>verify the token to [HTTPS]"| pia
  build -->|"sends the token and<br/>the SBOMs to [HTTPS]"| pia
  admin -->|"registers the project<br/>and its products in"| pia
  pia -->|"passes accepted<br/>SBOMs on to [HTTPS]"| service

  classDef person fill:#1f3a5f,stroke:#8aa4c4,color:#ffffff
  classDef project fill:#1d5fa8,stroke:#8ab4e0,color:#ffffff
  classDef external fill:#5f6670,stroke:#a8b0ba,color:#ffffff
  class maintainer,admin person
  class build project
  class ci,pia,service external
```

**Key**: a rounded box is a person, a box is a software system. Dark blue: people. Blue: the system
that this page is about. Gray: other systems. An arrow says what one element does with the next one,
with the technology in square brackets.

- The project has no password and no API key for PIA. The CI platform vouches for it.
- Only PIA decides whether a project may publish a product.
- The plugin talks only to the CI platform and to PIA, never to the service behind PIA.

## Containers

In the C4 model, a container is a program that runs, or a place for data. It has nothing to do with
the containers of a CI platform.

```mermaid
---
title: Container diagram of a Maven build that publishes its SBOMs
config:
  flowchart:
    wrappingWidth: 320
    subGraphTitleMargin:
      top: 4
      bottom: 12
---
flowchart TB
  ci["<b>CI platform</b><br/>[External software system]<br/><br/>Runs the job that publishes"]
  subgraph build ["Maven build [System]"]
    parent[("<b>Parent POM</b><br/>[XML file]<br/><br/>Can configure the publication<br/>for many projects at once")]
    pom[("<b>POM</b><br/>[XML file]<br/><br/>Says to which PIA the<br/>SBOMs go, and which ones")]
    producer["<b>SBOM producer</b><br/>[Maven plugin, such as the<br/>CycloneDX Maven plugin]<br/><br/>Lists the components<br/>of the product"]
    files[("<b>SBOM files</b><br/>[CycloneDX JSON]<br/><br/>By default target/bom.json,<br/>in a project without modules")]
    plugin["<b>pia-maven-plugin</b><br/>[Maven plugin, Java 17 or later]<br/><br/>Checks the selected SBOMs and<br/>publishes them unchanged"]
  end
  pia["<b>PIA installation</b><br/>[External software system]<br/><br/>Accepts the SBOMs of<br/>registered products"]

  parent -->|"passes its<br/>configuration on to"| pom
  pom -->|"configures"| producer
  pom -->|"says what to<br/>publish to"| plugin
  producer -->|"writes, before the<br/>publication"| files
  files -->|"are read and<br/>checked by"| plugin
  ci -->|"gives an identity token to<br/>[HTTPS, file or<br/>environment variable]"| plugin
  plugin -->|"sends the token and<br/>one SBOM in each<br/>request to [HTTPS]"| pia

  classDef project fill:#1d5fa8,stroke:#8ab4e0,color:#ffffff
  classDef plugin fill:#a84a06,stroke:#e0a070,color:#ffffff
  classDef external fill:#5f6670,stroke:#a8b0ba,color:#ffffff
  class parent,pom,producer,files project
  class plugin plugin
  class ci,pia external
  style build fill:none,stroke:#7a828c,stroke-width:2px,stroke-dasharray:6 4
```

**Key**: a box is a program, a cylinder contains data, and the dashed frame surrounds the parts of
the build. Blue: parts of the project. Orange: the plugin. Gray: other systems. The type of each
element is in square brackets. An arrow says what one element does with the next one.

- The plugin and the SBOM producer do not know each other. Only the files connect them, so any tool
  can produce the SBOMs.
- The plugin never creates or changes an SBOM. PIA receives exactly the bytes that were checked.
- The publication never starts by itself. Either the POM enables it, or a job calls the goal
  directly, see [publishing.md](publishing.md).

## Components

This diagram is for contributors. Its units are the packages below `org.eclipse.csi.pia`.

```mermaid
---
title: Component diagram of pia-maven-plugin
config:
  flowchart:
    wrappingWidth: 320
    subGraphTitleMargin:
      top: 4
      bottom: 12
---
flowchart TB
  build["<b>Maven</b><br/>[Build tool]<br/><br/>Runs the goals of a build<br/>and ends it"]
  subgraph plugin ["The plugin [Container]"]
    maven["<b>maven</b><br/>[Component: Java package]<br/><br/>Offers the goal, reads the<br/>options with their places, waits<br/>for the end of the build"]
    publish["<b>publish</b><br/>[Component: Java package]<br/><br/>Selects the SBOMs, collects all<br/>problems, sends in a fixed<br/>order and reports"]
    sbom["<b>sbom</b><br/>[Component: Java package]<br/><br/>Finds the files of a pattern,<br/>reads and checks each one"]
    identity["<b>identity</b><br/>[Component: Java package]<br/><br/>Obtains the token, checks<br/>it and protects it"]
    service["<b>service</b><br/>[Component: Java package]<br/><br/>Knows the services of PIA:<br/>path, request, answer"]
    transport["<b>transport</b><br/>[Component: Java package]<br/><br/>Makes every HTTPS call,<br/>with limits and without<br/>redirects"]
    json["<b>json</b><br/>[Component: Java package]<br/><br/>Reads and writes JSON"]
    text["<b>text</b><br/>[Component: Java package]<br/><br/>Cleans text from outside<br/>before a message shows it"]
  end
  files[("<b>SBOM files</b><br/>[CycloneDX JSON]<br/><br/>Were written by the<br/>build before")]
  ci["<b>CI platform</b><br/>[External software system]<br/><br/>Vouches for the project<br/>with an identity token"]
  pia["<b>PIA installation</b><br/>[External software system]<br/><br/>Accepts the SBOMs of<br/>registered products"]

  build -->|"runs the goal and reports<br/>the end of the build to"| maven
  maven -->|"hands the settings of<br/>all projects to"| publish
  publish -->|"asks for the files<br/>and their content"| sbom
  publish -->|"asks for a new token<br/>for each SBOM"| identity
  publish -->|"hands the token and<br/>one checked SBOM to"| service
  publish -->|"cleans names<br/>and answers with"| text
  sbom -->|"reads the<br/>content with"| json
  sbom -->|"reads"| files
  identity -->|"requests the<br/>token through"| transport
  service -->|"sends the<br/>SBOM through"| transport
  transport -->|"asks for a token<br/>[HTTPS]"| ci
  transport -->|"sends the token<br/>and the SBOM to [HTTPS]"| pia

  classDef project fill:#1d5fa8,stroke:#8ab4e0,color:#ffffff
  classDef unit fill:#fbe3cf,stroke:#a84a06,color:#1b1b1b
  classDef external fill:#5f6670,stroke:#a8b0ba,color:#ffffff
  class files project
  class maven,publish,sbom,identity,service,transport,json,text unit
  class build,ci,pia external
  style plugin fill:none,stroke:#a84a06,stroke-width:2px,stroke-dasharray:6 4
```

**Key**: a box is a unit or a system, a cylinder contains data, and the dashed frame surrounds the
plugin. Light orange: the units of the plugin. Blue: parts of the project. Gray: other systems. The
type of each element is in square brackets. An arrow says what one element does with the next one.
Uses of the two helpers `json` and `text`, and uses by `maven`, are not all drawn.

| Unit | Task | May use |
| --- | --- | --- |
| `maven` | The goal, its options and the place of each value. The end of the build, the root project, Maven's proxy and log | `publish`, `sbom`, `identity`, `service`, `transport`, `json`, `text` |
| `publish` | Selects the SBOMs, finds the project of each one, collects the problems, sends in the fixed order, reports | `sbom`, `identity`, `service`, `text` |
| `sbom` | File patterns. Reads and checks a file, and returns its bytes with the values that it states | `json` |
| `identity` | Obtains the token by request, from a file or from a variable, checks it and protects it | `transport`, `json`, `text` |
| `service` | What all services of PIA have in common: address, header, answer, outcome. Next to it, the upload of SBOMs | `transport`, `identity`, `json`, `text` |
| `transport` | HTTPS calls: rules for the address, certificates, time limits, the proxy, limited answers | None |
| `json` | Reads and writes JSON | None |
| `text` | Cleans text from outside | None |

Only `maven` uses classes of Maven, only `transport` opens connections, and only `json` uses the JSON
library. A test reads the compiled classes and refuses any other use:
[PackageRulesTest](../src/test/java/org/eclipse/csi/pia/project/PackageRulesTest.java).

## A publication step by step

```mermaid
---
title: Dynamic diagram of a publication
---
sequenceDiagram
  autonumber
  participant maven as Maven<br/>[Build tool]<br/>Runs the goals
  participant plugin as pia-maven-plugin<br/>[Maven plugin]<br/>Checks and publishes
  participant files as SBOM files<br/>[CycloneDX JSON]<br/>Exist already
  participant ci as CI platform<br/>[External system]<br/>Vouches for the project
  participant pia as PIA installation<br/>[External system]<br/>Checks and accepts

  maven->>plugin: runs the goal<br/>in each project
  plugin-->>maven: only notes<br/>the settings
  maven->>plugin: reports the<br/>end of the build
  alt a project has failed or was not built
    plugin-->>maven: says that nothing<br/>is published
  else every project has succeeded
    plugin->>files: reads and checks<br/>every selected SBOM
    plugin->>plugin: checks all options
    alt there is a problem
      plugin-->>maven: lists all problems<br/>and fails the build
    else it is a dry run
      plugin-->>maven: shows what a<br/>publication would send
    else everything is in order
      Note over maven,pia: Up to here, no token was obtained and nothing was sent
      loop each SBOM, one after the other
        plugin->>ci: obtains a new token<br/>for the audience of PIA
        Note over plugin,ci: If there is no usable token, the publication ends here
        plugin->>pia: sends the token, the product name, the version<br/>and the unchanged SBOM
        pia->>ci: uses its public keys<br/>to verify the token
        pia-->>plugin: accepts or refuses the SBOM
        plugin->>plugin: forgets the token
        Note over plugin,pia: The loop ends with the first SBOM that is not accepted
      end
      plugin-->>maven: shows the result of each SBOM,<br/>and fails the build if one was not accepted
    end
  end
```

**Key**: time runs from top to bottom. A solid arrow is a call, a dashed arrow is an answer, and an
arrow back to the same element is a step inside it. A box with `alt` shows cases, of which only one
happens. A box with `loop` repeats its steps. The type of each element is in square brackets.

Each SBOM has one result:

| Result | Meaning |
| --- | --- |
| Accepted | PIA has the SBOM. The plugin goes on with the next one |
| Not published | PIA does not have it from this run. The build fails |
| Unknown | It was sent, but no answer says what became of it. The build fails, and the plugin does not send it again |
| Not attempted | The publication had ended before it |

The page [troubleshooting.md](troubleshooting.md) says what to do in each case.

## Deployment

There are two ways to publish. They differ in the code that can reach the identity token. The page
[security.md](security.md) explains what follows from this.

### A job of its own

This is the recommended way.

```mermaid
---
title: Deployment diagram of a publication in a job of its own
config:
  flowchart:
    wrappingWidth: 320
    subGraphTitleMargin:
      top: 4
      bottom: 12
---
flowchart TB
  subgraph platform ["CI platform [System]"]
    subgraph job1 ["Build job [CI job]"]
      build["<b>Build of the project</b><br/>[Maven, with all its plugins and tests]<br/><br/>Builds the product and its<br/>SBOMs. Cannot get a token"]
    end
    files[("<b>Stored SBOM files</b><br/>[Files that the platform keeps]<br/><br/>Are all that one job<br/>passes to the next")]
    tokens["<b>Token service</b><br/>[Part of the CI platform]<br/><br/>Issues identity tokens<br/>for a job that may get them"]
    subgraph job2 ["Publication job [CI job]"]
      plugin["<b>pia-maven-plugin</b><br/>[Direct call of the goal]<br/><br/>Publishes the SBOMs without<br/>building the project"]
      other["<b>Extensions and libraries</b><br/>[Code that a POM can bring]<br/><br/>Run here only if the job uses the<br/>POM of the project. The dedicated<br/>POM brings none"]
    end
  end
  pia["<b>PIA installation</b><br/>[External software system]<br/><br/>Accepts the SBOMs of<br/>registered products"]

  build -->|"stores the SBOMs as"| files
  files -->|"are read and<br/>checked by"| plugin
  tokens -->|"gives a token to"| plugin
  tokens -.->|"can be reached by"| other
  plugin -->|"sends the token and<br/>the SBOMs to [HTTPS]"| pia

  classDef project fill:#1d5fa8,stroke:#8ab4e0,color:#ffffff
  classDef plugin fill:#a84a06,stroke:#e0a070,color:#ffffff
  classDef external fill:#5f6670,stroke:#a8b0ba,color:#ffffff
  class build,files,other project
  class plugin plugin
  class tokens,pia external
  style platform fill:none,stroke:#7a828c,stroke-width:2px,stroke-dasharray:6 4
  style job1 fill:none,stroke:#1d5fa8,stroke-width:2px,stroke-dasharray:6 4
  style job2 fill:none,stroke:#a84a06,stroke-width:2px,stroke-dasharray:6 4
```

**Key**: a box is a program or a service, a cylinder contains data, and a dashed frame surrounds what
runs in the same place. Blue: parts of the project. Orange: the plugin. Gray: other systems. The type
of each element is in square brackets. A solid arrow says what one element does with the next one. A
dotted arrow shows who else can get the token.

The publication job takes only the SBOM files from the build job, and no variable, cache or other
file.

### The main build

```mermaid
---
title: Deployment diagram of a publication in the main build
config:
  flowchart:
    wrappingWidth: 320
    subGraphTitleMargin:
      top: 4
      bottom: 12
---
flowchart TB
  subgraph platform ["CI platform [System]"]
    subgraph job ["Build job [CI job]"]
      other["<b>Other code of the build</b><br/>[Plugins, tests and tools]<br/><br/>Builds the product and its SBOMs.<br/>Can take the token and publish<br/>for the project"]
      files[("<b>SBOM files</b><br/>[CycloneDX JSON]<br/><br/>Stay in the job")]
      plugin["<b>pia-maven-plugin</b><br/>[Goal in the phase deploy]<br/><br/>Publishes the SBOMs after all<br/>goals of the build"]
    end
    tokens["<b>Token service</b><br/>[Part of the CI platform]<br/><br/>Issues identity tokens<br/>for a job that may get them"]
  end
  pia["<b>PIA installation</b><br/>[External software system]<br/><br/>Accepts the SBOMs of<br/>registered products"]

  other -->|"writes"| files
  files -->|"are read and<br/>checked by"| plugin
  tokens -->|"gives a token to"| plugin
  tokens -.->|"can be reached by"| other
  plugin -->|"sends the token and<br/>the SBOMs to [HTTPS]"| pia

  classDef project fill:#1d5fa8,stroke:#8ab4e0,color:#ffffff
  classDef plugin fill:#a84a06,stroke:#e0a070,color:#ffffff
  classDef external fill:#5f6670,stroke:#a8b0ba,color:#ffffff
  class other,files project
  class plugin plugin
  class tokens,pia external
  style platform fill:none,stroke:#7a828c,stroke-width:2px,stroke-dasharray:6 4
  style job fill:none,stroke:#1d5fa8,stroke-width:2px,stroke-dasharray:6 4
```

**Key**: a box is a program or a service, a cylinder contains data, and a dashed frame surrounds what
runs in the same place. Blue: parts of the project. Orange: the plugin. Gray: other systems. The type
of each element is in square brackets. A solid arrow says what one element does with the next one. A
dotted arrow shows who else can get the token.

One job does everything, so no file has to pass from one job to another. In return, all the code of
the build can reach the token.

## Adding to the plugin

A new service, format or token interface needs an approved specification first. The plugin offers
nothing that PIA does not support.

### A PIA service

1. Add a class to `service` that implements
   [PiaService](../src/main/java/org/eclipse/csi/pia/service/PiaService.java), next to
   [SbomUpload](../src/main/java/org/eclipse/csi/pia/service/SbomUpload.java). It contains the path,
   the body and the reading of the answer, and links to the code of PIA that defines them.
2. Add a goal of its own to `maven`. The options for the connection move into a common base class of
   both goals. Their names and rules stay the same.
3. Add the service to
   [MockPia](../src/test/java/org/eclipse/csi/pia/mock/MockPia.java), and a contract to the
   specification.

`identity`, `transport` and the upload of SBOMs do not change. Every service uses the same address,
the same token and the same protection.
[SecondServiceTest](../src/test/java/org/eclipse/csi/pia/service/SecondServiceTest.java) shows this
with an invented service.

### An SBOM format

1. Add a reader to `sbom`, next to
   [CycloneDxReader](../src/main/java/org/eclipse/csi/pia/sbom/CycloneDxReader.java). It returns the
   unchanged bytes, the format with its version, and the name and the version that the file states.
2. Choose the reader in one place of `sbom`, by the content of the file.
3. If PIA wants another field for the format, change the upload of SBOMs.

`identity` and `transport` do not change. There is no common interface for readers yet, because a
single format does not show what it would have to contain.

### A token interface

Every platform that can put a token into a variable or a file works already, see
[other-platforms.md](other-platforms.md). A platform with a request interface of its own needs

1. one class in `identity`, next to
   [TokenRequest](../src/main/java/org/eclipse/csi/pia/identity/TokenRequest.java), which sends its
   request through `transport`,
2. one more entry in the list `INTERFACES` of
   [TokenSource](../src/main/java/org/eclipse/csi/pia/identity/TokenSource.java).

The option `tokenSource`, the check of the token and the code that calls PIA do not change.
