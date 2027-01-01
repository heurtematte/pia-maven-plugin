# Research: Publish SBOMs to PIA

**Plan**: [plan.md](plan.md) | **Spec**: [spec.md](spec.md) | **Date**: 2026-12-29

This file records the decisions behind the plan, their reasons and what was rejected. It covers the
specifications [001](../001-secure-token-handling/spec.md),
[002](../002-ci-pipeline-dependabot/spec.md) and [003](spec.md), because one plugin implements all
three. Requirement numbers without a prefix belong to specification 003.

**How the trials were made**

- On Linux, with these pairs, which are also those of the checks (R26): Maven 3.9.0 with Java 17,
  Maven 3.9.16 with Java 21, Maven 3.10.3 with Java 25. Not every trial ran with all three pairs.
  Where several were used, they gave the same result unless the text says otherwise.
- With real Maven builds, small throwaway plugins and programs, servers on `127.0.0.1`, and invented
  tokens and keys. No SBOM, token or build result was sent to a real PIA, a CI platform, Maven
  Central or GitHub Packages. Statements about these come from their documentation, their source
  code or public data, never from a trial on a real installation.
- A second, independent pass tried to refute the results. Its corrections are included.
- At the end, the complete design was built once as a trial plugin, which is not part of the
  project. Its 186 samples with more than 550 Maven builds passed with each of the three pairs.
- The security review of this plan changed several rules. They were tried in the same way, and all
  these trials ended without a failure:
  - The rules for POMs (R2 to R5): 211 samples with 750 builds. The 132 samples that touch these
    rules ran with each of the three pairs.
  - The connection, the proxy and unforeseen errors (R12 to R18): 206 samples with 621 builds, of
    which 43 samples ran with each of the three pairs, 864 cases of a proxy and 210 builds with an
    injected error.
  - The release (R29 and R30): 331 Maven runs, 58 POMs, of which 53 were wrong, and 83 runs of the
    whole workflow with local servers in the place of GitHub and Maven Central.
  - The documented publication jobs (R24): 842 builds, and 26 cases of the download on GitLab CI in
    five shells, with a local server in the place of GitLab.
- No trial used a running GitHub, GitLab or Jenkins, a real product for a proxy, Windows or macOS.
  In the trials of the publication jobs, local servers without TLS took the place of the
  repositories.
- Trials prove that a design is possible. They do not replace the tests of the plugin, which repeat
  the important ones permanently (R25).

## Evaluation of the proposed technologies

| Proposal | Result | See |
| --- | --- | --- |
| Java 17 | Kept as the oldest version. 21 and 25 are supported and tested too (002) | R26 |
| Maven 3.9.x | Kept, from 3.9.0 on, together with 3.10 (002) | R26 |
| Maven Plugin API and Plugin Tools annotations | Kept | R1, R28 |
| JDK `HttpClient` | Kept. Its default settings are not safe enough, so the plugin sets every one that matters | R12 to R17 |
| Jackson | Kept, but only its streaming part `jackson-core`, the single runtime dependency | R6 |
| JUnit 5 | Kept | R25 |
| Maven Invoker Plugin | Kept for every test that needs a real Maven build | R25 |
| Local mock HTTP server | Kept: the HTTP server of the JDK, no further library | R25 |
| GitHub Actions | Kept | R26 |
| `central-publishing-maven-plugin` | Kept for the upload and the validation. It cannot publish a validated upload, follow it or remove it. The documented Publisher API does this | R29 |

## Working inside Maven

### R1. When the publication runs

**Decision**: The goal does not publish by itself. Each execution of the goal only registers what
its project has configured. The plugin publishes once, when Maven reports the end of the session,
and only if every project of the build has succeeded. To learn about the end, the plugin puts a
small listener in front of Maven's own `ExecutionListener`. It needs no Maven extension.

**Rationale**:

- Maven builds the root project first. A goal that runs there cannot know whether the modules will
  succeed (FR-017), and their SBOMs do not exist yet.
- Three candidates were tried in real builds with Maven 3.9.16 and Java 25. The first 14 situations
  below were the same for all three.

  | Candidate | Right in |
  | --- | --- |
  | Goal marked as aggregator | 1 of 14 situations |
  | The last module that runs the goal publishes, as `deployAtEnd` of the Maven Deploy Plugin does | 8 of 14 |
  | A listener publishes at the end of the session | 14 of 14 |

- The third one, in the form of R2, was then tried in 18 situations with the three pairs of Maven
  and Java. It was right in all of them.

  | No. | Situation | Expected |
  | --- | --- | --- |
  | S01 | The root configures the goal, every module inherits it | One publication |
  | S02 | Only one module configures the goal | One, after all modules |
  | S03 | As S02, another module fails, `--fail-at-end` | None |
  | S04 | `-T 4`, one slow module | One, after the slow module |
  | S05 | Only the root runs the goal (`<inherited>false</inherited>`) | One, after all modules |
  | S06 | `-T 4`, a slow module with another parent | One, after the slow module |
  | S07 | A module gives the plugin another dependency, so the plugin has two class loaders | One |
  | S08 | The goal runs twice, in `verify` and in `deploy` | One |
  | S09 | A later step of the last module fails | None |
  | S10 | Direct call, the job has only the POMs | One |
  | S11 | A module fails, `--fail-never` | None |
  | S12 | A module fails, `--fail-at-end` | None |
  | S13 | A single project | One |
  | S14 | The build is limited with `-pl a,b` | One |
  | S15 | Another plugin puts its own listener in front of ours | One |
  | S16 | Eight unrelated modules reach the goal at the same moment, `-T 9` | One, with all eight |
  | S17 | Two modules use different versions of the plugin | None, the build fails |
  | S18 | PIA refuses the SBOM | The build fails, the message appears once |

- At the end of the session, Maven has recorded the result of every project, also with
  `--fail-never`. A failure that the plugin adds to the result of the session gives `BUILD FAILURE`
  and the exit code 1.
- The goal's class loader still works at this point. A trial loaded a JSON library and sent a
  request with the JDK client there. The context class loader of the thread is not that of the
  plugin, so nothing may depend on it.
- There are precedents. The Maven Clean Plugin 3.5.0 wraps the listener in the same way and notes in
  its source code: "There's no clean API to do that properly as this is a very unusual use case for
  a plugin to outlive its main execution." The Maven plugin of JFrog Artifactory also sets the
  listener.
- Maven 4 is not supported yet (002). For information, the mechanism also passed all situations that
  were tried with 4.0.0-rc-7.

**Consequences**:

- The upload comes after all goals of a Maven run. If one of them fails, nothing is published. The
  edge case "A later step of the build fails after the publication" in the specification remains
  only for work that another plugin or an extension does by itself at the end of the session, such
  as a deployment. It can come after the upload, because our listener stands in front. The
  documentation says so and recommends a separate job for such a build.
- All checks run at the end as well, because the SBOMs of the modules do not exist earlier. A wrong
  configuration is therefore found after the artifacts have been deployed. It cannot stop a
  deployment halfway, and a dry run finds it before the release.
- With `--fail-never`, Maven reports a refused publication as "Build failures were ignored" and ends
  with the exit code 0. The person who sets this option asks for it.
- If the Java process ends without a normal end of the session, nothing is sent.

**Alternatives considered**:

- *Aggregator goal*: Maven runs it in the first project, before the modules are built, and once more
  in every module that inherits it.
- *Last module that runs the goal*: it fails when a module that does not run the goal is slower or
  fails later (S02, S03, S05, S06), when the goal runs twice (S08) and when a later step fails
  (S09).
- *Maven extension with `afterSessionEnd`*: Maven loads an extension in every build whose POM names
  the plugin, even if the build does not publish. Story 7 (scenarios 4 and 9) and SC-007 exclude
  this.
- *A second goal that the maintainer calls after the build*: it contradicts Story 1, scenario 2.

### R2. How the executions hand over their configuration

**Decision**:

- Each execution writes only into the plugin context of its own project, the map that Maven gives to
  the goal (`AbstractMojo.getPluginContext()`). At the end, a single thread collects the entries of
  all projects in Maven's build order.
- The entries contain only types of the JDK and of Maven, never classes of the plugin.
- The listener is a dynamic proxy of the JDK, as in the Maven Clean Plugin, and passes every event
  on to the one behind it. Each execution checks whether the outermost listener belongs to the
  plugin, by the class name of its `InvocationHandler`, and otherwise adds one. The first listener
  that Maven calls at the end does the work and leaves a mark. Any other one finds the mark and does
  nothing.
- Each entry contains the version of the plugin, and whether its execution takes part. If at least
  one execution takes part, two versions in one build are refused, also if one of them comes from a
  skipped project. The listener compares the versions before it reads anything else of the entries.
  The keys of these two values keep their names and types in every later version.

**Rationale**:

- Parallel builds must not lose or double a publication (FR-015). Nothing is shared while the
  modules are built, so there is nothing to protect with a lock. In situation S16, eight executions
  added eight listeners at the same moment, and there was still one publication with all eight
  entries.
- A module can add a dependency to the plugin. Maven then loads the plugin twice, each time with its
  own static fields and its own classes (S07). An object of one class loader cannot be cast in the
  other one.
- A later version of the plugin can write its entries in another form. In a trial, the listener read
  them first and failed with an unexpected error, instead of naming both versions. A unit test hands
  such entries to the listener, because the first release has no second version to try.

**Remaining risk**: In a parallel build, another plugin could replace Maven's listener at the very
moment at which the last execution of this goal adds its own, and ours would be lost. Nothing would
then be published, and the log would contain the announcement of the publication without a result.
No lock of this plugin can prevent this, because the other plugin does not know it. It takes `-T`, a
second plugin that sets the listener, and a coincidence of a few instructions. A separate
publication job with a direct call avoids it.

**Alternatives considered**:

- *The plugin context of the root project as a common place*, as `deployAtEnd` reads it: Maven
  creates this map without protection against simultaneous access. In several runs of a test in
  which four threads asked for it at the same moment, about 100 to 270 of 20,000 sessions returned
  different maps, with Maven 3.9.0 as well as with 3.10.3. Each case could lead to two publications.
- *`MavenExecutionRequest.getData()`*: a plain `HashMap`, created in the same unprotected way.
- *A static field*: it does not work with two class loaders, and it survives the build in a
  long-lived Maven process.

### R3. Where a configured value comes from

**Decision**: For every option that the POM sets, the plugin asks Maven's model in which POM it was
written (`InputLocation`) and compares this with the POM in which the `artifactId` of the project is
written. No project can inherit its artifactId, so this is always the project's own POM. The same
source means "own POM", and another source means "inherited". If neither the value nor the
`artifactId` has a place, the origin is unknown. The publication then fails only where the origin
decides: for the name or the version of a selected SBOM that the command line does not give, and for
an entry, or its `file`, in the list of a module. The path and the folder of a project come from the
same place as its `artifactId`. If this is not an existing file, those count that Maven itself has
(`MavenProject.getFile()` and `getBasedir()`). A value of the command line is a `-D` property: the
plugin reads the user properties of the session and then its system properties. The place, a POM and
a line, is shown with the address and the audience and in every problem report.

**Rationale**:

- FR-010 and FR-013 give a name, a version or the selection of a module effect only if the project's
  own POM sets it. Maven merges all parents into one configuration, and the result alone does not
  show the origin.
- 17 situations gave the same results with Maven 3.9.0 and 3.10.3, 11 of them also with 3.9.16:
  parent in the same build, external parent, `pluginManagement`, own profile, profile of the parent,
  configuration of an execution, `combine.children="append"`, `${revision}`, properties in a POM, in
  a profile, in `settings.xml` and on the command line.

**Traps that the trials showed**:

- The configuration that Maven hands to the goal hides an empty element if the option has a default
  or a `-D` property. The check of FR-009 therefore has to read the element in the model.
- An undefined property gives no value at all. A value that contains an undefined property in the
  middle keeps the text `${...}`. If the value itself comes from another property, Maven even writes
  `null` in its place, as in `https://null`. The check follows the properties down to their text.
- Maven ignores the command line if an element in the POM sets the same option. The rule "`true` on
  the command line wins" (FR-004) therefore needs the properties of the session.
- A `-D` in `MAVEN_OPTS` reaches the goal, but it is not among the user properties. It is found only
  in the system properties of the session. Without this second look, a dry run that is switched on
  there would be ignored if a POM sets the option to `false`.
- A property such as `pia.productName` in the `<properties>` of a POM sets the option without an
  element. Its location is known in the same way.
- A property in an active profile of `settings.xml` wins over the POMs. Maven gives it no location
  or, if a POM sets the property too, the location of this POM. In a trial, an SBOM was published
  under the name from `settings.xml`, while the log showed the line of the POM with another name.
  The plugin therefore looks in the active profiles of `settings.xml` first
  (`MavenProject.getInjectedProfileIds()`, key `external`). It treats such a value like an inherited
  one and names the profile. If the value hides a product name or a version of the project's own
  POM, the publication fails, because Maven no longer tells the project's own value. The command
  line, or an element in the project's own POM, avoids this.
- If an inherited element sets the product name or the version, Maven does not look at the property
  `pia.productName` or `pia.productVersion` in the project's own POM. The plugin ignores the element
  (FR-010), so it has to read this property itself. Without this, the project's own name was lost.
- Maven also prefers a value that a parent POM sets inside an `<execution>` to one that the
  project's own POM sets at the level of the plugin or as a property. In a trial with the three
  pairs, a goal got `enabled` = `true`, `skip` = `false` and the inherited name and list, although
  the project's own POM set other values for all four. Maven's model still contains the project's
  own values with their places, so the plugin takes them from there, as rule 5 of
  [maven-goal.md](contracts/maven-goal.md#rules-for-all-options) says.
- The Flatten Maven Plugin, which Maven's own guide recommends for `${revision}`, replaces the
  original model of the project by one without places, and the POM file as well. The place of the
  `artifactId` in the effective model stayed right.
- The Maven Bundle Plugin can name a POM file in another folder, such as `target`. Maven then also
  names this folder as the one of the project. In a trial, the plugin did not find an SBOM that was
  there, and it sent the one of a skipped module.
- A POM in another notation than XML, or a model that another plugin has replaced, can have no
  places at all. Refusing every project of this kind made a correct build fail. Only stand-ins were
  tried here: none of the 140 plugins whose files were searched replaces the effective model.
- A plugin that is configured only in `pluginManagement` is found there, also for a direct call.
- If no POM names the plugin, the model has no entry for it. This is how the goal recognizes the
  situation of Story 3, scenario 4.

**Alternatives considered**:

- *Reading the POM files again with an XML parser*: it would have to repeat Maven's rules for
  profiles, parents and properties.
- *Comparing the value with that of the parent*: it cannot tell a repeated value from an inherited
  one.
- *Taking the source of the project's original model for its own POM*: right in the 17 situations,
  but wrong after the Flatten Maven Plugin. Every value in the project's own POM then counted as
  inherited, and the plugin ignored its product name.

### R4. Which project is the root project

**Decision**: The list of the root project applies only if both conditions are met:

- The build contains the project in which Maven was started
  (`MavenSession.getTopLevelProject().isExecutionRoot()`).
- No other POM names this project as a module, directly or in a profile. The plugin looks at the
  local parent POMs and at the `pom.xml` files in the folders above. For a parent POM, the modules
  of its effective model count too, because Maven has replaced the properties there. If a `<module>`
  names a folder without a `pom.xml`, the plugin compares the folders.

Otherwise, only the selections in the modules' own POMs count (FR-014). For every project, the path
and the folder are those of R3.

**Rationale**: Maven treats a module that is started in its own folder as the root of the build, and
gives it the inherited list. If `-pl` or `-rf` leaves out the project in which Maven was started,
Maven names the first project of the limited build as the top-level project, but without the mark
for the execution root. 17 layouts were tried with Maven 3.9.0 and 3.10.3, among them a start in the
folder of a module, `-pl`, `-N`, `-rf`, `-f`, a nested aggregator, a root project in a folder next
to its modules, a module that only an inactive profile declares, and a release checkout inside the
`target` folder of another project. In these 17 layouts, the folders above and the local parent POMs
were enough. They were not enough for an aggregator in a folder next to its modules that is not
their parent, if the build is limited with `-pl ../api`. In a trial with the three pairs, `api` then
published an SBOM that only its parent POM selects. The missing mark shows that `api` is a module.
The path that Maven gives for the POM of a project (`MavenProject.getFile()`) is not enough, because
the Flatten Maven Plugin and the Maven Bundle Plugin point it to another file. With this path, a
module that was started alone counted as a root project and published an SBOM that only its parent
selects.

**Alternatives considered**:

- *The first project in the build order*: a parent in a subfolder is built before the root project.
- *Maven's mark for the execution root alone*: a module that is started in its own folder also has
  it.
- *Comparing with the POM files of all projects that Maven has read for this build*: it gave the
  same answers as the mark, with more code.
- *The folder with `.mvn`*: many projects have none.

### R5. How the options behave

**Decision**:

- On/off options are declared as text and accept exactly `true` and `false` (FR-016).
- The option `sboms` is declared as raw configuration (`PlexusConfiguration`) and the time limits as
  text. The plugin checks both itself, after `skip` and only if at least one project of the build
  takes part, and has Maven's evaluator replace the properties in the list.
- An option that is present but has no complete value is refused (FR-009).
- An element in the plugin's configuration that no goal of the plugin knows is refused. So are an
  unknown `-D` property that starts with `pia.`, a path in the list that stands outside of `<file>`,
  and an element that occurs twice in one `<sbom>`. This goes further than the specification.
  Maven's model does not contain a path that stands next to another element, so the plugin cannot
  refuse it.
- The prefix `pia.` is reserved in POMs and in `settings.xml` too, from the first version on,
  because a later reservation would be an incompatible change. A property there that sets no option
  leads to a warning, and so does an unknown element in a project in which the goal does not run. A
  refusal would go too far: a POM can already contain a property such as `pia.version` that has
  nothing to do with the plugin. The warning does not say that the property has no effect, because a
  POM can use it, as in `<enabled>${pia.enabled}</enabled>`.
- The known names of the options come from the descriptor of the plugin
  (`Parameter.getExpression()`), so the code has no second list of them. The descriptor does not
  describe the content of `sboms`, which is raw configuration. Inside the list, the plugin knows
  only `<sbom>` and its four elements. It refuses every other name there, also that of an option
  such as `skip`, because the SBOM that somebody wants to hold back would otherwise be published.
- Options that are also meant for the command line, such as the product name, are ordinary options.
  They are not declared as read-only.
- All `-D` names start with `pia.`. The CycloneDX Maven plugin shows why: its property `outputName`
  has no prefix, and `-DoutputName=sbom` changes the file in every module.

**Rationale**: For a boolean option, Maven converts every text except `true`, in upper or lower
case, to `false`. It silently uses the default if the property of a number is undefined. For an
unknown element, it only prints a warning: with `<skipp>true</skipp>`, the publication would not be
skipped. For a misspelled property in a POM, such as `pia.skpi`, it says nothing at all. An unknown
element inside `<sbom>` or a text in place of a number would make Maven fail before the goal starts,
even in a build that skips the publication or has not enabled it (FR-004). A read-only parameter
would make Maven print "must not be used in configuration" even if it is set correctly on the
command line. The comparison uses the options of all goals, so that a later goal can share the
configuration of the plugin (Principle III).

**Alternatives considered**: *Boolean parameters* are the convention, but they hide the mistakes
that Story 3, scenario 6, has to find. The generated documentation names the two valid values
instead.

## Reading and selecting SBOMs

### R6. JSON library

**Decision**: `tools.jackson.core:jackson-core` 3.3.1, the streaming part of Jackson, and no other
part of it. It is the only runtime dependency of the plugin, and only one package of the plugin uses
it.

**Rationale**:

- The plugin needs JSON for four small tasks: checking a file and reading six members of it, writing
  the beginning of a request, reading a few members of PIA's answer, and reading a few members of a
  token or of the answer of a token service. The streaming part does all of this. Mapping JSON to
  objects is not needed.
- It is one file of 637 KB without a dependency of its own, made for Java 17 and later. On
  2026-12-29 it had no open advisory. The six of the last three years were fixed in earlier
  versions.
- It gave the right answer for all 283 files of a public test suite for JSON parsers, 95 valid and
  188 invalid ones.
- The Jackson project recommends version 3 for new projects.
- Maven 3.9 and 3.10 do not hand any version of Jackson to a plugin, so two versions cannot collide.

**Consequence**: Jackson quotes the text that it does not understand, and a wrong file can contain a
secret. In a trial, Maven printed this text in its normal error line, because it adds the message of
the cause even without `-e`. The package that uses Jackson therefore catches every
`JacksonException` and passes on only the line and the column. The compiler does not ask for this,
because the exception is unchecked in Jackson 3.

**Alternatives considered**:

| Library | Reason against it |
| --- | --- |
| `jackson-databind` | Three files with 2.8 MB, 15 advisories in three years, and nothing in it is needed |
| `com.fasterxml.jackson.core:jackson-core` 2.23.1 | Does the same with small changes in the code. It remains the way out if version 3 ever causes a problem |
| Gson 2.15.0 | Accepted 3 of the 188 invalid files |
| Eclipse Parsson 1.1.9 | Accepts text that is not valid UTF-8 |
| A scanner of our own, about 70 lines | Passed all 283 files too, but the project would have to maintain a JSON parser on its own |

### R7. How an SBOM is read

**Decision**: The plugin goes through the whole file once and accepts it if all of this is true:

1. It is a regular file, or a link to one. A folder, a device or a named pipe is refused.
2. Its text is UTF-8, with or without a byte order mark.
3. It contains exactly one JSON value, and nothing behind it.
4. This value is an object. Its member `bomFormat` is the text `CycloneDX`, and its member
   `specVersion` is a text that is not blank. Any version that identifies itself in this way is
   accepted (FR-011).
5. `bomFormat`, `specVersion`, `metadata`, `metadata.component` and the `name` and `version` of this
   component occur at most once each.

The name and the version may be missing here. The checks of FR-016 decide what this means. JSON may
be nested up to 1000 levels deep. The other limits of Jackson, for example for the length of a text,
are switched off. The file is not validated against the schema of CycloneDX.

**Rationale**:

- 122 files that were made to deceive the reader brought nothing wrong through, no unexpected
  exception and no quoted content. 62 real SBOMs from Maven Central were accepted, and so were the
  official samples of the versions 1.2 to 1.7, except for the six that deliberately state a wrong
  format.
- JSON leaves open what a repeated member means. In a trial with the library of the service behind
  PIA, its validator took the first `specVersion` and its parser the last one. The plugin would then
  show a value that the service does not use. Repeated members elsewhere do no such harm and are
  accepted.
- The JSON standard requires UTF-8 between systems, and the parser of the service refuses UTF-16
  with a byte order mark.
- Without a limit for the depth, a prepared file could fill the memory of Maven. The parser of the
  service has the same limit.
- A named pipe would block the build for ever.

**Alternatives considered**:

- *Validation against the schema*: it needs the CycloneDX library with its 11 dependencies at run
  time, and refuses files that PIA accepts. The assumptions of the specification exclude it.
- *Reading only the beginning of the file*: a file that was cut off would pass, although FR-016 asks
  for well-formed JSON.

### R8. Exactly the content that was checked

**Decision**: The plugin reads each file once. It computes the checksum and makes its checks on
these bytes, and keeps them in memory until they have been sent. The request is encoded piece by
piece while it is sent.

**Rationale**:

- FR-011 asks that PIA receives exactly what was checked. With the bytes in memory, a file that
  changes later does not matter.
- The real SBOMs in the trials had at most 298 KB. The service behind PIA refuses more than about 15
  MB (stated in its source code and in PIA's threat model). The sum therefore stays small.
- For a file of 50 MB, the upload needed a heap of 80 MB. It needed 224 to 256 MB when the complete
  request was built first.
- Two technical limits remain: an array in Java holds about 2 GB, and the file has to fit into the
  memory of Maven. Each has a message of its own. The second one says how to give Maven more memory,
  because Maven alone would only print "Java heap space".

**Alternatives considered**:

- *Reading the file again before its upload and comparing the checksum*: it needs less memory for
  many large files. But a change would be found only after earlier SBOMs have been published, and it
  is one more failure to explain and to test.
- *Reading from the disk while sending*: a change is noticed when almost everything has been sent,
  so the outcome would be unknown.

### R9. File patterns

**Decision**: A class of about 60 lines with the usual signs of Maven, `*`, `**` and `?`. A test
compares it with the scanner that Maven's own plugins use. The test takes the one that comes with
`maven-core`, and the plugin does not use it.

- A text with `*` or `?` is a pattern, and any other text is a path. In both, `\` counts as `/`. At
  the end of a pattern, `/` stands for `/**`.
- A pattern finds files only in the folder of the project and below it (FR-012). It may be absolute,
  because Maven turns `${project.build.directory}/*.json` into an absolute text.
- Links to folders are not followed.
- The folders of version control systems and the backup files of editors, such as `bom.json~`, are
  left out, as Maven's scanner does.
- A folder that cannot be read is a problem like a missing SBOM. This goes further than the
  specification.
- The files are sorted by their relative path, character by character. The order does not depend on
  the language of the computer.
- The same file under two names is recognized by its real path (FR-015).

The plugin reads the element `file` as text. With a `java.io.File`, Maven would put the folder of
the current module in front of it, and an inherited list would mean other files in each module.

**Rationale**:

- The patterns of the JDK do not follow Maven's notation. With `**/target/bom.json`, they do not
  find `target/bom.json` of the root project, which Story 5, scenario 14, requires.
- Compared with Maven's scanner, about 1.9 million random pairs of a pattern and a path gave no
  difference. In 56,825 searches through random folders, three harmless kinds of differences
  appeared: backup files, which are now left out too, patterns that begin inside `.git`, and `a/**`
  for a file with the name `a`.
- A branch with the name `target/bom.json` leaves a file of this name inside `.git`. This is one
  reason to leave out such folders.

**Alternatives considered**:

- *`plexus-utils`, Maven's scanner, at run time*: a second runtime dependency, because Maven does
  not hand it to a plugin. By default it follows links, and a loop of links ended in an
  `OutOfMemoryError`. It passes over folders that it cannot read without a word.
- *`plexus-utils` 4.3.0 as a test dependency*: Maven uses one version of a library for the main code
  and for the tests, so this one would replace that of `maven-core`. It no longer contains the class
  `Xpp3Dom`, which the plugin needs to read Maven's model (R3), and the main code would not compile.
  The scanners of both versions gave the same results.
- *Its notation `%regex[...]`*: hardly known, and not needed for a file name. See "Points where a
  specification is not exact".

### R10. To which project an SBOM belongs, and builds that are limited

**Decision**: The owner of an SBOM supplies the default name and version (FR-008). The plugin looks
for it in this order:

1. the module that selects the SBOM in its own POM;
2. in a single-module project, the project, for an SBOM that is given by its path;
3. the project of the build whose build folder contains the file. If build folders lie inside each
   other, the deepest one wins. If two projects share a build folder, the file belongs to neither of
   them;
4. otherwise nobody, and the name and the version have to be configured.

For the skip option and `skipSnapshots`, an SBOM without an owner counts for the project whose
folder contains it (FR-004). The plugin reads both options in every project that Maven knows, also
in one that is left out of this build. Folders are compared by their real path, name by name.

If a build leaves out modules, FR-014 applies as it is written. Unless the command line names only
this goal, the plugin also warns and names the modules that were left out, because an SBOM of the
whole product may then be incomplete. This warning goes further than the specification.

**Rationale**:

- With `-pl impl -am`, the build contains the root project, so its list applies. In a trial, the
  CycloneDX Maven plugin then wrote an SBOM of the whole product with 3 components instead of 5, and
  with `-N` one with 0. PIA would accept both.
- A separate job that calls only this goal often leaves out modules on purpose, and its SBOM comes
  from an earlier, complete build. The warning would only confuse there.
- A comparison of folders as text would take `a/target-old` for a part of `a/target`.

**Alternatives considered**: *Treating every limited build like one without the root project*. This
contradicts FR-014, and it would refuse a direct call with `-pl .`, which does the same as `-N`.

### R11. What the CycloneDX Maven plugin produces

**Decision**: The default selection of a single-module project is
`${project.build.directory}/bom.json`. Together with the default names of FR-008 and the default
phase `deploy`, it fits the CycloneDX Maven plugin without a setting.

**Rationale**: The descriptors of the versions 2.7.9 to 2.9.3 and real builds gave the following.
The builds ran with Maven 3.9.0, 3.9.16 and 3.10.3.

| Topic | Result |
| --- | --- |
| Files | `bom.json` and `bom.xml` in the build folder |
| Default phase | `package`, for all three goals |
| Name and version in the SBOM | artifactId and version of the project, also for a root project of type `pom` |
| Version of CycloneDX | 1.4 in 2.7.x, 1.5 in 2.8.x, 1.6 in 2.9.x. If 1.7 is asked for, 2.9.3 warns and writes 1.6 |
| Module with `maven.deploy.skip` set to `true` | No SBOM, from 2.7.11 on |
| `makeAggregateBom` in the root POM | Runs in every project. The root project gets the SBOM of the whole product, each module its own |
| File in the Maven repository | Classifier `cyclonedx`, type `json`. A staged release thus contains its SBOM |

**Consequences**:

- The tests for CycloneDX 1.7 need a prepared file, as the specification assumes.
- The documentation also shows the pattern `*/**/target/bom.json`. It finds the SBOM of every module
  at any depth, but not that of the root project. It is needed when the root project lists its own
  SBOM under a product name, because `**/target/bom.json` would select this file a second time.

**Alternatives considered**: *Reading the configuration of the CycloneDX Maven plugin to find its
files*. Principle II asks for an integration through the files, and other tools produce SBOMs too.

## Talking to PIA

### R12. HTTP client

**Decision**: The `HttpClient` of the JDK, one implementation for PIA and for the token service. The
plugin sets everything that matters instead of trusting the defaults:

| Setting | Value | Reason |
| --- | --- | --- |
| Version | HTTP/1.1 only | With HTTP/2, the client sent a POST again after the server had closed the connection politely (GOAWAY) |
| Redirects | Never | This is the default, but a reader and a test can see it |
| Client | A new one for each call | No upload depends on a connection that the server is just closing |
| `Authenticator` | Never | With one, Java 17 and 21 remove the `Authorization` header from the request. It also sent the password to a proxy that offered Digest, and a wrong password four times |
| `User-Agent` | `pia-maven-plugin` | The default shows the exact version of Java |
| Answer | At most 64 KiB are read | An endless answer filled the memory |
| Thread | Each call waits in a thread of its own, not with `sendAsync` | `sendAsync` delivers the answer in the threads that all plugins of the build share. While these were busy, an accepted upload looked like one without an answer, with Java 17, 21 and 25 |
| TLS and host name | Own context, explicit check | R15 |
| Proxy | Always set, or explicitly none | R16 |

**Rationale**: It needs no dependency (Principle V), and one implementation means that PIA and the
token service get the same protection. Its method `close()`, new in Java 21, is not used: after a
failure it can wait without a limit. The threads of the client do not keep Maven alive and end when
Java clears its memory.

**Alternatives considered**:

| Client | Reason against it |
| --- | --- |
| `HttpURLConnection` | Repeated a POST with a buffered body by itself after a lost connection, has no limit for the complete answer, and has one more logger that prints the token |
| Apache HttpClient 5.7 | Printed the `Authorization` header with an ordinary `mvn -X`, because Maven switches its logger on. Repeats a POST after 503 or 429 by default. Three files with 2.5 MB |
| Maven's own transport | Made for repositories: it can check, read and store a file, but has no POST |

### R13. Sent at most once, and how the plugin knows that nothing was sent

**Decision**: The body of a request can be handed out only once. A small wrapper
(`HttpRequest.BodyPublisher`) remembers whether the client has asked for the length of the body. The
client does this once the connection is complete, including TLS, and before it writes the first byte
of the request.

- The plugin tries to lock the body, in one atomic step. If this succeeds, the client has never
  asked and can no longer do so: nothing was sent.
- The client asked, and there is no complete answer: the outcome is unknown.
- The client asks a second time: this is refused, so the JDK cannot repeat the upload by itself.

Each request has a wrapper of its own. If the plugin makes a call once more, for a login at the
proxy (R16) or after a missing connection (R14), the body of the earlier request stays locked for
ever.

**Rationale**:

- The JDK repeats a POST if the system property `jdk.httpclient.enableAllMethodRetry` is set.
  Without the wrapper, the test server then received two complete uploads. With it, it received one.
- The type of an exception proves nothing. A connection timeout was reported 24 times although the
  client had already asked for the body, and a failed TLS handshake occurs with and without a
  request that was sent.
- 49,500 calls whose connection broke at random moments and 12,411 whose connection was cut at an
  exact byte, on Java 17, 21 and 25: not one was wrongly reported as "nothing sent", and not one
  request arrived on two connections. These calls used longer forms of the wrapper. The form
  described here passed 4,872 more.
- In the source code of the JDK, only the method that builds the header asks for the length. This
  holds for all versions that were read, from the first Java 17 to the current development version.

**Remaining gap, on the safe side**: If a server or a firewall closes the connection during the TLS
handshake, the client asks for the body nevertheless. The plugin then reports "unknown", although
nothing was sent.

**Alternatives considered**: *A trust manager of our own that remembers whether the certificate was
accepted*. It closes the gap and passed its trials. But every security review would have to
understand it, and it would only make one rare message more exact.

### R14. Time limits and repeated attempts

**Decision**:

- The limit for the connection is 10 seconds by default. It covers the lookup of the name, the
  proxy, TCP and TLS.
- The limit for the answer is 120 seconds by default. It covers the sending and the complete answer.
- The plugin enforces both itself: it starts the call in the background, waits, and cancels it.
- It makes at most 3 attempts, with pauses of 3 and 10 seconds, and only if there was no connection.
  It does not try again after a certificate that cannot be verified or a 407 of the proxy, because
  the result would be the same. If the plugin answers a 407 with a login (R16), this second call
  belongs to the same attempt and shares its limit for the connection.

**Rationale**:

- `HttpRequest.timeout` ends with the header of the answer. A server that then sent one byte every
  100 milliseconds held the client for ever. None of the client's own limits covers the lookup of
  the name.
- Java remembers a failed lookup for 10 seconds. With pauses of 1 and 3 seconds, all three attempts
  failed, although the name existed after 0.6 seconds. With 3 and 10 seconds, the third one
  succeeded.
- PIA allows itself about one minute, so 120 seconds are longer, as FR-022 asks.

**Two facts about the client**: It tries a refused connection twice by itself, so a server can see
up to 6 attempts to connect, but no request. If a host name has several addresses, it tries only the
first one.

**Alternatives considered**: *Limits that the plugin sets for the client only* leave the two gaps
above open.

### R15. The identity of the server

**Decision**: The plugin creates its own TLS context with the certificates that the JDK trusts, and
asks explicitly for the check of the host name.

**Rationale**: Two things can weaken a client with default settings: the property
`jdk.internal.httpclient.disableHostnameVerification`, and another plugin that replaces the default
TLS context of the Java process. In both trials, the token went to the wrong server. With the
settings above, the connection was refused. A certificate authority of a company still works through
`javax.net.ssl.trustStore`. Each of the two settings has a test that fails without it (R25).

**How the plugin recognizes a refused certificate**: by the type of an exception in the chain of
causes, `CertificateException`, `CertPathBuilderException` or `CertPathValidatorException`, never by
its text. The JDK also reports an `SSLHandshakeException` if the server closes the connection, so
this type alone counts as a lost connection. The types do not tell the reasons apart: a trust store
with a wrong password looked like a certificate for another host. The message therefore names all of
them.

**Not covered**: Three deliberate settings of the Java process together, among them a changed
security file, allow a connection without any certificate. Whoever can set them controls the job
(assumptions of the specification).

**Alternatives considered**: *Refusing to start if the property is set* is not necessary, because it
has no effect any more.

### R16. Proxy

**Decision**: The plugin asks Maven's repository session for the proxy. Maven has then already
applied `nonProxyHosts` and decrypted the password. If there is none, the plugin tells the client
explicitly to use none. A loopback address never uses a proxy.

The first request of each attempt contains no login for the proxy. If the proxy answers 407, the
plugin reads which methods of login it offers. The first row that fits decides:

| Situation | What the plugin does |
| --- | --- |
| It has already sent the login in this attempt | It stops |
| The proxy does not offer Basic | It stops |
| Maven's settings name no user for this proxy | It stops |
| The property `jdk.http.auth.tunneling.disabledSchemes` is set and contains `Basic` | It stops |
| The property is not set, and the proxy also offers Digest or NTLM | It stops |
| Any other | It makes the call once more, with the login for Basic and a new body. The login is encoded in ISO-8859-1, as Maven itself does it. If Maven has no password, the plugin sends an empty one. Both calls are one attempt |

If it stops, it sends no password again and does not make another attempt. The
[message](contracts/messages.md#a-proxy-that-asks-for-a-login) names the reason and what helps.

**The property**: The JDK switches Basic off for HTTPS, with the value `Basic` in its own file
`conf/net.properties`. This file does not count here: the property is set only if it is a system
property of the Java process. Its value is a list separated by commas, and upper and lower case make
no difference. Before the plugin asks for the first token, it looks up the proxies for PIA and for
the token service. If Maven names a user for one of them, and the property is not set, the plugin
sets it to an empty text, creates an empty body with `HttpRequest.BodyPublishers.ofString("")`, and
removes the property again. This call makes the JDK read the property, which it does only once.
Basic therefore stays allowed for this HTTP client until the Java process ends. Nothing changes for
`HttpURLConnection` and the downloads of Maven. A dry run does not touch the property.

**Rationale**:

- `Settings.getActiveProxy()` returned the first active proxy even if it was not meant for HTTPS,
  ignored `nonProxyHosts` and left the password encrypted.
- Without an explicit setting, the client would use the proxy properties of the Java process. The
  specification names the proxy of Maven.
- For an address with HTTPS, the proxy sees only the name of the host, never the token. For plain
  HTTP it would see everything. Only a loopback address can use plain HTTP, and it never uses the
  proxy.
- With Basic, everyone who can listen between the job and the proxy can read the password. With
  NTLM, it is often the password of an account in the directory of a company. Maven 3.9.0, 3.9.16
  and 3.10.3 send no login before the proxy asks for one, and use Digest if the proxy offers it in a
  header of its own. The plugin cannot use Digest or NTLM, so it does not log in there.
- A user who accepts this risk sets the property to a value without `Basic`, for example an empty
  one. The plugin then uses Basic also next to Digest or NTLM.
- If another plugin has used the client earlier in the same Maven run, emptying the property comes
  too late, and Java leaves out the login without a word. The plugin cannot see this. After the
  second 407, the message names the property.
- 864 cases, 16 offers of methods with a right, a wrong and no login, six values of the property, on
  Java 17, 21 and 25: the proxy received a password only where the table allows it, and never the
  token. The trials used a proxy of their own, no real product.

**Not supported**: SOCKS, a proxy that is itself reached with TLS, and the methods Digest, NTLM and
Kerberos. See "Points where a specification is not exact".

**Alternatives considered**: *Sending the login in the first request*, as an earlier form of this
plan did: it saves one call, but gives the password in readable form also to a proxy that offers a
safer login. *Digest and NTLM*: the JDK offers them only through its `Authenticator` (R12). *Never
emptying the property*: this would be simpler, but every user of a proxy with a login would have to
set it. Without it, the JDK removed the header with the login in every form that was tried.

A status 407 has two meanings, which R13 separates. If the client never asked for the body, the
proxy has refused, and no server has received the token. Otherwise it is the answer of a server. The
JDK reports every other refusal of a proxy, such as 403 or 502, only as a failed connection, so the
plugin repeats it like one.

### R17. Network traces that would print the token

**Decision**: The plugin stops if one of these is true:

- one of the values in `jdk.httpclient.HttpClient.log`, which are separated by commas, is `headers`
  or `all`, as a system property or in the file `conf/net.properties` of the JDK;
- `javax.net.debug` is set and is empty, or contains `all` or `plaintext`.

For both options, upper and lower case make no difference, as in the JDK. This check is one of the
local checks. A dry run makes it too (FR-018).

**Rationale**: 89 runs with 68 different values were searched for the token, also in hexadecimal
output. 14 values printed it, and the rule finds all of them. Values such as `ssl` or `requests`
print no token and stay allowed, so that a connection can still be examined. The rule follows the
condition in the source code of the JDK. The same two values, `headers` and `all`, also print the
login of a proxy.

**Limits**: The JDK reads these switches once. If another plugin set one and removed it again
earlier in the same Maven run, it stays active and cannot be seen. The same is true for a debugger.

**Alternatives considered**: *Switching the trace off* is not possible, because the JDK has already
read the switch. *Refusing every value* would forbid harmless traces.

### R18. Text from outside

**Decision**: Every text from a server, from an SBOM or from the name of a file that a pattern found
is cleaned before it is shown:

- Control characters, line breaks, invisible characters and characters that change the direction of
  writing are written as `\uXXXX`. Letters of all languages stay.
- Of two `:` or two `#` that follow each other, the second one is written in the same way, so that
  neither `::` nor `##` remains. So are `"` and `\`.
- A name or a request ID is cut after 200 characters, an explanation or an address after 500.
- The text stands in quotes behind fixed words of the plugin, and each line of output is one call of
  Maven's log.
- Every text of a server, also an address or a request ID, is left out completely if it contains any
  piece of 12 characters of the token, even if the server has changed its form.

No exception of the JDK or of a library is attached to an exception of the plugin, and the message
of such an exception is not shown. The goal and the listener also catch every error that nobody has
foreseen, including a lack of memory. They show only the step, the class of the error and the place
in the code of the plugin, never its text. An error in a thread of the HTTP client arrives as the
cause of another exception, so the plugin looks for it there. An exception in such a thread stays a
call without a complete answer.

**Rationale**:

- GitHub Actions executes `::error::` at the beginning of a line, but the older form `##[...]`
  anywhere in it. Azure Pipelines and TeamCity also use `##`. It is therefore not enough to look at
  the beginning. 3 million random texts and every single character were tried: no command, no second
  line and no control character came through.
- If only the complete token were removed, 150 characters of a shortened token stayed in the text,
  or its readable part with an e-mail address. The rule with 12 characters found 8 of 9 changed
  copies and kept 6 of 6 useful texts. The ninth was a new encoding of the complete header.
- Several exceptions of the JDK contain the value of a header or the text of the server.
- When nothing caught an unforeseen error, Maven printed its complete text at the end of the
  session, with an invented token in it, and without "BUILD FAILURE". The warning about an unknown
  result and the summary were missing (FR-028, FR-030). With the protection, 114 runs with such
  errors at eight places showed neither the text nor the token.
- For a mistake in the code, the class alone did not help. "NullPointerException" together with the
  class, the method and the line did, and a line of the code contains no data.
- After a lack of memory, there may not be enough left for the message. The plugin therefore keeps a
  reserve of 1 MB, and gives back this reserve and the contents of all SBOMs first. Without the
  reserve, the message was missing in 11 of 15 runs in which another part of the process kept the
  memory full. With it, all 15 were complete.

**Printable names** (FR-016): PIA uses the Python function `str.isprintable()`. The same rule exists
in Java, but each version of Java and of Python knows other new characters. The plugin leaves such a
character to PIA.

## Obtaining and protecting the identity token

### R19. Where the token comes from

**Decision**: One option, `tokenSource`, with three forms: `request`, `env:NAME` and `file:PATH`. If
it is not set, the plugin requests the token when the platform offers this to the job, and otherwise
reads the variable `PIA_ID_TOKEN`. It never tries a second way (001, FR-002). The
[contract](contracts/identity-token.md) has the complete table.

**Rationale**:

- Maven merges the configuration of a parent POM and a project. With one option for a variable and
  another one for a file, a project that sets the file while its parent sets the variable got both,
  with all three versions of Maven. It could remove the inherited one only by an empty element with
  a special attribute, but an empty element has to fail (FR-009).
- Two options cannot express "request the token", which 001 names as a way that the configuration
  can choose.
- The form `env:NAME` and `file:PATH` is known from OpenSSL.
- The request counts as offered only if both variables of the platform have a value. A Forgejo
  runner always sets them, but leaves them empty if the job has no right. The plugin does not look
  at the name of the platform (Principle IX).
- The local checks and the dry run have to say which way a publication would use. For this, they
  look whether the two variables have a value, and nothing more. They do not read the token, the
  token file or the variable that holds the token (FR-018).

**Alternatives considered**: *One option for each way*, see above. *Recognizing the platform by its
name*: Principle IX excludes it, and an unknown platform would not work.

### R20. Requesting the token

**Decision**: One implementation of the interface that [GitHub
documents](https://docs.github.com/en/actions/reference/security/oidc). It serves GitHub.com, GitHub
Enterprise Server, Forgejo and Gitea. It uses the same HTTP client, the same time limits and the
same pauses as the upload. Because a request for a token changes nothing, it is also repeated after
a lost answer and after the statuses 429, 500, 502, 503 and 504. A message shows only the host and
the status of the service, never the text of its answer.

**Rationale**:

- The platforms give the address in different forms: with a double slash in its path, with
  parameters, or with a `?` at the end. The plugin leaves the address as it is and only adds the
  audience. This worked for all three forms in the trial. The differences between the platforms come
  from their documentation and their source code.
- The request has an empty body in the wrapper of R13. Without a body, the client asks nobody for a
  length, so the plugin could not see when the connection is ready. The wrapper also refuses the
  repetition of a lost `GET` that the JDK makes by itself. The request then contains
  `Content-Length: 0`.
- GitLab CI, Jenkins and most other platforms supply the token in a variable or a file. Google Cloud
  Build documents a service of its own. A step of the job can take the token there and hand it over
  with `file:`, so no second implementation is needed now. The service of Azure DevOps has no
  parameter for the audience.
- An error text could contain the credential. A filter that kept useful texts let up to 41 of 46
  characters of a changed copy through. The host and the status are enough to act.
- The plugin prints no command that masks the token. On GitHub Actions, this command contains the
  token itself. Maven would put `[INFO]` in front of it, the runner would not recognize it, and the
  token would be in the log.

**Alternatives considered**: *An interface for each platform*: Principle IX asks that platforms with
the same mechanism share its implementation. *Running a command of the platform*: the assumptions of
001 exclude it. A step in the CI configuration does this.

### R21. The check before the token is sent

**Decision**: The value has to be a signed JWT whose audience contains the configured one. The
contract lists the seven rules. Nothing else leads to a refusal (001, FR-012 and FR-013).

**Rationale**:

- 87 cases gave the expected result on Java 17, 21 and 25, and 43 more on Java 17, among them
  passwords, keys, tokens of GitHub and GitLab, encrypted tokens, a complete JSON answer and tokens
  with a repeated or missing audience. They used Jackson 2. The tests of the plugin repeat them with
  version 3.
- Counting the parts is no longer enough. Since 2026, the `GITHUB_TOKEN` can contain a JWT behind a
  prefix, and then has two dots as well.
- The limit of 64 KiB protects against a wrong file. An invented GitLab token for a user in 200
  groups had about 16 KB.

**Alternatives considered**: *A library for JWT*: a second runtime dependency to decode two parts.
Verifying the signature is the task of PIA (Principle I).

### R22. A token in the place of a name

**Decision**: The plugin refuses a value of `tokenSource` or of the audience if a token is anywhere
in it. The sign of a token is a run of base64url characters in front of a dot that decodes to a JSON
object. The message does not show the value and warns that Maven may already have printed it (001,
FR-006).

**Rationale**:

- The usual mistake is `${env.PIA_ID_TOKEN}` instead of `env:PIA_ID_TOKEN`. Maven then puts the
  token itself into the option.
- The audience is shown before every publication, so a token there would be printed.
- A first rule, which looked only at the complete value, showed a token behind a folder name. The
  final rule found all 65 values with a token and accepted all 10 ordinary names.

**What remains**: Another secret that looks like a name, such as a password behind `env:`, would be
shown. 001 speaks only of the identity token.

### R23. The warning about the audience

**Decision**: An audience names a host if it is a web address, or if the part before the first `/`,
`?` or `#` is an IP address, `localhost` or a name with a dot. If this host differs from that of the
configured address, the plugin shows both and warns (001, FR-003). It compares them without upper
and lower case, in the ASCII form of international names, and without the port. It never fails for
this reason.

**Rationale**: An audience may be any text, and `urn:example:pia` or a UUID names no host. A text
such as `client-1234.apps` can lead to a needless warning, which costs one line.

**Alternatives considered**: *The class `java.net.URI`*: it takes the host in `pia.example.org:8443`
for the name of a protocol.

### R24. The documented publication job

**Decision**: The examples for the CI platforms and the parent POM are real files in
`docs/examples/`. The documentation shows them, and the tests use them. Everything that Maven needs
in the publication job, apart from the SBOMs, lies in the `.mvn` folder next to the POM with which
it starts. The [contract](contracts/publication-job.md) defines what each example has to do.

**Rationale**: Nobody would notice a mistake in an example that is only text, and many of the
failure cases of the red teams concern these examples. The trials showed traps that a reader cannot
see:

- Fixed coordinates and a new local repository do not decide which plugin runs. Maven also asks the
  repositories that a POM or a parent POM names, and asks them before Maven Central. A repository in
  a parent POM supplied another plugin under the same coordinates, and it could read the token
  variable. Maven gave no warning. Settings that only name Maven Central first did not help: when
  Maven Central did not answer, the other plugin ran again. With a mirror for `*`, the job stopped
  instead.
- When this mirror left a repository out, for example the one with the parent POM, the other plugin
  ran again. Maven's group filter prevents this. It has no effect and gives no warning if its folder
  is relative or its file is missing. In the settings file, `${user.dir}` names the folder for all
  three versions of Maven. On the command line and in `.mvn/maven.config`, Maven 3.9.0 did not
  replace this expression.
- The profile with the options for the filter and the checksums has to stand in `<activeProfiles>`.
  When only `activeByDefault` in the profile made it active, Maven 3.9.0 and 3.9.16 asked its
  repositories but ignored these options. Another plugin then ran in spite of the filter or the
  list, without a warning. With another activation, such as the version of Java, Maven 3.10.3 did
  the same.
- A mirror for exactly the ID `central` in `conf/settings.xml` of the Maven installation came before
  the mirror for `*`, and the other plugin ran. It no longer did when the command named the file of
  the job with `--global-settings` too.
- GitHub Packages, too, supplied every file that Maven Central did not have. Another plugin under
  the same number ran without a warning, also with strict checksums, because these come from the
  same server. Only checksums in the checkout, which Maven has to compare, stopped it. As long as
  the list named only the plugin, Maven compared nothing and said nothing in three cases: with a
  relative folder, without a line for the version in use, and with a file `checksums.sha256` instead
  of `checksums.sha1`. With a complete list and the option `failIfMissing`, Maven stops if a line or
  the list is missing. Maven writes the list itself, and it was the same with all three versions.
- A line with a wrong checksum for another plugin shows whether Maven uses the list, before the
  plugin of this project runs. This call needs `failIfMissing=false`, because Maven otherwise also
  stops if it does not find the list. With all three versions, Maven stopped at such a line for
  `maven-help-plugin` exactly in those cases in which it also stopped a replaced plugin. If only the
  version of Java made the profile active, or if the list was missing, had another name or was
  searched in a relative folder, both plugins ran without a warning. Maven 3.8.9 does not know the
  list, and the replaced plugin ran too. `maven-help-plugin` 3.6.0 refuses this version of Maven.
- The complete list does not replace the group filter. When GitHub Packages offered another
  extension under the coordinates of the project's own one, Maven wrote this extension into the
  list, and the job then ran it. With a filter that allows only the group of the plugin from there,
  the right extension ran.
- A POM in a subfolder still loads the `.mvn` folder of the checkout. Only a `.mvn` folder next to
  the POM prevents this, and only if Maven is started there. With `--file=publish/pom.xml`, the
  start script of Maven looks for the folder from the current folder on.
- Maven looks for this folder above the checkout too. If the checkout lay below the files of the
  build job and had no `.mvn` folder of its own, Maven loaded the one of the build job, with its
  extension and its Java agent. A `.mvn` folder in the folder in which Maven is started prevents
  this. The settings file of the job lies in it, so the folder exists in every checkout. If somebody
  forgets this file, Maven stops.
- Maven 3.10 also loads `~/.m2/extensions.xml`. A new local repository is therefore not enough on a
  computer on which a build has run.
- One variable is enough to change what Maven runs. A Java agent in `MAVEN_OPTS`,
  `MAVEN_DEBUG_OPTS`, `JAVA_TOOL_OPTIONS` or `JDK_JAVA_OPTIONS` ran next to the documented command.
  `--settings` in `MAVEN_ARGS` won over the one in the command, and `MAVEN_BASEDIR` over the `.mvn`
  folder of the checkout. `MAVEN_REPO_CENTRAL`, which Maven 3.10 reads, had no effect next to the
  mirror. A `MAVEN_OPTS` with `-Dmaven.repo.local`, as in GitLab's own examples, replaced the new
  local repository, and the plugin from the folder of the build ran. The same option on the command
  line wins.
- `git status` in a folder with unpacked files ran a command from their `.git/config`.
- `find` with `\;` at the end of its command reported success although a copy had failed, and Maven
  was called. With `{} +`, the job stopped.
- By its documentation, GitLab unpacks the files of the build job over the checkout.
- By its source code (commit `a62b0fe` of 2026-12-29), GitLab accepts a report of the type `dotenv`
  that a running job uploads with its job token (`CI_JOB_TOKEN`), also if the configuration of the
  job declares none. It then gives these variables to every job that takes the files of this job,
  and they win over those in `.gitlab-ci.yml`. The build could thus set `MAVEN_ARGS` or `LD_PRELOAD`
  in the job that can obtain the identity token. A job that names the build job with
  `artifacts: false` gets neither its files nor its variables. The example therefore fetches the
  archive itself. This was not tried on a real server.
- By the same source code, a job can read the list of the jobs of its own pipeline and download the
  archive of one of them by its number (`GET /jobs/<number>/artifacts`), with its job token and
  without a paid plan. The address that contains the project
  (`GET /projects/<id>/jobs/<number>/artifacts`) needs a paid plan for such a token, and it can
  redirect. In the trials, `curl --location` sent the job token to the address of a redirect too.
- By the same source code, code of the build job can start another pipeline on a protected branch
  with its job token. Such a pipeline has the source `pipeline`, which PIA does not accept.
- Every global setting of a GitLab pipeline, such as `before_script`, also applies to the
  publication job, unless this job has `inherit` with `default: false` and `variables: false`.
- A script that writes the token into a file left this file behind when Maven failed, and when the
  job was ended with a signal. One `trap` for the end of the script was not enough in dash and in
  BusyBox. A single `trap` for the end and the signals deleted the file, but the script then went
  on.
- On Jenkins, a pull request from the same repository runs its own Jenkinsfile, even if forks are
  not trusted. This was read in the source code. The job must therefore discover no pull requests
  from the same repository.
- `unstash` of Jenkins wrote through links in the stash, into the checkout and into the home folder.
  Since Jenkins 2.565 and 2.555.3 (LTS), only the controller refuses such links by default, and an
  agent does not. With `-Dhudson.FilePath.ALLOW_UNTAR_SYMLINK_RESOLUTION=false`, the agent refused
  the stash. This was tried with the program files of Jenkins 2.580.3, not on a running instance.
- With Maven 3.9.16 and 3.10.3, the goal that copies the SBOM of a staged release kept an older copy
  with the same version in the target folder, until the option `mdep.overWriteReleases` was set. A
  new folder needs no such option.
- If the job calls this goal in the checkout, Maven also asks the repositories of the POM. The one
  with the parent POM supplied the SBOM of an attempt that was given up. In a folder without a POM,
  Maven asks only the repositories of the settings. These must not name the repository of the parent
  POM either: with the settings for this repository, the job copied the SBOM that was given up,
  because the filter file did not lie in the new folder.
- This goal needs no project, so Maven runs it only once, in the root project. A single call for all
  modules copied one SBOM, left an abandoned one in the folder of a module, and still ended with
  success. With one call for each module, all SBOMs arrived, and a missing one stopped the job.

**What is not proven**: No example has run on a real CI platform. The statements about GitLab,
GitHub and Jenkins come from their documentation and their source code. What `unstash` does was also
tried, see above. `docs/release.md` lists what a maintainer has to try there.

**Why the examples contain a copy step**: FR-033 asks that nothing but the SBOMs reaches the folder
in which Maven runs. The step takes regular files named `bom.json` from the folder in which the
files of the build job were unpacked. It consists of a few commands in the CI configuration. On
GitLab CI, they also fetch the files. If a job needs the group filter, one more command checks that
its files exist. The upload itself needs no script (Principle II, SC-006). The plan records this as
entry 6 under "Complexity Tracking" in [plan.md](plan.md).

**Alternatives considered**:

- *An option that reads the SBOMs from another folder*: it would make the copy step unnecessary. No
  specification has such an option. It can be proposed later.
- *A ready-made action for GitHub or a component for GitLab*: one more product to maintain and to
  trust.
- *The normal way of GitLab to hand over the files*, with a rule that the build job declares no
  `dotenv` report: the rule does not bind the code of the build, see above.
- *The package registry of GitLab as a place for the files of the build job*: it works on every plan
  too, but every job of the project that can write there can replace them, and somebody has to
  delete them.
- *A settings file in a folder `publish` of every project, with the options for the filter and the
  checksums on the command line*: the job then has to create an empty `.mvn` folder in some
  projects, the command needs six long options with an absolute folder, and this folder is another
  one for the dedicated POM.
- *A list with only the two checksums of the plugin*: it is shorter, but Maven says nothing if it is
  not used, see above.
- *Refusing a POM that adds a library to the plugin*: the plugin starts only after Maven has loaded
  this library, so the refusal can come too late. The documentation names it instead (AR-001 of
  001).

## Testing the plugin

### R25. Test tools

**Decision**:

- JUnit 5.14.5 for everything that one class or a few classes decide: every status code, every wrong
  token, every malformed SBOM, all message texts.
- The Maven Invoker Plugin 3.10.1 for everything that needs a real Maven build. Each scenario, each
  failure case and each edge case has its own small sample project in `src/it/`, or a unit test if
  it needs no Maven build.
- One mock server for both, written with the HTTP server of the JDK. It plays PIA and the token
  service.
- `mvn verify` runs all tests and checks (002, FR-008). There is no other command to learn.

No further library for assertions, mocks or HTTP is needed.

**How the samples work**:

- Each sample calls the first part of the mock's address with its own name, for example
  `http://127.0.0.1:<port>/s1-01-direct-call`. Parallel builds therefore do not mix. One sample uses
  an address without a path.
- Both hooks of a sample, before and after its builds, are one line of Groovy that calls a Java
  method of the test classes. The logic stays in Java, where the IDE and the compiler can check it.
- The versions of all plugins and libraries that the samples use are declared in the main POM and
  filled in as `@version.x@`. Dependabot reads only this POM (002, FR-014).
- The samples use a repository of their own in `target/`, chained to that of the contributor
  (`maven.repo.local.tail`). Nothing has to be downloaded twice, and the samples use the plugin that
  has just been built.
- Every sample runs with `-X`, also the successful ones (FR-031, SC-009; 001, SC-001). A search for
  every token, for the credential of the token request and for the password of a proxy covers all
  this output. A few samples also run without `-X`, so that a test notices a message that only `-X`
  shows.
- The ports of the mock are reserved before the sample builds, by the goal `reserve-network-port` of
  the `build-helper-maven-plugin`. A port that a hook chooses comes too late for the environment
  variables of a sample.
- No code of the plugin exists only for a test. An error that nobody has foreseen is provoked from
  outside. In a unit test, the console or the source of the tokens throws it, with an invented token
  in its text (SEC-015a before the first upload, SEC-015b). The package `maven` supplies both
  through interfaces. For the goal, a project that throws such an error takes the place of the real
  one (SEC-015a). In a sample, an empty library takes the place of `jackson-core` in the plugin
  (SEC-015a), or an SBOM of 300 MB meets a Maven with little memory (SEC-015c).
- The samples for R3 and R4 use the real Flatten Maven Plugin with `${revision}`, for FC-34 in both
  repositories, and the real Maven Bundle Plugin. Both run in the same Maven run as the goal,
  because a direct call in a separate job is right without the protections too. A unit test with a
  model of Maven covers a model without places, a replaced model and a project without a file.

**Rules that keep the tests honest**, each one learned from a trial:

| Rule | What happened without it |
| --- | --- |
| The mock counts an upload when its header arrives, not when it is complete | Two uploads began, and one was recorded |
| A second port only counts connections. It is used where no connection is allowed | The HTTP server of the JDK does not report a connection without a request |
| A unit test checks the folders of the samples: both hooks, no gap in the numbers of the builds, a check for each build | The Invoker Plugin passed over a build after a gap without a word |
| `failIfNoProjects` is set | A wrong path gave a green build without a single test |
| The mock answers by the contract baseline of the constitution unless a test asks for something else | A mock that always answers 200 proves little |
| The mock makes its checks in the order in which PIA makes them, which was measured with a copy of the structure of PIA's endpoint | A request with several faults would get another status than from PIA |
| The search for the token, the credential and the password of a proxy also looks for pieces of 16 characters, for their forms in Base64, in archives and in the names of files. For the password, Base64 means the form of the header `Proxy-Authorization`, together with the user | A token inside a JAR, or a part of one, was not found |
| Each sample that shows a protection of the documented jobs also runs once without it. Foreign extensions are compiled for Java 8 | Maven 3.9.0 passed over an extension with newer class files without a word, so the sample also succeeded without the protection |
| A unit test catches a lack of memory itself, not with `assertThrows` | JUnit throws an `OutOfMemoryError` on, and the process of all unit tests ended |

**Protections that an ordinary test does not prove**: A server with a throwaway certificate is
refused, and a cut connection gives the right result, even if one of these protections is missing.
Each of them therefore has a test that fails without it:

| Protection | The test |
| --- | --- |
| Check of the host name (R15) | A server has a certificate for another host, from an authority that the test trusts. The property `jdk.internal.httpclient.disableHostnameVerification` is `true` |
| TLS context of the plugin (R15) | The default TLS context of the Java process has been replaced by one that accepts every certificate |
| Body that is handed out only once (R13) | The connection is cut after the body. The property `jdk.httpclient.enableAllMethodRetry` is `true` |

Java reads both properties only once. Surefire therefore gives them to the process of all unit tests
from the start (`argLine`). Each of the three tests first makes the call with a client that has only
default settings, which has to reach the wrong server or to send the SBOM twice. The test thus also
fails if a property is missing, or if a later JDK ignores it.

**Which version of JUnit**: The 38 tests of the prototype pass with 5.14.5 and with 6.1.3. The plan
keeps the proposed version 5, which is still maintained. Version 6 has the same programming
interface and also needs Java 17. Dependabot will propose it as a major version, and the maintainers
can then accept it by changing one property.

**Time**: Several hundred Maven builds are expected, perhaps as many as in the trial plugin. Its 750
builds took 13 minutes, one sample after the other. Several samples can run at the same time, so the
limit of 15 minutes (002, SC-002) leaves a reserve. It was not measured on GitHub.

**One limit of the tests**: The Invoker Plugin can set a variable to an empty value, but it cannot
remove it. A variable that does not exist is therefore tested with JUnit only.

**Alternatives considered**:

- *JUnit tests that start Maven*: the libraries for this are retired (`maven-verifier`), declared
  obsolete by their own project (`maven-invoker`) or very new (`maven-executor`). They need more
  code of our own and are not faster.
- *`maven-plugin-testing-harness`*: it starts parts of Maven inside a test. Real builds show the
  same and more.
- *WireMock or a library for mocks*: the mock has about 200 lines, and it must do things that a
  general server prevents, such as cutting a connection at a given byte.

## Checking and maintaining the plugin

### R26. Checks of a change

**Decision**: One workflow, `ci.yml`, for every pull request and every change on the main branch. It
has three kinds of jobs:

| Check | What it does |
| --- | --- |
| `Java 17, Maven 3.9.0`, `Java 21, Maven 3.9.16`, `Java 25, Maven 3.10.3` | `mvn verify`, with the exact version of Maven, whose checksum is in the workflow |
| `Workflow files` | Checks the workflows, the examples for GitHub Actions, the release scripts and `dependabot.yml` |
| `All checks passed` | Succeeds only if every other job has succeeded. It is the only check that the branch rule requires |

It uses no cache, no secret and no right except to read the repository. The
[contract](contracts/ci-and-release.md) has the details.

**Rationale**:

- Three pairs cover every supported Java version, the oldest Maven and the newest version of each
  supported line (002, FR-005).
- GitHub counts a skipped check as passed. The last job therefore always runs and compares the
  results exactly. A first version with a loop accepted an empty list.
- Nothing uses a cache or an artifact of another run, as FR-012 of 002 asks. The price is a new
  download for each job. In a trial with a very small plugin, it had about 125 MB.
- The tool `zizmor` finds every fault that 002, FR-013, names, with two exceptions: it accepts a
  right that is not needed if a comment explains it, and a secret of an environment in a workflow
  for pull requests. A small rule of our own therefore refuses every right to write, `id-token` and
  every secret in every workflow of the project except `release.yml`. In `dependency-graph.yml`, it
  allows the right `contents: write` and no other one, and refuses every trigger except a push to
  `main` (R27).

**Alternatives considered**:

- *Maven Wrapper*: it has one version, and three are needed.
- *An action that installs Maven*: the one that was read does not check what it downloads.
- *`actionlint`*: it found none of the faults of FR-013, and Dependabot could not update it.
- *Merge queue*: it exists only for organizations. Scenario 6 of Story 1 in 002 describes the way
  without it.

**Maven 4** is not final, so it is not among the supported versions (002). The coordination of R1
also worked with a release candidate, so nothing in the design stands in its way.

### R27. Dependabot and alerts

**Decision**:

- `dependabot.yml` looks for new versions every week, waits 7 days, and puts minor and patch
  versions into one pull request for Maven and one for GitHub Actions. Major versions come alone.
- It ignores `org.apache.maven:*` for version updates only. Security updates are not affected. The
  plan records this exception to Principle VIII (see "Complexity Tracking" in [plan.md](plan.md)).
- For GitHub Actions, it reads the workflows and also `docs/examples/`, because most projects will
  copy these files. A maintainer renews the container image and the Maven plugins in them before
  each release.
- A small workflow reports the complete list of Maven dependencies to GitHub after each change on
  the main branch, so that alerts also cover indirect ones (002, FR-017). It has the right
  `contents: write`, because GitHub accepts this list with no smaller one. It is the only workflow
  besides `release.yml` with a right to write.

**Rationale**:

- The plugin declares only `maven-plugin-api` and `maven-core`. The other libraries of Maven that it
  uses come with them. One property therefore sets the oldest supported version, both for the
  compiler and for the check that Maven makes before it runs the plugin.
- GitHub can report the dependencies by itself. In a public repository, this feature ran the code of
  an unmerged pull request with the right to write, which 002, FR-011, forbids. It stays switched
  off.
- The action that reports them starts Maven with the foreign plugin `depgraph-maven-plugin` in the
  step that has the right to write. This is acceptable because it runs only for commits that are
  already in `main`, and because the rules for `main` and for the tags hold against this right too.
  An update of the action needs a security review.
- These settings were checked against the public schema and the source code of Dependabot. It was
  not run. The documentation of GitHub names only the root folder for GitHub Actions. By its source
  code, Dependabot reads every YAML file that lies directly in another folder that the configuration
  names, and passes over one without actions, such as the example for GitLab CI.

**A side effect**: Once a workflow reports the dependencies, GitHub no longer lists the build
plugins of the same POM, so there is no alert for them. The weekly updates still cover them. The
documentation for maintainers says so.

**Alternatives considered**: *No exception for the libraries of Maven*: Dependabot would propose to
raise the oldest supported version with every release of Maven, and the check with Maven 3.9.0 would
refuse it every time. *Two jobs for the list of dependencies, and only the one without Maven has the
right to write*: this would be safer, but the action does both in one step. The second job would
need a script of our own. It can be added later without a change for anybody.

### R28. Code quality rules

**Decision**: Four rules, all part of `mvn verify`:

| Rule | Tool |
| --- | --- |
| No compiler warning | `javac` with `-Xlint:all -Werror -proc:none`. Without the last option, Java 17 and 21 warn about the annotations of the Plugin Tools |
| One format of the code | Spotless 3.12.0 with palantir-java-format. `mvn spotless:apply` corrects it |
| Known kinds of mistakes | SpotBugs 4.10.5.0 |
| Fixed versions, and only approved runtime dependencies | Maven Enforcer Plugin 3.8.0 |

A unit test checks the plugin descriptor: every goal and option has a description, and the list of
goals and options is the approved one in `src/test/resources/public-api.txt`. A change of the public
interface thus appears in the pull request as a changed line (Principle V).

A second unit test checks the borders between the packages with `jdeps`, a tool of the JDK. It needs
no library.

**Rationale**: SpotBugs gave 8 findings for planted mistakes that the compiler did not see. Spotless
takes the same version of palantir-java-format on every Java. Of google-java-format it takes another
one on Java 17, so the result could differ. `maven-plugin-plugin` writes the descriptor from the
code but does not complain about a missing description.

**Alternatives considered**: *Error Prone* and *Checkstyle*: their current versions need Java 21.
*`dependency:analyze`*: false alarms on a correct project. *ArchUnit* for the borders between the
packages: one more library for a question that the JDK answers.

## Releasing the plugin

### R29. Release workflow

**Decision**: One workflow, `release.yml`. A maintainer starts it by hand on the main branch and
names the tag and the target. It has six jobs: `check`, `build`, `verify`, `release`, `record` and
`packages`. Only `release` runs in the protected environment, and only it receives secrets. The
[contract](contracts/ci-and-release.md) describes the jobs, their rights and the settings of the
repository.

The job `release` follows four rules:

- It calls single goals of pinned plugins, never a phase of the Maven lifecycle. It does this in an
  empty folder outside of every checkout, which contains only the POM of the authorized commit and
  the three finished JARs.
- It compares the checksums of the JARs with those of the build job before it signs anything.
- The signing key and the token of Maven Central are never given to the same process.
- The official plugin packs, uploads and validates. A short script uses the documented Publisher API
  for everything else: publishing, asking for the status, and removing an upload.

**Rationale**:

- Maven signs a changed JAR without a word. A phase such as `verify` rebuilds a missing JAR and runs
  the tests, next to the signing key. A goal that is called by its name cannot do this: with a
  missing file it ended with an error.
- The official plugin has only the goals `publish` and `help`. FR-036 asks for the validation, the
  publication and the status as separate steps, and for the removal of an upload that an earlier
  attempt has left.
- The plugin repeats an upload by itself after a 503 or a 429, and a lost answer looks like a
  failure. The script therefore finds every upload of this version by its component, or by its name,
  which begins with the coordinates of the plugin and also contains the version, the run and the
  commit. It reads the whole list and compares the whole version, because Maven Central shows 20
  uploads on a page, and the name of `1.0.0-rc.1` also begins with `1.0.0`. It removes all of them
  that are not being published, and no upload of another project in the same namespace. It reports
  "unknown" if the list is empty after a lost answer.
- The setting "Prevent self-review" of GitHub looks only at the person who started the first
  attempt. In a public example, somebody repeated a run and then authorized it. The job refuses such
  an authorization itself.
- In a POM, an element beats the command line. With `<centralBaseUrl>` in the entry of the official
  plugin, the token went to another server, and with `<autoPublish>`, the request asked Maven
  Central to publish at once, although the command line said the opposite. A property with such a
  name has the same effect if the command line does not name the option. `verify` therefore accepts
  only the version in the entries of `maven-gpg-plugin` and of the official plugin, and no property
  with the name of an option. The workflow names every option that decides about the key, the
  account and the publication.
- A plugin that the POM marked with `<extensions>` ran next to the signing key with Maven 3.9.16 and
  3.10.3, although the workflow called none of its goals. With `${env.MAVEN_GPG_KEY}` in the name of
  the project, all three versions printed the key. `verify` refuses both.
- An approval covers only one pull request. If the rule for `main` was switched off for a while, a
  commit that nobody has reviewed can lie below the tag, or between the tag and the commit from
  which the run takes its scripts. `check` therefore asks GitHub for the active rules and names
  every commit without an approved pull request. It does not stop for such a commit, because nobody
  can remove it from `main`.
- A library of the tests changed the JAR in the same way in two complete builds, so the comparison
  found nothing. A second build that neither compiled nor ran the tests showed the difference. One
  that still compiled them (`-DskipTests`) hid the change of a library whose code the Java compiler
  runs.
- `gpgv` and `gpg --verify` ended with the exit code 0 for a signature whose key had been revoked.
  Only their status lines show it, and only if `KEYS` already contains the revocation. The job
  therefore takes the newest `KEYS` of the main branch. It uses `gpg`, because the description of
  GitHub's machines does not name `gpgv`.
- A list of forbidden names in the POM is never complete: the three goals that the release calls
  have 46 options today, and an element in another namespace or a file in UTF-16 passed a search for
  text. The check therefore names what is allowed. It refused all 53 wrong POMs of the trial and
  accepted the 5 good ones.
- The complete draft was run 64 times with the real plugins and local servers, with lost answers,
  changed files and interrupted uploads. A second pass then found the gaps that the contract now
  closes.

**A release can be built again** from its tag with identical JARs, if the same main version of Java
is used and the new files can be read by everyone (umask 002 or 022). Another version of Java
changed two of the three JARs. The signatures always differ, because they contain the time. The
documentation lists these exceptions (FR-038).

**What is not proven**: Nothing was uploaded to the real Maven Central, and the workflow has never
run on GitHub. The rules for repeated and interrupted runs were checked with a model that goes
through their combinations. The lists of uploads and of published versions are described only in the
OpenAPI file of the Portal, not in its guide. The target `rehearsal` uploads, validates and removes
a version without publishing it. It is meant for the first real test. For the list of commits,
`check` compares each merge with the result of `git merge-tree` for its two parents. Whether
GitHub's own merges always have this content was not tried. If not, the list also names a correct
merge, and the run goes on.

The guide of Maven Central says that it can only check a signature of the main key, not of a subkey.
The design uses a subkey, so that the main key stays offline and can revoke a stolen subkey. The
target `rehearsal` shows whether Maven Central accepts it, before anything is published.
`docs/release.md` says what to do if it does not.

**Alternatives considered**:

- *The official plugin with `autoPublish`*: one call would do everything. But the steps would not be
  separate, and the plugin fails if it cannot read the status, although the publication continues.
- *A separate small POM for the release*: the plugin then publishes this small POM instead of that
  of the plugin.
- *One job for the signature and another one for the upload*: each job in the protected environment
  needs its own authorization, and the signed files would leave the job before they are published.
- *JReleaser*: a second release tool next to the required one.
- *Signing with GnuPG itself, without Maven*: Maven would then not read the POM in the step with the
  signing key. In a trial, about eight lines of shell gave four good signatures. The plan keeps
  `maven-gpg-plugin`, the usual way in Maven projects, and closes the ways through the POM with the
  check in `verify`. The maintainers can still choose this later, because the signatures stay the
  same.

### R30. GitHub Packages and the numbers of versions

**Decision**: A script stores each of the 24 files (four files, each with a signature and checksums)
with a request of its own. It first compares what is already there and stops if a file differs. It
stores a file before its signature and its checksums, and the POM last. Every version gets an
immutable GitHub Release that names the commit and contains the checksums.

**Rationale**:

- `deploy:deploy-file` cannot complete a version of which some files are already stored, writes
  checksums of its own, and failed with Maven 3.9.0.
- A version that an administrator has deleted from GitHub Packages is no longer visible to the
  workflow. Its GitHub Release remains and shows that the number is used (FR-043). GitHub accepts no
  other release for the tag of an immutable one, not even after a deletion, but with a Maven Central
  target this refusal comes only after the publication. Therefore nobody deletes the immutable
  GitHub Release of a version.
- A version that is on Maven Central can be completed later with the files from there. Its GitHub
  Release has to exist, or Maven Central still has to list its upload, and its signatures have to
  pass the check with `KEYS`. A test version is completed with "Re-run failed jobs", which takes the
  signed files of the run that created the GitHub Release. If this is no longer possible, the
  version is given up, as FR-043 allows.

**What is not proven**: How the real registry answers for a file that exists already, or for a
version that never existed. The script treats every answer that it does not know as "unknown" and
stops.

**Alternatives considered**: *Keeping the signed files of a test version in the GitHub Release*:
"Re-run failed jobs" already serves this purpose with less code.

## Documentation

### R31. Form of the documentation

**Decision**: Markdown files in the repository, `README.md` and `docs/`, which are read on GitHub.
`docs/options.md` is the reference of the options. A test compares it with the plugin descriptor:
every option, every environment variable and every default has to be in it. The Maven Plugin Tools
produce the descriptor and the goal `help` from the comments in the code. The pages are neutral:
they suit any project, any instance of a supported CI platform and any PIA installation, and name no
project that uses the plugin. The review of each pull request checks this (FR-045, SC-012).

**Rationale**: The documentation changes in the same pull request as the code (FR-044, Principle
VII), and nothing has to be published. GitHub shows Mermaid diagrams without a tool.

**Alternatives considered**: *A Maven site* needs a place for publication, a design and several more
plugins. It can be added later from the same descriptor. *A documentation generator* adds another
language and its dependencies to the build.

### R32. Tool for the C4 diagrams

**Decision**: Mermaid diagrams in `docs/architecture.md`, with the notation of the C4 model. Every
element shows its name, its type and its task, every arrow says what is exchanged, and every diagram
has a title and a key. The colors are readable on a light and on a dark background. The diagrams are
drawn with the documentation, not in this plan (FR-044).

**Rationale**: The source of a diagram is reviewed like code, and the pull request that makes a
diagram wrong can correct it. The C4 model prescribes neither a tool nor shapes. Six trial diagrams,
one of each kind that FR-044 asks for, were drawn correctly by Mermaid 10.9.3, 11.4.1 and 11.12.0.
Version 13 was not tried.

**Alternatives considered**: *The C4 diagram type of Mermaid*: its documentation called it
experimental up to version 12, and version 13 lays out such diagrams in another way. *Structurizr*
and *PlantUML*: GitHub does not show them, so every change would need an export and image files in
the repository.

## Beyond the specifications

The plan adds these points. Each one follows from a requirement or closes a gap that the trials
showed.

| Point | Reason | See |
| --- | --- | --- |
| An unknown element in the configuration, inside `<sboms>` also one with the name of an option, a path outside of `<file>` as far as Maven's model contains it, an element that occurs twice in one `<sbom>`, and an unknown property on the command line that starts with `pia.` are refused, also in a project that is not enabled | With `<skipp>true</skipp>`, Maven only warns and the plugin would publish. Of two paths in one `<sbom>`, one would be lost without a word | R5 |
| An SBOM that states one of the values that the plugin reads twice is refused | The service behind PIA can read the other value | R7 |
| A folder below a pattern that cannot be read is a problem | An SBOM could be missing without a word | R9 |
| A warning names the modules that a limited build leaves out | The SBOM of the whole product can be incomplete | R10 |
| A token in the audience is refused | The audience is shown before every publication | R22 |
| The upload comes after all goals of a Maven run | It is the only place at which all modules are known to have succeeded | R1 |
| A token of more than 64 KiB, or one that repeats a member, is refused | A larger value is a wrong file. A repeated `aud` has no clear meaning | R21 |
| Projects of one build that differ in `tokenSource`, the time limits or `allowHttpOnLoopback` are refused, not only those with another address or audience (FR-006) | A build has one connection | [Goal](contracts/maven-goal.md) |
| Two versions of the plugin in one build are refused if at least one project takes part | Only one of them can publish the entries of both | R2 |
| An unknown property in a POM that starts with `pia.`, and an unknown element in a project in which the goal does not run, lead to a warning | A misspelled skip option in such a place would publish an SBOM without a word | R5 |
| A product name or a version in `settings.xml` that hides the one of the project's own POM stops the publication | Maven no longer tells the project's own value, and the SBOM would be stored under another name without a word | R3 |
| Every documented publication job has Maven settings that name the only allowed repositories | A repository in a POM or a parent POM can supply another file in the place of the plugin | R24 |
| A job that uses a version from GitHub Packages compares its checksum in every run | Such a version can be deleted, and other files can then have the same number | R24 |
| The summary of a release names every commit of `main` since the last version on Maven Central that did not come through an approved pull request, and the versions on Maven Central without a GitHub Release | The approval of the tagged commit says nothing about the older ones | R29 |
| A release is built only from a commit in `main`, not from a protected release branch, which FR-035 also allows. A maintenance release of an older version is therefore not possible yet | A release branch would need a check of every commit between `main` and the tag | [Contract](contracts/ci-and-release.md) |

## Points where a specification is not exact

The trials showed that some sentences cannot be met word for word, or leave a question open. The
plan uses the reading in the third column. For these points, the specifications have not been
changed. A change of their wording is up to the maintainers.

| Requirement | What the trials showed | What the plan does |
| --- | --- | --- |
| 001, FR-007 and SC-001 | With `-X`, Maven prints a token that somebody has written into the configuration before the goal starts. In a complete build, some plugins print every environment variable, among them a token, for example `maven-resources-plugin` and `maven-bundle-plugin` | The plugin warns as FR-006 asks. The documentation recommends the separate job, where these plugins do not run, and warns about `-X` in a complete build. The tests exclude only the configured token |
| 001, FR-003; 003, FR-006 and FR-008; constitution, Principle I | With `-q`, Maven hides all lines of the levels INFO and WARNING, and with them the address, the audience and every warning. The option can also stand in `.mvn/maven.config` | The plugin does not give these lines a higher level. The page about the publication job says not to use `-q`. Entry 8 of [Complexity Tracking](plan.md#complexity-tracking) gives the reason |
| 001, FR-008 | A trace that another plugin of the same Maven run has switched on and hidden again cannot be seen | The plugin judges the values that are set when it runs (R17) |
| 001, FR-011 | PIA's explanation of a 401 can name the event of the job, which is also a part of the token | The plugin itself shows nothing that it has read in a token, except the audiences. It shows PIA's explanation, because the maintainer needs it to correct the job |
| 001, FR-016 | The plugin sees only that the platform offers no token. It cannot tell a missing right from a platform without such a service | One message names both causes |
| 001, FR-018 | Jenkins and an unknown platform know the name of a branch, not whether it is protected | The examples name the branches. The documentation asks to protect them in the repository |
| 001, FR-018 | On GitLab CI and Jenkins, a setting decides how long a token lives. The shortest possible value can be too short for a publication | "As briefly as the platform allows" means as briefly as a publication needs: 10 minutes in the example for GitLab CI. On Jenkins, the longest publication of the instance decides |
| 002, Story 1 | GitHub holds back the first run of contributors who are new to GitHub until a maintainer allows it | The least strict setting is used. The documentation says so |
| 002, FR-001 | A text such as `[skip ci]` in the message of a merge prevents the run on the main branch | The documentation for maintainers warns about it. In a pull request, such a text blocks the merge |
| 002, FR-007 | The 30 days also depend on a setting of the repository | The setting is in the list for administrators |
| 002, FR-013 | No tool can decide whether a right that a comment explains is really needed | The checks find missing, broad and unexplained rights, and every right to write outside of `release.yml`, `dependency-graph.yml` and the job `snapshot` in `ci.yml`. The review decides the rest |
| 002, FR-015 and SC-007 | A version that differs only in a fourth number gets its own pull request. Only SpotBugs has such versions here | Accepted |
| 002, FR-017 | Alerts for indirect dependencies need a workflow that reports them. GitHub then no longer raises alerts for build plugins | A workflow on the main branch does it. The weekly updates cover the build plugins |
| 002, SC-006 | 7 days of waiting and a weekly run can add up to a little more than 14 days. While a major version is open, smaller ones are not proposed | Accepted |
| 003, edge case on size | "No limit of its own" has three technical exceptions: 1000 levels of nesting, about 2 GB for one file, and the memory of Maven | Each has a message of its own. The one about the memory says how to give Maven more |
| 003, edge case on a later step | No goal can fail after the publication. Only work that another plugin or an extension does by itself at the end of the session still can (R1) | The documentation says so and recommends a separate job for such a build |
| 003, FR-001 and the key entity "Direct call" | The specification defines a direct call as a command that runs only this goal, but also asks a job without `deploy` to call it next to other goals | If the command line names the goal, it is a direct call, also next to a build as in `mvn verify pia:publish-sbom`. It then needs no activation |
| 003, FR-004 | Maven does not read a module that `-N` hides or that only an inactive profile declares | Its skip option is not known. Its SBOM counts as one without a project and is sent only if its name and version are configured (FR-008) |
| 003, FR-010 and FR-013 | A value can also stand in `settings.xml`, which is no POM. And Maven does not always say where a value was written, for example if the POM of the project is in another notation than XML | A value in `settings.xml` counts as inherited. An unknown place stops the publication only where it decides (R3) |
| 003, FR-010, FR-013 and SC-007 | A parent POM with the complete configuration can itself be a module of the build. Its list then counts for the root project and for this module | An entry can then select a file twice or find none, and the publication fails. The documentation asks such a project to write the list into the POM of its root project |
| 003, FR-011 and FR-016 | The draft of CycloneDX 2.0 identifies itself with `specFormat` instead of `bomFormat` | "Identifies itself as CycloneDX" means `bomFormat`, as in all published versions up to 1.7. Another form needs a new version of the plugin |
| 003, FR-012 | Maven's scanner also knows `%regex[...]` | Not supported. The notation is `*`, `**` and `?` |
| 003, FR-014 | The POM that names the modules can lie in a folder next to them without being their parent. A build that is started in the folder of a module cannot find it. In a POM in a folder above that is not a parent, the value of a property is not known | A module of the first kind counts as a root project, so an inherited list or the default applies to it. A property of the second kind stands for any text, the safe side. The documentation says so |
| 003, FR-016 | "Well-formed JSON" leaves open the encoding and repeated members | UTF-8 only. The values that the plugin reads may occur once |
| 003, FR-016 | Each version of Java and Python knows other new printable characters | Such a character is left to PIA (R18) |
| 003, FR-025 | A connection that is cut during the TLS handshake cannot always be told from one that is cut later. An early answer 413 to a large SBOM can be lost | Both are reported as "unknown", the safe side. The message gives the size of the SBOM |
| 003, FR-025 and FR-028 | The table has no row for a failure before the sending: a failed local check, or a token that could not be obtained. It has none for an error that nobody has foreseen either | The outcome is "not published". After an unforeseen error during a call, it is "unknown". The message names the step instead of a category |
| 003, FR-028 | With `--fail-never`, Maven ends with the exit code 0 even if the publication has failed | Accepted. The person who sets this option asks for it (R1) |
| 003, FR-034 | An administrator can change the settings of the environment at any time | The bypass for administrators is off, and every run checks the settings before it uses a credential |
| 003, FR-034 | The official plugin cannot publish a validated upload, follow it or remove it | The documented Publisher API does this |
| 003, FR-034 and FR-035 | "Maintainer" is not defined, and GitHub knows only roles | The roles are a setting of the workflow, `admin` and `maintain` by default. The project moves to an official repository, where both exist (decision of the owner, 2026-12-30) |
| 003, FR-034 and FR-041 | Maven Central can register the namespace `org.eclipse.csi` itself or only its parent `org.eclipse` | The registered name is a setting of its own. It is `org.eclipse.csi` (answer of the owner, 2026-12-30) |
| 003, FR-036 | After an unknown result, a version can be on Maven Central without a GitHub Release that names its commit (FR-035). FR-036 lets a new run go on for a published version only if GitHub Packages is missing | A new run may also create the missing GitHub Release, if the published upload names the commit of the tag. It publishes nothing |
| 003, FR-037 | Besides "package, sign and publish", one plugin has to tell Maven which finished files belong to the release | `build-helper-maven-plugin`, pinned like the others |
| 003, FR-042 | GitHub deletes the results of the checks after 90 days at most, and tells only the present role of the person who has approved. A version can be completed later than that | The signature takes the place of the checks and of the approval, because only this workflow can create it. This is true only if no copy of the key exists outside of the environment. After the key has been revoked, an older version can no longer be completed on GitHub Packages |
| 003, assumption on the proxy | Maven also knows proxies with Digest, NTLM and Kerberos | Only proxies without a login or with Basic work. If a proxy offers Basic next to Digest or NTLM, the user has to allow Basic with a property of the JDK (R16). The documentation says so |
