package org.eclipse.csi.pia.publish;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.eclipse.csi.pia.publish.OptionValue.Gap;
import org.eclipse.csi.pia.publish.OptionValue.Origin;
import org.eclipse.csi.pia.publish.ProjectSettings.Position;
import org.eclipse.csi.pia.publish.ProjectSettings.Project;
import org.eclipse.csi.pia.publish.SelectedSbom.State;
import org.eclipse.csi.pia.sbom.FilePattern;
import org.eclipse.csi.pia.sbom.RealPath;
import org.eclipse.csi.pia.sbom.SbomProblem;
import org.eclipse.csi.pia.text.Text;

/**
 * Turns the entries of the projects into SBOMs with their final values, and applies the rules that come before the first
 * token (data-model.md, "Selected SBOM"). It collects all problems and never stops at the first one.
 */
final class Selection {
    /** The file that the CycloneDX Maven plugin writes into the build folder. */
    private static final String DEFAULT_FILE = "bom.json";

    /** What a single project selects without a list. */
    private static final SbomEntry DEFAULT_ENTRY = new SbomEntry(
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Origin.DEFAULT,
            "default of the plugin",
            0);

    private final Build build;
    private final List<ProjectSettings> projects;
    private final List<SelectedSbom> sboms = new ArrayList<>();
    private final List<Problem> problems = new ArrayList<>();

    /** The values of each entry so far, by project and place. Several executions can share one entry. */
    private final Map<String, Map<String, String>> known = new HashMap<>();

    /** The SBOMs that are left out if their final version is a SNAPSHOT version. */
    private final Set<SelectedSbom> withoutSnapshots = new HashSet<>();

    /** The inherited names and versions that an SBOM would get if a project inherited them, by option and place. */
    private final Map<String, OptionValue> ignored = new LinkedHashMap<>();

    private Optional<SelectedSbom> beingChecked = Optional.empty();

    /** A name or a version of a product, with what the messages say about it. */
    private enum Value {
        NAME("name", "artifactId", ProjectSettings::productName, SbomEntry::productName, Project::artifactId),
        VERSION("version", "version", ProjectSettings::productVersion, SbomEntry::productVersion, Project::version);

        private final String word;
        private final String wordInProject;
        private final Function<ProjectSettings, OptionValue> option;
        private final Function<SbomEntry, Optional<OptionValue>> element;
        private final Function<Project, String> ofProject;

        Value(
                String word,
                String wordInProject,
                Function<ProjectSettings, OptionValue> option,
                Function<SbomEntry, Optional<OptionValue>> element,
                Function<Project, String> ofProject) {
            this.word = word;
            this.wordInProject = wordInProject;
            this.option = option;
            this.element = element;
            this.ofProject = ofProject;
        }
    }

    /**
     * Prepares a selection.
     *
     * @param build what Maven knows about the run
     * @param projects the executions that take part
     */
    Selection(Build build, List<ProjectSettings> projects) {
        this.build = build;
        this.projects = projects;
    }

    /** Selects and checks the SBOMs. After an error that nobody has foreseen, the other methods say how far it came. */
    void run() {
        if (projects.stream()
                .noneMatch(each -> each.selectsSomething()
                        || each.entries().stream()
                                .anyMatch(
                                        entry -> entry.problems(each).findAny().isPresent()))) {
            problems.add(nothingSelected());
        }
        add(position -> position != Position.MODULE);
        add(position -> position == Position.MODULE);
        // An SBOM that is left out because of skip is already in its final state. Nothing about it is a problem.
        List<SelectedSbom> counting =
                sboms.stream().filter(sbom -> sbom.state() == State.FOUND).toList();
        List<SelectedSbom> different = refuseTwice(
                counting,
                sbom -> sbom.file().toString(),
                sbom -> "this is the same file",
                "Select each file only once.");
        for (SelectedSbom sbom : counting) {
            beingChecked = Optional.of(sbom);
            check(sbom);
        }
        beingChecked = Optional.empty();
        refuseTwice(
                different,
                sbom -> sbom.state() == State.FOUND ? "" : sbom.product(),
                sbom -> "both would be published as " + sbom.product(),
                "Give each SBOM a name of its own with <productName>.");
    }

    List<SelectedSbom> sboms() {
        return sboms;
    }

    /** The projects that select an SBOM. Only they need an address, and the same one. */
    List<ProjectSettings> selecting() {
        return projects.stream().filter(ProjectSettings::selectsSomething).toList();
    }

    List<Problem> problems() {
        return problems;
    }

    /** The inherited names and versions that have no effect, each place once (FR-010). */
    List<OptionValue> ignored() {
        return List.copyOf(ignored.values());
    }

    Optional<SelectedSbom> beingChecked() {
        return beingChecked;
    }

    // Which files

    private Problem nothingSelected() {
        String list = "<sboms><sbom><file>target/bom.json</file></sbom></sboms>";
        return build.otherRoot()
                .map(reason -> new Problem(
                        "Option sboms",
                        "",
                        "no module of this build selects an SBOM in its own POM, and the list of the root project does"
                                + " not count, because " + reason,
                        "To publish what the root project selects, start Maven in the folder of the root project,"
                                + " without leaving it out. Or write " + list + " into the POM of the module."))
                .orElseGet(() -> new Problem(
                        "Option sboms",
                        "",
                        "no project of this build selects an SBOM. A project with several modules has no default",
                        "Write " + list + " into the configuration of the plugin in the POM of the root project, with"
                                + " the path of each SBOM or with a pattern such as **/target/bom.json. A module can"
                                + " also select its own SBOM in its own POM."));
    }

    private void add(Predicate<Position> positions) {
        for (ProjectSettings project : projects) {
            if (positions.test(project.position())) {
                List<SbomEntry> entries = project.entries().isEmpty() && project.position() == Position.SINGLE
                        ? List.of(DEFAULT_ENTRY)
                        : project.countingEntries();
                entries.forEach(entry -> add(project, entry));
            }
        }
    }

    private void add(ProjectSettings project, SbomEntry entry) {
        if (!hasUsableFile(project, entry) || isKnown(project, entry)) {
            return;
        }
        Optional<FilePattern> pattern = entry.pattern();
        if (pattern.isPresent()) {
            addPattern(project, entry, pattern.get());
        } else if (entry.file().isEmpty()) {
            select(project, entry, project.buildFolder().resolve(DEFAULT_FILE));
        } else {
            OptionValue file = entry.file().get();
            try {
                select(project, entry, project.folder().resolve(file.value().replace('\\', '/')));
            } catch (InvalidPathException e) {
                problems.add(file.wrong(Text.name(file.value()) + " is no valid path", "Correct the path."));
            }
        }
    }

    /** If not, the problems of the entry itself say why. */
    private static boolean hasUsableFile(ProjectSettings project, SbomEntry entry) {
        if (entry.file().isEmpty()) {
            return project.position() == Position.SINGLE;
        }
        return entry.file().get().problem().isEmpty()
                && entry.pattern()
                        .filter(pattern -> pattern.leadsOutOf(project.folder()))
                        .isEmpty();
    }

    private void addPattern(ProjectSettings project, SbomEntry entry, FilePattern pattern) {
        OptionValue file = entry.file().orElseThrow();
        String shown = "the pattern " + Text.name(file.value());
        FilePattern.Found found = pattern.find(project.folder());
        for (Path folder : found.unreadable()) {
            problems.add(file.wrong(
                    shown + " leads to the folder " + Text.name(shown(folder)) + ", which cannot be read, so an SBOM"
                            + " could be missing",
                    "Check who may read this folder."));
        }
        if (found.files().isEmpty() && found.unreadable().isEmpty()) {
            problems.add(file.wrong(
                    shown + " finds no file in the folder "
                            + Text.name(project.folder().toString()),
                    "Create the SBOMs before the publication, or select others with <file>, by a path or by a pattern"
                            + " such as **/target/bom.json."));
        }
        found.files().forEach(each -> select(project, entry, each));
    }

    private void select(ProjectSettings project, SbomEntry entry, Path file) {
        Path real = RealPath.of(file);
        Optional<KnownProject> owner = belongsToItsProject(project, entry) ? known(project) : byBuildFolder(real);
        Optional<KnownProject> holder = owner.or(() -> byFolder(real));
        SelectedSbom sbom = new SelectedSbom(
                real,
                shown(file),
                project,
                entry,
                owner.map(KnownProject::project),
                choose(Value.NAME, project, entry, owner),
                choose(Value.VERSION, project, entry, owner),
                latest(project, entry).isOn());
        holder.map(KnownProject::skip)
                .filter(OptionValue::isOn)
                .ifPresentOrElse(skip -> sbom.leaveOut("skip, " + skip.place()), () -> rememberIgnored(project, entry));
        if (project.skipSnapshots().isOn()
                || holder.filter(each -> each.skipSnapshots().isOn()).isPresent()) {
            withoutSnapshots.add(sbom);
        }
        sboms.add(sbom);
    }

    // To which project a file belongs (research.md, R10)

    private static boolean belongsToItsProject(ProjectSettings project, SbomEntry entry) {
        return switch (project.position()) {
            case MODULE -> true;
            case SINGLE -> entry.pattern().isEmpty();
            case ROOT -> false;
        };
    }

    private Optional<KnownProject> known(ProjectSettings project) {
        return build.projects().stream()
                .filter(each -> each.project().equals(project.project()))
                .findFirst();
    }

    /** The project of this build with the deepest build folder around the file. None if two projects share it. */
    private Optional<KnownProject> byBuildFolder(Path file) {
        List<KnownProject> around = build.projects().stream()
                .filter(each -> each.inThisBuild() && each.folder().isPresent())
                .filter(each -> file.startsWith(each.buildFolder()))
                .toList();
        int deepest = around.stream()
                .mapToInt(each -> each.buildFolder().getNameCount())
                .max()
                .orElse(0);
        List<KnownProject> owners = around.stream()
                .filter(each -> each.buildFolder().getNameCount() == deepest)
                .toList();
        return owners.size() == 1 ? Optional.of(owners.get(0)) : Optional.empty();
    }

    /** The project with the deepest folder around the file, also one that this build leaves out. */
    private Optional<KnownProject> byFolder(Path file) {
        return build.projects().stream()
                .filter(each -> each.folder().filter(file::startsWith).isPresent())
                .max(Comparator.comparingInt(each -> each.folder().orElseThrow().getNameCount()));
    }

    /**
     * Recognizes an entry that another execution of the goal in the same project has selected already. It counts once,
     * but both have to want the same.
     */
    private boolean isKnown(ProjectSettings project, SbomEntry entry) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("file", entry.file().map(OptionValue::value).orElse(""));
        for (Value value : Value.values()) {
            OptionValue chosen = choose(
                    value, project, entry, belongsToItsProject(project, entry) ? known(project) : Optional.empty());
            values.put(chosen.name(), chosen.value());
        }
        values.put("latest", latest(project, entry).value());
        String key = project.project() + " " + project.folder() + " " + entry.place() + " " + entry.column();
        Map<String, String> before = known.putIfAbsent(key, values);
        if (before == null) {
            return false;
        }
        String different = values.keySet().stream()
                .filter(name -> !values.get(name).equals(before.get(name)))
                .collect(Collectors.joining(", "));
        if (!different.isEmpty()) {
            problems.add(new Problem(
                    "Project " + project.project(),
                    entry.place(),
                    "two executions of the goal give different values for the same SBOM: " + different,
                    "Use the same values in all executions, or give each one a list of its own."));
        }
        return true;
    }

    private String shown(Path file) {
        Path path = file.toAbsolutePath().normalize();
        Path shown = Objects.equals(path.getRoot(), build.root().getRoot())
                ? build.root().relativize(path)
                : path;
        return shown.toString().replace('\\', '/');
    }

    // Which values

    /**
     * The command line comes first, then the entry, then the project. The default is the value of the owner (FR-008). An
     * inherited value is passed over, whatever it contains (FR-010).
     */
    private static OptionValue choose(
            Value value, ProjectSettings project, SbomEntry entry, Optional<KnownProject> owner) {
        return given(value, project, entry)
                .filter(each -> each.origin() != Origin.INHERITED)
                .findFirst()
                .orElseGet(() -> {
                    Optional<Project> its = owner.map(KnownProject::project);
                    return new OptionValue(
                            value.option.apply(project).name(),
                            its.map(value.ofProject).orElse(""),
                            Origin.DEFAULT,
                            its.map(each -> value.wordInProject + " of " + each).orElse("no project"),
                            Gap.NONE);
                });
    }

    /** What somebody has written, the most important one first. */
    private static Stream<OptionValue> given(Value value, ProjectSettings project, SbomEntry entry) {
        OptionValue option = value.option.apply(project);
        return option.origin() == Origin.COMMAND_LINE
                ? Stream.of(option)
                : Stream.concat(value.element.apply(entry).stream(), Stream.of(option))
                        .filter(each -> each.origin() != Origin.DEFAULT);
    }

    private void rememberIgnored(ProjectSettings project, SbomEntry entry) {
        for (Value value : Value.values()) {
            given(value, project, entry)
                    .takeWhile(each -> each.origin() == Origin.INHERITED)
                    .forEach(each -> ignored.putIfAbsent(each.name() + " " + each.place(), each));
        }
    }

    private static OptionValue latest(ProjectSettings project, SbomEntry entry) {
        return entry.latest().orElse(project.latest());
    }

    // The rules for one SBOM

    private void check(SelectedSbom sbom) {
        try {
            sbom.read();
        } catch (SbomProblem e) {
            problems.add(new Problem(
                    sbom.shownFile(),
                    sbom.entry().place(),
                    e.getMessage(),
                    "Create this SBOM as CycloneDX JSON before the publication, or select another file with <sboms>."));
        }
        if (sbom.owner().isEmpty() && (hasNoValue(sbom.productName()) || hasNoValue(sbom.productVersion()))) {
            problems.add(new Problem(
                    sbom.shownFile(),
                    sbom.entry().place(),
                    "it does not lie in the build folder of exactly one project of this build, so nothing supplies its"
                            + " name and its version",
                    "Set <productName> and <productVersion> for it, include its module in the build, or select another"
                            + " file."));
            return;
        }
        boolean nameIsRight = isRight(Value.NAME, sbom.productName(), sbom);
        if (!isRight(Value.VERSION, sbom.productVersion(), sbom) || !nameIsRight) {
            return;
        }
        if (withoutSnapshots.contains(sbom)
                && build.snapshot().test(sbom.productVersion().value())) {
            sbom.leaveOut("skipSnapshots");
        } else {
            sbom.state(State.READY);
        }
    }

    private static boolean hasNoValue(OptionValue chosen) {
        return chosen.origin() == Origin.DEFAULT;
    }

    /** Checks the final name or version, and compares it with the one in the file. */
    private boolean isRight(Value value, OptionValue chosen, SelectedSbom sbom) {
        if (chosen.origin() == Origin.UNKNOWN) {
            problems.add(chosen.wrong(
                    "Maven does not say where this value of "
                            + sbom.selectedBy().project() + " was written, so the plugin cannot tell whether the"
                            + " project's own POM sets it. " + OptionValue.WITHOUT_PLACES,
                    "Give the value on the command line, or publish with a separate POM that selects the files and sets"
                            + " their names and versions."));
            return false;
        }
        if (chosen.problem().isPresent()) {
            return false; // It is in the list of problems already.
        }
        if (!Text.isPrintable(chosen.value())) {
            problems.add(chosen.wrong("it contains characters that cannot be printed", "Correct the value."));
            return false;
        }
        if (sbom.isRead()) {
            compare(value, chosen, sbom);
        }
        return true;
    }

    /** FR-016. A difference that is no problem appears in the overview. */
    private void compare(Value value, OptionValue chosen, SelectedSbom sbom) {
        String stated = value == Value.NAME
                ? sbom.checked().statedName()
                : sbom.checked().statedVersion();
        if (stated.equals(chosen.value())) {
            return;
        }
        String states = stated.isEmpty()
                ? "the SBOM states no " + value.word
                : "the SBOM states the " + value.word + " " + Text.name(stated);
        if (chosen.origin() == Origin.DEFAULT) {
            problems.add(new Problem(
                    sbom.shownFile(),
                    sbom.entry().place(),
                    states + ", but the project has the " + value.wordInProject + " " + Text.name(chosen.value()),
                    stated.isEmpty()
                            ? "If this is the right SBOM, set <" + chosen.name() + ">."
                            : "Publish the SBOM of this " + value.word + ", or set <" + chosen.name() + ">."));
        } else if (chosen.origin() == Origin.COMMAND_LINE && sboms.size() > 1 && !stated.isEmpty()) {
            problems.add(new Problem(
                    sbom.shownFile(),
                    sbom.entry().place(),
                    states + ", but the command line gives the " + value.word + " " + Text.name(chosen.value())
                            + " to every selected SBOM",
                    "The command line comes before the POM. Leave out -Dpia." + chosen.name()
                            + " and set the value of each SBOM in the POM, or select only the SBOMs that state this "
                            + value.word + "."));
        }
    }

    // The rules for all SBOMs together

    /** Returns the SBOMs without those that repeat another one. */
    private List<SelectedSbom> refuseTwice(
            List<SelectedSbom> counting,
            Function<SelectedSbom, String> key,
            Function<SelectedSbom, String> what,
            String correct) {
        Map<String, SelectedSbom> first = new HashMap<>();
        List<SelectedSbom> different = new ArrayList<>();
        for (SelectedSbom sbom : counting) {
            String same = key.apply(sbom);
            SelectedSbom other = same.isEmpty() ? null : first.putIfAbsent(same, sbom);
            if (other == null) {
                different.add(sbom);
            } else {
                problems.add(new Problem(
                        other.shownFile() + " and " + sbom.shownFile(),
                        other.entry().place() + ", and " + sbom.entry().place(),
                        what.apply(sbom) + ". Selected by "
                                + Stream.of(other, sbom)
                                        .map(each -> each.selectedBy().project().toString())
                                        .distinct()
                                        .collect(Collectors.joining(" and ")),
                        correct));
            }
        }
        return different;
    }
}
