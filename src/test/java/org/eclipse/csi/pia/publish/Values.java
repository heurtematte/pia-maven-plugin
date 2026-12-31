package org.eclipse.csi.pia.publish;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.eclipse.csi.pia.publish.OptionValue.Gap;
import org.eclipse.csi.pia.publish.OptionValue.Origin;
import org.eclipse.csi.pia.publish.ProjectSettings.Position;
import org.eclipse.csi.pia.publish.ProjectSettings.Project;

/** Option values and the settings of a project, as the package {@code maven} hands them over. */
final class Values {
    static final String ENDPOINT = "https://pia.example.org";
    static final String AUDIENCE = "pia.example.org";

    private Values() {}

    static OptionValue value(String name, String text, Origin origin) {
        String place = switch (origin) {
            case COMMAND_LINE -> "command line";
            case OWN_POM -> "POM org.example:my-product, line 7";
            case INHERITED -> "POM org.example:parent, line 9";
            case UNKNOWN -> "a place that Maven does not name";
            case ENVIRONMENT -> "environment variable PIA_" + name.toUpperCase(java.util.Locale.ROOT);
            case DEFAULT -> "default of the plugin";
        };
        return new OptionValue(name, text, origin, place, Gap.NONE);
    }

    static OptionValue own(String name, String text) {
        return value(name, text, Origin.OWN_POM);
    }

    static OptionValue byDefault(String name, String text) {
        return value(name, text, Origin.DEFAULT);
    }

    static OptionValue incomplete(String name, Origin origin, Gap gap) {
        return new OptionValue(name, "", origin, value(name, "", origin).place(), gap);
    }

    static ConnectionSettings connection() {
        return connection(own("endpoint", ENDPOINT));
    }

    /** The connection of a project that sets only what it needs, with some other values. */
    static ConnectionSettings connection(OptionValue... others) {
        return new ConnectionSettings(
                choose("endpoint", ENDPOINT, others),
                choose("audience", AUDIENCE, others),
                choose("tokenSource", "", others),
                choose("connectTimeoutSeconds", "10", others),
                choose("answerTimeoutSeconds", "120", others),
                choose("allowHttpOnLoopback", "false", others));
    }

    private static OptionValue choose(String name, String usual, OptionValue... others) {
        for (OptionValue other : others) {
            if (other.name().equals(name)) {
                return other;
            }
        }
        boolean required = name.equals("endpoint") || name.equals("audience");
        return required ? own(name, usual) : byDefault(name, usual);
    }

    /** The same projects as every build knows them, without another one. */
    static List<KnownProject> known(List<ProjectSettings> projects) {
        return projects.stream().map(each -> known(each, true)).distinct().toList();
    }

    static KnownProject known(ProjectSettings project, boolean inThisBuild) {
        return new KnownProject(
                project.project(),
                Optional.of(project.folder()),
                project.buildFolder(),
                inThisBuild,
                project.skip(),
                project.skipSnapshots(),
                List.of());
    }

    static Build build(List<ProjectSettings> projects, Path root) {
        return build(projects, known(projects), root);
    }

    static Build build(List<ProjectSettings> projects, List<KnownProject> known, Path root) {
        return new Build(
                projects,
                known,
                root,
                Optional.empty(),
                List.of(),
                false,
                version -> version.endsWith("-SNAPSHOT"),
                List.of(),
                null);
    }

    static SbomEntry entry(int line, OptionValue... values) {
        return new SbomEntry(
                find("file", values),
                find("productName", values),
                find("productVersion", values),
                find("latest", values),
                Origin.OWN_POM,
                "POM org.example:my-product, line " + line,
                1);
    }

    private static Optional<OptionValue> find(String name, OptionValue... values) {
        return List.of(values).stream()
                .filter(value -> value.name().equals(name))
                .findFirst();
    }

    /** A project that publishes, called {@code my-product} in the version 1.1.0. */
    static final class Settings {
        private final Path folder;
        private String artifactId = "my-product";
        private Path buildFolder;
        private OptionValue skip = byDefault("skip", "false");
        private Position position = Position.SINGLE;
        private OptionValue skipSnapshots = byDefault("skipSnapshots", "false");
        private OptionValue dryRun = byDefault("dryRun", "false");
        private OptionValue latest = byDefault("latest", "true");
        private OptionValue productName = byDefault("productName", "");
        private OptionValue productVersion = byDefault("productVersion", "");
        private String version = "1.1.0";
        private List<SbomEntry> entries = List.of();
        private ConnectionSettings connection = Values.connection();

        Settings(Path folder) {
            this.folder = folder;
            this.buildFolder = folder.resolve("target");
        }

        Settings named(String newArtifactId) {
            artifactId = newArtifactId;
            return this;
        }

        Settings buildFolder(Path newBuildFolder) {
            buildFolder = newBuildFolder;
            return this;
        }

        Settings position(Position newPosition) {
            position = newPosition;
            return this;
        }

        Settings version(String newVersion) {
            version = newVersion;
            return this;
        }

        Settings connection(OptionValue... values) {
            connection = Values.connection(values);
            return this;
        }

        Settings entries(SbomEntry... newEntries) {
            entries = List.of(newEntries);
            return this;
        }

        /** Sets an option of the project itself. */
        Settings with(OptionValue option) {
            switch (option.name()) {
                case "skip" -> skip = option;
                case "skipSnapshots" -> skipSnapshots = option;
                case "dryRun" -> dryRun = option;
                case "latest" -> latest = option;
                case "productName" -> productName = option;
                case "productVersion" -> productVersion = option;
                default -> throw new IllegalArgumentException(option.name());
            }
            return this;
        }

        ProjectSettings build() {
            return new ProjectSettings(
                    new Project("org.example", artifactId, version),
                    folder,
                    buildFolder,
                    position,
                    true,
                    true,
                    "1.0.0",
                    skip,
                    byDefault("enabled", "false"),
                    skipSnapshots,
                    dryRun,
                    latest,
                    productName,
                    productVersion,
                    entries,
                    connection,
                    List.of());
        }
    }
}
