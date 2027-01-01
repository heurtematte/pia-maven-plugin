package org.eclipse.csi.pia.publish;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.eclipse.csi.pia.publish.ProjectSettings.Project;

/**
 * What the plugin needs to know about every project, also about one in which the goal does not run, or which this build
 * leaves out. An SBOM can belong to it, and its options can then hold the SBOM back (FR-004, FR-008).
 *
 * @param project the project
 * @param folder the folder of its own POM. A project that exists only in memory has none, and owns nothing
 * @param buildFolder its build folder
 * @param inThisBuild whether this build contains the project
 * @param skip whether its SBOMs are left out
 * @param skipSnapshots whether those with a SNAPSHOT version are left out
 * @param problems the wrong values of these two options, if the goal does not run in the project
 */
public record KnownProject(
        Project project,
        Optional<Path> folder,
        Path buildFolder,
        boolean inThisBuild,
        OptionValue skip,
        OptionValue skipSnapshots,
        List<Problem> problems) {
    /**
     * Puts together what several places in one project say: an option is on if it is on in one of them. If the project
     * is skipped, nothing in it is a problem.
     *
     * @param same the same project, read for each place. At least one
     * @return the project
     */
    public static KnownProject together(List<KnownProject> same) {
        KnownProject first = same.get(0);
        OptionValue skip = on(first.skip, same.stream().map(KnownProject::skip));
        return new KnownProject(
                first.project,
                first.folder,
                first.buildFolder,
                first.inThisBuild,
                skip,
                on(first.skipSnapshots, same.stream().map(KnownProject::skipSnapshots)),
                skip.isOn()
                        ? List.of()
                        : same.stream().flatMap(each -> each.problems.stream()).toList());
    }

    private static OptionValue on(OptionValue first, Stream<OptionValue> all) {
        return all.filter(OptionValue::isOn).findFirst().orElse(first);
    }
}
