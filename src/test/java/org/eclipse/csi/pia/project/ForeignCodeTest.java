package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.eclipse.csi.pia.project.Examples.Platform;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Which foreign code can take the token in the publication job: publication-job.md, "How the examples are tested",
 * 001-FC-09 and SEC-020a. Such code is allowed only if the page of each platform says that it can take the token.
 */
class ForeignCodeTest {
    private static final String EXTENSION = "Maven extensions of your project and of its parent POMs";
    private static final String LIBRARY = "libraries that your POM or a parent POM adds to this plugin";
    private static final String CONSEQUENCE = "This code can take the token.";

    @TempDir
    private Path folder;

    @BeforeEach
    void copyTheExample() throws IOException {
        Files.writeString(folder.resolve("pom.xml"), Examples.example("project-pom.xml"));
    }

    @Test
    void theExamplesThemselvesBringNoForeignCode() throws Exception {
        assertEquals(List.of(), foreignCode(Path.of("docs/examples/project-pom.xml")));
        assertEquals(List.of(), foreignCode(Path.of("docs/examples/publish/pom.xml")));
        assertFalse(Examples.example("publish/pom.xml").contains("<parent>"));
        try (Stream<Path> files = Files.list(Path.of("docs/examples/publish/.mvn"))) {
            assertEquals(
                    List.of("publish-settings.xml"),
                    files.map(file -> file.getFileName().toString()).toList());
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            <extensions><extension><groupId>org.example</groupId><artifactId>x</artifactId></extension></extensions>                                               | extension x
            <plugins><plugin><artifactId>x</artifactId><extensions>true</extensions></plugin></plugins>                                                            | extension x
            <pluginManagement><plugins><plugin><artifactId>x</artifactId><extensions> true </extensions></plugin></plugins></pluginManagement>                     | extension x
            <plugins><plugin><artifactId>pia-maven-plugin</artifactId><dependencies><dependency><artifactId>x</artifactId></dependency></dependencies></plugin></plugins> | library x
            <pluginManagement><plugins><plugin><artifactId>pia-maven-plugin</artifactId><dependencies><dependency><artifactId>x</artifactId></dependency></dependencies></plugin></plugins></pluginManagement> | library x
            <plugins><plugin><artifactId>other-maven-plugin</artifactId><dependencies><dependency><artifactId>x</artifactId></dependency></dependencies></plugin></plugins> | ''
            """)
    void findsTheForeignCodeOfAParentPom(String build, String found) throws Exception {
        // The parent of the parent brings it.
        insert("pom.xml", "parent/pom.xml");
        Files.createDirectories(folder.resolve("parent"));
        Files.writeString(folder.resolve("parent/pom.xml"), "<project><artifactId>parent</artifactId></project>");
        insert("parent/pom.xml", "company.xml");
        Files.writeString(folder.resolve("company.xml"), "<project><build>" + build + "</build></project>");

        List<String> code = foreignCode(folder.resolve("pom.xml"));

        assertEquals(found.isEmpty() ? List.of() : List.of(found), code);
        for (Platform platform : Platform.values()) {
            assertEquals(List.of(), unexplained(code, platform.page()));
        }
    }

    @Test
    void findsTheExtensionsOfTheMvnFolder() throws Exception {
        Files.createDirectories(folder.resolve(".mvn"));
        Files.writeString(
                folder.resolve(".mvn/extensions.xml"),
                "<extensions><extension><artifactId>x</artifactId></extension></extensions>");

        assertEquals(List.of("extension x"), foreignCode(folder.resolve("pom.xml")));
    }

    /** The test above fails for a page that leaves out one of the texts. */
    @ParameterizedTest
    @EnumSource
    void noticesAPageThatDoesNotSaySo(Platform platform) {
        List<String> code = List.of("extension x", "library y");
        String page = words(platform.page());

        assertEquals(List.of("extension x"), unexplained(code, page.replace(EXTENSION, "")));
        assertEquals(List.of("library y"), unexplained(code, page.replace(LIBRARY, "")));
        assertEquals(code, unexplained(code, page.replace(CONSEQUENCE, "")));
    }

    private void insert(String pom, String parent) throws IOException {
        Path file = folder.resolve(pom);
        String relative = file.getParent().relativize(folder.resolve(parent)).toString();
        String text = Files.readString(file);
        Files.writeString(
                file,
                text.replaceFirst(
                        "<artifactId>",
                        "<parent><artifactId>p</artifactId><relativePath>" + relative + "</relativePath></parent>$0"));
        assertTrue(Files.readString(file).contains("<parent>"));
    }

    private static List<String> unexplained(List<String> code, String page) {
        String words = words(page);
        return code.stream()
                .filter(part -> !words.contains(CONSEQUENCE)
                        || !words.contains(part.startsWith("extension") ? EXTENSION : LIBRARY))
                .toList();
    }

    private static String words(String page) {
        return page.replaceAll("\\s+", " ");
    }

    /** The extensions, and the libraries of this plugin, from a POM, its parent POMs and the folder {@code .mvn}. */
    private static List<String> foreignCode(Path pom) throws Exception {
        List<String> found = new ArrayList<>();
        Path core = pom.resolveSibling(".mvn/extensions.xml");
        if (Files.exists(core)) {
            children(root(core), "extension").forEach(extension -> found.add("extension " + name(extension)));
        }
        Path file = pom;
        while (file != null) {
            Element project = root(file);
            for (Element build : children(project, "build")) {
                for (Element extensions : children(build, "extensions")) {
                    children(extensions, "extension").forEach(extension -> found.add("extension " + name(extension)));
                }
                collect(found, build);
                children(build, "pluginManagement").forEach(management -> collect(found, management));
            }
            List<Element> parent = children(project, "parent");
            file = parent.isEmpty() ? null : file.resolveSibling(text(parent.get(0), "relativePath"));
        }
        return found;
    }

    private static void collect(List<String> found, Element place) {
        for (Element plugins : children(place, "plugins")) {
            for (Element plugin : children(plugins, "plugin")) {
                if (text(plugin, "extensions").equals("true")) {
                    found.add("extension " + name(plugin));
                }
                if (name(plugin).equals("pia-maven-plugin")) {
                    children(plugin, "dependencies").stream()
                            .flatMap(dependencies -> children(dependencies, "dependency").stream())
                            .forEach(library -> found.add("library " + name(library)));
                }
            }
        }
    }

    private static Element root(Path file) throws Exception {
        return DocumentBuilderFactory.newDefaultInstance()
                .newDocumentBuilder()
                .parse(file.toFile())
                .getDocumentElement();
    }

    private static String name(Element element) {
        return text(element, "artifactId");
    }

    private static String text(Element element, String name) {
        List<Element> found = children(element, name);
        return found.isEmpty() ? "" : found.get(0).getTextContent().strip();
    }

    private static List<Element> children(Element element, String name) {
        List<Element> found = new ArrayList<>();
        for (Node node = element.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element child && child.getTagName().equals(name)) {
                found.add(child);
            }
        }
        return found;
    }
}
