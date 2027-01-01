package org.eclipse.csi.pia.project;

import static org.eclipse.csi.pia.project.Yaml.value;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * FR-040: any authorized maintainer can release with {@code docs/release.md}. This test looks for every topic of
 * ci-and-release.md, "docs/release.md".
 */
class ReleaseDocumentationTest {
    private static final Path PAGE = Path.of("docs/release.md");

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource(delimiter = '|', textBlock = """
            the settings       | "Required reviewers": the maintainers, at least two people
            the settings       | "Prevent self-review": on
            the settings       | "Allow administrators to bypass configured protection rules": off
            the settings       | "Selected branches and tags" with one rule, the branch `main`
            the settings       | no change and no deletion, with an empty bypass list
            the settings       | creation only by maintainers
            the settings       | "Enable release immutability" is on
            the namespace      | The maintainers ask the Eclipse Foundation, which owns it, for access
            the key            | Who keeps the main key
            the key            | Export only the subkey
            the key            | Write the public key into the file `KEYS`
            the key            | Renew `KEYS` in a pull request, send the key to the key server again, and export the subkey again for `GPG_PRIVATE_KEY`
            the key            | A key that is only replaced is not revoked
            the key            | **Delete the exported copy at once**
            the key            | it can only check a signature of the main key
            a stolen key       | GnuPG has also written a revocation certificate
            a stolen key       | **Put the revoked key into `KEYS` on the main branch at once**
            a stolen key       | A version that was signed with this key can no longer be completed
            a stolen key       | Tell the users in an advisory
            a stolen token     | Revoke the token on the page
            the account        | The account has a second factor
            the account        | It has access only to the namespace of the plugin, if this is possible
            the account        | Its token has an end date
            the account        | Sign in to the account at Maven Central
            before a release   | with the current PIA
            before a release   | (maintaining.md#accepted-risks), as with every pull request
            before a release   | the newest version of each supported line of Maven
            before a release   | raise the container image, the versions of the Maven plugins and the version of this plugin
            before a release   | Nobody can use a number again
            before a release   | For a new major version, write there what a project has to change
            the first release  | set `HISTORY_BEGINS`
            the first release  | it is the last commit from the old repository
            a release          | After the approval, nobody pushes to this pull request again
            a release          | Another maintainer reads the summary of the run and authorizes it
            a release          | sets the next version in [pom.xml](../pom.xml), with the ending `-SNAPSHOT`
            a stopped run      | **Take no new number.**
            a moved tag        | lets the tag point to the released commit, and switches the rule on again
            a foreign version  | If Maven Central shows a version that no maintainer has released
            to build it again  | another main version of Java gives other files
            to build it again  | (`umask 002` or `022`)
            to build it again  | the signatures always differ
            a move             | Push all tags to the new repository, and never use an old number again
            a move             | takes the role `write` out of `MAINTAINER_ROLES`
            a move             | Enter the secrets only when all of them have the expected result
            SEC-013a           | **delete the environment `release` of the old repository**
            SEC-013a           | Then archive the old one
            SEC-013a           | After a move: look at the environments of the old repository
            the checks         | No check sends the SBOM of a sample project to a PIA in production
            """, maxCharsPerColumn = 500, ignoreLeadingAndTrailingWhitespace = true)
    void thePageContainsTheTopic(String topic, String text) throws IOException {
        assertTrue(words(PAGE).contains(text), topic + ": this text is missing: " + text);
    }

    /** The last table of the contract, row by row. */
    @ParameterizedTest
    @CsvSource({
        "FC-06",
        "FC-27",
        "FC-49",
        "FC-25",
        "SEC-004a",
        "SEC-007",
        "SEC-008",
        "SEC-013a",
        "SC-001",
        "SC-004",
        "SC-005",
        "SC-006",
        "SC-010",
        "FR-034",
        "FR-035"
    })
    void theChecksByHandContainTheCase(String id) throws IOException {
        String page = Files.readString(PAGE);
        String checks = page.substring(page.indexOf("## Checks by hand"));

        assertTrue(
                checks.lines().anyMatch(line -> line.matches("\\| .*\\| [^|]*\\b" + id + "\\b[^|]* \\|[^|]*\\|")), id);
    }

    /** A maintainer searches for the text of a message. */
    @Test
    void quotesOnlyMessagesOfTheRelease() throws IOException {
        StringBuilder code = new StringBuilder(words(Path.of(".github/workflows/release.yml")));
        try (Stream<Path> scripts = Files.list(Path.of(".github/release"))) {
            for (Path script :
                    scripts.filter(file -> file.toString().endsWith(".sh")).toList()) {
                code.append(Files.readString(script).replaceAll("\" \\\\\\n +\"", " "));
            }
        }
        List<String> quoted = Files.readString(PAGE)
                .lines()
                .filter(line -> line.startsWith("| \""))
                .flatMap(line -> Pattern.compile("\"([^\"]+)\"")
                        .matcher(line.split(" \\| ")[0])
                        .results()
                        .map(text -> text.group(1)))
                .toList();

        assertTrue(quoted.size() > 20, "too few texts: " + quoted);
        assertEquals(
                List.of(),
                quoted.stream().filter(text -> code.indexOf(text) < 0).toList());
    }

    /** FR-038: another version could give other files. */
    @Test
    void namesTheJavaAndTheMavenOfTheRelease() throws IOException {
        Object workflow = Yaml.parse(Files.readString(Path.of(".github/workflows/release.yml")));
        String maven = value(Yaml.map(workflow, "env"), "MAVEN_VERSION").toString();

        assertTrue(words(PAGE).contains("`Java 21, Maven " + maven + "`"));
    }

    private static String words(Path file) throws IOException {
        return Files.readString(file).replaceAll("\\s+", " ");
    }
}
