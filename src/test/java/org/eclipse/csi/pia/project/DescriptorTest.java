package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.apache.maven.plugin.descriptor.MojoDescriptor;
import org.apache.maven.plugin.descriptor.Parameter;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.plugin.descriptor.PluginDescriptorBuilder;
import org.codehaus.plexus.configuration.PlexusConfigurationException;
import org.junit.jupiter.api.Test;

/** Compares the descriptor of the plugin with the approved public interface in {@code public-api.txt}. */
class DescriptorTest {
    private static final Path APPROVED = Path.of("src/test/resources/public-api.txt");
    private static final Path DESCRIPTOR = Path.of("target/classes/META-INF/maven/plugin.xml");
    private static final String VARIABLE = "environment variable ";

    @Test
    void theDescriptorIsTheApprovedInterface() throws Exception {
        List<String> approved = approvedLines().stream()
                .filter(line -> !line.startsWith(VARIABLE))
                .toList();

        assertEquals(String.join("\n", approved), String.join("\n", describe(descriptor())));
    }

    @Test
    void everyGoalAndOptionHasADescription() throws Exception {
        List<String> without = new ArrayList<>();
        for (MojoDescriptor goal : descriptor().getMojos()) {
            if (isBlank(goal.getDescription())) {
                without.add(goal.getGoal());
            }
            options(goal).stream()
                    .filter(option -> isBlank(option.getDescription()))
                    .forEach(option -> without.add(goal.getGoal() + ": " + option.getName()));
        }

        assertEquals(List.of(), without);
    }

    /** The names of the environment variables that belong to the public interface. */
    static List<String> environmentVariables() throws IOException {
        return approvedLines().stream()
                .filter(line -> line.startsWith(VARIABLE))
                .map(line -> line.substring(VARIABLE.length()))
                .toList();
    }

    /** The descriptor that Maven reads when it runs the plugin. */
    static PluginDescriptor descriptor() throws IOException, PlexusConfigurationException {
        try (Reader reader = Files.newBufferedReader(DESCRIPTOR)) {
            return new PluginDescriptorBuilder().build(reader);
        }
    }

    /** The options of a goal that a user can set, in alphabetical order. */
    static List<Parameter> options(MojoDescriptor goal) {
        return goal.getParameters().stream()
                .filter(Parameter::isEditable)
                .sorted(Comparator.comparing(Parameter::getName))
                .toList();
    }

    /** The name of an option after {@code -D}, or an empty text if only a POM can set it. */
    static String propertyOf(Parameter option) {
        String expression = option.getExpression();
        return isBlank(expression) ? "" : expression.replaceFirst("^\\$\\{(.*)}$", "$1");
    }

    private static List<String> approvedLines() throws IOException {
        return Files.readAllLines(APPROVED).stream()
                .filter(line -> !line.isBlank() && !line.startsWith("#"))
                .toList();
    }

    /** Writes a descriptor in the notation of {@code public-api.txt}. */
    private static List<String> describe(PluginDescriptor plugin) {
        List<String> lines = new ArrayList<>();
        lines.add("plugin " + plugin.getGroupId() + ":" + plugin.getArtifactId());
        lines.add("prefix " + plugin.getGoalPrefix());
        plugin.getMojos().stream()
                .sorted(Comparator.comparing(MojoDescriptor::getGoal))
                .forEach(goal -> lines.addAll(describe(goal)));
        return lines;
    }

    private static List<String> describe(MojoDescriptor goal) {
        List<String> lines = new ArrayList<>(List.of("goal " + goal.getGoal()));
        if (goal.getGoal().equals("help")) {
            return lines; // The Maven Plugin Tools generate this goal and decide about its options.
        }
        lines.add("  default phase " + goal.getPhase());
        lines.add(goal.isProjectRequired() ? "  needs a project" : "  needs no project");
        lines.add(goal.isThreadSafe() ? "  supports parallel builds" : "  does not support parallel builds");
        options(goal).forEach(option -> lines.add(describe(option)));
        return lines;
    }

    private static String describe(Parameter option) {
        String property = propertyOf(option);
        return "  option " + option.getName()
                + (isBlank(option.getAlias()) ? "" : ", also called " + option.getAlias())
                + (property.isEmpty() ? ", only in a POM" : ", -D" + property)
                + (isBlank(option.getDefaultValue()) ? ", no default" : ", default " + option.getDefaultValue())
                + (option.isRequired() ? ", required" : "")
                + (option.getDeprecated() == null ? "" : ", deprecated");
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
