package org.eclipse.csi.pia.maven;

import static org.eclipse.csi.pia.maven.Models.child;
import static org.eclipse.csi.pia.maven.Models.configured;
import static org.eclipse.csi.pia.maven.Models.id;
import static org.eclipse.csi.pia.maven.Models.inExecution;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.apache.maven.execution.BuildSuccess;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.project.MavenProject;
import org.eclipse.csi.pia.mock.Tokens;
import org.eclipse.csi.pia.samples.Sample;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Which projects take part in a build, and what the build then checks (maven-goal.md, rules 4, 5 and 8). */
class BuildRulesTest {
    /** What a build says that would publish, because Maven works offline here. */
    private static final String OFFLINE = "  \\d+\\. Maven: it works offline, .*";

    /** Only the first project here is a root project. Whether another one selects an SBOM is no rule of this test. */
    private static final String NOT_SELECTED = "  \\d+\\. Option sboms: no project of this build selects an SBOM\\. .*";

    private static final String ON = "<enabled>true</enabled>";

    @TempDir
    private Path folder;

    private final PluginDescriptor descriptor = Models.descriptor();
    private final Map<String, List<String>> executions = new LinkedHashMap<>();
    private final List<String> leftOut = new ArrayList<>();
    private Models models;
    private Goal.Lines lines;

    @BeforeEach
    void begin() {
        models = new Models(folder);
        executions.clear();
    }

    /** Adds an address and an audience to a configuration that has no address. */
    private static String[] connected(String... content) {
        return Stream.of(content)
                .map(xml -> xml.contains("<endpoint")
                        ? xml
                        : xml.replace(
                                "<configuration>",
                                "<configuration><endpoint>https://pia.example.org</endpoint>"
                                        + "<audience>pia.example.org</audience>"))
                .toArray(String[]::new);
    }

    /** Adds a project in which the goal runs, with the SBOM of the CycloneDX plugin. */
    private BuildRulesTest project(String name, String... content) {
        models.pom(name + "/pom.xml", connected(content));
        Path sbom = folder.resolve(name).resolve("target/bom.json");
        try {
            Files.createDirectories(sbom.getParent());
            Files.writeString(sbom, Sample.sbomText(name, "1.1.0", "1.6"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        executions.put(name, List.of("publish"));
        return this;
    }

    private BuildRulesTest runs(String name, String... ids) {
        executions.put(name, List.of(ids));
        return this;
    }

    /** Makes the build, in which every project succeeds, and gives its failure or an empty text. */
    private String build() {
        List<MavenProject> projects = executions.keySet().stream()
                .map(name -> models.project(name + "/pom.xml"))
                .toList();
        MavenSession session = models.session(new ArrayList<>(projects));
        session.setProjects(projects.stream()
                .filter(project -> !leftOut.contains(project.getArtifactId()))
                .toList());
        session.getRequest().setOffline(true);
        lines = new Goal.Lines();
        for (MavenProject project : session.getProjects()) {
            session.getResult().addBuildSummary(new BuildSuccess(project, 1));
            for (String id : executions.get(project.getArtifactId())) {
                try {
                    Goal.in(PublishSbomMojo.class, descriptor, id, session, project, lines)
                            .execute();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        session.getRequest().getExecutionListener().sessionEnded(null);
        assertTrue(session.getResult().getExceptions().size() <= 1);
        return session.getResult().getExceptions().stream()
                .map(Throwable::getMessage)
                .findFirst()
                .orElse("");
    }

    /** Counts the problems of the configuration. */
    private static int problems(String message) {
        return (int) message.lines()
                .filter(line -> line.matches(" {2}\\d+\\. .*"))
                .filter(line -> !line.matches(OFFLINE) && !line.matches(NOT_SELECTED))
                .count();
    }

    /** Only a build that would publish is refused for one of these reasons. */
    private static void wouldPublish(String message) {
        assertEquals(0, problems(message), message);
        assertTrue(message.lines().anyMatch(line -> line.matches(OFFLINE) || line.matches(NOT_SELECTED)), message);
    }

    @Test
    void doesNothingIfNoProjectIsEnabled() {
        assertEquals(
                "",
                project("a", id("a"), inExecution("<endpoint/><latest>x</latest><skipp/>"))
                        .build());
        assertEquals(
                List.of("INFO The publication of SBOMs is not enabled for this project. To publish in a build, set"
                        + " <enabled>true</enabled> in the configuration of the plugin."),
                lines.all());
    }

    @Test
    void publishesAnEnabledProject() {
        wouldPublish(project("a", id("a"), inExecution(ON)).build());
        assertEquals(
                List.of("INFO At the end of the build, the SBOMs of this project are published if every project has"
                        + " succeeded."),
                lines.usual());
    }

    @Test
    void leavesOutASkippedProjectWithoutALookAtIt() {
        models.commandLine("pia.skip", "true");

        assertEquals(
                "",
                project("a", id("a"), inExecution(ON + "<latest>x</latest>")).build());
        assertEquals(
                List.of("INFO The publication of SBOMs is skipped: the option skip is on (command line)."),
                lines.all());
    }

    /** The line of a project that is not enabled stays the same, because nothing says yet who else takes part. */
    @Test
    void makesADryRunWithAndWithoutAnEnabledProject() {
        models.commandLine("pia.dryRun", "true");

        String last = "INFO Dry run: nothing was sent, and no token was obtained.";

        assertEquals("", project("a", id("a"), inExecution("")).build());
        assertTrue(lines.all().get(0).startsWith("INFO The publication of SBOMs is not enabled"));
        assertTrue(lines.all().contains(last));

        assertEquals("", project("a", id("a"), inExecution(ON)).build());
        assertEquals(
                "INFO At the end of the build, the SBOMs of this project are only checked and shown (dry run).",
                lines.all().get(0));
        assertTrue(lines.all().contains(last));
    }

    /** A direct call does not need {@code enabled}. */
    @Test
    void publishesAfterADirectCall() {
        wouldPublish(project("a", id("a"), configured(""))
                .runs("a", Models.DIRECT_CALL)
                .build());
    }

    @Test
    void refusesADirectCallThatNoPomConfigures() {
        project("a", id("a")).runs("a", Models.DIRECT_CALL);
        project("b", id("b")).runs("b", Models.DIRECT_CALL);

        String message = build();

        assertEquals(1, problems(message));
        assertTrue(message.contains("no POM of this build configures the plugin"), message);
        assertTrue(message.contains("<endpoint>"), message);
        assertEquals(
                List.of("INFO This project selects no SBOM itself, because none of its POMs configures the plugin."),
                lines.all().stream().distinct().toList());
    }

    /** One project that names the plugin is enough, for example a parent project with the SBOM of all modules. */
    @Test
    void acceptsADirectCallIfOneProjectConfiguresThePlugin() {
        project("a", id("a")).runs("a", Models.DIRECT_CALL);
        project("b", id("b"), configured("")).runs("b", Models.DIRECT_CALL);

        wouldPublish(build());
    }

    @Test
    void doesNothingAfterADirectCallIfTheOnlyConfiguredProjectIsSkipped() {
        project("a", id("a")).runs("a", Models.DIRECT_CALL);
        project("b", id("b"), configured("<skip>true</skip>")).runs("b", Models.DIRECT_CALL);

        assertEquals("", build());
    }

    @Test
    void doesNothingAfterASkippedDirectCallWithoutAConfiguration() {
        models.commandLine("pia.skip", "true");

        assertEquals("", project("a", id("a")).runs("a", Models.DIRECT_CALL).build());
    }

    // Values that are neither true nor false

    @Test
    void refusesAWrongValueThatCouldMeanAPublication() {
        String message =
                project("a", id("a"), inExecution("<enabled>yes</enabled>")).build();

        assertEquals(1, problems(message));
        assertTrue(
                message.contains("  1. Option enabled (POM org.example:a, line 4): the value \"yes\" is not valid."));
        assertTrue(message.contains("\n     Use true or false."), message);
    }

    @Test
    void refusesAWrongValueThatCouldMeanADryRun() {
        assertEquals(
                1,
                problems(
                        project("a", id("a"), inExecution("<dryRun>1</dryRun>")).build()));
    }

    /** Whatever {@code skip} was meant to be, this build does nothing. */
    @Test
    void acceptsAWrongSkipInABuildThatDoesNothing() {
        assertEquals("", project("a", id("a"), inExecution("<skip>yes</skip>")).build());
    }

    @Test
    void refusesAWrongSkipInABuildThatPublishes() {
        project("a", id("a"), inExecution("<skip>yes</skip>"));
        project("b", id("b"), inExecution(ON));

        String message = build();

        assertEquals(1, problems(message));
        assertTrue(message.contains("Option skip (POM org.example:a, line 4)"), message);
    }

    @Test
    void namesTheOptionForSnapshots() {
        String message = project("a", id("a"), inExecution(ON + "<skip>snapshots</skip>"))
                .build();

        assertTrue(message.contains("The option skipSnapshots leaves out SNAPSHOT versions."), message);
    }

    @Test
    void neverRepeatsATokenThatStandsInAWrongPlace() {
        String token = Tokens.token("pia");

        String message = project("a", id("a"), inExecution(ON + "<latest>" + token + "</latest>"))
                .build();

        assertEquals(1, problems(message));
        assertFalse(message.contains(token));
        assertTrue(message.contains("the value is not valid"), message);
    }

    // All problems of the build

    @Test
    void checksAlsoAProjectThatIsNotEnabled() {
        project(
                "a",
                id("a"),
                inExecution("<endpoint/><tokenSource>${no}</tokenSource><allowHttpOnLoopback>no"
                        + "</allowHttpOnLoopback><productName/><latest>x</latest><skipp>true</skipp>"));
        project("b", id("b"), inExecution(ON));

        String message = build();

        assertEquals(6, problems(message), message);
        for (String subject : List.of(
                "Option endpoint",
                "Option tokenSource",
                "Option allowHttpOnLoopback",
                "Option productName",
                "Option latest",
                "Element <skipp>")) {
            assertTrue(message.contains(". " + subject + " (POM org.example:a, line 4): "), message);
        }
        assertTrue(message.contains("The plugin does not use the environment variable instead."), message);
        assertTrue(message.contains("The plugin does not use the default instead."), message);
    }

    @Test
    void namesAMistakeThatManyModulesInheritOnlyOnce() {
        models.pom(
                "parent/pom.xml",
                connected(id("parent"), "<packaging>pom</packaging>", inExecution(ON + "<latest>x</latest>")));
        String parent = "<relativePath>../parent/pom.xml</relativePath>";
        for (String name : List.of("a", "b", "c")) {
            project(name, child(name).replace("<relativePath>parent/pom.xml</relativePath>", parent));
        }

        String message = build();

        assertEquals(1, problems(message), message);
        assertTrue(message.contains("(POM org.example:parent, line "), message);
    }

    /** FR-013: a module selects only what stands in its own POM, so a mistake elsewhere does not concern it. */
    @Test
    void ignoresAnInheritedEntryOfAModule() {
        String wrong = "<sboms><sbom><file/><productName/><productVersion/><latest>x</latest></sbom></sboms>";
        models.pom("parent/pom.xml", connected(id("parent"), "<packaging>pom</packaging>", inExecution(ON + wrong)));
        project("first", id("first"), inExecution(""));
        project("a", child("a").replace("parent/pom.xml", "../parent/pom.xml"));

        wouldPublish(build());

        project("b", id("b"), inExecution(ON + wrong));
        assertEquals(4, problems(build()));
    }

    // Several executions in one project

    private static String two(String first, String second) {
        return Models.plugin("<executions>"
                + Stream.of("one:" + first, "two:" + second)
                        .map(each -> "<execution><id>" + each.substring(0, 3)
                                + "</id><goals><goal>publish-sbom</goal></goals><configuration>" + each.substring(4)
                                + "</configuration></execution>")
                        .reduce("", String::concat)
                + "</executions>");
    }

    @Test
    void skipsAProjectIfOneOfItsExecutionsSaysSo() {
        project("a", id("a"), two(ON, "<skip>true</skip>")).runs("a", "one", "two");

        assertEquals("", build());
    }

    @Test
    void reportsAWrongValueThatTheOtherExecutionWouldMakeGood() {
        project("a", id("a"), two(ON + "<dryRun>yes</dryRun>", "<dryRun>true</dryRun>"))
                .runs("a", "one", "two");

        assertEquals(1, problems(build()));
    }

    @Test
    void checksEachExecution() {
        project("a", id("a"), two(ON + "<latest>x</latest>", "<latest>y</latest>"))
                .runs("a", "one", "two");

        assertEquals(2, problems(build()));
    }

    // Names that the plugin does not know

    /** SEC-022a. The warning comes also if the build then fails, because it can name the reason. */
    @Test
    void warnsAboutAPropertyThatSetsNoOption() {
        models.settingsProfile("ci", "pia.dryrun", "true");
        project(
                "a",
                id("a"),
                Models.properties(
                        "<pia.endpoint>x</pia.endpoint><pia.latest>true</pia.latest>" + "<my.pia.x>1</my.pia.x>"),
                inExecution(ON));

        wouldPublish(build());

        List<String> warnings =
                lines.all().stream().filter(line -> line.startsWith("WARNING")).toList();
        assertEquals(2, warnings.size(), warnings::toString);
        assertTrue(warnings.get(0).startsWith("WARNING Property pia.dryrun (settings.xml, profile ci): "));
        assertTrue(warnings.get(1).startsWith("WARNING Property pia.endpoint (POM org.example:a, line 4): "));
    }

    @Test
    void doesNotWarnAboutAProjectThatPublishesNothing() {
        String wrong = Models.properties("<pia.endpoint>x</pia.endpoint>");
        project("a", id("a"), wrong, inExecution("")).build();
        assertEquals(1, lines.all().size());

        project("a", id("a"), wrong, inExecution(ON + "<skip>true</skip>")).build();
        assertEquals(1, lines.all().size());

        project("b", id("b"), inExecution(ON)).build();
        assertEquals(
                0,
                lines.all().stream().filter(line -> line.startsWith("WARNING")).count(),
                "a is skipped");
    }

    // Projects in which the goal does not run (FR-004)

    private static final String LIST = "<sboms><sbom><file>PATH</file></sbom></sboms>";

    /** A project that selects the SBOM of the project {@code b}. */
    private BuildRulesTest selecting() {
        return project(
                "a",
                id("a"),
                "<packaging>pom</packaging><modules><module>../b</module></modules>",
                inExecution(ON + LIST.replace("PATH", "../b/target/bom.json")));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "<build><plugins>PLUGIN</plugins></build>",
                "<build><pluginManagement><plugins>PLUGIN</plugins></pluginManagement></build>",
                "<profiles><profile><id>ci</id><build><plugins>PLUGIN</plugins></build></profile></profiles>",
                "<properties><pia.skip>true</pia.skip></properties>"
            })
    void leavesOutTheSbomOfAProjectWithoutTheGoal(String xml) {
        for (String plugin : List.of(
                "<configuration><skip>true</skip></configuration>",
                "<executions><execution><id>x</id><configuration><skip>true</skip></configuration></execution>"
                        + "</executions>")) {
            selecting().project("b", id("b"), xml.replace("PLUGIN", Models.pluginOnly(plugin)));

            assertEquals("", runs("b").build(), plugin);
            assertTrue(
                    lines.usual().stream()
                            .anyMatch(line ->
                                    line.matches("INFO {3}Left out \\(skip, POM org.example:b, line \\d+\\): .*")),
                    () -> plugin + lines.usual());
        }
    }

    @Test
    void refusesAWrongSkipOfAProjectWithoutTheGoal() {
        selecting().project("b", id("b"), configured("<skip>snapshots</skip>"));

        String message = runs("b").build();

        assertEquals(1, problems(message), message);
        assertTrue(message.contains("Option skip (POM org.example:b, line "), message);
    }

    /** FR-004: one place says that the project is skipped, so nothing else in it is a mistake. */
    @Test
    void ignoresAWrongSkipOfASkippedProject() {
        selecting()
                .project(
                        "b",
                        id("b"),
                        Models.plugin(
                                "<configuration><skip>true</skip></configuration><executions><execution><id>x</id>"
                                        + "<configuration><skip>snapshots</skip></configuration></execution></executions>"));

        assertEquals("", runs("b").build());
    }

    /** Maven knows the project, but {@code -pl} or {@code -rf} leaves it out. */
    @Test
    void asksAlsoAProjectThatIsNotInTheBuild() {
        selecting().project("b", id("b"), configured("<skip>true</skip>"));
        leftOut.add("b");

        assertEquals("", build());
        assertTrue(lines.usual().stream().anyMatch(line -> line.contains("Left out (skip, POM org.example:b")));

        project("b", id("b"));
        String message = build();
        assertEquals(1, problems(message), message);
        assertTrue(message.contains("it does not lie in the build folder of exactly one project"), message);
    }

    /** SEC-022a. A mistake there can change nothing except {@code skip}, so it is a warning. */
    @Test
    void warnsAboutAnUnknownElementOfAProjectWithoutTheGoal() {
        String element = "<skpi>true</skpi>";
        selecting()
                .project(
                        "b",
                        id("b"),
                        configured(element + LIST.replace("PATH", "x").replace("file", "path")));

        wouldPublish(runs("b").build());
        List<String> warnings =
                lines.all().stream().filter(line -> line.startsWith("WARNING")).toList();
        assertEquals(2, warnings.size(), warnings::toString);
        assertTrue(warnings.get(0).startsWith("WARNING Element <skpi> (POM org.example:b, line "));
        assertTrue(warnings.get(1).startsWith("WARNING Element <path> (POM org.example:b, line "));

        selecting().project("b", id("b"), configured(element + "<skip>true</skip>"));
        assertEquals("", runs("b").build());
        assertTrue(lines.all().stream().noneMatch(line -> line.startsWith("WARNING")), "b is skipped");
    }
}
