package org.eclipse.csi.pia.maven;

import static org.eclipse.csi.pia.maven.Models.id;
import static org.eclipse.csi.pia.maven.Models.inExecution;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.apache.maven.execution.BuildFailure;
import org.apache.maven.execution.BuildSuccess;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.execution.ExecutionListener;
import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Decisions R1 and R2 of research.md: one build has exactly one publication, or one failure (FR-015). */
class EndOfBuildTest {
    /** With this wrong value, each project shows up in the one message. */
    private static final String ENABLED = "<enabled>true</enabled><dryRun>%s</dryRun>";

    private static final String HAS_FAILED =
            "INFO No SBOM is published, because a project of this build has failed or was not built.";

    @TempDir
    private Path folder;

    private final Goal.Lines lines = new Goal.Lines();
    private final PluginDescriptor descriptor = Models.descriptor();
    private final MavensOwnListener maven = new MavensOwnListener();
    private final Thread main = Thread.currentThread();
    private MavenExecutionRequest request = new DefaultMavenExecutionRequest();
    private Models models;

    @BeforeEach
    void begin() {
        models = new Models(folder);
    }

    /** Records every event, and how many failures the session has when Maven looks at its result. */
    private static final class MavensOwnListener {
        private final List<String> events = new ArrayList<>();
        private int failuresAtTheEnd = -1;
        private RuntimeException error;

        ExecutionListener of(MavenSession session) {
            return listener((proxy, method, arguments) -> {
                events.add(method.getName());
                if (method.getName().equals("sessionEnded")) {
                    failuresAtTheEnd = session.getResult().getExceptions().size();
                }
                if (error != null) {
                    throw error;
                }
                return null;
            });
        }
    }

    private static ExecutionListener listener(java.lang.reflect.InvocationHandler handler) {
        return (ExecutionListener) Proxy.newProxyInstance(
                EndOfBuildTest.class.getClassLoader(), new Class<?>[] {ExecutionListener.class}, handler);
    }

    /** A build with one project for each configuration. All projects have succeeded. */
    private MavenSession build(String... configurations) {
        List<MavenProject> projects = new ArrayList<>();
        for (String configuration : configurations) {
            String name = "p" + projects.size();
            models.pom(name + "/pom.xml", id(name), inExecution(configuration));
            projects.add(models.project(name + "/pom.xml"));
        }
        MavenSession session = models.session(projects, request);
        projects.forEach(project -> session.getResult().addBuildSummary(new BuildSuccess(project, 1)));
        session.getRequest().setExecutionListener(maven.of(session));
        return session;
    }

    private AbstractMojo goal(MavenSession session, int project) throws ReflectiveOperationException {
        return Goal.in(
                PublishSbomMojo.class,
                descriptor,
                "publish",
                session,
                session.getProjects().get(project),
                lines);
    }

    private static ExecutionListener first(MavenSession session) {
        return session.getRequest().getExecutionListener();
    }

    /** Ends the build and gives the only failure. */
    private String failure(MavenSession session) {
        first(session).sessionEnded(null);
        List<Throwable> failures = session.getResult().getExceptions();
        assertEquals(1, failures.size(), failures.toString());
        assertEquals(1, maven.failuresAtTheEnd, "Maven reads the result before the failure is in it");
        assertFalse(lines.all().contains(HAS_FAILED), "a second listener has worked too");
        assertEquals(MojoFailureException.class, failures.get(0).getClass());
        return failures.get(0).getMessage();
    }

    /** The wrong values in one message. These projects have other problems too, for example no address. */
    private static long wrongValues(String message) {
        assertTrue(message.startsWith("No SBOM was sent. The plugin found "), message);
        return message.lines().filter(line -> line.contains("\" is not valid.")).count();
    }

    private void assertNoFailure(MavenSession session) {
        first(session).sessionEnded(null);
        assertEquals(List.of(), session.getResult().getExceptions());
        assertEquals(List.of("sessionEnded"), maven.events);
    }

    /** Each execution has looked at the listener before any of them adds its own, so there are eight. */
    @Test
    void publishesOnceForEightExecutionsAtTheSameMoment() throws Exception {
        CyclicBarrier together = new CyclicBarrier(8);
        AtomicInteger added = new AtomicInteger();
        request = new DefaultMavenExecutionRequest() {
            @Override
            public ExecutionListener getExecutionListener() {
                ExecutionListener first = super.getExecutionListener();
                if (Thread.currentThread() != main) {
                    try {
                        together.await(10, TimeUnit.SECONDS);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }
                return first;
            }

            @Override
            public MavenExecutionRequest setExecutionListener(ExecutionListener listener) {
                added.incrementAndGet();
                return super.setExecutionListener(listener);
            }
        };
        MavenSession session = build(Stream.of("a", "b", "c", "d", "e", "f", "g", "h")
                .map(ENABLED::formatted)
                .toArray(String[]::new));
        ExecutorService threads = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Void>> goals = new ArrayList<>();
            for (int project = 0; project < 8; project++) {
                AbstractMojo goal = goal(session, project);
                goals.add(() -> {
                    goal.execute();
                    return null;
                });
            }
            for (Future<Void> each : threads.invokeAll(goals)) {
                each.get();
            }
        } finally {
            threads.shutdownNow();
        }

        assertEquals(1 + 8, added.get());
        String message = failure(session);

        assertEquals(8, wrongValues(message), message);
        List<Integer> places = Stream.of("a", "b", "c", "d", "e", "f", "g", "h")
                .map(value -> message.indexOf("the value \"" + value + "\" is not valid"))
                .toList();
        assertEquals(places.stream().sorted().toList(), places, "the order of the build");
        assertTrue(places.get(0) > 0, message);
        assertEquals(8, lines.usual().size());
        assertEquals(List.of("sessionEnded"), maven.events);
    }

    /** A module that gives the plugin another dependency makes Maven load the plugin twice (R1, S07). */
    @Test
    void publishesOnceWithTwoClassLoaders() throws Exception {
        MavenSession session = build(ENABLED.formatted("a"), ENABLED.formatted("b"));
        goal(session, 0).execute();
        ExecutionListener before = first(session);
        try (ClassLoader2 second = new ClassLoader2()) {
            Class<?> other = second.loadClass(PublishSbomMojo.class.getName());
            assertNotSame(PublishSbomMojo.class, other);
            Goal.in(
                            other,
                            Models.descriptor(),
                            "publish",
                            session,
                            session.getProjects().get(1),
                            lines)
                    .execute();

            assertSame(before, first(session));
            assertEquals(2, wrongValues(failure(session)));
        }
    }

    /** Loads the classes of the plugin once more. */
    private static final class ClassLoader2 extends URLClassLoader {
        ClassLoader2() throws IOException {
            super(new URL[] {Path.of("target/classes").toUri().toURL()}, EndOfBuildTest.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith("org.eclipse.csi.pia.")) {
                return super.loadClass(name, resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                return loaded == null ? findClass(name) : loaded;
            }
        }
    }

    @Test
    void publishesOnceIfAnotherPluginPutsItsListenerInFront() throws Exception {
        MavenSession session = build(ENABLED.formatted("a"), ENABLED.formatted("b"));
        goal(session, 0).execute();
        ExecutionListener own = first(session);
        ExecutionListener foreign = listener((proxy, method, arguments) -> method.invoke(own, arguments));
        session.getRequest().setExecutionListener(foreign);
        goal(session, 1).execute();

        assertNotSame(foreign, first(session));
        assertEquals(2, wrongValues(failure(session)));
        assertEquals(List.of("sessionEnded"), maven.events);
    }

    @Test
    void handsEveryEventToMavensOwnListener() throws Exception {
        MavenSession session = build("");
        goal(session, 0).execute();
        List<Method> events = Arrays.asList(ExecutionListener.class.getMethods());

        for (Method event : events) {
            event.invoke(first(session), (Object) null);
        }

        assertEquals(events.stream().map(Method::getName).toList(), maven.events);
        assertTrue(events.size() > 15);
    }

    @Test
    void handsOnTheErrorOfMavensOwnListener() throws Exception {
        MavenSession session = build("");
        goal(session, 0).execute();
        maven.error = new IllegalStateException("of Maven");

        assertSame(
                maven.error,
                assertThrows(IllegalStateException.class, () -> first(session).projectStarted(null)));
    }

    @Test
    void worksWithoutAnotherListener() throws Exception {
        MavenSession session = build(ENABLED.formatted("a"));
        session.getRequest().setExecutionListener(null);
        goal(session, 0).execute();

        assertDoesNotThrow(() -> first(session).projectStarted(null));
        first(session).sessionEnded(null);
        assertEquals(1, session.getResult().getExceptions().size());
        assertDoesNotThrow(() -> first(session).toString());
    }

    // Two versions of the plugin

    /** What another version of the plugin could write. Only the version and "takes part" have a fixed form. */
    private void otherVersion(MavenSession session, int project, boolean takesPart) {
        session.getPluginContext(descriptor, session.getProjects().get(project))
                .put(EndOfBuild.EXECUTIONS, List.of(Map.of("version", "9.9.9", "takes part", takesPart, "new", 5)));
    }

    @Test
    void refusesTwoVersionsBeforeItReadsAnythingElse() throws Exception {
        for (boolean skipped : List.of(true, false)) {
            MavenSession session = build(ENABLED.formatted("a"), "", skipped ? "<skip>true</skip>" : "");
            goal(session, 0).execute();
            otherVersion(session, 1, !skipped);
            goal(session, 2).execute();

            String message = failure(session);

            assertTrue(message.contains("1 problem before"), message);
            assertTrue(message.contains("9.9.9 in org.example:p1"), message);
            assertTrue(message.contains(descriptor.getVersion() + " in org.example:p0, org.example:p2"), message);
            assertTrue(message.contains("Use the same version in all projects."), message);
        }
    }

    @Test
    void refusesTwoVersionsAlsoIfOnlyTheOtherOneTakesPart() throws Exception {
        MavenSession session = build("", "");
        goal(session, 0).execute();
        otherVersion(session, 1, true);

        assertTrue(failure(session).contains("several versions"));
    }

    @Test
    void doesNotCareAboutTwoVersionsIfNobodyTakesPart() throws Exception {
        MavenSession session = build("", "");
        goal(session, 0).execute();
        otherVersion(session, 1, false);

        assertNoFailure(session);
    }

    @Test
    void saysOnlyThatTheBuildHasFailedIfItAlsoHasTwoVersions() throws Exception {
        MavenSession session = build(ENABLED.formatted("a"), "");
        goal(session, 0).execute();
        otherVersion(session, 1, true);
        session.getResult()
                .addBuildSummary(new BuildFailure(session.getProjects().get(1), 1, new IllegalStateException()));

        assertNoFailure(session);
        assertEquals(1, lines.all().stream().filter(HAS_FAILED::equals).count());
    }

    // A project that has not succeeded

    @Test
    void publishesNothingAfterAFailedOrAMissingProject() throws Exception {
        for (String how : List.of("failed", "not built", "exception")) {
            maven.events.clear();
            MavenSession session = build(ENABLED.formatted("a"), "");
            if (how.equals("not built")) {
                models.pom("late/pom.xml", id("late"));
                List<MavenProject> all = new ArrayList<>(session.getProjects());
                all.add(models.project("late/pom.xml"));
                session.setProjects(all);
            }
            goal(session, 0).execute();
            if (how.equals("failed")) {
                session.getResult()
                        .addBuildSummary(
                                new BuildFailure(session.getProjects().get(1), 1, new IllegalStateException()));
            }
            if (how.equals("exception")) {
                session.getResult().addException(new IllegalStateException());
                first(session).sessionEnded(null);
                assertEquals(1, session.getResult().getExceptions().size());
            } else {
                assertNoFailure(session);
            }
        }
        assertEquals(3, lines.all().stream().filter(HAS_FAILED::equals).count());
    }

    @Test
    void saysNothingAboutAFailedBuildThatWouldNotPublish() throws Exception {
        MavenSession session = build("");
        goal(session, 0).execute();
        session.getResult()
                .addBuildSummary(new BuildFailure(session.getProjects().get(0), 1, new IllegalStateException()));

        assertNoFailure(session);
        assertEquals(1, lines.all().size());
    }

    /** The goal can run twice in one project, for example in two phases. */
    @Test
    void publishesOnceForTwoExecutionsInOneProject() throws Exception {
        MavenSession session = build(ENABLED.formatted("a"));
        goal(session, 0).execute();
        goal(session, 0).execute();

        assertEquals(1, wrongValues(failure(session)));
        assertEquals(2, lines.usual().size());
    }
}
