package org.eclipse.csi.pia.maven;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Model;
import org.apache.maven.model.io.xpp3.MavenXpp3Reader;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.util.xml.pull.XmlPullParserException;
import org.eclipse.csi.pia.publish.ProjectSettings.Position;
import org.eclipse.csi.pia.sbom.RealPath;
import org.eclipse.csi.pia.text.Text;

/** Finds the root project of a build, and whether its list of SBOMs counts (research.md, R4). */
final class RootProject {
    /** The goal of this plugin in the command, by its prefix or by its coordinates. */
    private static final Pattern THIS_GOAL =
            Pattern.compile("(pia|org\\.eclipse\\.csi:pia-maven-plugin(:[^:@]+)?):publish-sbom(@.*)?");

    private RootProject() {}

    static Position position(MavenSession session, MavenProject project) {
        if (!project.equals(session.getTopLevelProject())
                || isNotInThisBuild(session).isPresent()) {
            return Position.MODULE;
        }
        return project.getModel().getModules().isEmpty() ? Position.SINGLE : Position.ROOT;
    }

    /**
     * Says why the list of the root project does not count. Maven treats a module that is started in its own folder as
     * the root of the build, and hands it the list that its parent POM contains.
     *
     * @return a reason that fits behind "because", or nothing if this build contains the root project
     */
    static Optional<String> isNotInThisBuild(MavenSession session) {
        MavenProject top = session.getTopLevelProject();
        if (!top.isExecutionRoot()) {
            return Optional.of("this build leaves out "
                    + session.getAllProjects().stream()
                            .filter(MavenProject::isExecutionRoot)
                            .map(RootProject::name)
                            .findFirst()
                            .orElse("the root project"));
        }
        return aggregator(top)
                .map(pom -> name(top) + " is a module of another project (" + Text.name(relative(top, pom)) + ")");
    }

    /** The folder from which Maven was started, also if this build leaves out its project. */
    static Optional<Path> folder(MavenSession session) {
        return Stream.concat(
                        session.getAllProjects().stream().filter(MavenProject::isExecutionRoot),
                        Stream.of(session.getTopLevelProject()))
                .flatMap(project -> new OwnPom(project).folder().stream())
                .findFirst();
    }

    /**
     * Finds the modules without which an SBOM of the whole product may be incomplete.
     *
     * @return their names. None if the command names only this goal, because the SBOMs then come from another build
     */
    static List<String> leftOutModules(MavenSession session) {
        List<String> goals = session.getGoals();
        if (!goals.isEmpty()
                && goals.stream().allMatch(goal -> THIS_GOAL.matcher(goal).matches())) {
            return List.of();
        }
        MavenProject top = session.getTopLevelProject();
        Stream<String> known = session.getAllProjects().stream()
                .filter(project -> !project.isExecutionRoot())
                .filter(project -> !session.getProjects().contains(project))
                .map(RootProject::name);
        // With -N, Maven does not even read the POMs of the modules.
        Stream<String> unread = session.getRequest().isRecursive()
                ? Stream.empty()
                : top.getModel().getModules().stream().map(Text::name);
        return Stream.concat(known, unread).toList();
    }

    private static String name(MavenProject project) {
        return project.getGroupId() + ":" + project.getArtifactId();
    }

    private static String relative(MavenProject project, Path pom) {
        Path folder = new OwnPom(project).folder().orElseThrow();
        return Objects.equals(folder.getRoot(), pom.getRoot())
                ? folder.relativize(pom).toString().replace('\\', '/')
                : pom.toString();
    }

    /** Looks for a POM that names the project as a module: a parent POM, or a {@code pom.xml} in a folder above. */
    private static Optional<Path> aggregator(MavenProject project) {
        OwnPom own = new OwnPom(project);
        if (own.folder().isEmpty()) {
            return Optional.empty();
        }
        Path folder = own.folder().get();
        Path file = RealPath.of(own.file().orElseThrow());
        Set<Path> parents = new HashSet<>();
        for (MavenProject parent = project.getParent(); parent != null; parent = parent.getParent()) {
            Optional<Path> pom = new OwnPom(parent).file();
            if (parent.getFile() == null || pom.isEmpty()) {
                continue; // It comes from a repository.
            }
            // Maven has replaced the properties in the effective modules. The file also has those of every profile.
            Set<String> modules = new HashSet<>(parent.getModel().getModules());
            read(pom.get()).ifPresent(model -> modules.addAll(ofProfiles(model)));
            if (names(modules, pom.get().toAbsolutePath().getParent(), folder, file)) {
                return Optional.of(RealPath.of(pom.get()));
            }
            parents.add(RealPath.of(pom.get()));
        }
        for (Path above = folder.getParent(); above != null; above = above.getParent()) {
            Path pom = above.resolve("pom.xml");
            if (Files.isRegularFile(pom) && !parents.contains(RealPath.of(pom))) {
                Set<String> modules = new HashSet<>();
                read(pom).ifPresent(model -> {
                    modules.addAll(model.getModules());
                    modules.addAll(ofProfiles(model));
                });
                if (names(modules, above, folder, file)) {
                    return Optional.of(pom);
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<Model> read(Path pom) {
        try (InputStream file = Files.newInputStream(pom)) {
            return Optional.of(new MavenXpp3Reader().read(file, false));
        } catch (IOException | XmlPullParserException e) {
            return Optional.empty(); // Maven could not build it either.
        }
    }

    /** Also the profiles that are not active now. */
    private static List<String> ofProfiles(Model model) {
        return model.getProfiles().stream()
                .flatMap(profile -> profile.getModules().stream())
                .toList();
    }

    private static boolean names(Collection<String> modules, Path aggregator, Path folder, Path file) {
        return modules.stream().anyMatch(module -> names(module, aggregator, folder, file));
    }

    /**
     * A module is a folder or a POM file. In its folder, only the usual {@code pom.xml} is the module, so a separate POM
     * next to it is not.
     */
    private static boolean names(String module, Path aggregator, Path folder, Path file) {
        try {
            Path named = aggregator.resolve(module.replace('\\', '/')).normalize();
            if (module.contains("${")) {
                Pattern pattern = withAnyValues(named.toString());
                return Stream.of(folder, file)
                        .anyMatch(own -> pattern.matcher(own.toString()).matches());
            }
            if (!Files.isDirectory(named)) {
                return RealPath.of(named).equals(file);
            }
            Path pom = named.resolve("pom.xml");
            return Files.exists(pom)
                    ? RealPath.of(pom).equals(file)
                    : RealPath.of(named).equals(folder); // The POM has another notation than XML.
        } catch (InvalidPathException e) {
            return false;
        }
    }

    /** Nobody has replaced the properties here, so each one stands for any text. */
    private static Pattern withAnyValues(String path) {
        return Pattern.compile(
                Stream.of(path.split("\\$\\{[^}]*}", -1)).map(Pattern::quote).collect(Collectors.joining(".*")));
    }
}
