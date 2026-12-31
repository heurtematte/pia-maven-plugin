package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * FC-42: the address of a staging repository can serve the files of several attempts. The examples for a staged release
 * therefore name only the repository in which the release has become public.
 */
class StagedReleaseTest {
    private static final Pattern ADDRESS = Pattern.compile("\\b[a-z][a-z0-9+.-]*://[^\\s\"'<>]+");

    /** The first one names the format of the settings file. */
    private static final List<String> ALLOWED =
            List.of("http://maven.apache.org/SETTINGS/1.0.0", "https://repo.maven.apache.org/maven2");

    @Test
    void theExamplesNameOnlyMavenCentral() {
        assertEquals(ALLOWED, addresses(Examples.example("staged-settings.xml")));
        // The commands name no address at all, so the settings decide.
        assertEquals(List.of(), addresses(Examples.example("staged-release.yml")));
        assertEquals(List.of(), foreign(Examples.example("staged-settings.xml")));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://central.sonatype.com/api/v1/publisher/deployments/download/",
                "https://staging.example.org/content/repositories/example-1001",
                "http://repo.maven.apache.org/maven2"
            })
    void refusesAnotherAddress(String address) {
        String settings = Examples.example("staged-settings.xml").replace(ALLOWED.get(1), address);
        String workflow =
                Examples.example("staged-release.yml").replace(":copy ", ":copy -DremoteRepositories=" + address + " ");

        assertEquals(List.of(address), foreign(settings));
        assertEquals(List.of(address), foreign(workflow));
    }

    @Test
    void thePageNamesTheReason() {
        String page = Examples.page("publishing.md").replaceAll("\\s+", " ");

        assertTrue(page.contains("**It never names the address of a staging repository**, because one address can serve"
                + " the files of several attempts."));
    }

    private static List<String> foreign(String text) {
        return addresses(text).stream()
                .filter(address -> !ALLOWED.contains(address))
                .toList();
    }

    private static List<String> addresses(String text) {
        return ADDRESS.matcher(text).results().map(MatchResult::group).toList();
    }
}
