package org.eclipse.csi.pia.publish;

import static org.eclipse.csi.pia.publish.Values.entry;
import static org.eclipse.csi.pia.publish.Values.incomplete;
import static org.eclipse.csi.pia.publish.Values.own;
import static org.eclipse.csi.pia.publish.Values.value;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.eclipse.csi.pia.mock.Tokens;
import org.eclipse.csi.pia.publish.OptionValue.Gap;
import org.eclipse.csi.pia.publish.OptionValue.Origin;
import org.eclipse.csi.pia.publish.ProjectSettings.Position;
import org.eclipse.csi.pia.publish.SelectedSbom.State;
import org.eclipse.csi.pia.publish.Values.Settings;
import org.eclipse.csi.pia.samples.Sample;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Which files a project selects, with which values, and the rules before the first token (data-model.md). */
class SelectionTest {
    @TempDir
    private Path temporary;

    private Path folder;

    @BeforeEach
    void create() throws IOException {
        folder = Files.createDirectories(temporary.toRealPath().resolve("my-product"));
    }

    private Path sbom(String file, String name, String version) throws IOException {
        Path path = folder.resolve(file);
        Files.createDirectories(path.getParent());
        return Files.writeString(path, Sample.sbomText(name, version, "1.6"));
    }

    private Settings project() {
        return new Settings(folder);
    }

    private Selection select(Settings... projects) {
        List<ProjectSettings> all =
                List.of(projects).stream().map(Settings::build).toList();
        Build build = Values.build(all, folder);
        Selection selection = new Selection(build, all);
        selection.run();
        return selection;
    }

    private SelectedSbom only(Settings... projects) {
        Selection selection = select(projects);
        assertEquals(List.of(), selection.problems());
        assertEquals(1, selection.sboms().size());
        return selection.sboms().get(0);
    }

    private Problem problem(Settings... projects) {
        List<Problem> problems = select(projects).problems();
        assertEquals(1, problems.size(), problems::toString);
        return problems.get(0);
    }

    private static OptionValue file(String path) {
        return own("file", path);
    }

    private static void contains(String text, String... parts) {
        for (String part : parts) {
            assertTrue(text.contains(part), () -> "\"" + part + "\" is missing in: " + text);
        }
    }

    // Files

    @Test
    void selectsTheFileOfTheCycloneDxPluginByDefault() throws IOException {
        Path file = sbom("target/bom.json", "my-product", "1.1.0");

        SelectedSbom sbom = only(project());

        assertEquals(file, sbom.file());
        assertEquals("\"target/bom.json\"", sbom.shownFile());
        assertEquals(State.READY, sbom.state());
        assertEquals(Files.size(file), sbom.size());
        assertEquals("org.example:my-product", sbom.owner().orElseThrow().toString());
        assertTrue(sbom.latest());
    }

    /** Also for an entry that sets only a name. */
    @Test
    void usesTheDefaultFileForAnEntryWithoutAFile() throws IOException {
        Path file = sbom("target/bom.json", "my-product", "1.1.0");

        SelectedSbom sbom = only(project().entries(entry(1, own("productName", "my-product"))));

        assertEquals(file, sbom.file());
    }

    @Test
    void keepsTheOrderOfTheList() throws IOException {
        sbom("b.json", "b", "1.1.0");
        sbom("a.json", "a", "1.1.0");
        sbom("c/d.json", "d", "1.1.0");

        Selection selection = select(project()
                .entries(
                        entry(1, file("b.json"), own("productName", "b")),
                        entry(2, file("a.json"), own("productName", "a")),
                        entry(3, file("c\\d.json"), own("productName", "d"))));

        assertEquals(List.of(), selection.problems());
        assertEquals(
                List.of("\"b.json\"", "\"a.json\"", "\"c/d.json\""),
                selection.sboms().stream().map(SelectedSbom::shownFile).toList());
    }

    @Test
    void acceptsAPathThatLeadsOutOfTheFolder() throws IOException {
        Path file = sbom("../elsewhere/bom.json", "my-product", "1.1.0");

        for (String path : List.of(
                "../elsewhere/bom.json",
                "target/../../elsewhere/bom.json",
                file.toRealPath().toString())) {
            SelectedSbom sbom = only(project().entries(entry(1, file(path))));

            assertEquals("\"../elsewhere/bom.json\"", sbom.shownFile());
            assertEquals("org.example:my-product", sbom.owner().orElseThrow().toString());
        }
    }

    @Test
    void namesAMissingFileAndItsPlace() {
        Problem byDefault = problem(project());
        assertEquals("\"target/bom.json\"", byDefault.subject());
        assertEquals("default of the plugin", byDefault.place());
        assertEquals("it does not exist", byDefault.what());

        Problem selected = problem(project().entries(entry(12, file("sbom/bom.json"))));
        assertEquals("\"sbom/bom.json\"", selected.subject());
        assertEquals("POM org.example:my-product, line 12", selected.place());
        contains(selected.correction(), "<sboms>");
    }

    @Test
    void neverQuotesAWrongFile() throws IOException {
        Files.writeString(folder.resolve("bom.json"), "{\"bomFormat\": hunter2}");

        Problem problem = problem(project().entries(entry(1, file("bom.json"))));

        assertFalse(problem.toString().contains("hunter2"));
        contains(problem.what(), "line 1");
    }

    @Test
    void refusesAPathThatIsNone() {
        contains(problem(project().entries(entry(1, file("a\0b")))).what(), "\"a\\u0000b\" is no valid path");
    }

    /** The list of problems of the project contains it already. */
    @Test
    void passesOverAFileWithoutAValue() {
        Selection selection = select(project().entries(entry(1, incomplete("file", Origin.OWN_POM, Gap.UNDEFINED))));

        assertEquals(List.of(), selection.sboms());
        assertEquals(List.of(), selection.problems());
    }

    // Names, versions and the latest flag

    @Test
    void takesTheNameAndTheVersionOfTheProjectByDefault() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");

        SelectedSbom sbom = only(project());

        assertEquals("\"my-product\" \"1.1.0\"", sbom.product());
        assertEquals("artifactId of org.example:my-product", sbom.productName().place());
        assertEquals("version of org.example:my-product", sbom.productVersion().place());
    }

    @Test
    void prefersTheEntryToTheOptionAndTheCommandLineToBoth() throws IOException {
        sbom("target/bom.json", "other", "2");
        OptionValue nameInEntry = own("productName", "entry");
        OptionValue versionInEntry = own("productVersion", "3");
        Settings settings = project().with(own("productName", "option")).with(own("productVersion", "4"));

        assertEquals("\"option\" \"4\"", only(settings).product());
        assertEquals(
                "\"entry\" \"3\"",
                only(settings.entries(entry(1, nameInEntry, versionInEntry))).product());
        assertEquals(
                "\"command\" \"5\"",
                only(settings.with(value("productName", "command", Origin.COMMAND_LINE))
                                .with(value("productVersion", "5", Origin.COMMAND_LINE)))
                        .product());
    }

    @Test
    void prefersTheLatestFlagOfTheEntry() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");

        assertFalse(only(project().with(own("latest", "false"))).latest());
        assertTrue(only(project().with(own("latest", "false")).entries(entry(1, own("latest", "true"))))
                .latest());
        assertFalse(only(project().entries(entry(1, own("latest", "false")))).latest());
    }

    /** FR-016: the SBOM of another product or version, or one that does not say what it describes. */
    @Test
    void refusesAnSbomThatStatesAnotherValueThanTheProject() throws IOException {
        sbom("target/bom.json", "other", "1.1.0");
        Problem name = problem(project());
        contains(name.what(), "states the name \"other\"", "the artifactId \"my-product\"");
        contains(name.correction(), "<productName>");

        sbom("target/bom.json", "my-product", "1.0.0");
        Problem version = problem(project());
        contains(version.what(), "states the version \"1.0.0\"", "the version \"1.1.0\"");
        contains(version.correction(), "<productVersion>");

        sbom("target/bom.json", null, "1.1.0");
        Problem noName = problem(project());
        contains(noName.what(), "states no name", "\"my-product\"");
        contains(noName.correction(), "<productName>");

        sbom("target/bom.json", "my-product", null);
        Problem noVersion = problem(project());
        contains(noVersion.what(), "states no version", "\"1.1.0\"");
        contains(noVersion.correction(), "<productVersion>");
    }

    @Test
    void acceptsAnotherValueIfTheProjectHasConfiguredIt() throws IOException {
        sbom("target/bom.json", "other", null);

        assertEquals(
                "\"name\" \"9\"",
                only(project().with(own("productName", "name")).with(own("productVersion", "9")))
                        .product());
    }

    /** SEC-022c: one value of the command line cannot be right for SBOMs that state different ones. */
    @Test
    void refusesAValueOfTheCommandLineOnlyIfItMeetsSeveralSboms() throws IOException {
        sbom("a.json", "a", "1");
        sbom("b.json", "b", "2");
        OptionValue version = value("productVersion", "1", Origin.COMMAND_LINE);
        SbomEntry a = entry(1, file("a.json"), own("productName", "a"));
        SbomEntry b = entry(2, file("b.json"), own("productName", "b"));

        assertEquals("\"b\" \"1\"", only(project().with(version).entries(b)).product());
        Problem problem = problem(project().with(version).entries(a, b));
        assertEquals("\"b.json\"", problem.subject());
        contains(problem.what(), "states the version \"2\"", "command line", "\"1\"");
        contains(problem.correction(), "-Dpia.productVersion", "select only the SBOMs that state this version");
    }

    /** FR-010. It is ignored whatever it contains, and the log names each place once. */
    @Test
    void ignoresAnInheritedNameOrVersion() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("b.json", "b", "1.1.0");
        for (String option : List.of("productName", "productVersion")) {
            for (OptionValue inherited : List.of(
                    inherited(option, "Whole Product"),
                    inherited(option, Tokens.token("pia")),
                    incomplete(option, Origin.INHERITED, Gap.EMPTY),
                    incomplete(option, Origin.INHERITED, Gap.UNDEFINED))) {
                for (Settings settings :
                        List.of(project().with(inherited), project().entries(entry(1, inherited)))) {
                    Selection selection = select(settings);

                    assertEquals(List.of("\"my-product\" \"1.1.0\""), products(selection));
                    assertEquals(List.of(), settings.build().allProblems());
                    assertEquals(List.of(inherited), selection.ignored());
                }
                SbomEntry other = entry(2, file("b.json"), own("productName", "b"));
                Selection two = select(project().with(inherited).entries(entry(1), other));
                assertEquals(1, two.ignored().size(), "the same place");
            }
        }
    }

    /** The default does not come before a name that the project itself gives at another place. */
    @Test
    void looksForTheOwnNameBehindAnInheritedOne() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        OptionValue inherited = inherited("productName", "Whole Product");

        Selection selection = select(project().entries(entry(1, inherited)).with(own("productName", "shop")));
        assertEquals(List.of("\"shop\" \"1.1.0\""), products(selection));
        assertEquals(List.of(inherited), selection.ignored());

        // Nobody needs the inherited one here.
        selection =
                select(project().entries(entry(1, own("productName", "shop"))).with(inherited));
        assertEquals(List.of(), selection.ignored());
        OptionValue given = value("productName", "given", Origin.COMMAND_LINE);
        selection = select(project().entries(entry(1, inherited)).with(given));
        assertEquals(List.of("\"given\" \"1.1.0\""), products(selection));
        assertEquals(List.of(), selection.ignored());
        // This SBOM is not published at all.
        selection = select(project().with(inherited).with(own("skip", "true")));
        assertEquals(List.of(), selection.ignored());
    }

    @Test
    void doesNotTakeAnInheritedNameForAFileWithoutAProject() throws IOException {
        sbom("api/sbom/bom.json", "api", "1.1.0");

        Problem problem = problem(root().with(inherited("productName", "api"))
                .entries(entry(1, file("api/sbom/bom.json"), own("productVersion", "1.1.0"))));

        contains(problem.what(), "nothing supplies its name and its version");
    }

    @Test
    void refusesAValueOfAnUnknownPlaceUnlessTheCommandLineDecides() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        OptionValue unknown = value("productName", "my-product", Origin.UNKNOWN);

        Problem problem = problem(project().entries(entry(1, unknown)));
        contains(problem.what(), "org.example:my-product", "another notation than XML", "replaced the model");
        contains(problem.correction(), "command line", "separate POM");

        only(project().entries(entry(1, unknown)).with(value("productName", "my-product", Origin.COMMAND_LINE)));
    }

    @Test
    void refusesANameThatCannotBePrinted() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");

        Problem problem = problem(project().with(own("productName", "my\u202eproduct")));

        assertEquals("Option productName", problem.subject());
        contains(problem.what(), "cannot be printed");
    }

    @Test
    void passesOverAValueThatIsAProblemAlready() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        String token = Tokens.token("pia");
        for (OptionValue wrong : List.of(
                incomplete("productName", Origin.OWN_POM, Gap.EMPTY),
                incomplete("productVersion", Origin.OWN_POM, Gap.HIDDEN),
                own("productName", token))) {
            Settings settings = project().with(wrong);

            Selection selection = select(settings);

            assertEquals(List.of(), selection.problems());
            assertEquals(State.FOUND, selection.sboms().get(0).state());
            List<Problem> ofTheProject = settings.build().allProblems();
            assertEquals(1, ofTheProject.size());
            assertFalse(ofTheProject.toString().contains(token));
        }
    }

    // Several SBOMs

    @Test
    void refusesTheSameFileTwice() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        Files.createSymbolicLink(folder.resolve("link.json"), folder.resolve("target/bom.json"));
        for (String second : List.of("target/bom.json", "./target/../target/bom.json", "link.json")) {
            Problem problem = problem(project()
                    .entries(entry(4, file("target/bom.json")), entry(5, file(second), own("productName", "second"))));

            contains(problem.what(), "the same file", "Selected by org.example:my-product");
            contains(problem.place(), "line 4", "line 5");
        }
    }

    @Test
    void refusesTheSameNameAndVersionTwice() throws IOException {
        sbom("a.json", "my-product", "1.1.0");
        sbom("b.json", "my-product", "1.1.0");

        Problem problem = problem(project().entries(entry(4, file("a.json")), entry(5, file("b.json"))));

        assertEquals("\"a.json\" and \"b.json\"", problem.subject());
        contains(problem.place(), "line 4", "line 5");
        contains(problem.what(), "\"my-product\" \"1.1.0\"");
        contains(problem.correction(), "<productName>");
        assertEquals(
                List.of(),
                select(project()
                                .entries(
                                        entry(4, file("a.json")),
                                        entry(5, file("b.json"), own("productVersion", "1.2"))))
                        .problems());
    }

    @Test
    void doesNotCompareAProductWhoseNameIsAProblemAlready() throws IOException {
        sbom("a.json", "my-product", "1.1.0");
        sbom("b.json", "my-product", "1.1.0");
        OptionValue empty = incomplete("productName", Origin.OWN_POM, Gap.EMPTY);
        Settings settings = project().entries(entry(4, file("a.json"), empty), entry(5, file("b.json"), empty));

        assertEquals(List.of(), select(settings).problems());
        assertEquals(2, settings.build().allProblems().size());
    }

    @Test
    void collectsTheProblemsOfAllSboms() throws IOException {
        sbom("a.json", "a", "2");

        assertEquals(
                3,
                select(project()
                                .entries(
                                        entry(1, file("a.json")),
                                        entry(2, file("missing.json"), own("productName", "b"))))
                        .problems()
                        .size());
    }

    @Test
    void countsAnEntryOfSeveralExecutionsOnce() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("b.json", "b", "1.1.0");
        SbomEntry b = entry(1, file("b.json"), own("productName", "b"));

        only(project(), project());
        only(project().entries(b), project().entries(b));
        assertEquals(2, select(project(), project().entries(b)).sboms().size());
    }

    /** Two entries can stand in one line of the POM. */
    @Test
    void tellsTwoEntriesInOneLineApart() throws IOException {
        sbom("a.json", "a", "1.1.0");
        sbom("b.json", "b", "1.1.0");
        SbomEntry a = entry(1, file("a.json"), own("productName", "a"));
        SbomEntry b = entry(1, file("b.json"), own("productName", "b"));
        SbomEntry later =
                new SbomEntry(b.file(), b.productName(), Optional.empty(), Optional.empty(), b.origin(), b.place(), 40);

        assertEquals(2, select(project().entries(a, later)).sboms().size());
    }

    @Test
    void refusesDifferentValuesForOneEntry() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");

        Problem problem = problem(
                project(),
                project()
                        .with(own("latest", "false"))
                        .with(own("productName", "x"))
                        .with(own("productVersion", "2")));

        assertEquals("Project org.example:my-product", problem.subject());
        contains(problem.what(), "productName, productVersion, latest");
        assertFalse(problem.what().contains("file"));
    }

    // Patterns

    @Test
    void selectsEveryFileThatAPatternFinds() throws IOException {
        sbom("target/b.json", "b", "1.1.0");
        sbom("target/a.json", "a", "1.1.0");
        sbom("target/no/c.json", "c", "1.1.0");

        List<SelectedSbom> sboms =
                select(project().entries(entry(1, file("target/*.json")))).sboms();

        assertEquals(
                List.of("\"target/a.json\"", "\"target/b.json\""),
                sboms.stream().map(SelectedSbom::shownFile).toList());
    }

    @Test
    void namesAPatternThatFindsNothing() {
        Problem problem = problem(project().entries(entry(3, file("**/no.json"))));

        assertEquals("Option file", problem.subject());
        contains(problem.what(), "\"**/no.json\" finds no file in the folder \"" + folder + "\"");
        contains(problem.correction(), "**/target/bom.json");
    }

    /** FR-033: somebody has to know that an SBOM may be missing. */
    @Test
    void refusesAPatternThatCannotSearchEverywhere() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        Path locked = Files.createDirectories(folder.resolve("locked"));
        Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("---------"));
        assumeTrue(!Files.isReadable(locked), "somebody may read everything here");
        try {
            Problem problem = problem(project().entries(entry(3, file("**/bom.json"))));

            contains(problem.what(), "\"**/bom.json\" leads to the folder \"locked\"", "an SBOM could be missing");
        } finally {
            Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    void refusesAPatternThatLeadsOut() throws IOException {
        sbom("../other/bom.json", "my-product", "1.1.0");
        Settings settings = project().entries(entry(3, file("../*/bom.json")));

        assertEquals(List.of(), select(settings).problems());
        assertEquals(List.of(), select(settings).sboms());
        List<Problem> problems = settings.build().allProblems();
        assertEquals(1, problems.size());
        contains(problems.get(0).what(), "\"../*/bom.json\" leads out of the folder");
        assertEquals("POM org.example:my-product, line 7", problems.get(0).place());
    }

    /** FR-012: without a list, only a path can name an SBOM outside of the build folder. */
    @Test
    void givesAFileOfAPatternToTheProjectOfItsBuildFolder() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("sbom/bom.json", "my-product", "1.1.0");

        assertEquals(
                "\"my-product\" \"1.1.0\"",
                only(project().entries(entry(1, file("target/*.json")))).product());
        only(project().entries(entry(1, file("sbom/bom.json"))));

        Problem problem = problem(project().entries(entry(1, file("sbom/*.json"))));
        assertEquals("\"sbom/bom.json\"", problem.subject());
        contains(problem.what(), "build folder", "name");
        contains(problem.correction(), "<productName>", "<productVersion>", "module");
    }

    // Several projects

    private Settings root() {
        return project().position(Position.ROOT);
    }

    /** A module in a folder of the same name. */
    private Settings module(String name) {
        return new Settings(folder.resolve(name)).named(name).position(Position.MODULE);
    }

    private static OptionValue inherited(String name, String text) {
        return value(name, text, Origin.INHERITED);
    }

    private static SbomEntry inheritedEntry(OptionValue... values) {
        SbomEntry entry = entry(9, values);
        return new SbomEntry(
                entry.file(),
                entry.productName(),
                entry.productVersion(),
                entry.latest(),
                Origin.INHERITED,
                "POM org.example:parent, line 9",
                1);
    }

    private static List<String> products(Selection selection) {
        assertEquals(List.of(), selection.problems());
        return selection.sboms().stream().map(SelectedSbom::product).toList();
    }

    /** FR-024: the list of the root project, then the modules in the order of the build. */
    @Test
    void beginsWithTheRootProject() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("b/target/bom.json", "b", "1.1.0");
        sbom("a/target/bom.json", "a", "1.1.0");
        SbomEntry own = entry(1, file("target/bom.json"));

        assertEquals(
                List.of("\"my-product\" \"1.1.0\"", "\"b\" \"1.1.0\"", "\"a\" \"1.1.0\""),
                products(select(
                        module("b").entries(own),
                        root().entries(own),
                        module("a").entries(own))));
    }

    @Test
    void takesTheNameOfTheModuleToWhichAFileBelongs() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "2.0");
        SbomEntry all = entry(1, file("**/target/bom.json"));

        assertEquals(
                List.of("\"api\" \"2.0\"", "\"my-product\" \"1.1.0\""),
                products(select(root().entries(all), module("api").version("2.0"))));
    }

    /** Also if the file lies in the build folder of another project, or in none. */
    @Test
    void givesAModuleWhatItSelectsItself() throws IOException {
        sbom("target/api.json", "api", "1.1.0");
        sbom("api/sbom/bom.json", "api", "1.1.0");

        for (String path : List.of("../target/api.json", "sbom/bom.json")) {
            SelectedSbom sbom = only(root(), module("api").entries(entry(2, file(path))));
            assertEquals("\"api\" \"1.1.0\"", sbom.product());
        }
    }

    /** maven-goal.md, "sboms": the options of a module do not count for what the root project selects. */
    @Test
    void takesTheOptionsOfTheProjectThatSelects() throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        SbomEntry path = entry(1, file("api/target/bom.json"));

        SelectedSbom sbom = only(
                root().entries(path).with(own("latest", "false")),
                module("api").with(own("productName", "x")).with(own("latest", "true")));

        assertEquals("\"api\" \"1.1.0\"", sbom.product());
        assertFalse(sbom.latest());
        assertEquals(
                "\"product\" \"1.1.0\"",
                only(root().entries(path).with(own("productName", "product")), module("api"))
                        .product());
    }

    /** The build folder of a module can lie inside the one of its parent. */
    @Test
    void takesTheDeepestBuildFolder() throws IOException {
        sbom("target/api/bom.json", "api", "1.1.0");
        Settings api = module("api").buildFolder(folder.resolve("target/api"));

        assertEquals(
                List.of("\"api\" \"1.1.0\""),
                products(select(root().entries(entry(1, file("target/api/bom.json"))), api)));
    }

    @Test
    void comparesFoldersNameByName() throws IOException {
        sbom("api/target-old/bom.json", "api", "1.1.0");

        contains(
                problem(root().entries(entry(1, file("api/target-old/bom.json"))), module("api"))
                        .what(),
                "build folder");
    }

    @Test
    void givesAFileInASharedBuildFolderToNobody() throws IOException {
        Path shared = folder.resolve("target");
        sbom("target/a.json", "a", "1.1.0");
        SbomEntry path = entry(1, file("target/a.json"));
        Settings a = module("a").buildFolder(shared);
        Settings b = module("b").buildFolder(shared);

        contains(problem(root().entries(path), a, b).what(), "exactly one project");

        SbomEntry named = entry(1, file("target/a.json"), own("productName", "a"), own("productVersion", "1.1.0"));
        SelectedSbom sbom = only(root().entries(named), a, b);
        assertEquals(Optional.empty(), sbom.owner());
        assertEquals("\"a\" \"1.1.0\"", sbom.product());
    }

    /** FR-008: one configured value is not enough. */
    @Test
    void needsANameAndAVersionForAFileWithoutAProject() throws IOException {
        sbom("elsewhere/bom.json", "x", "1.1.0");
        for (OptionValue one : List.of(own("productName", "x"), own("productVersion", "1.1.0"))) {
            contains(
                    problem(root().entries(entry(1, file("elsewhere/bom.json"), one)))
                            .what(),
                    "exactly one project");
        }
    }

    @Test
    void refusesOneFileThatTheRootAndAModuleSelect() throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");

        Problem problem = problem(
                root().entries(entry(1, file("*/target/bom.json"))),
                module("api").entries(entry(2, file("target/bom.json"))));

        contains(problem.what(), "the same file", "org.example:my-product and org.example:api");
    }

    // What counts in a module (FR-013)

    @Test
    void ignoresAnInheritedEntryInAModule() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
        SbomEntry inherited = inheritedEntry(inherited("file", "target/bom.json"));

        assertEquals(
                List.of("\"my-product\" \"1.1.0\""),
                products(select(root().entries(inherited), module("api").entries(inherited))));
        assertFalse(module("api").entries(inherited).build().selectsSomething());
    }

    /** Maven puts the first entry of a module and the first one of its parent POM together. */
    @Test
    void dropsWhatAnEntryOfAModuleInherits() throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        SbomEntry mixed = entry(
                2,
                file("target/bom.json"),
                inherited("productName", "my-product"),
                inherited("productVersion", "9"),
                inherited("latest", "false"));
        for (Settings api : List.of(
                module("api").entries(mixed),
                module("api")
                        .entries(new SbomEntry(
                                mixed.file(),
                                mixed.productName(),
                                mixed.productVersion(),
                                mixed.latest(),
                                Origin.INHERITED,
                                mixed.place(),
                                1)))) {
            SelectedSbom sbom = only(root(), api);

            assertEquals("\"api\" \"1.1.0\"", sbom.product());
            assertTrue(sbom.latest());
            assertEquals(
                    List.of("productName", "productVersion"),
                    select(root(), api).ignored().stream()
                            .map(OptionValue::name)
                            .toList());
        }
        // The option itself is inherited, so that one setting is enough for a maintenance release.
        assertFalse(only(root(), module("api").entries(mixed).with(inherited("latest", "false")))
                .latest());
    }

    private static Problem onlyProblem(Settings settings) {
        List<Problem> problems = settings.build().allProblems();
        assertEquals(1, problems.size(), problems::toString);
        return problems.get(0);
    }

    @Test
    void refusesAnEntryWithoutAFileOfItsOwn() {
        SbomEntry inherited = entry(2, inherited("file", "target/bom.json"), own("productName", "x"));
        Problem inModule = onlyProblem(module("api").entries(inherited));
        contains(inModule.what(), "in the POM of this module", "inherited");
        assertEquals("POM org.example:my-product, line 2", inModule.place());

        assertEquals(
                "it names no file",
                onlyProblem(root().entries(entry(2, own("productName", "x")))).what());
        assertEquals(
                List.of(),
                project().entries(entry(2, own("productName", "x"))).build().allProblems());
        assertEquals(List.of(), select(module("api").entries(inherited)).problems(), "only one message");
    }

    @Test
    void refusesAnEntryOfAnUnknownPlaceOnlyInAModule() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        SbomEntry unknown = new SbomEntry(
                Optional.of(value("file", "target/bom.json", Origin.UNKNOWN)),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Origin.UNKNOWN,
                "a place that Maven does not name",
                0);

        assertEquals(List.of("\"my-product\" \"1.1.0\""), products(select(root().entries(unknown))));
        Problem problem = onlyProblem(module("api").entries(unknown));
        contains(problem.subject(), "org.example:api");
        contains(problem.what(), "whether the module selects it itself", "another notation than XML");
        assertEquals(List.of(), select(module("api").entries(unknown)).problems(), "only one message");
    }

    // Nothing is selected

    @Test
    void saysHowToSelectAnSbom() {
        Problem problem = problem(root(), module("api"));
        contains(problem.what(), "no project of this build selects an SBOM", "no default");
        contains(problem.correction(), "<sboms><sbom><file>", "**/target/bom.json");

        List<ProjectSettings> alone = List.of(module("api").build());
        Build build = Values.build(alone, folder);
        Selection selection = new Selection(
                new Build(
                        alone,
                        build.projects(),
                        folder,
                        Optional.of("org.example:api is a module"),
                        List.of(),
                        false,
                        build.snapshot(),
                        List.of(),
                        null),
                alone);
        selection.run();
        assertEquals(1, selection.problems().size());
        contains(selection.problems().get(0).what(), "because org.example:api is a module");
        contains(selection.problems().get(0).correction(), "start Maven in the folder of the root project");
    }

    // skip

    private Selection selectNextTo(Settings root, KnownProject... others) {
        List<ProjectSettings> taking = List.of(root.build());
        List<KnownProject> known =
                Stream.concat(Values.known(taking).stream(), Stream.of(others)).toList();
        Selection selection = new Selection(Values.build(taking, known, folder), taking);
        selection.run();
        return selection;
    }

    private KnownProject skipped(String name, boolean inThisBuild) {
        return Values.known(module(name).with(own("skip", "true")).build(), inThisBuild);
    }

    /** FR-004: nothing about the SBOM of a skipped project is a problem, not even that it is missing. */
    @Test
    void leavesOutTheSbomOfASkippedModule() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        Files.createDirectories(folder.resolve("docs/target"));
        Files.writeString(folder.resolve("docs/target/bom.json"), "no JSON");
        Settings root = root().entries(
                        entry(1, file("**/target/bom.json")),
                        entry(2, file("docs/target/missing.json")),
                        entry(3, file("docs/target/missing.json")));

        for (boolean inThisBuild : List.of(true, false)) {
            Selection selection = selectNextTo(root, skipped("docs", inThisBuild));

            assertEquals(List.of(), selection.problems());
            assertEquals(
                    List.of(State.LEFT_OUT, State.READY, State.LEFT_OUT, State.LEFT_OUT),
                    selection.sboms().stream().map(SelectedSbom::state).toList());
            SelectedSbom leftOut = selection.sboms().get(0);
            assertEquals("skip, POM org.example:my-product, line 7", leftOut.reason());
            assertFalse(leftOut.isRead());
        }
    }

    /** A file outside of every build folder counts for the project with the deepest folder around it. */
    @Test
    void looksForSkipInTheFolderOfAFileWithoutAProject() throws IOException {
        sbom("docs/sbom/bom.json", "x", "1.1.0");
        sbom("docs/inner/sbom/bom.json", "y", "1.1.0");
        Settings root = root().entries(
                        entry(1, file("docs/sbom/bom.json"), own("productName", "x"), own("productVersion", "1.1.0")),
                        entry(
                                2,
                                file("docs/inner/sbom/bom.json"),
                                own("productName", "y"),
                                own("productVersion", "1.1.0")));

        Selection selection = selectNextTo(
                root, skipped("docs", false), Values.known(module("docs/inner").build(), false));

        assertEquals(List.of(), selection.problems());
        assertEquals(
                List.of(State.LEFT_OUT, State.READY),
                selection.sboms().stream().map(SelectedSbom::state).toList());
    }

    // SNAPSHOT versions

    @Test
    void leavesOutASnapshotOnlyIfAskedTo() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0-SNAPSHOT");
        OptionValue on = own("skipSnapshots", "true");

        assertEquals(State.READY, only(project().version("1.1.0-SNAPSHOT")).state());
        SelectedSbom leftOut = only(project().version("1.1.0-SNAPSHOT").with(on));
        assertEquals(State.LEFT_OUT, leftOut.state());
        assertEquals("1.6", leftOut.checked().specVersion());
        assertEquals(
                State.READY,
                only(project().version("1.1.0-SNAPSHOT").with(on).with(own("productVersion", "1.1.0")))
                        .state());
    }

    @Test
    void checksASnapshotThatIsLeftOut() throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");

        contains(
                problem(project().version("1.1.0-SNAPSHOT").with(own("skipSnapshots", "true")))
                        .what(),
                "\"1.1.0\"",
                "\"1.1.0-SNAPSHOT\"");
    }

    /** The project that selects the SBOM or the one to which it belongs can say so. */
    @Test
    void leavesOutASnapshotForItsProjectToo() throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0-SNAPSHOT");
        SbomEntry path = entry(1, file("api/target/bom.json"));
        OptionValue on = own("skipSnapshots", "true");
        Settings api = module("api").version("1.1.0-SNAPSHOT");

        assertEquals(State.READY, only(root().entries(path), api).state());
        assertEquals(State.LEFT_OUT, only(root().entries(path).with(on), api).state());
        SelectedSbom leftOut = only(root().entries(path), api.with(on));
        assertEquals(State.LEFT_OUT, leftOut.state());
        assertEquals("skipSnapshots", leftOut.reason());
    }
}
