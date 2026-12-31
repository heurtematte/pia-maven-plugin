package org.eclipse.csi.pia.maven;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.InputLocation;
import org.apache.maven.model.InputSource;
import org.apache.maven.model.Profile;
import org.apache.maven.project.MavenProject;
import org.eclipse.csi.pia.publish.OptionValue.Origin;
import org.eclipse.csi.pia.sbom.RealPath;

/**
 * The POM of a project, as opposed to its parent POMs. It is the one in which the artifactId is written, because no
 * project can inherit this element. This stays right if another plugin has replaced the original model or the POM file
 * (research.md, R3).
 */
final class OwnPom {
    private final MavenProject project;
    private final Optional<InputSource> source;

    OwnPom(MavenProject project) {
        this.project = project;
        this.source = source(project.getModel().getLocation("artifactId"));
    }

    /** Maven's lists and raw configurations hand over the place of a value as an {@code Object}. */
    private static Optional<InputSource> source(Object location) {
        return location instanceof InputLocation place ? Optional.ofNullable(place.getSource()) : Optional.empty();
    }

    /** Says whether the project itself has written a value at this place. */
    Origin origin(Object location) {
        Optional<InputSource> written = source(location);
        if (written.isEmpty()) {
            return source.isEmpty() ? Origin.UNKNOWN : Origin.INHERITED;
        }
        return source.filter(own -> isSame(own, written.get())).isPresent() ? Origin.OWN_POM : Origin.INHERITED;
    }

    private static boolean isSame(InputSource one, InputSource other) {
        return Objects.equals(one.getLocation(), other.getLocation())
                && Objects.equals(one.getModelId(), other.getModelId());
    }

    /** Names a place in a POM for a message, without the version of the POM, which Maven may not have replaced. */
    static String place(Object location) {
        Optional<String> id = source(location).map(InputSource::getModelId);
        if (id.isEmpty()) {
            return "a place that Maven does not name";
        }
        String[] parts = id.get().split(":");
        return "POM " + (parts.length > 1 ? parts[0] + ":" + parts[1] : id.get()) + ", line "
                + ((InputLocation) location).getLineNumber();
    }

    /**
     * Finds the active profile of {@code settings.xml} that sets a property. Maven prefers it to every POM, but if a POM
     * sets the property too, Maven names the line of this POM.
     */
    Optional<String> settingsProfile(MavenSession session, String property) {
        List<String> active = project.getInjectedProfileIds().getOrDefault("external", List.of());
        return session.getRequest().getProfiles().stream()
                .filter(profile -> active.contains(profile.getId()))
                .filter(profile -> profile.getProperties().containsKey(property))
                .map(Profile::getId)
                .reduce((first, last) -> last);
    }

    /** The POM file, which another plugin may have moved for Maven. */
    Optional<Path> file() {
        return source.map(InputSource::getLocation)
                .flatMap(OwnPom::existingFile)
                .or(() -> Optional.ofNullable(project.getFile()).map(File::toPath));
    }

    /** The real path of the folder that contains the POM. Nothing for a project that exists only in memory. */
    Optional<Path> folder() {
        return file().map(Path::toAbsolutePath).map(Path::getParent).map(RealPath::of);
    }

    private static Optional<Path> existingFile(String location) {
        try {
            Path file = Path.of(location);
            return file.isAbsolute() && Files.isRegularFile(file) ? Optional.of(file) : Optional.empty();
        } catch (InvalidPathException e) {
            return Optional.empty(); // Maven's own POM has the address of an entry in a JAR.
        }
    }
}
