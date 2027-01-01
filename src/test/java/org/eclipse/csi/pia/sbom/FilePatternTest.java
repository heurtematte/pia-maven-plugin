package org.eclipse.csi.pia.sbom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.codehaus.plexus.util.DirectoryScanner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class FilePatternTest {
    @TempDir
    private Path temporary;

    private Path folder;

    @BeforeEach
    void create() throws IOException {
        folder = Files.createDirectories(temporary.toRealPath().resolve("product"));
    }

    private void files(String... names) throws IOException {
        for (String name : names) {
            Path file = folder.resolve(name);
            Files.createDirectories(file.getParent());
            Files.writeString(file, "");
        }
    }

    private String found(String pattern) {
        return found(new FilePattern(pattern).find(folder));
    }

    private String found(FilePattern.Found result) {
        return result.files().stream()
                .map(file -> folder.relativize(file).toString().replace('\\', '/'))
                .collect(Collectors.joining(" "));
    }

    @ParameterizedTest
    @CsvSource({
        "target/bom.json,false",
        "a/b c/[x]{y}.json,false",
        "*.json,true",
        "a/bom?.json,true",
        "**/bom.json,true"
    })
    void tellsAPatternFromAPath(String text, boolean isPattern) {
        assertEquals(isPattern, FilePattern.isPattern(text));
    }

    /** Story 5, scenario 14: the same pattern fits a project with and without modules. */
    @ParameterizedTest
    @CsvSource({
        "**/target/bom.json,api/target/bom.json impl/core/target/bom.json target/bom.json",
        "*/**/target/bom.json,api/target/bom.json impl/core/target/bom.json",
        "*/target/bom.json,api/target/bom.json",
        "target/bom.*,target/bom.json target/bom.xml",
        "target/bom.????,target/bom.json",
        "api/target/,api/target/bom.json",
        "**\\target\\bom.xml,target/bom.xml",
        "./target/./*.xml,target/bom.xml",
        "*/./target/bom.json,api/target/bom.json",
        "api/../target/*.xml,target/bom.xml",
        "**/no.json,",
        "missing/*.json,"
    })
    void findsFilesInTheNotationOfMaven(String pattern, String expected) throws IOException {
        files("target/bom.json", "target/bom.xml", "api/target/bom.json", "impl/core/target/bom.json", "impl/pom.xml");

        assertEquals(expected == null ? "" : expected, found(pattern));
    }

    /** Maven turns {@code ${project.build.directory}} into an absolute path. */
    @Test
    void acceptsAnAbsolutePattern() throws IOException {
        files("target/bom.json");

        assertEquals("target/bom.json", found(folder + "/target/*.json"));

        Path link = Files.createSymbolicLink(temporary.resolve("link"), folder);
        assertEquals("target/bom.json", found(link + "/target/*.json"));
    }

    /** The order does not depend on the language or on the file system. */
    @Test
    void sortsByTheCharactersOfThePath() throws IOException {
        files("b/x", "a-b/x", "a/x", "Z/x", "é/x");

        assertEquals("Z/x a-b/x a/x b/x é/x", found("*/x"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"../*.json", "*/../../x*.json", "a/../../*/bom.json", "**/../x.json", "/*.json"})
    void refusesAPatternThatLeadsOut(String pattern) throws IOException {
        files("a/bom.json", "../x.json");

        assertTrue(new FilePattern(pattern).leadsOutOf(folder));
        assertEquals("", found(pattern));
    }

    @Test
    void doesNotTakeAFolderWithASimilarNameForTheProject() throws IOException {
        files("../product-old/bom.json", "bom.json");

        assertTrue(new FilePattern(folder + "-old/*.json").leadsOutOf(folder));
        assertFalse(new FilePattern(folder + "/*.json").leadsOutOf(folder));
        assertFalse(new FilePattern("missing/*.json").leadsOutOf(folder));
    }

    @Test
    void followsNoLinkToAFolder() throws IOException {
        files("real/bom.json", "../outside/bom.json");
        Files.createSymbolicLink(folder.resolve("inside"), folder.resolve("real"));
        Files.createSymbolicLink(folder.resolve("circle"), folder);
        Files.createSymbolicLink(folder.resolve("out"), temporary.toRealPath().resolve("outside"));

        assertEquals("real/bom.json", found("**/bom.json"));
        assertEquals("", found("inside/*.json"));
        assertEquals("", found("out/*.json"));
    }

    /** One file under two names is noticed later, by its real path. */
    @Test
    void findsALinkToAFile() throws IOException {
        files("real.json");
        Files.createSymbolicLink(folder.resolve("link.json"), folder.resolve("real.json"));
        Files.createSymbolicLink(folder.resolve("broken.json"), folder.resolve("missing.json"));

        assertEquals("link.json real.json", found("*.json"));
    }

    /** A branch with the name {@code target/bom.json} leaves such a file. */
    @Test
    void leavesOutVersionControlAndBackupFiles() throws IOException {
        files(
                ".git/refs/heads/target/bom.json",
                "a/.svn/target/bom.json",
                "target/bom.json~",
                "target/#bom.json#",
                "target/.#bom.json",
                "target/%bom.json%",
                "target/ChangeSet",
                "target/._bom.json",
                "target/bom.json");

        assertEquals("target/bom.json", found("**/target/*bom.json*"));
        assertEquals("", found(".git/refs/**/bom.json"));
        assertEquals("", found("target/Change*"));
    }

    /** An SBOM could be missing without a word. */
    @Test
    void namesAFolderThatItCannotRead() throws IOException {
        files("a/target/bom.json", "b/target/bom.json", "b/locked/bom.json", "c/locked/bom.json");
        for (String name : List.of("b/locked", "c/locked")) {
            Files.setPosixFilePermissions(folder.resolve(name), PosixFilePermissions.fromString("---------"));
        }
        assumeTrue(!Files.isReadable(folder.resolve("b/locked")), "somebody may read everything here");
        try {
            FilePattern.Found result = new FilePattern("**/bom.json").find(folder);
            assertEquals("a/target/bom.json b/target/bom.json", found(result));
            assertEquals(List.of(folder.resolve("b/locked"), folder.resolve("c/locked")), result.unreadable());

            // The pattern does not need these folders.
            assertEquals(
                    List.of(), new FilePattern("*/target/bom.json").find(folder).unreadable());
            assertEquals(
                    List.of(folder.resolve("b/locked")),
                    new FilePattern("b/locked/*.json").find(folder).unreadable());
        } finally {
            for (String name : List.of("b/locked", "c/locked")) {
                Files.setPosixFilePermissions(folder.resolve(name), PosixFilePermissions.fromString("rwx------"));
            }
        }
    }

    @Test
    void findsNothingForATextThatIsNoPath() {
        assertEquals("", found("a\0/*.json"));
        assertFalse(new FilePattern("a\0/*.json").leadsOutOf(folder));
    }

    /** The scanner that Maven's own plugins use, as it comes with Maven. */
    private String byMaven(String pattern) {
        DirectoryScanner scanner = new DirectoryScanner();
        scanner.setBasedir(folder.toFile());
        scanner.setIncludes(new String[] {pattern});
        scanner.addDefaultExcludes();
        scanner.setFollowSymlinks(false);
        scanner.scan();
        return String.join(" ", new TreeSet<>(List.of(scanner.getIncludedFiles())));
    }

    private static String random(Random random, List<String> parts, int longest) {
        return Stream.generate(() -> parts.get(random.nextInt(parts.size())))
                .limit(1L + random.nextInt(longest))
                .collect(Collectors.joining());
    }

    @Test
    void findsTheSameFilesAsMaven() throws IOException {
        Random random = new Random(7);
        List<String> letters = List.of("a", "b", ".");
        List<String> wildcards = List.of("a", "b", ".", "*", "?");
        int hits = 0;
        for (int tree = 0; tree < 20; tree++) {
            for (int file = 0; file < 25; file++) {
                String path = Stream.generate(() -> random(random, letters, 3) + "c")
                        .limit(1L + random.nextInt(4))
                        .collect(Collectors.joining("/"));
                if (Files.exists(folder.resolve(path))
                        || Stream.iterate(folder.resolve(path).getParent(), Path::getParent)
                                .limit(4)
                                .anyMatch(Files::isRegularFile)) {
                    continue;
                }
                files(path);
            }
            for (int number = 0; number < 200; number++) {
                String pattern = Stream.generate(
                                () -> random.nextInt(3) == 0 ? "**" : random(random, wildcards, 3) + "c")
                        .limit(1L + random.nextInt(4))
                        .collect(Collectors.joining("/"));
                // For Maven, "a/**" also stands for a file "a". Here, a name in front of a wildcard is a folder.
                boolean behindAFile = Files.isRegularFile(folder.resolve(pattern.replaceFirst("(/\\*\\*)+$", "")));
                if (FilePattern.isPattern(pattern) && !behindAFile) {
                    String expected = byMaven(pattern);
                    assertEquals(expected, found(pattern), pattern);
                    hits += expected.isEmpty() ? 0 : 1;
                }
            }
        }
        assertTrue(hits > 500, "only " + hits + " patterns have found a file");
    }
}
