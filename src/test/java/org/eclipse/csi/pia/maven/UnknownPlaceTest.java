package org.eclipse.csi.pia.maven;

import static org.eclipse.csi.pia.maven.Models.configured;
import static org.eclipse.csi.pia.maven.Models.id;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import org.apache.maven.execution.BuildSuccess;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.io.xpp3.MavenXpp3Reader;
import org.apache.maven.model.io.xpp3.MavenXpp3Writer;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.project.MavenProject;
import org.eclipse.csi.pia.samples.Sample;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * SEC-011g: Maven does not say where a value was written. Nobody can then tell whether a project has set the name of its
 * product itself, or whether a module has selected an SBOM itself. The builds are complete, but Maven works offline.
 */
class UnknownPlaceTest {
    private static final String ENABLED =
            "<enabled>true</enabled><endpoint>https://pia.example.org</endpoint><audience>pia.example.org</audience>";
    private static final String LIST = "<sboms><sbom><file>target/bom.json</file></sbom></sboms>";

    /** The only reason why a build does not publish that has no other problem. */
    private static final String OFFLINE = "Maven: it works offline, so nothing can be sent.";

    private static final String UNKNOWN = "Maven does not say where ";

    @TempDir
    private Path folder;

    private final PluginDescriptor descriptor = Models.descriptor();
    private Models models;

    /** How a model loses its places. */
    enum Loss {
        /** Something other than Maven's own reader has built the model, for example from another notation. */
        FROM_THE_BEGINNING,
        /** Another plugin has written the model to a file during the build and has read it again. */
        DURING_THE_BUILD
    }

    @BeforeEach
    void begin() {
        models = new Models(folder);
    }

    private MavenProject project(String name, Loss loss, String... content) throws Exception {
        models.pom(name + "/pom.xml", content);
        Path sbom =
                Files.createDirectories(folder.resolve(name).resolve("target")).resolve("bom.json");
        Files.writeString(sbom, Sample.sbomText(name, "1.1.0", "1.6"));
        if (loss == Loss.FROM_THE_BEGINNING) {
            models.withoutPlaces();
        }
        MavenProject project = models.project(name + "/pom.xml");
        if (loss == Loss.DURING_THE_BUILD) {
            Path file = folder.resolve(name).resolve("target/replaced.xml");
            try (var writer = Files.newBufferedWriter(file)) {
                new MavenXpp3Writer().write(writer, project.getModel());
            }
            try (Reader reader = Files.newBufferedReader(file)) {
                project.setModel(new MavenXpp3Reader().read(reader));
            }
        }
        return project;
    }

    private String build(MavenProject... projects) throws Exception {
        MavenSession session = models.session(new ArrayList<>(Arrays.asList(projects)));
        session.getRequest().setOffline(true);
        for (MavenProject project : projects) {
            session.getResult().addBuildSummary(new BuildSuccess(project, 1));
            Goal.in(PublishSbomMojo.class, descriptor, "publish", session, project, new Goal.Lines())
                    .execute();
        }
        session.getRequest().getExecutionListener().sessionEnded(null);
        return session.getResult().getExceptions().get(0).getMessage();
    }

    private static void onlyOffline(String message) {
        assertTrue(message.contains("found 1 problem ") && message.contains(OFFLINE), message);
    }

    @ParameterizedTest
    @EnumSource
    void refusesAProductNameOfAnUnknownPlace(Loss loss) throws Exception {
        String message = build(project("a", loss, id("a"), configured(ENABLED + "<productName>shop</productName>")));

        assertTrue(
                message.contains("1. Option productName (a place that Maven does not name): " + UNKNOWN
                        + "this value of org.example:a was written"),
                message);
        assertTrue(message.contains("found 1 problem "), message);
    }

    @ParameterizedTest
    @EnumSource
    void refusesANameInAnEntry(Loss loss) throws Exception {
        String message = build(project(
                "a",
                loss,
                id("a"),
                configured(ENABLED + LIST.replace("</sbom>", "<productName>x</productName></sbom>"))));

        assertTrue(message.contains("1. Option productName (a place that Maven does not name): " + UNKNOWN), message);
        assertTrue(message.contains("found 1 problem "), message);
    }

    @ParameterizedTest
    @EnumSource
    void acceptsANameOnTheCommandLineInstead(Loss loss) throws Exception {
        models.commandLine("pia.productName", "shop");

        onlyOffline(build(project("a", loss, id("a"), configured(ENABLED + "<productName>other</productName>"))));
    }

    /** The place of these options decides nothing. The defaults come from the project, not from a place. */
    @ParameterizedTest
    @EnumSource
    void needsNoPlaceForAnotherOption(Loss loss) throws Exception {
        onlyOffline(build(project(
                "a",
                loss,
                id("a"),
                configured(ENABLED + LIST + "<latest>false</latest><skip>false</skip><tokenSource>request</tokenSource>"
                        + "<connectTimeoutSeconds>5</connectTimeoutSeconds>"))));
    }

    @ParameterizedTest
    @EnumSource
    void refusesTheSelectionOfAModule(Loss loss) throws Exception {
        MavenProject root = project(
                "a",
                loss,
                id("a"),
                "<packaging>pom</packaging><modules><module>../b</module></modules>",
                configured(ENABLED + LIST));
        MavenProject module = project("b", loss, id("b"), configured(ENABLED + LIST));

        String message = build(root, module);

        assertTrue(message.contains("1. Option sboms of org.example:b: " + UNKNOWN + "an entry of this list"), message);
        assertFalse(message.contains("Option sboms of org.example:a"), message);
    }

    /** An extension can build a project in memory. It has no folder, so nothing in it can be selected. */
    @Test
    void refusesAProjectWithoutAFile() throws Exception {
        MavenProject project = project("a", Loss.FROM_THE_BEGINNING, id("a"), configured(ENABLED));
        project.setFile(null);

        String message = build(project);

        assertTrue(message.contains("1. Project org.example:a: it has no POM file"), message);
    }

    /** Only a project that names the plugin asks for something that is not possible. */
    @Test
    void passesOverAProjectWithoutAFileThatDoesNotNameThePlugin() throws Exception {
        MavenProject root = project("a", Loss.DURING_THE_BUILD, id("a"), configured(ENABLED + LIST));
        MavenProject inMemory = project("b", Loss.DURING_THE_BUILD, id("b"));
        inMemory.setFile(null);

        onlyOffline(build(root, inMemory));
    }
}
