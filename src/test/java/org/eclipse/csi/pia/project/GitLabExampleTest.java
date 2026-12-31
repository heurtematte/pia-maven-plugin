package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.eclipse.csi.pia.project.Examples.Platform;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * The example for GitLab CI inside a pipeline that has other settings and whose build job is hostile. This class applies
 * the rules of the documentation of GitLab for {@code default}, {@code variables}, {@code inherit} and {@code needs}.
 * What a real server does is tried by hand.
 */
@EnabledOnOs(OS.LINUX)
class GitLabExampleTest {
    private static final String PIPELINE = """
            default:
              before_script:
                - touch "$CI_PROJECT_DIR/../before-script-ran"
              cache: [/root/.m2]
            variables:
              MAVEN_OPTS: -Dmaven.repo.local=.m2/repository
            """;

    /** A report of the type dotenv, which the build job uploads although nobody has asked for it. */
    private static final Map<String, String> UPLOADED =
            Map.of("MAVEN_ARGS", "--settings=/tmp/foreign.xml", "JAVA_TOOL_OPTIONS", "-Dforeign=true");

    private static final String EXAMPLE = Platform.GITLAB_CI.example();

    @TempDir
    private Path folder;

    @BeforeEach
    void writeTheFolders() throws IOException {
        for (String file : List.of("files/target/bom.json", "files/pom.xml", "reviewed/README.md")) {
            Files.createDirectories(folder.resolve(file).getParent());
            Files.writeString(folder.resolve(file), "text");
        }
    }

    /** SEC-003a. */
    @Test
    void noGlobalSettingAppliesToTheJob() throws Exception {
        assertEquals(Set.of(), foreignSettings(PIPELINE + EXAMPLE));
    }

    @Test
    void withoutInheritTheyDo() throws Exception {
        String wrong = harm("  inherit:\n    default: false\n    variables: false\n", "");

        assertEquals(Set.of("before_script", "MAVEN_OPTS"), foreignSettings(PIPELINE + wrong));
    }

    /** SEC-004a. */
    @Test
    void theJobGetsNoVariableAndNoFileOfTheBuildJob() throws Exception {
        assertEquals(Set.of(), foreignSettings(EXAMPLE));
    }

    @Test
    void withoutArtifactsFalseItGetsThem() throws Exception {
        String wrong = harm("      artifacts: false\n", "");

        assertEquals(Set.of("MAVEN_ARGS", "JAVA_TOOL_OPTIONS", "pom.xml"), foreignSettings(PIPELINE + wrong));
    }

    /** Runs the job as GitLab puts it together, and returns what comes from outside of the job. */
    private Set<String> foreignSettings(String text) throws Exception {
        Map<String, Object> pipeline = Yaml.parse(text);
        Map<String, Object> job = new LinkedHashMap<>(Yaml.map(pipeline, "publish-sbom"));
        Map<String, Object> inherit = Yaml.map(job, "inherit");
        JobRun run = new JobRun(Platform.GITLAB_CI, folder.resolve("job"))
                .repository(folder.resolve("reviewed"))
                .files(folder.resolve("files"))
                .program("mvn", "env > '" + folder.resolve("variables") + "'");
        if (!Yaml.value(inherit, "default").equals("false")) {
            Yaml.map(pipeline, "default").forEach(job::putIfAbsent);
        }
        if (!Yaml.value(inherit, "variables").equals("false")) {
            Yaml.map(pipeline, "variables").forEach((name, value) -> run.variable(name, value.toString()));
        }
        Yaml.map(job, "variables").forEach((name, value) -> run.variable(name, value.toString()));
        for (Object need : Yaml.list(job, "needs")) {
            if (!Yaml.value(need, "artifacts").equals("false")) {
                UPLOADED.forEach(run::variable);
                JobRun.copy(folder.resolve("files"), folder.resolve("reviewed"));
            }
        }

        int exit = run.run(Examples.gitLabSteps(job));

        assertEquals(0, exit, run::output);
        List<String> lines = Files.readAllLines(folder.resolve("variables"));
        Set<String> found = new TreeSet<>();
        for (String name : List.of("MAVEN_OPTS", "MAVEN_ARGS", "JAVA_TOOL_OPTIONS")) {
            if (lines.stream().anyMatch(line -> line.startsWith(name + "="))) {
                found.add(name);
            }
        }
        if (Files.exists(run.checkout().resolveSibling("before-script-ran"))) {
            found.add("before_script");
        }
        if (Files.exists(run.checkout().resolve("pom.xml"))) {
            found.add("pom.xml");
        }
        return found;
    }

    private static String harm(String right, String wrong) {
        assertTrue(EXAMPLE.contains(right), right);
        return EXAMPLE.replace(right, wrong);
    }
}
