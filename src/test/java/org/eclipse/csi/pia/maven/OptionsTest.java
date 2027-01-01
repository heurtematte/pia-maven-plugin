package org.eclipse.csi.pia.maven;

import static org.eclipse.csi.pia.maven.Models.child;
import static org.eclipse.csi.pia.maven.Models.configured;
import static org.eclipse.csi.pia.maven.Models.id;
import static org.eclipse.csi.pia.maven.Models.inExecution;
import static org.eclipse.csi.pia.maven.Models.pluginOnly;
import static org.eclipse.csi.pia.maven.Models.properties;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.maven.model.Model;
import org.apache.maven.project.MavenProject;
import org.eclipse.csi.pia.publish.OptionValue;
import org.eclipse.csi.pia.publish.OptionValue.Gap;
import org.eclipse.csi.pia.publish.OptionValue.Origin;
import org.eclipse.csi.pia.publish.Problem;
import org.eclipse.csi.pia.publish.ProjectSettings;
import org.eclipse.csi.pia.publish.SbomEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The rules of {@code maven-goal.md}, "Rules for all options", and the traps of research.md, R3. */
class OptionsTest {
    private static final String OWN = "pom.xml";
    private static final String PARENT = "parent/pom.xml";

    @TempDir
    private Path folder;

    private Models models;

    @BeforeEach
    void begin() {
        models = new Models(folder);
    }

    /** Reads the options of the execution {@code publish}. */
    private ProjectSettings read() {
        return models.settings("publish");
    }

    private static void assertValue(String value, Origin origin, String place, OptionValue actual) {
        assertEquals(new OptionValue(actual.name(), value, origin, place, Gap.NONE), actual);
    }

    private static void assertGap(Gap gap, Origin origin, OptionValue actual) {
        assertEquals(new OptionValue(actual.name(), "", origin, actual.place(), gap), actual);
    }

    private static List<String> subjects(ProjectSettings settings) {
        return settings.problems().stream()
                .map(problem -> problem.subject() + " (" + problem.place() + ")")
                .toList();
    }

    // Where a value comes from

    @Test
    void readsAnElementOfTheOwnPom() {
        models.pom(OWN, id("a"), configured("\n<tokenSource>request</tokenSource>"));

        assertValue(
                "request",
                Origin.OWN_POM,
                "POM org.example:a, line 5",
                read().connection().tokenSource());
    }

    @Test
    void readsAnInheritedElement() {
        models.pom(PARENT, id("parent"), "<packaging>pom</packaging>", configured("<audience>pia</audience>"));
        models.pom(OWN, child("a"));

        assertValue(
                "pia",
                Origin.INHERITED,
                "POM org.example:parent, line 5",
                read().connection().audience());
    }

    @Test
    void readsAPropertyThatSetsAnOptionWithoutAnElement() {
        models.pom(PARENT, id("parent"), "<packaging>pom</packaging>", properties("<pia.latest>false</pia.latest>"));
        models.pom(OWN, child("a"), properties("<pia.tokenSource>request</pia.tokenSource>"));

        assertValue("false", Origin.INHERITED, "POM org.example:parent, line 5", read().latest());
        assertValue(
                "request",
                Origin.OWN_POM,
                "POM org.example:a, line 4",
                read().connection().tokenSource());
    }

    @Test
    void readsTheCommandLineAndThenTheJavaProcess() {
        models.pom(OWN, id("a"), configured(""));
        models.commandLine("pia.latest", "false")
                .mavenOpts("pia.latest", "true")
                .mavenOpts("pia.dryRun", "true");

        assertValue("false", Origin.COMMAND_LINE, "command line", read().latest());
        assertValue("true", Origin.COMMAND_LINE, "command line", read().dryRun());
    }

    @Test
    void readsTheEnvironmentOnlyForTheAddressAndTheAudience() {
        models.pom(OWN, id("a"), configured(""));
        models.variable("PIA_ENDPOINT", "https://pia.example.org")
                .variable("PIA_AUDIENCE", "")
                .variable("PIA_SKIP", "true")
                .variable("", "wrong");

        assertValue(
                "https://pia.example.org",
                Origin.ENVIRONMENT,
                "environment variable PIA_ENDPOINT",
                read().connection().endpoint());
        assertValue(
                "pia.example.org",
                Origin.DEFAULT,
                "host of the endpoint",
                read().connection().audience());
        assertFalse(read().skip().isOn());
        assertValue("", Origin.DEFAULT, "default of the plugin", read().productName());
    }

    @Test
    void knowsEveryDefault() {
        models.pom(OWN, id("a"), configured(""));

        ProjectSettings settings = read();

        assertValue("true", Origin.DEFAULT, "default of the plugin", settings.latest());
        assertValue("false", Origin.DEFAULT, "default of the plugin", settings.enabled());
        assertValue(
                "10",
                Origin.DEFAULT,
                "default of the plugin",
                settings.connection().connectTimeoutSeconds());
        assertValue(
                "120",
                Origin.DEFAULT,
                "default of the plugin",
                settings.connection().answerTimeoutSeconds());
        assertEquals(List.of(), settings.entries());
        assertEquals(List.of(), settings.problems());
    }

    @Test
    void countsAProfileOfTheOwnPomAsTheOwnPom() {
        models.pom(
                OWN,
                id("a"),
                "<profiles><profile><id>ci</id>",
                configured("<enabled>true</enabled><productName>shop</productName>"),
                "</profile></profiles>");

        assertValue("true", Origin.OWN_POM, "POM org.example:a, line 5", read().enabled());
        assertValue("shop", Origin.OWN_POM, "POM org.example:a, line 5", read().productName());
    }

    @Test
    void readsTheConfigurationOfAPluginThatIsOnlyManaged() {
        models.pom(
                OWN,
                id("a"),
                "<build><pluginManagement><plugins>",
                pluginOnly("<configuration><audience>pia</audience></configuration>"),
                "</plugins></pluginManagement></build>");

        ProjectSettings settings = models.settings(Models.DIRECT_CALL);

        assertTrue(settings.named());
        assertTrue(settings.directCall());
        assertEquals("pia", settings.connection().audience().value());
    }

    @Test
    void noticesThatNoPomNamesThePlugin() {
        models.pom(OWN, id("a"));

        ProjectSettings settings = models.settings(Models.DIRECT_CALL);

        assertFalse(settings.named());
        assertEquals(List.of(), settings.problems());
    }

    @Test
    void namesTheProfileOfTheSettingsAlsoIfAPomSetsThePropertyToo() {
        models.pom(OWN, id("a"), properties("<pia.latest>true</pia.latest>"), configured(""));
        models.settingsProfile("other", "unrelated", "x")
                .settingsProfile("work", "pia.latest", "false")
                .inactiveSettingsProfile("home", "pia.latest", "true");

        assertValue("false", Origin.INHERITED, "settings.xml, profile work", read().latest());
    }

    @Test
    void staysRightIfAnotherPluginHasReplacedTheOriginalModelAndThePomFile() throws IOException {
        models.pom(OWN, id("a"), configured("<productName>shop</productName>"));
        MavenProject project = models.project(OWN);
        project.setOriginalModel(new Model());
        Path other = Files.createDirectories(folder.resolve("target")).resolve(".flattened-pom.xml");
        project.setFile(Files.writeString(other, "<project/>").toFile());

        ProjectSettings settings = models.settings(project, "publish");

        assertEquals(Origin.OWN_POM, settings.productName().origin());
        assertEquals(folder.toRealPath(), settings.folder());
    }

    @Test
    void saysThatAPlaceIsUnknownIfTheModelNamesNone() {
        models.pom(
                        OWN,
                        id("a"),
                        configured("<productName>shop</productName><sboms><sbom><file>x</file></sbom></sboms>"))
                .withoutPlaces();

        assertValue("shop", Origin.UNKNOWN, "a place that Maven does not name", read().productName());
        assertEquals(Origin.UNKNOWN, read().entries().get(0).origin());
        assertEquals(folder.resolve("target"), read().buildFolder());
    }

    @Test
    void refusesAProjectWithoutAPomFile() {
        models.pom(OWN, id("a"), configured("")).withoutPlaces();
        MavenProject project = models.project(OWN);
        project.setFile(null);

        assertEquals(List.of("Project org.example:a ()"), subjects(models.settings(project, "publish")));
        models.commandLine("pia.skip", "true");
        assertEquals(List.of(), subjects(models.settings(project, "publish")));
    }

    // Values that are not complete

    @ParameterizedTest
    @CsvSource({
        "EMPTY,     ''",
        "EMPTY,     '  '",
        "EMPTY,     ${empty}",
        "UNDEFINED, ${missing}",
        "UNDEFINED, https://${missing}",
        "UNDEFINED, ${address}",
        "UNDEFINED, https://${address}/x"
    })
    void refusesAnElementWithoutACompleteValue(Gap gap, String text) {
        models.pom(
                OWN,
                id("a"),
                properties("<address>https://${missing}</address><empty/>"),
                configured("<endpoint>" + text + "</endpoint>"));
        models.variable("PIA_ENDPOINT", "https://pia.example.org");

        assertGap(gap, Origin.OWN_POM, read().connection().endpoint());
    }

    /** Maven replaces an empty property of a POM itself. One that is emptied during the build is still visible. */
    @Test
    void refusesAPropertyThatIsEmptyDuringTheBuild() {
        models.pom(OWN, id("a"), configured("<endpoint>https://${host}/x</endpoint>"));
        MavenProject project = models.project(OWN);
        project.getProperties().setProperty("host", "");

        assertGap(
                Gap.UNDEFINED,
                Origin.OWN_POM,
                models.settings(project, "publish").connection().endpoint());
    }

    @Test
    void refusesPropertiesThatLeadToEachOther() {
        models.pom(OWN, id("a"), configured("<endpoint>${one}</endpoint>"));
        MavenProject project = models.project(OWN);
        project.getProperties().setProperty("one", "${two}");
        project.getProperties().setProperty("two", "${one}");

        assertGap(
                Gap.UNDEFINED,
                Origin.OWN_POM,
                models.settings(project, "publish").connection().endpoint());
    }

    @ParameterizedTest
    @CsvSource({"EMPTY, ''", "UNDEFINED, ${missing}"})
    void refusesACommandLineWithoutACompleteValue(Gap gap, String text) {
        models.pom(OWN, id("a"), configured("")).commandLine("pia.productVersion", text);

        assertGap(gap, Origin.COMMAND_LINE, read().productVersion());
    }

    @Test
    void replacesTheProperties() {
        models.pom(
                OWN,
                id("a"),
                properties("<host>pia.example.org</host><address>https://${host}</address>"),
                configured(
                        "<endpoint>${address}/x</endpoint><audience>${given}</audience>"
                                + "<tokenSource>env:${user.home}</tokenSource><productVersion>${project.version}</productVersion>"));
        models.commandLine("given", "of the command").mavenOpts("user.home", "/home/a");

        assertEquals("https://pia.example.org/x", read().connection().endpoint().value());
        assertEquals("of the command", read().connection().audience().value());
        assertEquals("env:/home/a", read().connection().tokenSource().value());
        assertEquals("1.1.0", read().productVersion().value());
    }

    @Test
    void takesAPropertyThatAnotherPluginHasSetDuringTheBuild() {
        models.pom(OWN, id("a"), configured("<productVersion>${released}</productVersion>"));
        MavenProject project = models.project(OWN);
        project.getProperties().setProperty("released", "2.0");

        assertEquals("2.0", models.settings(project, "publish").productVersion().value());
    }

    /** Rule 3: Maven fills an empty element with the inherited value. */
    @Test
    void takesTheInheritedValueForAnEmptyElement() {
        models.pom(PARENT, id("parent"), "<packaging>pom</packaging>", configured("<audience>pia</audience>"));
        models.pom(OWN, child("a"), configured("<audience/>"));

        assertEquals("pia", read().connection().audience().value());
    }

    // Which value counts

    @Test
    void prefersAnElementToTheCommandLineButNotAProperty() {
        models.pom(
                OWN,
                id("a"),
                properties("<pia.tokenSource>request</pia.tokenSource>"),
                configured("<latest>true</latest>"));
        models.commandLine("pia.latest", "false").commandLine("pia.tokenSource", "env:TOKEN");

        assertValue("true", Origin.OWN_POM, "POM org.example:a, line 5", read().latest());
        assertValue(
                "env:TOKEN",
                Origin.COMMAND_LINE,
                "command line",
                read().connection().tokenSource());
    }

    @Test
    void prefersTheCommandLineToANameInAPom() {
        models.pom(OWN, id("a"), configured("<productName>shop</productName>")).commandLine("pia.productName", "given");

        assertValue("given", Origin.COMMAND_LINE, "command line", read().productName());
        assertEquals(List.of(), read().problems());
    }

    /** A mistake in a POM stays one, although the command line replaces the value in this build. */
    @ParameterizedTest
    @CsvSource({
        "productName,    <productName/>,            POM org.example:a, 1",
        "dryRun,         <dryRun>yes</dryRun>,      POM org.example:a, 1",
        "skipSnapshots,  <skipSnapshots/>,          POM org.example:a, 1"
    })
    void reportsAMistakeBehindTheCommandLine(String option, String element, String place, int number) {
        models.pom(OWN, id("a"), configured(element)).commandLine("pia." + option, "true");

        assertEquals(List.of("Option " + option + " (" + place + ", line 4)"), subjects(read()));
    }

    @Test
    void ignoresAMistakeInAnInheritedName() {
        models.pom(PARENT, id("parent"), "<packaging>pom</packaging>", configured("<productName/>"));
        models.pom(OWN, child("a")).commandLine("pia.productName", "given");

        assertEquals(List.of(), subjects(read()));
    }

    @ParameterizedTest
    @CsvSource({
        "true,  false, true",
        "false, true,  true",
        "false, false, false",
        "true,  ,      true",
        ",      true,  true",
        "yes,   true,  true",
        "true,  yes,   true",
        "yes,   false, yes",
        "false, yes,   yes"
    })
    void turnsAnOptionOnIfThePomOrTheCommandLineSaysSo(String pom, String command, String expected) {
        for (String option : List.of("skip", "skipSnapshots", "dryRun")) {
            models = new Models(folder);
            models.pom(OWN, id("a"), configured(pom == null ? "" : "<" + option + ">" + pom + "</" + option + ">"));
            if (command != null) {
                models.commandLine("pia." + option, command);
            }

            ProjectSettings settings = read();

            OptionValue actual = switch (option) {
                case "skip" -> settings.skip();
                case "dryRun" -> settings.dryRun();
                default -> settings.skipSnapshots();
            };
            assertEquals(expected, actual.value(), option);
        }
    }

    @Test
    void turnsAnOptionOnIfOnlyAPropertyOfThePomSaysSo() {
        models.pom(OWN, id("a"), properties("<pia.skip>true</pia.skip>"), configured(""))
                .commandLine("pia.skip", "false");

        assertTrue(read().skip().isOn());
        assertEquals("POM org.example:a, line 4", read().skip().place());
    }

    /** Rule 5: Maven itself would take the values of the parent POM, because they stand inside an execution. */
    @Test
    void prefersTheOwnPomToAnInheritedExecution() {
        models.pom(
                PARENT,
                id("parent"),
                "<packaging>pom</packaging>",
                inExecution("<productName>inherited</productName><endpoint>https://parent.example.org</endpoint>"
                        + "<latest>true</latest><sboms><sbom><file>parent.json</file></sbom></sboms>"));
        models.pom(
                OWN,
                child("a"),
                properties("<pia.latest>false</pia.latest>"),
                configured("<productName>own</productName><endpoint>https://own.example.org</endpoint>"
                        + "<sboms><sbom><file>own.json</file></sbom></sboms>"));

        assertEquals("own", read().productName().value());
        assertEquals("https://own.example.org", read().connection().endpoint().value());
        assertEquals("false", read().latest().value());
        assertEquals("own.json", read().entries().get(0).file().orElseThrow().value());
        assertEquals(1, read().entries().size());
    }

    @Test
    void prefersThePropertyOfTheOwnPomToAnInheritedElement() {
        models.pom(
                PARENT, id("parent"), "<packaging>pom</packaging>", configured("<productName>inherited</productName>"));
        models.pom(OWN, child("a"), properties("<pia.productName>own</pia.productName>"));

        assertValue("own", Origin.OWN_POM, "POM org.example:a, line 4", read().productName());
    }

    /** The careful value of the own POM counts, the other one does not. */
    @ParameterizedTest
    @CsvSource({
        "enabled,       true,  false, false",
        "enabled,       false, true,  false",
        "enabled,       true,  yes,   yes",
        "skip,          false, true,  true",
        "skip,          true,  false, true",
        "skipSnapshots, false, true,  true",
        "skipSnapshots, true,  false, true",
        "dryRun,        false, true,  true",
        "dryRun,        true,  false, true",
        "dryRun,        false, yes,   yes"
    })
    void takesOnlyTheCarefulValueBeforeAnInheritedExecution(
            String option, String inherited, String own, String expected) {
        String element = "<" + option + ">%s</" + option + ">";
        models.pom(PARENT, id("parent"), "<packaging>pom</packaging>", inExecution(element.formatted(inherited)));
        models.pom(OWN, child("a"), configured(element.formatted(own)));

        ProjectSettings settings = read();

        OptionValue actual = switch (option) {
            case "enabled" -> settings.enabled();
            case "skip" -> settings.skip();
            case "dryRun" -> settings.dryRun();
            default -> settings.skipSnapshots();
        };
        assertEquals(expected, actual.value());
    }

    @Test
    void letsTheOwnExecutionReplaceTheInheritedOne() {
        models.pom(PARENT, id("parent"), "<packaging>pom</packaging>", inExecution("<skip>true</skip>"));
        models.pom(OWN, child("a"), inExecution("<skip>false</skip>"));

        assertFalse(read().skip().isOn());
    }

    @Test
    void noticesThatTheSettingsHideTheNameOfTheOwnPom() {
        models.pom(OWN, id("a"), properties("<pia.productName>own</pia.productName>"), configured(""));
        models.settingsProfile("work", "pia.productName", "other");

        assertGap(Gap.HIDDEN, Origin.OWN_POM, read().productName());
        assertEquals("settings.xml, profile work", read().productName().place());

        models.commandLine("pia.productName", "given");
        assertEquals("given", read().productName().value());
        assertEquals(List.of(), read().problems());
    }

    /** Otherwise, a forgotten profile of the settings would publish what the POM holds back. */
    @ParameterizedTest
    @ValueSource(strings = {"skip", "skipSnapshots", "dryRun"})
    void noticesThatTheSettingsTurnOffWhatAPomTurnsOn(String option) {
        String property = "<pia." + option + ">true</pia." + option + ">";
        models.pom(PARENT, id("parent"), "<packaging>pom</packaging>", properties(property), configured(""));
        models.pom(OWN, child("a"));
        models.settingsProfile("work", "pia." + option, "false");

        assertEquals(List.of("Option " + option + " (settings.xml, profile work)"), subjects(read()));
        assertEquals(
                "Remove the property from settings.xml, or set it to true there.",
                read().problems().get(0).correction());

        models.commandLine("pia." + option, "true");
        assertEquals(List.of(), subjects(read()));
    }

    @Test
    void acceptsASettingThatHidesNothing() {
        models.pom(OWN, id("a"), configured(""));
        models.settingsProfile("work", "pia.skip", "false").settingsProfile("work", "pia.dryRun", "true");

        assertEquals(List.of(), subjects(read()));
        assertValue("true", Origin.INHERITED, "settings.xml, profile work", read().dryRun());
    }

    @Test
    void doesNotCareAboutTheSettingsIfAnElementNamesTheProduct() {
        models.pom(
                OWN,
                id("a"),
                properties("<pia.productName>own</pia.productName>"),
                configured("<productName>shop</productName>"));
        models.settingsProfile("work", "pia.productName", "other");

        assertValue("shop", Origin.OWN_POM, "POM org.example:a, line 5", read().productName());
    }

    // The option skip

    /** FR-004: for a skipped project, the plugin looks at no other option. */
    @Test
    void looksAtNothingElseInASkippedProject() {
        models.pom(
                OWN,
                id("a"),
                configured("<skip>true</skip><dryRun>yes</dryRun><latest/><unknown/><sboms><sbom>x</sbom></sboms>"));
        models.commandLine("pia.wrong", "x");

        ProjectSettings settings = read();

        assertEquals(List.of(), settings.problems());
        assertEquals(List.of(), settings.entries());
        assertEquals("false", settings.dryRun().value());
        assertEquals(Gap.NONE, settings.latest().gap());
    }

    // The list of SBOMs

    @Test
    void readsTheListWithThePlaceOfEachEntry() {
        models.pom(
                OWN,
                id("a"),
                configured("<sboms>\n<sbom><file>${project.artifactId}.json</file></sbom><sbom>\n"
                        + "<productName>shop</productName><productVersion/><latest>false</latest></sbom></sboms>"));

        List<SbomEntry> entries = read().entries();

        assertEquals(2, entries.size());
        assertEquals("a.json", entries.get(0).file().orElseThrow().value());
        assertEquals("POM org.example:a, line 5", entries.get(0).place());
        assertEquals("POM org.example:a, line 5", entries.get(1).place());
        assertTrue(entries.get(0).column() < entries.get(1).column());
        assertEquals(Origin.OWN_POM, entries.get(1).origin());
        assertTrue(entries.get(1).file().isEmpty());
        assertEquals("shop", entries.get(1).productName().orElseThrow().value());
        assertEquals(Gap.EMPTY, entries.get(1).productVersion().orElseThrow().gap());
        assertEquals("false", entries.get(1).latest().orElseThrow().value());
    }

    @Test
    void readsAnInheritedList() {
        models.pom(
                PARENT,
                id("parent"),
                "<packaging>pom</packaging>",
                configured("<sboms><sbom><file>x.json</file></sbom></sboms>"));
        models.pom(OWN, child("a"));

        assertEquals(Origin.INHERITED, read().entries().get(0).origin());
        assertEquals(
                Origin.INHERITED, read().entries().get(0).file().orElseThrow().origin());
    }

    @Test
    void refusesAnEmptyList() {
        models.pom(OWN, id("a"), configured("<sboms/>"));

        assertEquals(List.of("Option sboms (POM org.example:a, line 4)"), subjects(read()));
    }

    // Names and texts at a wrong place

    @Test
    void refusesEveryElementThatNoGoalKnows() {
        models.pom(
                OWN,
                id("a"),
                configured(
                        "<skipp>true</skipp>\n<project>x</project>\n<detail>true</detail><sboms>\n<file>a.json</file>"
                                + "<sbom>\n<skip>true</skip><file>b.json</file></sbom></sboms>"));

        assertEquals(
                List.of(
                        "Element <skipp> (POM org.example:a, line 4)",
                        "Element <project> (POM org.example:a, line 5)",
                        "Element <file> (POM org.example:a, line 7)",
                        "Element <skip> (POM org.example:a, line 8)"),
                subjects(read()));
        assertEquals(
                List.of(
                        "Correct the name. Known are: allowHttpOnLoopback, answerTimeoutSeconds, audience,"
                                + " connectTimeoutSeconds, dryRun, enabled, endpoint, latest, productName,"
                                + " productVersion, sboms, skip, skipSnapshots, tokenSource.",
                        "Correct the name. Known are: sbom.",
                        "Correct the name. Known are: file, productName, productVersion, latest."),
                read().problems().stream().map(Problem::correction).distinct().toList());
    }

    @ParameterizedTest
    @ValueSource(strings = {"<sboms>a.json</sboms>", "<sboms><sbom>a.json</sbom></sboms>"})
    void refusesATextOutsideOfFile(String list) {
        models.pom(OWN, id("a"), configured(list));

        assertEquals(1, read().problems().size());
        assertEquals(
                "a text stands directly inside of it", read().problems().get(0).what());
        assertTrue(read().problems().get(0).correction().contains("<file>"));
    }

    @Test
    void refusesAnElementThatOccursTwiceInOneEntry() {
        models.pom(OWN, id("a"), configured("<sboms><sbom><file>a.json</file>\n<file>b.json</file></sbom></sboms>"));

        assertEquals(List.of("Element <file> (POM org.example:a, line 5)"), subjects(read()));
    }

    @Test
    void refusesUnknownPropertiesOfTheCommandLine() {
        models.pom(OWN, id("a"), configured(""));
        models.commandLine("pia.skpi", "true")
                .commandLine("pia.latest", "true")
                .commandLine("skip", "true")
                .mavenOpts("pia.enabled", "true")
                .mavenOpts("pia.endpoint", "https://pia.example.org");

        List<Problem> problems = read().problems();

        assertEquals(
                List.of(
                        "Property pia.enabled (command line)",
                        "Property pia.endpoint (command line)",
                        "Property pia.skpi (command line)"),
                subjects(read()));
        assertEquals(
                "Write <enabled> into the configuration of the plugin in a POM.",
                problems.get(0).correction());
        assertEquals(
                "Write <endpoint> into the configuration of the plugin in a POM or set the environment variable"
                        + " PIA_ENDPOINT.",
                problems.get(1).correction());
        assertEquals(
                "Correct the name. Known are: pia.allowHttpOnLoopback, pia.answerTimeoutSeconds,"
                        + " pia.connectTimeoutSeconds, pia.dryRun, pia.latest, pia.productName, pia.productVersion,"
                        + " pia.skip, pia.skipSnapshots, pia.tokenSource.",
                problems.get(2).correction());
    }

    /** Problem, data-model.md: one that many modules inherit is the same for all of them. */
    @Test
    void describesAnInheritedMistakeInTheSameWayForEachModule() {
        models.pom(PARENT, id("parent"), "<packaging>pom</packaging>", configured("<skipp/><dryRun>no</dryRun>"));
        models.pom(OWN, child("a"));
        List<Problem> first = read().problems();
        models.pom(OWN, child("b"));

        assertEquals(2, first.size());
        assertEquals(first, read().problems());
    }
}
