package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.spi.ToolProvider;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Checks the borders between the packages: the table "Units" in {@code specs/003-publish-sbom/plan.md}. The test reads
 * the compiled classes with {@code jdeps}, a tool of the JDK.
 */
class PackageRulesTest {
    private static final String BASE = "org.eclipse.csi.pia.";

    /** Which packages of the plugin each one may use. A new package needs a line here and in the table of the plan. */
    static final Map<String, Set<String>> MAY_USE = Map.of(
            "maven", Set.of("publish", "sbom", "identity", "service", "transport", "json", "text"),
            "publish", Set.of("sbom", "identity", "service", "text"),
            "sbom", Set.of("json"),
            "identity", Set.of("transport", "json", "text"),
            "service", Set.of("transport", "identity", "json", "text"),
            "transport", Set.of(),
            "json", Set.of(),
            "text", Set.of());

    /** The packages of the JDK whose classes open connections. Only {@code transport} may use them. */
    private static final Pattern NETWORK = Pattern.compile("(java\\.net|java\\.nio\\.channels|javax\\.net)\\..+");

    /** The classes in these packages that open none. A class that is missing here is refused, not overlooked. */
    private static final Set<String> OPENS_NO_CONNECTION = Set.of(
            "java.net.IDN",
            "java.net.URI",
            "java.net.URISyntaxException",
            "java.net.URLEncoder",
            "java.net.http.HttpRequest",
            "java.net.http.HttpRequest$BodyPublisher",
            "java.net.http.HttpRequest$BodyPublishers");

    /** A line of {@code jdeps}: a class, a class that it uses, and the module of the second one. */
    private static final Pattern USE = Pattern.compile("(?m)^ +(\\S+) +-> (\\S+) +(\\S.*)$");

    @Test
    void everyPackageUsesOnlyWhatThePlanAllows() throws IOException {
        assertEquals(Set.of(), violations(Path.of("target/classes")));
    }

    @ParameterizedTest(name = "{0} uses {1}")
    @CsvSource({
        "identity,  org.eclipse.csi.pia.service.Stub",
        "publish,   org.eclipse.csi.pia.transport.Stub",
        "transport, org.eclipse.csi.pia.text.Stub",
        "sbom,      org.eclipse.csi.pia.maven.Stub",
        "publish,   org.apache.maven.Stub",
        "maven,     tools.jackson.core.Stub",
        "text,      org.example.Stub",
        "service,   java.net.http.HttpClient",
        "identity,  javax.net.ssl.SSLContext",
        "maven,     java.net.URL",
        "json,      java.net.URLConnection",
        "text,      java.net.Socket",
        "sbom,      java.nio.channels.SocketChannel",
        "unknown,   java.lang.Object"
    })
    void findsAForbiddenUse(String unit, String used, @TempDir Path folder) throws IOException {
        Set<String> violations = violations(compile(unit, used, folder));

        assertTrue(violations.contains(BASE + unit + ".User uses " + used), () -> "Found only " + violations);
    }

    @ParameterizedTest(name = "{0} uses {1}")
    @CsvSource({
        "maven,     org.eclipse.csi.pia.publish.Stub",
        "maven,     org.apache.maven.Stub",
        "json,      tools.jackson.core.Stub",
        "service,   java.net.http.HttpRequest.BodyPublisher",
        "transport, java.net.http.HttpClient",
        "transport, javax.net.ssl.SSLContext"
    })
    void acceptsAnAllowedUse(String unit, String used, @TempDir Path folder) throws IOException {
        assertEquals(Set.of(), violations(compile(unit, used, folder)));
    }

    private static Set<String> violations(Path classes) throws IOException {
        Set<String> violations = new TreeSet<>();
        Set<String> seen = new TreeSet<>();
        Matcher use = USE.matcher(run("jdeps", "-verbose:class", classes.toString()));
        while (use.find()) {
            seen.add(use.group(1));
            boolean partOfTheJdk = use.group(3).matches("(java|jdk)\\..+");
            if (!isAllowed(unitOf(use.group(1)), use.group(2), partOfTheJdk)) {
                violations.add(use.group(1) + " uses " + use.group(2));
            }
        }
        // Without this check, a change in the output of jdeps could hide everything.
        classNames(classes).stream()
                .filter(name -> !seen.contains(name))
                .forEach(name -> violations.add("jdeps does not show " + name));
        return violations;
    }

    private static boolean isAllowed(String unit, String used, boolean partOfTheJdk) {
        if (!MAY_USE.containsKey(unit)) {
            return false;
        }
        if (used.startsWith(BASE)) {
            return unitOf(used).equals(unit) || MAY_USE.get(unit).contains(unitOf(used));
        }
        if (partOfTheJdk) {
            return unit.equals("transport") || !NETWORK.matcher(used).matches() || OPENS_NO_CONNECTION.contains(used);
        }
        return unit.equals(used.startsWith("tools.jackson.") ? "json" : "maven");
    }

    /** The package of a class without the common beginning, such as {@code maven}. */
    private static String unitOf(String className) {
        return className.startsWith(BASE) ? className.substring(BASE.length()).replaceFirst("\\..*", "") : "";
    }

    private static List<String> classNames(Path classes) throws IOException {
        try (Stream<Path> files = Files.walk(classes)) {
            return files.map(file -> classes.relativize(file).toString())
                    .filter(name -> name.endsWith(".class"))
                    .map(name -> name.replaceFirst("\\.class$", "").replaceAll("[/\\\\]", "."))
                    .toList();
        }
    }

    /** Compiles the class {@code User} in a package of the plugin, with a field of the given type. */
    private static Path compile(String unit, String used, Path folder) throws IOException {
        Path user = write(folder, BASE + unit + ".User", "class User { " + used + " field; }");
        if (used.endsWith(".Stub")) {
            write(folder, used, "public class Stub { }");
        }
        Path classes = folder.resolve("classes");
        run("javac", "-d", classes.toString(), "-sourcepath", folder.toString(), "-implicit:none", user.toString());
        return classes;
    }

    private static Path write(Path folder, String className, String code) throws IOException {
        Path file = folder.resolve(className.replace('.', '/') + ".java");
        Files.createDirectories(file.getParent());
        return Files.writeString(file, "package " + className.replaceFirst("\\.[^.]+$", "") + "; " + code);
    }

    private static String run(String tool, String... arguments) {
        StringWriter output = new StringWriter();
        StringWriter errors = new StringWriter();
        int result = ToolProvider.findFirst(tool)
                .orElseThrow()
                .run(new PrintWriter(output), new PrintWriter(errors), arguments);
        assertEquals(0, result, () -> tool + ": " + errors + output);
        return output.toString();
    }
}
