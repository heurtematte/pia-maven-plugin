package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** 004, FR-024: neither the site nor its tool can reach the files of a release. */
class WebsiteIsNotReleasedTest {
    private static final Pattern FOLDER = Pattern.compile("(?i)\\bwebsite\\b");

    @Test
    void nothingOfAReleaseNamesTheFolderOfTheWebsite() throws IOException {
        List<Path> files = new ArrayList<>(List.of(Path.of("pom.xml"), Path.of(".github/workflows/release.yml")));
        try (Stream<Path> all = Files.walk(Path.of(".github/release"))) {
            all.filter(Files::isRegularFile).forEach(files::add);
        }
        assertTrue(files.size() > 10);

        List<String> found = new ArrayList<>();
        for (Path file : files) {
            if (FOLDER.matcher(Files.readString(file)).find()) {
                found.add(file.toString());
            }
        }
        assertEquals(List.of(), found);
    }

    /** Maven packs only what is below {@code src/main}. */
    @Test
    void noSourceFolderContainsTheWebsite() throws IOException {
        assertTrue(Files.isDirectory(Path.of("website")));
        try (Stream<Path> sources = Files.walk(Path.of("src/main"))) {
            assertEquals(
                    List.of(),
                    sources.filter(file -> FOLDER.matcher(file.toString()).find())
                            .toList());
        }
        String pom = Files.readString(Path.of("pom.xml")).replaceAll("\\s+", "");
        String license =
                "<resource><directory>${project.basedir}</directory><targetPath>META-INF</targetPath><includes>"
                        + "<include>LICENSE</include></includes></resource>";
        assertTrue(pom.contains(license));
        for (String element : List.of("<resource>", "<sourceDirectory>", "<directory>", "<testResource>")) {
            assertTrue(
                    !pom.replace(license, "").contains(element),
                    element + " can add another folder to the files of a release");
        }
    }
}
