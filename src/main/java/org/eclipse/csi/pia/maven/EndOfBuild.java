package org.eclipse.csi.pia.maven;

import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.apache.maven.artifact.ArtifactUtils;
import org.apache.maven.execution.BuildSuccess;
import org.apache.maven.execution.ExecutionListener;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.MojoExecution;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.project.MavenProject;
import org.eclipse.csi.pia.identity.TokenSource;
import org.eclipse.csi.pia.publish.Build;
import org.eclipse.csi.pia.publish.ConnectionSettings;
import org.eclipse.csi.pia.publish.Console;
import org.eclipse.csi.pia.publish.KnownProject;
import org.eclipse.csi.pia.publish.Problem;
import org.eclipse.csi.pia.publish.ProjectSettings;
import org.eclipse.csi.pia.publish.Publication;
import org.eclipse.csi.pia.publish.PublicationFailure;
import org.eclipse.csi.pia.sbom.RealPath;
import org.eclipse.csi.pia.service.PiaClient;
import org.eclipse.csi.pia.text.Unexpected;
import org.eclipse.csi.pia.transport.ProxyLogin;
import org.eclipse.csi.pia.transport.Transport;

/**
 * Publishes when Maven reports the end of the session, because only then all projects have succeeded and all SBOMs
 * exist. This listener stands in front of Maven's own one and hands every event on (research.md, R1).
 *
 * <p>Each execution of the goal {@linkplain #register writes} only into the plugin context of its own project. Nothing
 * is shared while the projects are built, so parallel builds need no lock (R2).
 */
final class EndOfBuild implements InvocationHandler {
    /** The entries of a project, in its plugin context. One build can contain two versions of these classes. */
    static final String EXECUTIONS = "org.eclipse.csi.pia/executions";

    /** The mark of the listener that has done the work, in the plugin context of the top-level project. */
    private static final String DONE = "org.eclipse.csi.pia/done";

    // An entry contains only types of the JDK and of Maven. The names and types of the first two values must never
    // change, because another version of the plugin reads them.
    private static final String VERSION = "version";
    private static final String TAKES_PART = "takes part";
    private static final String EXECUTION = "execution";

    private final ExecutionListener next;
    private final MavenSession session;
    private final PluginDescriptor descriptor;
    private final Console console;

    private EndOfBuild(ExecutionListener next, MavenSession session, PluginDescriptor descriptor, Console console) {
        this.next = next;
        this.session = session;
        this.descriptor = descriptor;
        this.console = console;
    }

    /**
     * Hands over one execution of the goal, and adds a listener if none of this plugin is the first one. Several can be
     * added at the same moment. The first one that Maven calls does the work.
     */
    static void register(
            Map<String, Object> pluginContext,
            MavenSession session,
            MojoExecution execution,
            boolean takesPart,
            Console console) {
        PluginDescriptor descriptor = execution.getMojoDescriptor().getPluginDescriptor();
        List<Object> entries = new ArrayList<>(entries(pluginContext));
        entries.add(Map.of(VERSION, descriptor.getVersion(), TAKES_PART, takesPart, EXECUTION, execution));
        pluginContext.put(EXECUTIONS, entries);
        ExecutionListener first = session.getRequest().getExecutionListener();
        if (!isOfThePlugin(first)) {
            session.getRequest().setExecutionListener((ExecutionListener) Proxy.newProxyInstance(
                    ExecutionListener.class.getClassLoader(),
                    new Class<?>[] {ExecutionListener.class},
                    new EndOfBuild(first, session, descriptor, console)));
        }
    }

    /** Compares the names, because Maven can have loaded the class twice. */
    private static boolean isOfThePlugin(ExecutionListener listener) {
        return listener != null
                && Proxy.isProxyClass(listener.getClass())
                && Proxy.getInvocationHandler(listener).getClass().getName().equals(EndOfBuild.class.getName());
    }

    private static List<?> entries(Map<String, Object> pluginContext) {
        return (List<?>) pluginContext.getOrDefault(EXECUTIONS, List.of());
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] arguments) throws Throwable {
        if (method.getDeclaringClass() == Object.class) {
            return method.invoke(this, arguments);
        }
        if (method.getName().equals("sessionEnded")) {
            end();
        }
        if (next == null) {
            return null;
        }
        try {
            return method.invoke(next, arguments);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    /** Adds every failure to the result of the session, from which Maven's own listener reads it afterwards. */
    private void end() {
        try {
            Map<String, Object> context = session.getPluginContext(descriptor, session.getTopLevelProject());
            if (context.putIfAbsent(DONE, Boolean.TRUE) == null) {
                publish();
            }
        } catch (PublicationFailure e) {
            fail(e.getMessage());
        } catch (Throwable e) {
            // The message of the publication itself may have failed, so this one is short and needs little.
            fail("Step \"publish the SBOMs\" failed because of an unexpected error: " + Unexpected.classAndPlace(e)
                    + ". The lines above show which SBOMs PIA has accepted. An SBOM whose sending has begun may have"
                    + " been stored.");
        }
    }

    private void fail(String message) {
        session.getResult().addException(new MojoFailureException(message));
    }

    private void publish() throws PublicationFailure {
        boolean allSucceeded = !session.getResult().hasExceptions()
                && session.getProjects().stream()
                        .allMatch(project -> session.getResult().getBuildSummary(project) instanceof BuildSuccess);
        Map<String, Set<String>> versions = versions();
        if (versions.size() > 1) {
            if (somebodyTakesPart()) {
                if (allSucceeded) {
                    throw Publication.severalVersions(versions);
                }
                Publication.buildHasFailed(console);
            }
            return;
        }
        new Publication(build(), console).run(allSucceeded);
    }

    /** All entries with their projects, in Maven's build order. */
    private List<Map.Entry<MavenProject, Map<?, ?>>> all() {
        List<Map.Entry<MavenProject, Map<?, ?>>> all = new ArrayList<>();
        for (MavenProject project : session.getProjects()) {
            for (Object entry : entries(session.getPluginContext(descriptor, project))) {
                all.add(Map.entry(project, (Map<?, ?>) entry));
            }
        }
        return all;
    }

    private Map<String, Set<String>> versions() {
        Map<String, Set<String>> versions = new TreeMap<>();
        all().forEach(each -> versions.computeIfAbsent(
                        String.valueOf(each.getValue().get(VERSION)), version -> new TreeSet<>())
                .add(each.getKey().getGroupId() + ":" + each.getKey().getArtifactId()));
        return versions;
    }

    private boolean somebodyTakesPart() {
        return all().stream()
                .anyMatch(each -> !Boolean.FALSE.equals(each.getValue().get(TAKES_PART)));
    }

    private Build build() {
        List<ProjectSettings> executions = new ArrayList<>();
        List<Problem> warnings = new ArrayList<>();
        Map<MavenProject, List<KnownProject>> withTheGoal = new HashMap<>();
        for (Map.Entry<MavenProject, Map<?, ?>> each : all()) {
            MojoExecution execution = (MojoExecution) each.getValue().get(EXECUTION);
            Options options = new Options(each.getKey(), session, execution, System.getenv());
            ProjectSettings settings = options.settings();
            executions.add(settings);
            withTheGoal
                    .computeIfAbsent(each.getKey(), project -> new ArrayList<>())
                    .add(options.withTheGoal(settings));
        }
        List<KnownProject> projects = new ArrayList<>();
        for (MavenProject project : session.getAllProjects()) {
            boolean goalRuns = withTheGoal.containsKey(project);
            boolean inThisBuild = session.getProjects().contains(project);
            List<Options> places =
                    Options.ofAllPlaces(project, session, descriptor.getMojo(PublishSbomMojo.GOAL), System.getenv());
            KnownProject known = KnownProject.together(
                    goalRuns
                            ? withTheGoal.get(project)
                            : places.stream()
                                    .map(place -> place.withoutTheGoal(inThisBuild))
                                    .toList());
            projects.add(known);
            if (!known.skip().isOn()) {
                warnings.addAll(places.get(0).propertiesWithoutEffect());
                if (!goalRuns) {
                    places.forEach(place -> warnings.addAll(place.unknownElements()));
                }
            }
        }
        Path root = RootProject.folder(session).orElseGet(() -> RealPath.of(Path.of("")));
        return new Build(
                executions,
                projects,
                root,
                RootProject.isNotInThisBuild(session),
                RootProject.leftOutModules(session),
                session.isOffline(),
                ArtifactUtils::isSnapshot,
                warnings,
                new Connections(root));
    }

    /** Creates what opens connections, with the limits of the configuration. */
    private final class Connections implements Build.Connector {
        private final Path root;

        Connections(Path root) {
            this.root = root;
        }

        @Override
        public TokenSource tokenSource(ConnectionSettings connection) {
            // A relative path starts at the POM with which Maven was started, whatever its project is.
            File pom = session.getRequest().getPom();
            Path start = pom == null ? root : RealPath.of(pom.toPath()).getParent();
            return TokenSource.choose(
                    Optional.of(connection.tokenSource().value()).filter(way -> !way.isEmpty()),
                    System.getenv(),
                    start,
                    transport(connection),
                    connection.allowHttpOnLoopback().isOn());
        }

        @Override
        public PiaClient client(ConnectionSettings connection, TokenSource source) {
            Transport transport = transport(connection);
            String endpoint = connection.endpoint().value();
            ProxyLogin.allowBasic(Stream.concat(Stream.of(URI.create(endpoint)), source.service().stream())
                    .flatMap(address -> transport.proxy(address).stream())
                    .toList());
            return new PiaClient(endpoint, transport);
        }

        private Transport transport(ConnectionSettings connection) {
            return new Transport(
                    connection.connectLimit(),
                    connection.answerLimit(),
                    address -> MavenProxy.of(session.getRepositorySession(), address));
        }
    }
}
