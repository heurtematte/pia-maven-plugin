package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 004, FR-028, FR-036 and FR-041: what the maintainers have to know about the website. */
class WebsiteDocumentationTest {
    private static final Path MAINTAINING = Path.of("docs/maintaining.md");
    private static final Path RELEASE = Path.of("docs/release.md");

    /** FC-12: also an update of the publishing action gets a security review. */
    @Test
    void aChangeOfTheWebsiteNeedsASecurityReview() throws IOException {
        String list = section(MAINTAINING, "### Security review of a change");
        String skill = Files.readString(Path.of(".claude/skills/sensitive-change/SKILL.md"));
        String description = skill.substring(0, skill.indexOf("\n---\n", 4));
        for (String part : List.of("website.yml", "website/", "dependabot.yml")) {
            assertTrue(list.contains("`" + part + "`"), part);
            assertTrue(description.contains(part), part);
        }
        assertTrue(list.contains("This is also true for the weekly pull requests of Dependabot"));
        assertTrue(section(MAINTAINING, "### Judge an update").contains("everything in the group `website`"));
    }

    /** FC-26. */
    @Test
    void theAcceptedRisksNameTheAddressThatIsNotAllowed() throws IOException {
        String risks = section(MAINTAINING, "## Accepted risks");
        for (String risk : List.of("AR-001 of the website", "AR-002 of the website", "AR-003 of the website")) {
            assertTrue(risks.contains(risk), risk);
        }
        assertTrue(risks.contains("https://www.eclipse.org/projects/handbook/#trademarks-website"));
        assertTrue(risks.contains("No agreement of the Foundation is on record"));
    }

    /** FC-27. */
    @Test
    void theMoveTurnsTheOldSiteOffBeforeTheArchiving() throws IOException {
        String move = section(RELEASE, "## Move the repository");
        int off = move.indexOf("Turn GitHub Pages off in the old repository");
        int archive = move.indexOf("archive the old one");
        int open = move.indexOf("open the old address of the site");

        assertTrue(0 < off && off < archive && archive < open, move);
        assertTrue(move.contains("The move is finished only when"), move);
        assertTrue(move.contains("| Old address of the site | Seen that it is gone, date and name |"), move);
    }

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource(delimiter = '|', textBlock = """
            maintaining.md | the source of the site is "GitHub Actions"
            maintaining.md | "Selected branches and tags" with one rule, the branch `main`
            maintaining.md | "Allow administrators to bypass configured protection rules" is off
            maintaining.md | It has no secret and no variable
            maintaining.md | "Enforce HTTPS" is on
            maintaining.md | The previous site stays online
            maintaining.md | Choose "Re-run failed jobs", within 7 days
            maintaining.md | 1. Turn GitHub Pages off in the settings.
            maintaining.md | reaches the documents of a release only with the next release
            maintaining.md | `python3 website/website.py accessibility`
            maintaining.md | listen to one page of each kind with a screen reader
            maintaining.md | [security-notices.json](../website/security-notices.json)
            maintaining.md | [exceptions.json](../website/exceptions.json)
            maintaining.md | [known-files.json](../website/known-files.json)
            release.md     | The website shows the new version by itself
            release.md     | Maven Central does not show version
            release.md     | Start a changed `website.yml` from another branch
            release.md     | In a fork, run a workflow with the name "Release"
            """)
    void thePagesContainTheTopic(String page, String text) throws IOException {
        assertTrue(words(Files.readString(Path.of("docs", page))).contains(text), text);
    }

    /** Somebody who looks for a message of the run finds it in the documentation. */
    @Test
    void everyReasonForAStopIsExplained() throws IOException {
        String workflow = Files.readString(Path.of(".github/workflows/website.yml"));
        List<String> titles = Pattern.compile("::(?:error|notice) title=([^:]+)::")
                .matcher(workflow)
                .results()
                .map(result -> result.group(1))
                .distinct()
                .toList();

        assertEquals(List.of("Nothing was published", "Result unknown", "Turn GitHub Pages off now"), titles);
        String page = words(Files.readString(MAINTAINING));
        for (String title : titles) {
            assertTrue(page.contains("\"" + title + "\""), title);
        }
    }

    @Test
    void theReportOfAWeaknessAlsoCoversTheWebsite() throws IOException {
        assertTrue(words(Files.readString(Path.of("SECURITY.md"))).contains("a weakness of the website"));
    }

    private static String section(Path page, String title) throws IOException {
        String text = Files.readString(page);
        int start = text.indexOf("\n" + title + "\n");
        assertTrue(start >= 0, title);
        String level = title.substring(0, title.indexOf(' '));
        Matcher next = Pattern.compile("\n#{1," + level.length() + "} ").matcher(text);
        return words(next.find(start + 1) ? text.substring(start, next.start()) : text.substring(start));
    }

    private static String words(String text) {
        return Stream.of(text.split("\\s+")).reduce("", (all, word) -> all + " " + word);
    }
}
