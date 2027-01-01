package org.eclipse.csi.pia.publish;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.eclipse.csi.pia.publish.OptionValue.Origin;
import org.eclipse.csi.pia.publish.ProjectSettings.Position;
import org.eclipse.csi.pia.sbom.FilePattern;
import org.eclipse.csi.pia.text.Text;

/**
 * One {@code <sbom>} in the list of a project, before the plugin looks for its file.
 *
 * @param file a path or a pattern
 * @param productName the product name for this SBOM
 * @param productVersion the product version for this SBOM
 * @param latest the latest flag for this SBOM
 * @param origin the kind of place where the entry is written
 * @param place the POM and the line of the entry, for a message
 * @param column the column of the entry, because two entries can stand in one line
 */
public record SbomEntry(
        Optional<OptionValue> file,
        Optional<OptionValue> productName,
        Optional<OptionValue> productVersion,
        Optional<OptionValue> latest,
        Origin origin,
        String place,
        int column) {
    /** The names of the elements in an entry. */
    public static final List<String> ELEMENTS = List.of("file", "productName", "productVersion", "latest");

    /** In a module, only an entry of its own POM counts. A file can also be written there without the entry. */
    private boolean isOwn() {
        return origin == Origin.OWN_POM || file.filter(SbomEntry::isOwn).isPresent();
    }

    private static boolean isOwn(OptionValue value) {
        return value.origin() == Origin.OWN_POM;
    }

    /** Maven names no place, so nobody can tell whether the module has written the entry itself. */
    private boolean isOfAnUnknownPlace() {
        return !isOwn()
                && (origin == Origin.UNKNOWN
                        || file.filter(value -> value.origin() == Origin.UNKNOWN)
                                .isPresent());
    }

    /**
     * What counts of the entry in a project.
     *
     * @param position the place of the project in the build
     * @return the entry. For a module, without the file and the flag that it inherits, or nothing if all of it is
     *     inherited. The selection passes over inherited names and versions itself, in every project
     */
    Optional<SbomEntry> counting(Position position) {
        if (position != Position.MODULE) {
            return Optional.of(this);
        }
        if (!isOwn()) {
            return Optional.empty();
        }
        return Optional.of(new SbomEntry(
                file.filter(SbomEntry::isOwn),
                productName,
                productVersion,
                latest.filter(SbomEntry::isOwn),
                origin,
                place,
                column));
    }

    /**
     * Finds what is wrong in the entry itself, whatever its files are.
     *
     * @param project the project whose list contains the entry
     * @return the problems. An inherited value of a module is none (FR-013)
     */
    Stream<Problem> problems(ProjectSettings project) {
        if (project.position() == Position.MODULE && isOfAnUnknownPlace()) {
            return Stream.of(new Problem(
                    "Option sboms of " + project.project(),
                    "",
                    "Maven does not say where an entry of this list was written, so the plugin cannot tell whether the"
                            + " module selects it itself. " + OptionValue.WITHOUT_PLACES,
                    "Publish with a separate POM that selects the files and sets their names and versions."));
        }
        return counting(project.position()).stream().flatMap(entry -> entry.ownProblems(project));
    }

    private Stream<Problem> ownProblems(ProjectSettings project) {
        Stream<Problem> noFile = file.isEmpty() && project.position() != Position.SINGLE
                ? Stream.of(new Problem(
                        "Element <sbom>",
                        place,
                        project.position() == Position.MODULE
                                ? "it names no file in the POM of this module. An inherited one does not count"
                                : "it names no file",
                        "Add <file> with the path of the SBOM or with a pattern."))
                : Stream.empty();
        Stream<Problem> incomplete = Stream.concat(
                        file.stream(),
                        Stream.of(productName, productVersion)
                                .flatMap(Optional::stream)
                                .filter(SbomEntry::isOwn))
                .flatMap(value -> value.problem().stream());
        Stream<Problem> leadsOut = pattern()
                .filter(pattern -> pattern.leadsOutOf(project.folder()))
                .map(pattern -> file.get()
                        .wrong(
                                "the pattern " + Text.name(file.get().value())
                                        + " leads out of the folder of the project",
                                "Write the path of each file outside of this folder into a <file> of its own."))
                .stream();
        Stream<Problem> wrongFlag =
                latest.filter(value -> !value.isOnOrOff()).map(OptionValue::neitherOnNorOff).stream();
        return Stream.of(noFile, incomplete, leadsOut, wrongFlag).flatMap(problems -> problems);
    }

    /** The pattern in {@code <file>}, or nothing if it is a path or has a problem. */
    Optional<FilePattern> pattern() {
        return file.filter(value -> value.problem().isEmpty())
                .map(OptionValue::value)
                .filter(FilePattern::isPattern)
                .map(FilePattern::new);
    }
}
