package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.eclipse.csi.pia.project.Examples.Platform;
import org.eclipse.csi.pia.service.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Some mistakes only the documentation can prevent. This test looks for the text about each of them on the page where a
 * reader needs it (publication-job.md, "What the documentation says next to the examples").
 */
class DocumentedTextsTest {
    private static final Path DOCS = Path.of("docs");

    @ParameterizedTest(name = "{0} in {1}")
    @DisplayName("The page contains the text")
    @CsvSource(delimiter = '|', textBlock = """
            FC-38      | docs/publishing.md       | Publishing again cannot correct a wrong latest mark
            FC-36      | docs/publishing.md       | Publish only the file of the release again
            FC-36      | docs/publishing.md       | Another file under the same name and version may replace the SBOM of the release
            FR-033     | docs/publishing.md       | Compare its SHA-256 with the one in the log of the first publication
            FC-32      | docs/publishing.md       | PIA accepts both, and the second SBOM replaces the first one
            AR-001     | docs/publishing.md       | Each product name has to be unique among all repositories that publish for your project in PIA
            AR-001     | docs/publishing.md       | Choose another name in one of the repositories, and have it registered in PIA
            FR-033     | docs/publishing.md       | Compare each product name with the products that are registered for your project in PIA
            FR-018     | docs/publishing.md       | whether the CI job gets a token at all
            FR-033     | docs/publishing.md       | The plugin supports CycloneDX JSON in the versions 1.4, 1.5, 1.6 and 1.7
            FR-033     | docs/multi-module.md     | A pattern cannot tell that an SBOM is missing
            FR-014     | docs/multi-module.md     | A module that is started in its own folder then counts as a root project
            FR-033     | docs/publishing.md       | The result `unknown` means that PIA may have stored the SBOM, and may not
            FR-033     | docs/troubleshooting.md  | `push`, `workflow_dispatch`, `release` and `schedule`
            FR-033     | docs/troubleshooting.md  | `push`, `web`, `schedule` and `api`
            FR-033     | docs/troubleshooting.md  | The plugin does not check this itself
            FR-033     | docs/troubleshooting.md  | Use `-X` only in a publication job of its own
            SEC-018a   | docs/troubleshooting.md  | If others can read this output, delete it or limit the access to it
            SEC-018a   | docs/troubleshooting.md  | Tell the administrators of PIA
            001-FC-14  | docs/troubleshooting.md  | Do not start the job again before the address is right
            R16        | docs/options.md          | The password then travels to the proxy in readable form
            R16        | docs/options.md          | the proxy stands in the settings file of this job
            001-FC-10  | docs/end-to-end-test.md  | Every test server needs one.
            001-FC-10  | docs/end-to-end-test.md  | it could use the token that it receives to publish there in the name of your project
            001-FC-10  | docs/security.md         | Every test server needs an audience of its own
            001-FC-15  | docs/jenkins.md          | everyone who can change or replay a job can publish for your project, also from a branch that nobody has reviewed
            001-FC-16  | docs/jenkins.md          | Let it discover no pull requests from the same repository
            001-FC-16  | docs/jenkins.md          | If it discovers pull requests from forks, choose to trust nobody
            001-FC-17  | docs/jenkins.md          | Do not create it in a folder: PIA refuses the token of such a credential, because it has another issuer
            001 FR-018 | docs/jenkins.md          | By default, Jenkins lists a new tag but does not build it
            001 FR-018 | docs/jenkins.md          | A strategy for the tags alone is not enough
            001 FR-018 | docs/jenkins.md          | Jenkins knows only their names, not whether they are protected
            FC-25      | docs/jenkins.md          | -Dhudson.FilePath.ALLOW_UNTAR_SYMLINK_RESOLUTION=false
            FC-25      | docs/jenkins.md          | it has to show `hudson.FilePath.ALLOW_UNTAR_SYMLINK_RESOLUTION` with the value `false`
            001 FR-019 | docs/security.md         | A merge to the protected main branch is enough to publish. PIA checks neither the branch nor the workflow, so everyone with write access to the repository can publish
            001 FR-019 | docs/security.md         | Publishing from the main build is possible, but exposes the token to all the code that the build runs
            001 FR-019 | docs/security.md         | Such a job protects the token, not the content of the SBOM
            001 FR-019 | docs/security.md         | PIA accepts a token any number of times until it expires
            001 FR-019 | docs/security.md         | Any code in a job that can obtain a token can publish for the project
            001 FR-019 | docs/security.md         | from somebody who can read the memory of the build
            001 FR-019 | docs/security.md         | -XX:+HeapDumpOnOutOfMemoryError
            001 FR-019 | docs/security.md         | Do not use `-X` in a complete build that has a token
            001        | docs/security.md         | Use a token for PIA alone
            SEC-001a   | docs/security.md         | Maven downloads everything from Maven Central
            SEC-001a   | docs/security.md         | The mirror must contain only files of Maven Central
            SEC-001c   | docs/security.md         | Let the job print this file directly before it calls Maven
            SEC-001c   | docs/security.md         | Maven gives no warning if the file is missing, and would then ask the repository for everything
            SEC-001c   | docs/security.md         | Test it once.
            SEC-001c   | docs/security.md         | **The job has to fail**
            SEC-001c   | docs/security.md         | The profile has to stand in `<activeProfiles>`
            SEC-007a   | docs/security.md         | Maven asks Maven Central first, and GitHub Packages only for this plugin
            SEC-007b   | docs/security.md         | An administrator can delete a version there, and other files can then come under the same number
            SEC-007b   | docs/security.md         | Write a new list for each version of the plugin, before this version runs for the first time
            SEC-007b   | docs/security.md         | **Maven has to stop, and its message has to name the 40 zeros.**
            SEC-007b   | docs/security.md         | **If Maven stops, do not go on.**
            SEC-007b   | docs/security.md         | Test the job once after the first setup: delete the list in a branch
            FR-033     | docs/security.md         | Maven Central is the recommended source
            FR-033     | docs/security.md         | GitHub Packages asks for a login even for a public package
            FR-033     | docs/security.md         | The signature does not cover the libraries that the plugin needs
            FR-033     | docs/security.md         | The signature is good only if a line begins with `[GNUPG:] GOODSIG`
            FR-033     | docs/security.md         | Only the newest one shows that a key was revoked
            FR-033     | docs/security.md         | compare the fingerprint that the first command prints with the one on this page
            FR-033     | docs/publishing.md       | **The normal publication job must not run for the release.**
            FR-033     | docs/publishing.md       | this SBOM would stay in PIA as the latest version
            FR-033     | docs/publishing.md       | Remove the tags from its trigger
            FR-033     | docs/publishing.md       | It must not run for a commit with the version of the release either
            FC-41      | docs/publishing.md       | **It copies into a new folder.**
            FC-44      | docs/publishing.md       | **It calls Maven once for each module.**
            SEC-001d   | docs/publishing.md       | **It does not call Maven in the checkout.**
            SEC-001d   | docs/publishing.md       | Do not use the settings from [examples/company/](examples/company/) here
            001 FR-019 | docs/parent-pom.md       | **This publishes from the main build, which exposes the token to all the code that the build runs**
            001 FR-019 | docs/parent-pom.md       | This is the recommended way
            FC-29      | docs/parent-pom.md       | so `PUBLISH_SBOM=false` would publish too
            FR-010     | docs/parent-pom.md       | **A product name or a product version in a parent POM applies to nobody.**
            FR-033     | docs/parent-pom.md       | fits a project with and without modules
            SEC-020    | docs/security.md         | The version of the plugin in the command wins over the one in a POM
            SEC-020    | docs/security.md         | Somebody has to raise it, above all after a security fix
            SEC-022    | docs/security.md         | Do not call Maven with `-q`
            SEC-020    | docs/gitlab-ci.md        | Name such a file by its full commit SHA, and a remote file with `integrity`
            SEC-020    | docs/gitlab-ci.md        | A schedule or an access token with the scope `api` can start a pipeline on a protected branch
            SEC-020    | docs/gitlab-ci.md        | Give an access token the smallest scope and the shortest life
            SEC-020    | docs/gitlab-ci.md        | 'Minimum role to use pipeline variables | `no_one_allowed`'
            FR-033     | docs/other-platforms.md  | The installation of PIA decides which platforms, instances and projects it accepts
            """)
    void thePageContainsTheText(String reason, String page, String text) throws IOException {
        String words = Files.readString(Path.of(page)).replaceAll("\\s+", " ");

        assertTrue(words.contains(text), reason + ": this text is missing in " + page + ": " + text);
    }

    /** FR-025: the page explains every category, and in the words that the reader finds in the log. */
    @ParameterizedTest
    @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "SUCCESS")
    void explainsEveryCategory(Outcome.Category category) throws IOException {
        assertTrue(quotedTexts().contains(category.toString()), category.toString());
    }

    /** A reader searches for the text of a message. A text that the plugin does not print would mislead. */
    @Test
    void quotesOnlyTextsOfThePlugin() throws IOException {
        StringBuilder code = new StringBuilder();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file :
                    files.filter(each -> each.toString().endsWith(".java")).toList()) {
                code.append(Files.readString(file).replaceAll("\"\\s*\\+\\s*\"", ""));
            }
        }

        assertEquals(
                List.of(),
                quotedTexts().stream().filter(text -> code.indexOf(text) < 0).toList());
    }

    /** The texts in quotes in the first column of the tables. */
    private static List<String> quotedTexts() throws IOException {
        List<String> texts = Files.readString(DOCS.resolve("troubleshooting.md"))
                .lines()
                .filter(line -> line.startsWith("| \""))
                .flatMap(line -> Pattern.compile("\"([^\"]+)\"")
                        .matcher(line.split(" \\| ")[0])
                        .results()
                        .map(text -> text.group(1)))
                .toList();
        assertTrue(texts.size() > 20, "too few texts: " + texts);
        return texts;
    }

    /** 001-FC-06, 001-FC-07, 001-FC-10, SEC-020a, SEC-021a and SEC-021b. */
    @ParameterizedTest
    @EnumSource
    void thePageOfEachPlatformContainsTheText(Platform platform) {
        String page = platform.page().replaceAll("\\s+", " ");

        for (String text : List.of(
                "Maven extensions of your project and of its parent POMs, "
                        + "- libraries that your POM or a parent POM adds to this plugin. This code can take the token.",
                "(examples/publish/pom.xml) avoids this",
                "tag, because the version of the product comes from the name of the tag",
                "Do not call it in the folder above with `--file=publish/pom.xml` instead",
                "The next run then corrects an older SBOM",
                "A merge to the protected main branch is enough to publish.",
                "[examples/publish/.mvn/publish-settings.xml](examples/publish/.mvn/publish-settings.xml) into the "
                        + "`.mvn` folder of your project",
                "(security.md)")) {
            assertTrue(page.contains(text), text);
        }
    }

    /** publication-job.md, "The files": a second copy of an example would soon differ from the first one. */
    @ParameterizedTest
    @EnumSource
    void thePageLinksToItsExampleAndDoesNotRepeatIt(Platform platform) {
        String page = platform.page();
        String file = platform.file();

        assertTrue(page.contains("(examples/" + file + ")"), file);
        assertEquals(List.of(), repeated(platform.example(), page));
    }

    @Test
    void noticesARepeatedPart() {
        String example = Platform.GITHUB_ACTIONS.example();
        String part = example.substring(example.indexOf("jobs:"));

        assertEquals(1, repeated(example, "Text\n\n```yaml\n" + part + "```\n").size());
    }

    /** The blocks of the page in which more than five lines in a row stand in the example too. */
    private static List<String> repeated(String example, String page) {
        List<String> lines = example.lines().map(String::strip).toList();
        return Pattern.compile("^```\\w+\\n(.*?)^```$", Pattern.MULTILINE | Pattern.DOTALL)
                .matcher(page)
                .results()
                .map(block -> block.group(1))
                .filter(block -> {
                    List<String> own = block.lines().map(String::strip).toList();
                    return Stream.iterate(0, i -> i + 6 <= own.size(), i -> i + 1)
                            .anyMatch(i -> Collections.indexOfSubList(lines, own.subList(i, i + 6)) >= 0);
                })
                .toList();
    }
}
