package org.eclipse.csi.pia.maven;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.InputLocation;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginExecution;
import org.apache.maven.plugin.MojoExecution;
import org.apache.maven.plugin.PluginParameterExpressionEvaluator;
import org.apache.maven.plugin.descriptor.MojoDescriptor;
import org.apache.maven.plugin.descriptor.Parameter;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.component.configurator.expression.ExpressionEvaluationException;
import org.codehaus.plexus.util.xml.Xpp3Dom;
import org.eclipse.csi.pia.publish.ConnectionSettings;
import org.eclipse.csi.pia.publish.KnownProject;
import org.eclipse.csi.pia.publish.OptionValue;
import org.eclipse.csi.pia.publish.OptionValue.Gap;
import org.eclipse.csi.pia.publish.OptionValue.Origin;
import org.eclipse.csi.pia.publish.Problem;
import org.eclipse.csi.pia.publish.ProjectSettings;
import org.eclipse.csi.pia.publish.SbomEntry;
import org.eclipse.csi.pia.sbom.RealPath;

/**
 * Reads the options of one execution of the goal, each with its place. The values that Maven hands to the goal are not
 * enough for this: they name no place, and an empty element or an undefined property is missing in them. So this class
 * reads Maven's model (research.md, R3 and R5).
 *
 * <p>The rules are those of {@code maven-goal.md}, "Rules for all options".
 */
final class Options {
    /** The beginning of the names of all properties that set an option. It is reserved for the plugin everywhere. */
    private static final String PREFIX = "pia.";

    private static final String LIST = "sboms";
    private static final String ENTRY = "sbom";

    /** The options that the command line can always turn on, and a POM too. */
    private static final Set<String> ON_IF_ANYBODY_SAYS_SO = Set.of("skip", "skipSnapshots", "dryRun");

    /** The options of the command line that come before an element in a POM. */
    private static final Set<String> COMMAND_LINE_FIRST = Set.of("productName", "productVersion");

    private static final Map<String, String> VARIABLES = Map.of("endpoint", "PIA_ENDPOINT", "audience", "PIA_AUDIENCE");

    private static final Pattern PROPERTY = Pattern.compile("\\$\\{([^}]*)}");

    /** Properties that lead to each other in a circle have no value. */
    private static final int DEEPEST = 20;

    private final MavenProject project;
    private final MavenSession session;
    private final MojoExecution execution;
    private final Map<String, String> environment;
    private final OwnPom ownPom;
    private final Map<String, Parameter> parameters = new TreeMap<>();
    private final Optional<Plugin> plugin;

    /** What Maven hands to this execution, with everything that it has put together. */
    private final Xpp3Dom configuration;

    /** What stands outside of an {@code <execution>}. */
    private final Xpp3Dom outside;

    private final List<Problem> problems = new ArrayList<>();

    /** A value in a POM or in {@code settings.xml}. Maven prefers an element to the command line, but not a property. */
    private record InPom(OptionValue value, boolean isElement) {}

    Options(MavenProject project, MavenSession session, MojoExecution execution, Map<String, String> environment) {
        this.project = project;
        this.execution = execution;
        this.environment = environment;
        this.ownPom = new OwnPom(project);
        if (session.getCurrentProject() == project) {
            this.session = session;
        } else {
            this.session = session.clone();
            this.session.setCurrentProject(project);
        }
        for (Parameter parameter : execution.getMojoDescriptor().getParameters()) {
            if (parameter.isEditable()) {
                parameters.put(parameter.getName(), parameter);
            }
        }
        plugin = plugin(descriptor().getPluginLookupKey());
        outside = plugin.map(each -> (Xpp3Dom) each.getConfiguration()).orElse(null);
        Optional<PluginExecution> written =
                plugin.map(each -> each.getExecutionsAsMap().get(execution.getExecutionId()));
        configuration = written.map(each -> (Xpp3Dom) each.getConfiguration()).orElse(outside);
    }

    /** Every place in a project that can configure the goal, also in {@code pluginManagement}, although it does not run. */
    static List<Options> ofAllPlaces(
            MavenProject project, MavenSession session, MojoDescriptor goal, Map<String, String> environment) {
        Function<String, Options> place = id ->
                new Options(project, session, new MojoExecution(goal, id, MojoExecution.Source.LIFECYCLE), environment);
        Options outside = place.apply("");
        return Stream.concat(
                        Stream.of(outside),
                        outside.plugin.stream()
                                .flatMap(plugin -> plugin.getExecutions().stream())
                                .map(PluginExecution::getId)
                                .map(place))
                .toList();
    }

    private PluginDescriptor descriptor() {
        return execution.getMojoDescriptor().getPluginDescriptor();
    }

    private Optional<Plugin> plugin(String key) {
        Optional<Plugin> found =
                Optional.ofNullable(project.getBuild().getPluginsAsMap().get(key));
        return found.or(() -> Optional.ofNullable(project.getPluginManagement())
                .map(managed -> managed.getPluginsAsMap().get(key)));
    }

    /** Reads everything, but for a skipped project nothing except {@code skip} (FR-004). */
    ProjectSettings settings() {
        problems.clear();
        OptionValue skip = read("skip");
        boolean skipped = skip.isOn();
        List<SbomEntry> entries = List.of();
        if (skipped) {
            problems.clear();
        } else {
            checkNames();
            entries = entries();
        }
        boolean named = plugin.isPresent();
        Optional<Path> folder = ownPom.folder();
        if (named && !skipped && folder.isEmpty()) {
            problems.add(new Problem(
                    "Project " + project.getGroupId() + ":" + project.getArtifactId(),
                    "",
                    "it has no POM file, so the plugin does not know its folder",
                    "Publish without this project, or set the option skip for it."));
        }
        return new ProjectSettings(
                coordinates(),
                folder.orElse(RealPath.of(Path.of(""))),
                buildFolder(),
                RootProject.position(session, project),
                execution.getSource() == MojoExecution.Source.CLI,
                named,
                descriptor().getVersion(),
                skip,
                unless(skipped, "enabled"),
                unless(skipped, "skipSnapshots"),
                unless(skipped, "dryRun"),
                unless(skipped, "latest"),
                unless(skipped, "productName"),
                unless(skipped, "productVersion"),
                entries,
                new ConnectionSettings(
                        unless(skipped, "endpoint"),
                        unless(skipped, "audience"),
                        unless(skipped, "tokenSource"),
                        unless(skipped, "connectTimeoutSeconds"),
                        unless(skipped, "answerTimeoutSeconds"),
                        unless(skipped, "allowHttpOnLoopback")),
                List.copyOf(problems));
    }

    private ProjectSettings.Project coordinates() {
        return new ProjectSettings.Project(project.getGroupId(), project.getArtifactId(), project.getVersion());
    }

    private Path buildFolder() {
        return RealPath.of(Path.of(project.getBuild().getDirectory()));
    }

    /**
     * Reads what counts for a project in which the goal does not run: only whether its SBOMs are left out.
     *
     * @param inThisBuild whether this build contains the project
     */
    KnownProject withoutTheGoal(boolean inThisBuild) {
        problems.clear();
        OptionValue skip = read("skip");
        OptionValue skipSnapshots = unless(skip.isOn(), "skipSnapshots");
        List<Problem> all = new ArrayList<>(problems);
        Stream.of(skip, skipSnapshots)
                .filter(value -> !value.isOnOrOff())
                .map(OptionValue::neitherOnNorOff)
                .forEach(all::add);
        return new KnownProject(
                coordinates(), ownPom.folder(), buildFolder(), inThisBuild, skip, skipSnapshots, List.copyOf(all));
    }

    /** The same project as {@link #settings} have described it. */
    KnownProject withTheGoal(ProjectSettings settings) {
        return new KnownProject(
                settings.project(),
                ownPom.folder(),
                settings.buildFolder(),
                true,
                settings.skip(),
                settings.skipSnapshots(),
                List.of());
    }

    private OptionValue unless(boolean skipped, String option) {
        return skipped ? byDefault(option) : read(option);
    }

    // The value that counts

    private OptionValue read(String option) {
        Optional<OptionValue> command = onCommandLine(option);
        Optional<InPom> pom = inPom(option);
        if (ON_IF_ANYBODY_SAYS_SO.contains(option)) {
            return onIfAnybodySaysSo(option, command, pom.map(InPom::value));
        }
        if (pom.isEmpty()) {
            return command.or(() -> inEnvironment(option)).orElseGet(() -> byDefault(option));
        }
        OptionValue written = pom.get().value();
        if (command.isEmpty() || pom.get().isElement() && !COMMAND_LINE_FIRST.contains(option)) {
            return written;
        }
        boolean ignored = COMMAND_LINE_FIRST.contains(option) && written.origin() == Origin.INHERITED;
        if (!ignored && written.gap() != Gap.HIDDEN && !written.isComplete()) {
            problems.add(written.incomplete());
        }
        return command.get();
    }

    /** A value that is neither on nor off is chosen if nobody turns the option on, so that it is reported. */
    private OptionValue onIfAnybodySaysSo(String option, Optional<OptionValue> command, Optional<OptionValue> pom) {
        List<OptionValue> given =
                Stream.of(command, pom).flatMap(Optional::stream).toList();
        OptionValue chosen = given.stream()
                .filter(OptionValue::isOn)
                .findFirst()
                .or(() -> given.stream().filter(value -> !value.isOnOrOff()).findFirst())
                .or(() -> given.stream().findFirst())
                .orElseGet(() -> byDefault(option));
        pom.filter(value -> !value.isOnOrOff() && !(value.gap() == Gap.HIDDEN && chosen.isOn()))
                .map(OptionValue::neitherOnNorOff)
                .ifPresent(problems::add);
        return chosen;
    }

    private OptionValue byDefault(String option) {
        String value = Objects.requireNonNullElse(parameters.get(option).getDefaultValue(), "");
        return new OptionValue(option, value, Origin.DEFAULT, "default of the plugin", Gap.NONE);
    }

    /** An empty variable counts as one that is not set. */
    private Optional<OptionValue> inEnvironment(String option) {
        return Optional.ofNullable(VARIABLES.get(option))
                .filter(variable -> !environment.getOrDefault(variable, "").isEmpty())
                .map(variable -> new OptionValue(
                        option,
                        environment.get(variable),
                        Origin.ENVIRONMENT,
                        "environment variable " + variable,
                        Gap.NONE));
    }

    /** The properties that were given to Maven, then those of its Java process, for example from MAVEN_OPTS. */
    private Optional<OptionValue> onCommandLine(String option) {
        return property(parameters.get(option))
                .flatMap(name -> Stream.of(session.getUserProperties(), session.getSystemProperties())
                        .map(properties -> properties.getProperty(name))
                        .filter(Objects::nonNull)
                        .findFirst()
                        .map(text -> complete(option, text, Origin.COMMAND_LINE, "command line")));
    }

    /** The property that sets an option. The descriptor contains it as the expression that Maven evaluates. */
    private static Optional<String> property(Parameter option) {
        return Optional.ofNullable(option.getExpression())
                .filter(expression -> expression.startsWith("${" + PREFIX) && expression.endsWith("}"))
                .map(expression -> expression.substring(2, expression.length() - 1));
    }

    /**
     * Finds the value that the POMs give. Maven prefers what a parent POM writes inside an {@code <execution>} to what
     * the project's own POM writes outside of it, and an inherited element to a property. Here, the project's own POM
     * comes first in both cases.
     */
    private Optional<InPom> inPom(String option) {
        Optional<InPom> element = element(configuration, option);
        if (element.isPresent() && element.get().value().origin() != Origin.INHERITED) {
            return element;
        }
        Optional<InPom> property = propertyInPom(option).map(value -> new InPom(value, false));
        if (element.isEmpty()) {
            return property;
        }
        return Stream.of(element(outside, option), property)
                .flatMap(Optional::stream)
                .filter(each -> each.value().origin() == Origin.OWN_POM && countsBeforeAnInheritedOne(each.value()))
                .findFirst()
                .or(() -> element);
    }

    /** For the options that decide whether something is sent, only the careful value does. */
    private static boolean countsBeforeAnInheritedOne(OptionValue own) {
        if (own.name().equals("enabled")) {
            return !own.isOn();
        }
        return !ON_IF_ANYBODY_SAYS_SO.contains(own.name()) || own.mayBeOn();
    }

    private Optional<InPom> element(Xpp3Dom parent, String option) {
        return child(parent, option).map(element -> new InPom(value(element), true));
    }

    private static Optional<Xpp3Dom> child(Xpp3Dom parent, String name) {
        return Optional.ofNullable(parent).map(each -> each.getChild(name));
    }

    private OptionValue value(Xpp3Dom element) {
        Object location = element.getInputLocation();
        return complete(element.getName(), element.getValue(), ownPom.origin(location), OwnPom.place(location));
    }

    /** A property such as {@code pia.latest} in a POM or in {@code settings.xml} sets the option without an element. */
    private Optional<OptionValue> propertyInPom(String option) {
        Optional<String> name = property(parameters.get(option))
                .filter(each -> project.getProperties().containsKey(each));
        if (name.isEmpty()) {
            return Optional.empty();
        }
        InputLocation location = locationOfProperty(name.get());
        Origin origin = ownPom.origin(location);
        String text = project.getProperties().getProperty(name.get());
        Optional<String> profile = ownPom.settingsProfile(session, name.get());
        if (profile.isEmpty()) {
            return Optional.of(complete(option, text, origin, OwnPom.place(location)));
        }
        String place = "settings.xml, profile " + profile.get();
        return Optional.of(
                hides(option, text, origin, location != null)
                        ? new OptionValue(option, "", origin, place, Gap.HIDDEN)
                        : complete(option, text, Origin.INHERITED, place));
    }

    /**
     * Tells whether a profile of {@code settings.xml} hides a value that decides: a name of the project's own POM, or a
     * value of any POM that may turn on one of the options that everybody can turn on.
     */
    private static boolean hides(String option, String text, Origin origin, boolean alsoInPom) {
        return ON_IF_ANYBODY_SAYS_SO.contains(option)
                ? alsoInPom && text.equals("false")
                : COMMAND_LINE_FIRST.contains(option) && origin == Origin.OWN_POM;
    }

    // Properties inside a value

    private OptionValue complete(String option, String text, Origin origin, String place) {
        Gap gap = Gap.NONE;
        String value = "";
        if (text == null || text.isBlank()) {
            gap = Gap.EMPTY;
        } else if (usesNothing(text, 0)) {
            gap = Gap.UNDEFINED;
        } else {
            value = evaluate(text).orElse("");
        }
        return new OptionValue(option, value, origin, place, gap);
    }

    /**
     * Follows the properties in a text down to their values. Maven itself leaves {@code ${...}} in a longer text or even
     * writes {@code null} there, as in {@code https://null}.
     */
    private boolean usesNothing(String text, int depth) {
        Matcher property = PROPERTY.matcher(text);
        while (property.find()) {
            Optional<String> value = Stream.of(
                            session.getUserProperties(), session.getSystemProperties(), project.getProperties())
                    .map(properties -> properties.getProperty(property.group(1)))
                    .filter(Objects::nonNull)
                    .findFirst();
            boolean nothing = value.isPresent()
                    ? value.get().isEmpty() || depth == DEEPEST || usesNothing(value.get(), depth + 1)
                    : evaluate(property.group()).isEmpty();
            if (nothing) {
                return true;
            }
        }
        return false;
    }

    private Optional<String> evaluate(String text) {
        if (!text.contains("${")) {
            return Optional.of(text);
        }
        try {
            return Optional.ofNullable(new PluginParameterExpressionEvaluator(session, execution).evaluate(text))
                    .map(Object::toString);
        } catch (ExpressionEvaluationException e) {
            return Optional.empty();
        }
    }

    // The list of SBOMs

    /** The list that counts, by the same rule as for the other elements. */
    private Optional<Xpp3Dom> list() {
        Optional<Xpp3Dom> handedOver = child(configuration, LIST);
        return handedOver
                .filter(each -> ownPom.origin(each.getInputLocation()) == Origin.INHERITED)
                .flatMap(each -> child(outside, LIST))
                .filter(each -> ownPom.origin(each.getInputLocation()) == Origin.OWN_POM)
                .or(() -> handedOver);
    }

    private List<SbomEntry> entries() {
        Optional<Xpp3Dom> list = list();
        if (list.isEmpty()) {
            return List.of();
        }
        if (list.get().getChildCount() == 0 && !hasText(list.get())) {
            problems.add(value(list.get()).incomplete());
        }
        return Stream.of(list.get().getChildren(ENTRY)).map(this::entry).toList();
    }

    private SbomEntry entry(Xpp3Dom entry) {
        Object location = entry.getInputLocation();
        return new SbomEntry(
                child(entry, "file").map(this::value),
                child(entry, "productName").map(this::value),
                child(entry, "productVersion").map(this::value),
                child(entry, "latest").map(this::value),
                ownPom.origin(location),
                OwnPom.place(location),
                location instanceof InputLocation place ? place.getColumnNumber() : 0);
    }

    // Names that nobody knows, and values at a wrong place

    private void checkNames() {
        problems.addAll(unknownElements());
        list().ifPresent(list -> {
            checkText(list, "Write each path into <file>, inside an <sbom> of its own.");
            for (Xpp3Dom entry : list.getChildren(ENTRY)) {
                checkText(entry, "Write the path into <file>. Use one <sbom> for each file.");
                checkRepeated(entry);
            }
        });
        checkCommandLine();
    }

    /** Finds the elements that no goal of the plugin knows, also inside the list. */
    List<Problem> unknownElements() {
        List<Problem> unknown = new ArrayList<>(unknown(configuration, knownElements(), parameters.keySet()));
        list().ifPresent(list -> {
            unknown.addAll(unknown(list, Set.of(ENTRY), Set.of(ENTRY)));
            for (Xpp3Dom entry : list.getChildren(ENTRY)) {
                unknown.addAll(unknown(entry, SbomEntry.ELEMENTS, SbomEntry.ELEMENTS));
            }
        });
        return unknown;
    }

    /** The options of all goals, because they can share one configuration. */
    private Set<String> knownElements() {
        Set<String> known = new HashSet<>();
        for (MojoDescriptor goal : descriptor().getMojos()) {
            for (Parameter parameter : goal.getParameters()) {
                if (parameter.isEditable()) {
                    known.add(parameter.getName());
                }
            }
        }
        return known;
    }

    private static List<Problem> unknown(Xpp3Dom parent, Collection<String> known, Collection<String> shown) {
        return Stream.ofNullable(parent)
                .flatMap(each -> Stream.of(each.getChildren()))
                .filter(child -> !known.contains(child.getName()))
                .map(child -> new Problem(
                        "Element <" + child.getName() + ">",
                        OwnPom.place(child.getInputLocation()),
                        "the plugin does not know this name here",
                        "Correct the name. Known are: " + String.join(", ", shown) + "."))
                .toList();
    }

    private static boolean hasText(Xpp3Dom element) {
        return element.getValue() != null && !element.getValue().isBlank();
    }

    /** Maven would drop the text without a word. If it stands next to an element, the model does not contain it. */
    private void checkText(Xpp3Dom element, String correction) {
        if (hasText(element)) {
            problems.add(new Problem(
                    "Element <" + element.getName() + ">",
                    OwnPom.place(element.getInputLocation()),
                    "a text stands directly inside of it",
                    correction));
        }
    }

    private void checkRepeated(Xpp3Dom entry) {
        Set<String> seen = new HashSet<>();
        for (Xpp3Dom child : entry.getChildren()) {
            if (!seen.add(child.getName())) {
                problems.add(new Problem(
                        "Element <" + child.getName() + ">",
                        OwnPom.place(child.getInputLocation()),
                        "it occurs twice in one <sbom>",
                        "Use one <sbom> for each file."));
            }
        }
    }

    private void checkCommandLine() {
        Set<String> known = knownProperties();
        Set<String> given = new TreeSet<>(session.getUserProperties().stringPropertyNames());
        given.addAll(session.getSystemProperties().stringPropertyNames());
        given.removeIf(name -> !name.startsWith(PREFIX) || known.contains(name));
        for (String name : given) {
            problems.add(withoutEffect(name, "command line", "the command line cannot set the option "));
        }
    }

    /** The properties of all goals that set an option. */
    private Set<String> knownProperties() {
        Set<String> known = new TreeSet<>();
        for (MojoDescriptor goal : descriptor().getMojos()) {
            goal.getParameters().stream()
                    .map(Options::property)
                    .flatMap(Optional::stream)
                    .forEach(known::add);
        }
        return known;
    }

    private Problem withoutEffect(String name, String place, String noProperty) {
        String option = name.substring(PREFIX.length());
        String variable =
                VARIABLES.containsKey(option) ? " or set the environment variable " + VARIABLES.get(option) : "";
        return parameters.containsKey(option)
                ? new Problem(
                        "Property " + name,
                        place,
                        noProperty + option,
                        "Write <" + option + "> into the configuration of the plugin in a POM" + variable + ".")
                : new Problem(
                        "Property " + name,
                        place,
                        "the plugin does not know this name",
                        "Correct the name. Known are: " + String.join(", ", knownProperties()) + ".");
    }

    /**
     * Finds the properties in the POMs and in {@code settings.xml} that have the prefix of the plugin but set nothing.
     * This is only good for a warning, because a property such as {@code pia.version} can have another purpose.
     */
    List<Problem> propertiesWithoutEffect() {
        Set<String> known = knownProperties();
        return project.getProperties().stringPropertyNames().stream()
                .filter(name -> name.startsWith(PREFIX) && !known.contains(name))
                .sorted()
                .map(name -> withoutEffect(
                        name,
                        ownPom.settingsProfile(session, name)
                                .map(profile -> "settings.xml, profile " + profile)
                                .orElseGet(() -> OwnPom.place(locationOfProperty(name))),
                        "this property does not set the option "))
                .toList();
    }

    private InputLocation locationOfProperty(String name) {
        InputLocation all = project.getModel().getLocation("properties");
        return all == null ? null : all.getLocation(name);
    }
}
