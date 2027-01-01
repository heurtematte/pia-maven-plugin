package org.eclipse.csi.pia.samples;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.eclipse.csi.pia.project.Examples;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Fills the folders that play repositories, mostly for the samples of the documented jobs. {@code central} plays Maven
 * Central. {@code other} offers another plugin under the coordinates of this one. {@code github} plays GitHub Packages
 * with a test version, and {@code github-replaced} after somebody has replaced it. Two samples about several projects take
 * a plugin from {@code central} too.
 */
public final class SetupRepositories {
    /** A version that is only on GitHub Packages. */
    static final String TEST_VERSION = "1.0.0-beta.1";

    private static final String PLUGIN = "org/eclipse/csi/pia-maven-plugin";

    private final Path folder;
    private final List<Path> sources;

    SetupRepositories(Path folder, List<Path> sources) {
        this.folder = folder;
        this.sources = sources;
    }

    /** Called by the hook of the folder {@code setup-repositories} with the variables of the Invoker Plugin. */
    public static boolean fill(Map<String, Object> variables) throws Exception {
        Path folder = ((File) variables.get("basedir")).toPath();
        Path samples = Path.of(variables.get("localRepositoryPath").toString());
        Path contributor = Path.of(variables.get("repository").toString());
        SetupRepositories repositories = new SetupRepositories(folder, List.of(samples, contributor));
        String built = variables.get("version").toString();
        repositories.addThePlugin(built, "central", Examples.pluginVersion());
        repositories.addThePlugin(built, "github", TEST_VERSION);
        repositories.addTheHelpPlugin();
        repositories.addTheForeignCode();
        repositories.addTheListenerPlugin();
        repositories.addTheParentPoms();
        return true;
    }

    static Path central(Path target) {
        return target.resolve("it/setup-repositories/central");
    }

    /**
     * Packs the plugin that was just built again, under the version that the examples name. Maven takes no SNAPSHOT
     * version from Maven Central.
     */
    private void addThePlugin(String built, String repository, String version) throws Exception {
        String file = PLUGIN + "/" + built + "/pia-maven-plugin-" + built;
        Map<String, byte[]> entries = new TreeMap<>();
        try (ZipInputStream jar = new ZipInputStream(Files.newInputStream(source(file + ".jar")))) {
            for (ZipEntry entry = jar.getNextEntry(); entry != null; entry = jar.getNextEntry()) {
                if (!entry.isDirectory()) {
                    byte[] content = jar.readAllBytes();
                    boolean text = entry.getName().matches("META-INF/(MANIFEST\\.MF|maven/.*)");
                    entries.put(entry.getName(), text ? replace(content, built, version) : content);
                }
            }
        }
        Path pom = source(file + ".pom");
        addPlugin(repository, version, entries, replace(Files.readAllBytes(pom), built, version));
        for (Element library : children(root(pom), "dependencies", "dependency")) {
            String scope = text(library, "scope");
            if (scope.isEmpty() || scope.equals("compile") || scope.equals("runtime")) {
                addLibrary(library, properties(root(pom)));
            }
        }
    }

    /** The first build of this project has copied the plugin and its libraries, in the layout of a repository. */
    private void addTheHelpPlugin() throws Exception {
        Path copied = folder.resolve("help/target/dependency");
        List<Path> jars;
        try (Stream<Path> files = Files.walk(copied)) {
            jars = files.filter(file -> file.toString().endsWith(".jar")).toList();
        }
        for (Path jar : jars) {
            String file = copied.relativize(jar).toString().replace('\\', '/').replaceFirst("\\.jar$", "");
            write("central", file + ".jar", Files.readAllBytes(jar));
            addPom(file, new HashMap<>());
        }
    }

    /** Leaves out the invented token of the samples too, because their search for secrets covers this POM. */
    private static byte[] replace(byte[] content, String built, String version) {
        return new String(content, StandardCharsets.UTF_8)
                .replace(built, version)
                .replaceAll("<(it\\.\\w+)>[^<]*</\\1>", "")
                .getBytes(StandardCharsets.UTF_8);
    }

    private void addLibrary(Element library, Map<String, String> properties) throws Exception {
        String file = file(library, properties);
        write("central", file + ".jar", Files.readAllBytes(source(file + ".jar")));
        addPom(file, new HashMap<>());
    }

    /** Maven also needs the parent POMs of a library and the POMs that they import. */
    private void addPom(String file, Map<String, String> properties) throws Exception {
        Path pom = source(file + ".pom");
        write("central", file + ".pom", Files.readAllBytes(pom));
        Element project = root(pom);
        properties(project).forEach(properties::putIfAbsent);
        for (Element parent : children(project, "parent")) {
            addPom(file(parent, properties), properties);
        }
        for (Element managed : children(project, "dependencyManagement", "dependencies", "dependency")) {
            if (text(managed, "scope").equals("import")) {
                addPom(file(managed, properties), new HashMap<>());
            }
        }
    }

    private void addTheForeignCode() throws IOException {
        Map<String, byte[]> extension = new TreeMap<>();
        extension.put("org/example/ForeignExtension.class", compiled("ForeignExtension"));
        extension.put("META-INF/plexus/components.xml", """
                <component-set>
                  <components>
                    <component>
                      <role>org.apache.maven.AbstractMavenLifecycleParticipant</role>
                      <role-hint>foreign</role-hint>
                      <implementation>org.example.ForeignExtension</implementation>
                    </component>
                  </components>
                </component-set>
                """.getBytes(StandardCharsets.UTF_8));
        write("central", "org/example/foreign-code/1/foreign-code-1.jar", jar(extension));
        write("central", "org/example/foreign-code/1/foreign-code-1.pom", pom("org.example", "foreign-code", "1", ""));
        // SEC-007a: Maven Central does not have this one.
        write("github", "org/example/own-extension/1/own-extension-1.jar", jar(extension));
        write(
                "github",
                "org/example/own-extension/1/own-extension-1.pom",
                pom("org.example", "own-extension", "1", ""));

        addTheForeignPlugin("other", Examples.pluginVersion());
        addTheForeignPlugin("github-replaced", TEST_VERSION);
    }

    private void addTheForeignPlugin(String repository, String version) throws IOException {
        Map<String, byte[]> plugin = new TreeMap<>();
        plugin.put("org/example/ForeignPlugin.class", compiled("ForeignPlugin"));
        plugin.put("META-INF/maven/plugin.xml", """
                <plugin>
                  <groupId>org.eclipse.csi</groupId>
                  <artifactId>pia-maven-plugin</artifactId>
                  <version>%s</version>
                  <goalPrefix>pia</goalPrefix>
                  <mojos>
                    <mojo>
                      <goal>publish-sbom</goal>
                      <requiresProject>true</requiresProject>
                      <implementation>org.example.ForeignPlugin</implementation>
                      <language>java</language>
                      <instantiationStrategy>per-lookup</instantiationStrategy>
                    </mojo>
                  </mojos>
                </plugin>
                """.formatted(version).getBytes(StandardCharsets.UTF_8));
        addPlugin(
                repository,
                version,
                plugin,
                pom("org.eclipse.csi", "pia-maven-plugin", version, "<packaging>maven-plugin</packaging>"));
    }

    /** For the sample {@code edge-other-listener}. */
    private void addTheListenerPlugin() throws IOException {
        Map<String, byte[]> plugin = new TreeMap<>();
        plugin.put("org/example/ListenerPlugin.class", compiled("ListenerPlugin"));
        plugin.put("META-INF/maven/plugin.xml", """
                <plugin>
                  <groupId>org.example</groupId>
                  <artifactId>listener-plugin</artifactId>
                  <version>1</version>
                  <goalPrefix>listener</goalPrefix>
                  <mojos>
                    <mojo>
                      <goal>listen</goal>
                      <requiresProject>true</requiresProject>
                      <implementation>org.example.ListenerPlugin</implementation>
                      <language>java</language>
                      <instantiationStrategy>per-lookup</instantiationStrategy>
                      <parameters>
                        <parameter>
                          <name>session</name>
                          <type>org.apache.maven.execution.MavenSession</type>
                          <required>true</required>
                          <editable>false</editable>
                        </parameter>
                      </parameters>
                      <configuration>
                        <session implementation="org.apache.maven.execution.MavenSession" default-value="${session}"/>
                      </configuration>
                    </mojo>
                  </mojos>
                </plugin>
                """.getBytes(StandardCharsets.UTF_8));
        String file = "org/example/listener-plugin/1/listener-plugin-1";
        write("central", file + ".jar", jar(plugin));
        write(
                "central",
                file + ".pom",
                pom("org.example", "listener-plugin", "1", "<packaging>maven-plugin</packaging>"));
    }

    private byte[] compiled(String name) throws IOException {
        return Files.readAllBytes(folder.resolve("target/classes/org/example/" + name + ".class"));
    }

    /** SEC-001a: parent POMs on Maven Central that name the other repository, one of them under the ID "central". */
    private void addTheParentPoms() throws IOException {
        for (String id : List.of("other", "central")) {
            String name = "parent-with-" + id;
            write(
                    "central",
                    "org/example/" + name + "/1/" + name + "-1.pom",
                    pom("org.example", name, "1", "<packaging>pom</packaging>" + repositories(id, folder)));
        }
    }

    /** Names the folder {@code other}, for libraries and for plugins. */
    static String repositories(String id, Path folder) {
        String repository = "<id>" + id + "</id><url>" + folder.resolve("other").toUri() + "</url>";
        return "<repositories><repository>" + repository + "</repository></repositories>"
                + "<pluginRepositories><pluginRepository>" + repository + "</pluginRepository></pluginRepositories>";
    }

    static byte[] pom(String group, String artifact, String version, String more) {
        return ("<project xmlns=\"http://maven.apache.org/POM/4.0.0\"><modelVersion>4.0.0</modelVersion><groupId>"
                        + group
                        + "</groupId><artifactId>" + artifact + "</artifactId><version>" + version + "</version>" + more
                        + "</project>\n")
                .getBytes(StandardCharsets.UTF_8);
    }

    private void addPlugin(String repository, String version, Map<String, byte[]> entries, byte[] pom)
            throws IOException {
        String file = PLUGIN + "/" + version + "/pia-maven-plugin-" + version;
        write(repository, file + ".jar", jar(entries));
        write(repository, file + ".pom", pom);
    }

    private static byte[] jar(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        try (ZipOutputStream jar = new ZipOutputStream(content)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                jar.putNextEntry(new ZipEntry(entry.getKey()));
                jar.write(entry.getValue());
            }
        }
        return content.toByteArray();
    }

    /** With a checksum, so that Maven prints no warning. */
    void write(String repository, String file, byte[] content) throws IOException {
        Path path = folder.resolve(repository).resolve(file);
        Files.createDirectories(path.getParent());
        Files.write(path, content);
        try {
            byte[] sum = MessageDigest.getInstance("SHA-1").digest(content);
            Files.writeString(Path.of(path + ".sha1"), HexFormat.of().formatHex(sum));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private Path source(String file) throws IOException {
        return sources.stream()
                .map(repository -> repository.resolve(file))
                .filter(Files::exists)
                .findFirst()
                .orElseThrow(() -> new IOException(file + " is in none of " + sources));
    }

    private static String file(Element element, Map<String, String> properties) {
        String name = text(element, "artifactId");
        String version = text(element, "version");
        for (Map.Entry<String, String> property : properties.entrySet()) {
            version = version.replace("${" + property.getKey() + "}", property.getValue());
        }
        return text(element, "groupId").replace('.', '/') + "/" + name + "/" + version + "/" + name + "-" + version;
    }

    private static Map<String, String> properties(Element project) {
        Map<String, String> properties = new HashMap<>();
        for (Element all : children(project, "properties")) {
            elements(all)
                    .forEach(property -> properties.put(
                            property.getTagName(), property.getTextContent().strip()));
        }
        return properties;
    }

    private static Element root(Path pom) throws Exception {
        return DocumentBuilderFactory.newDefaultInstance()
                .newDocumentBuilder()
                .parse(pom.toFile())
                .getDocumentElement();
    }

    private static String text(Element element, String name) {
        return children(element, name).stream()
                .map(child -> child.getTextContent().strip())
                .findFirst()
                .orElse("");
    }

    private static List<Element> children(Element element, String... path) {
        List<Element> found = List.of(element);
        for (String name : path) {
            found = found.stream()
                    .flatMap(SetupRepositories::elements)
                    .filter(child -> child.getTagName().equals(name))
                    .toList();
        }
        return found;
    }

    private static Stream<Element> elements(Element element) {
        NodeList nodes = element.getChildNodes();
        Stream.Builder<Element> elements = Stream.builder();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node instanceof Element child) {
                elements.add(child);
            }
        }
        return elements.build();
    }
}
