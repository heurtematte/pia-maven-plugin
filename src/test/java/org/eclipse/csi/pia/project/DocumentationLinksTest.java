package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** A reader finds every page, every example and every topic of FR-033, and no link leads nowhere. */
class DocumentationLinksTest {
    private static final Path README = Path.of("README.md");
    private static final Path DOCS = Path.of("docs");

    /**
     * A link to a file or a heading of this repository. {@code ../../security/} and the issues are pages of GitHub, not
     * files. The issues are one level higher for a page in {@code docs/}.
     */
    private static final Pattern LINK = Pattern.compile(
            "]\\((?!https?:|\\.\\./\\.\\./security/|(?:\\.\\./){2,3}issues\\))([^)#\\s]*)(#[^)\\s]*)?\\)");

    /** One link: the page that contains it, the file and the heading to which it leads. */
    private record Link(Path page, Path file, String heading) {}

    @Test
    void everyLinkLeadsToSomething() throws IOException {
        List<Path> pages = pages();

        assertTrue(pages.contains(Path.of("SECURITY.md")) && pages.contains(DOCS.resolve("architecture.md")));
        assertEquals(List.of(), broken(pages));
    }

    @Test
    void noticesABrokenLink(@TempDir Path folder) throws IOException {
        Path page = folder.resolve("page.md");
        Files.writeString(page, """
                # A page
                [right](#a-page), [right](page.md#a-page), [elsewhere](https://pia.example.org/x)
                [the issues](../../issues), [no page of GitHub](../../issue)
                [no file](other.md), [no heading](page.md#b-page), [only a comment](#a-comment)
                ```sh
                # A comment
                ```
                """);

        assertEquals(
                List.of("issue", "other.md", "page.md#b-page", "page.md#a-comment"),
                broken(List.of(page)).stream()
                        .map(link -> link.substring(link.lastIndexOf('/') + 1))
                        .toList());
    }

    @Test
    void theReadmeLinksEveryPage() throws IOException {
        List<Path> linked = links(README).stream().map(Link::file).toList();

        assertEquals(
                List.of(),
                files(DOCS)
                        .filter(file -> file.toString().endsWith(".md") && !linked.contains(file))
                        .toList());
    }

    @Test
    void aPageLinksEveryExample() throws IOException {
        List<Path> linked = pages().stream()
                .flatMap(page -> links(page).stream())
                .map(Link::file)
                .toList();

        assertEquals(
                List.of(), files(DOCS).filter(file -> !linked.contains(file)).toList());
    }

    /** The comments of the examples and the messages of the release name pages too. */
    @Test
    void theFilesNameOnlyPagesThatExist() throws IOException {
        Pattern page = Pattern.compile("\\bdocs/[\\w/-]+\\.md\\b");
        List<String> missing = Stream.of(DOCS, Path.of("src/main"), Path.of(".github"), Path.of("pom.xml"))
                .flatMap(DocumentationLinksTest::files)
                .filter(file -> !file.startsWith(".github/release/tests"))
                .flatMap(file -> page.matcher(text(file)).results().map(name -> file + ": " + name.group()))
                .filter(name -> !Files.exists(Path.of(name.substring(name.indexOf(": ") + 2))))
                .toList();

        assertEquals(List.of(), missing);
    }

    /** FR-033, point by point. {@link DocumentedTextsTest} looks for single sentences. */
    @ParameterizedTest(name = "{0}: {1}#{2}")
    @CsvSource(delimiter = '|', textBlock = """
            how to install the plugin                 | README.md                | a-first-publication
            every option and environment variable     | docs/options.md          | overview
            the diagrams                              | docs/architecture.md     | system-context
            a version from GitHub Packages            | docs/security.md         | a-version-of-the-plugin-from-github-packages
            the signature of the plugin               | docs/security.md         | the-signature-of-the-plugin
            a parent POM                              | docs/parent-pom.md       | two-ways-for-the-projects
            the SBOMs of a project with modules       | docs/multi-module.md     | which-sbom-to-publish
            a maintenance release                     | docs/publishing.md       | maintenance-releases
            the publication as the last step          | docs/publishing.md       | if-something-fails-after-the-publication
            a job that does not reach `deploy`        | docs/publishing.md       | part-of-a-build
            SNAPSHOT versions                         | docs/options.md          | skipsnapshots
            a staged release                          | docs/publishing.md       | staged-releases
            the versions of CycloneDX                 | docs/publishing.md       | choose-the-files
            where to set the environment variables    | docs/security.md         | where-to-set-the-environment-variables
            GitHub Actions                            | docs/github-actions.md   | set-it-up
            GitLab CI                                 | docs/gitlab-ci.md        | set-it-up
            Jenkins                                   | docs/jenkins.md          | set-it-up
            a platform that the plugin does not know  | docs/other-platforms.md  | a-platform-that-the-plugin-does-not-know
            supported and accepted platforms          | docs/other-platforms.md  | platforms-that-the-plugin-supports-and-those-that-pia-accepts
            who registers the project                 | README.md                | before-the-first-publication
            each name only once                       | docs/publishing.md       | each-name-only-once-in-your-project
            what an accepted SBOM is not              | docs/security.md         | what-accepted-does-not-mean
            to publish the same file again            | docs/publishing.md       | publish-again
            the messages                              | docs/troubleshooting.md  | find-the-reason
            the events that PIA refuses               | docs/troubleshooting.md  | ci-events-that-pia-refuses
            debug logs                                | docs/troubleshooting.md  | safe-debug-logs
            where to ask a question                   | docs/troubleshooting.md  | ask-a-question
            """)
    void theTopicHasItsPlace(String topic, Path page, String heading) {
        assertTrue(headings(page).contains("#" + heading), topic);
    }

    private static List<String> broken(List<Path> pages) {
        return pages.stream()
                .flatMap(page -> links(page).stream())
                .filter(link -> !Files.exists(link.file())
                        || !link.heading().isEmpty() && !headings(link.file()).contains(link.heading()))
                .map(link -> link.page() + ": " + link.file() + link.heading())
                .toList();
    }

    private static List<Link> links(Path page) {
        return LINK.matcher(text(page))
                .results()
                .map(link -> new Link(
                        page,
                        link.group(1).isEmpty()
                                ? page
                                : page.resolveSibling(link.group(1)).normalize(),
                        link.group(2) == null ? "" : link.group(2)))
                .toList();
    }

    /** The pages for readers: those in the root folder and in {@code docs/}. */
    private static List<Path> pages() throws IOException {
        try (Stream<Path> root = Files.list(Path.of(""))) {
            return Stream.concat(root.filter(Files::isRegularFile), files(DOCS))
                    .filter(file -> file.toString().endsWith(".md"))
                    .toList();
        }
    }

    /** The headings of a page as GitHub names them in a link. A comment in an example is none. */
    private static List<String> headings(Path page) {
        return text(page)
                .replaceAll("(?ms)^ *```.*?^ *```$", "")
                .lines()
                .filter(line -> line.startsWith("#"))
                .map(line -> "#"
                        + line.replaceFirst("^#+ ", "")
                                .toLowerCase(Locale.ROOT)
                                .replaceAll("[^\\p{L}\\p{N}_ -]", "")
                                .replace(' ', '-'))
                .toList();
    }

    private static Stream<Path> files(Path folder) {
        try (Stream<Path> all = Files.walk(folder)) {
            return all.filter(Files::isRegularFile).sorted().toList().stream();
        } catch (IOException e) {
            throw new AssertionError(folder.toString(), e);
        }
    }

    private static String text(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new AssertionError(file.toString(), e);
        }
    }
}
