package org.eclipse.csi.pia.publish;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import org.eclipse.csi.pia.publish.OptionValue.Origin;

/**
 * What one execution of the goal knows about its project. If the goal runs twice in a project, there are two of them,
 * and {@link #together} puts them together.
 *
 * @param project the project
 * @param folder the folder of its own POM
 * @param buildFolder its build folder
 * @param position its place in the build
 * @param directCall whether the command line names the goal
 * @param named whether a POM of the project names the plugin
 * @param pluginVersion the version of the plugin that has run
 * @param skip the option that comes before all others
 * @param enabled whether a build publishes
 * @param skipSnapshots whether SNAPSHOT versions are left out
 * @param dryRun whether nothing is sent
 * @param latest the latest flag for the SBOMs that the project selects
 * @param productName the product name for them
 * @param productVersion the product version for them
 * @param entries the list of SBOMs. Empty if the option {@code sboms} is not set
 * @param connection how to reach PIA
 * @param problems what is wrong in the configuration apart from these values, such as a name that nobody knows
 */
public record ProjectSettings(
        Project project,
        Path folder,
        Path buildFolder,
        Position position,
        boolean directCall,
        boolean named,
        String pluginVersion,
        OptionValue skip,
        OptionValue enabled,
        OptionValue skipSnapshots,
        OptionValue dryRun,
        OptionValue latest,
        OptionValue productName,
        OptionValue productVersion,
        List<SbomEntry> entries,
        ConnectionSettings connection,
        List<Problem> problems) {
    /**
     * The coordinates of a project.
     *
     * @param groupId the groupId
     * @param artifactId the artifactId
     * @param version the version
     */
    public record Project(String groupId, String artifactId, String version) {
        @Override
        public String toString() {
            return groupId + ":" + artifactId;
        }
    }

    /** The place of a project in the build. It decides which entries of its list count (FR-013, FR-014). */
    public enum Position {
        /** The root project, without a module. */
        SINGLE,
        /** The root project, with modules. */
        ROOT,
        /** Every other project. */
        MODULE
    }

    /**
     * Tells whether this execution would publish, or could be meant to.
     *
     * @return true if the goal was called directly or is enabled, and the project is not skipped
     */
    public boolean mayPublish() {
        return !skip.isOn() && (directCall ? named : enabled.mayBeOn());
    }

    /**
     * Tells whether this execution would publish or make a dry run, or could be meant to.
     *
     * @return false if it makes no difference to the build
     */
    public boolean mayTakePart() {
        return mayPublish() || !skip.isOn() && dryRun.mayBeOn() && (!directCall || named);
    }

    /** The entries of the list that count for this project, without the default. */
    List<SbomEntry> countingEntries() {
        return entries.stream()
                .flatMap(entry -> entry.counting(position).stream())
                .toList();
    }

    /**
     * Tells whether the project asks for an SBOM.
     *
     * @return false for a root project with modules that has no list, and for a module whose own POM names no SBOM
     */
    public boolean selectsSomething() {
        return position == Position.SINGLE || !countingEntries().isEmpty();
    }

    /**
     * Puts the executions of each project together: {@code skip}, {@code skipSnapshots} and {@code dryRun} are on for
     * all of them if they are on for one.
     */
    static List<ProjectSettings> together(List<ProjectSettings> executions) {
        List<ProjectSettings> result = new ArrayList<>();
        for (ProjectSettings each : executions) {
            List<ProjectSettings> same = executions.stream()
                    .filter(other -> other.project.equals(each.project) && other.folder.equals(each.folder))
                    .toList();
            result.add(each.with(
                    on(each, same, ProjectSettings::skip),
                    on(each, same, ProjectSettings::skipSnapshots),
                    on(each, same, ProjectSettings::dryRun)));
        }
        return result;
    }

    private static OptionValue on(
            ProjectSettings each, List<ProjectSettings> same, Function<ProjectSettings, OptionValue> option) {
        return same.stream().map(option).filter(OptionValue::isOn).findFirst().orElse(option.apply(each));
    }

    /** A wrong value that another execution makes good stays a problem. It is already in the list of problems. */
    private ProjectSettings with(OptionValue newSkip, OptionValue newSkipSnapshots, OptionValue newDryRun) {
        return new ProjectSettings(
                project,
                folder,
                buildFolder,
                position,
                directCall,
                named,
                pluginVersion,
                newSkip,
                enabled,
                newSkipSnapshots,
                newDryRun,
                latest,
                productName,
                productVersion,
                entries,
                connection,
                problems);
    }

    /**
     * Chooses the executions that take part in the publication.
     *
     * @param all all executions, {@linkplain #together put together}
     * @return those that publish. If there is none, but a dry run, all that are not skipped
     */
    static List<ProjectSettings> takingPart(List<ProjectSettings> all) {
        List<ProjectSettings> publishing =
                all.stream().filter(ProjectSettings::mayPublish).toList();
        if (!publishing.isEmpty() || all.stream().noneMatch(ProjectSettings::mayTakePart)) {
            return publishing;
        }
        return all.stream()
                .filter(each -> !each.skip.isOn() && (!each.directCall || each.named))
                .toList();
    }

    /** Everything that is wrong in the values of this project, whether it takes part or not (maven-goal.md, rule 8). */
    List<Problem> allProblems() {
        List<Problem> all = new ArrayList<>(problems);
        Stream.of(skip, enabled, skipSnapshots, dryRun, latest)
                .filter(value -> !value.isOnOrOff())
                .map(OptionValue::neitherOnNorOff)
                .forEach(all::add);
        // An inherited name or version is ignored, whatever it contains (FR-010).
        Stream.of(productName, productVersion)
                .filter(value -> value.origin() != Origin.INHERITED)
                .flatMap(value -> value.problem().stream())
                .forEach(all::add);
        connection.problems().forEach(all::add);
        entries.stream().flatMap(entry -> entry.problems(this)).forEach(all::add);
        return all;
    }
}
