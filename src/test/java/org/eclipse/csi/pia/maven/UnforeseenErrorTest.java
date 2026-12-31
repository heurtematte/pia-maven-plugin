package org.eclipse.csi.pia.maven;

import static org.eclipse.csi.pia.maven.Models.id;
import static org.eclipse.csi.pia.maven.Models.inExecution;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.apache.maven.execution.BuildFailure;
import org.apache.maven.execution.BuildSuccess;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Build;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.project.MavenProject;
import org.eclipse.csi.pia.mock.Tokens;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * SEC-015a: the text of an error that nobody has foreseen can repeat the token, so nobody gets to see it. Each error
 * here has an invented token in its text.
 */
class UnforeseenErrorTest {
    private static final String TOKEN = Tokens.token("pia");

    @TempDir
    private Path folder;

    private final PluginDescriptor descriptor = Models.descriptor();

    /** An error of the JDK, a missing class, and a lack of memory. */
    static Stream<Throwable> errors() {
        return Stream.of(
                new IllegalStateException(TOKEN, new IllegalArgumentException(TOKEN)),
                new NoClassDefFoundError(TOKEN),
                new StackOverflowError(TOKEN),
                new OutOfMemoryError(TOKEN));
    }

    private static void raise(Throwable error) {
        if (error instanceof Error serious) {
            throw serious;
        }
        throw (RuntimeException) error;
    }

    /** What Maven would print: the message of the failure and those of its causes. */
    private static void check(Throwable failure, Throwable error, String step, String consequence) {
        String message = failure.getMessage();
        assertEquals(MojoFailureException.class, failure.getClass());
        assertNull(failure.getCause());
        assertEquals(0, failure.getSuppressed().length);
        assertFalse(message.contains(TOKEN), "the message repeats the token");
        assertTrue(message.startsWith("Step \"" + step + "\" failed because of an unexpected error."), message);
        assertTrue(message.contains(consequence), message);
        assertTrue(
                message.contains("Error: " + error.getClass().getName() + " at org.eclipse.csi.pia.maven."), message);
        assertEquals(error instanceof OutOfMemoryError, message.contains("MAVEN_OPTS=-Xmx2g"), message);
        assertEquals(!(error instanceof OutOfMemoryError), message.contains("Report this error"), message);
    }

    /** The last way out, if even the message of the publication cannot be written. */
    private static void checkTheOneLine(Throwable failure, Throwable error) {
        String message = failure.getMessage();
        assertEquals(MojoFailureException.class, failure.getClass());
        assertNull(failure.getCause());
        assertFalse(message.contains(TOKEN), "the message repeats the token");
        assertTrue(
                message.startsWith("Step \"publish the SBOMs\" failed because of an unexpected error: "
                        + error.getClass().getName() + " at org.eclipse.csi.pia.maven."),
                message);
        assertTrue(
                message.endsWith(". The lines above show which SBOMs PIA has accepted. An SBOM whose sending has begun"
                        + " may have been stored."),
                message);
        assertEquals(1, message.lines().count());
    }

    /** JUnit hands on a lack of memory instead of comparing it, so this test catches everything itself. */
    @ParameterizedTest
    @MethodSource("errors")
    void theGoalHidesTheText(Throwable error) throws ReflectiveOperationException {
        MavenProject project = new MavenProject() {
            @Override
            public Build getBuild() {
                raise(error);
                return null;
            }
        };
        project.setGroupId("org.example");
        project.setArtifactId("a");
        project.setVersion("1");
        Goal.Lines lines = new Goal.Lines();
        MavenSession session = new Models(folder).session(List.of(project));
        Throwable caught = null;
        try {
            Goal.in(PublishSbomMojo.class, descriptor, "publish", session, project, lines)
                    .execute();
        } catch (Throwable e) {
            caught = e;
        }

        check(caught, error, "read the configuration", "No SBOM of this build is published.");
        assertEquals(List.of(), lines.all());
    }

    /** A console that cannot write. With two versions, the listener itself writes, otherwise the publication. */
    @ParameterizedTest
    @MethodSource("errors")
    void theEndOfTheBuildHidesTheText(Throwable error) throws ReflectiveOperationException, MojoFailureException {
        for (boolean twoVersions : List.of(true, false)) {
            Models models = new Models(folder).pom("pom.xml", id("a"), inExecution("<enabled>true</enabled>"));
            models.pom("b/pom.xml", id("b"));
            List<MavenProject> projects = List.of(models.project("pom.xml"), models.project("b/pom.xml"));
            MavenSession session = models.session(projects);
            session.getResult().addBuildSummary(new BuildSuccess(projects.get(0), 1));
            session.getResult().addBuildSummary(new BuildFailure(projects.get(1), 1, new IllegalStateException()));
            Goal.Lines lines = new Goal.Lines() {
                @Override
                public void info(CharSequence line) {
                    if (line.toString().startsWith("No SBOM is published")) {
                        raise(error);
                    }
                }
            };
            ((PublishSbomMojo) Goal.in(PublishSbomMojo.class, descriptor, "publish", session, projects.get(0), lines))
                    .execute();
            if (twoVersions) {
                session.getPluginContext(descriptor, projects.get(1))
                        .put(EndOfBuild.EXECUTIONS, List.of(Map.of("version", "9.9.9", "takes part", true)));
            }

            Throwable thrown = null;
            try {
                session.getRequest().getExecutionListener().sessionEnded(null);
            } catch (Throwable e) {
                thrown = e;
            }

            assertNull(thrown);
            assertEquals(1, session.getResult().getExceptions().size());
            Throwable failure = session.getResult().getExceptions().get(0);
            if (twoVersions) {
                checkTheOneLine(failure, error);
            } else {
                check(
                        failure,
                        error,
                        "check the configuration and the SBOMs",
                        "No SBOM was sent, and no token was obtained.");
            }
        }
    }
}
