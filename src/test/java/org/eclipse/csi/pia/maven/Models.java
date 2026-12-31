package org.eclipse.csi.pia.maven;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.execution.DefaultMavenExecutionResult;
import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Profile;
import org.apache.maven.model.building.DefaultModelBuilderFactory;
import org.apache.maven.model.building.DefaultModelBuildingRequest;
import org.apache.maven.model.building.ModelBuildingException;
import org.apache.maven.model.building.ModelBuildingResult;
import org.apache.maven.plugin.MojoExecution;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.plugin.descriptor.PluginDescriptorBuilder;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.configuration.PlexusConfigurationException;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.csi.pia.publish.ProjectSettings;

/**
 * Builds the effective model of real POM files with Maven's own classes, but without starting Maven. A test can then
 * look at the place of each value and at what Maven makes of a mistake.
 */
final class Models {
    /** The execution that the command line starts. */
    static final String DIRECT_CALL = "default-cli";

    private final Path folder;
    private final Properties userProperties = new Properties();
    private final Properties systemProperties = new Properties();
    private final Map<String, String> environment = new HashMap<>();
    private final List<Profile> settingsProfiles = new ArrayList<>();
    private final List<String> inactive = new ArrayList<>();
    private boolean withPlaces = true;
    private RepositorySystemSession repositorySession;

    Models(Path folder) {
        this.folder = folder;
    }

    /** Writes a POM. Its folder is also its artifactId, except for the POM at the top. */
    Models pom(String file, String... content) {
        Path path = folder.resolve(file);
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(
                    path,
                    "<project>\n<modelVersion>4.0.0</modelVersion>\n" + String.join("\n", content) + "\n</project>\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return this;
    }

    static String id(String artifactId) {
        return "<groupId>org.example</groupId><artifactId>" + artifactId + "</artifactId><version>1.1.0</version>";
    }

    /** The parent POM, which stands in the folder {@code parent}. */
    static String child(String artifactId) {
        return "<parent><groupId>org.example</groupId><artifactId>parent</artifactId><version>1.1.0</version>"
                + "<relativePath>parent/pom.xml</relativePath></parent><artifactId>" + artifactId + "</artifactId>";
    }

    static String properties(String xml) {
        return "<properties>" + xml + "</properties>";
    }

    /** The configuration of the plugin outside of an execution. */
    static String configured(String xml) {
        return plugin("<configuration>" + xml + "</configuration>");
    }

    /** The configuration inside the execution {@code publish}. */
    static String inExecution(String xml) {
        return plugin("<executions><execution><id>publish</id><goals><goal>publish-sbom</goal></goals><configuration>"
                + xml + "</configuration></execution></executions>");
    }

    static String plugin(String xml) {
        return "<build><plugins>" + pluginOnly(xml) + "</plugins></build>";
    }

    static String pluginOnly(String xml) {
        return "<plugin><groupId>org.eclipse.csi</groupId><artifactId>pia-maven-plugin</artifactId>"
                + "<version>1.0.0</version>" + xml + "</plugin>";
    }

    /** {@code -D} in the command. */
    Models commandLine(String name, String value) {
        userProperties.setProperty(name, value);
        return this;
    }

    /** {@code -D} in {@code MAVEN_OPTS}. */
    Models mavenOpts(String name, String value) {
        systemProperties.setProperty(name, value);
        return this;
    }

    Models variable(String name, String value) {
        environment.put(name, value);
        return this;
    }

    /** An active profile of {@code settings.xml} with one property. */
    Models settingsProfile(String id, String name, String value) {
        Profile profile = new Profile();
        profile.setId(id);
        profile.addProperty(name, value);
        settingsProfiles.add(profile);
        return this;
    }

    /** A profile of {@code settings.xml} that is not active in this build. */
    Models inactiveSettingsProfile(String id, String name, String value) {
        settingsProfile(id, name, value);
        inactive.add(id);
        return this;
    }

    /** As if another plugin had replaced the model by one without places. */
    Models withoutPlaces() {
        withPlaces = false;
        return this;
    }

    /** What Maven knows about its proxies. */
    Models repositorySession(RepositorySystemSession session) {
        repositorySession = session;
        return this;
    }

    MavenProject project(String file) {
        Path path = folder.resolve(file);
        List<String> settings = settingsProfiles.stream()
                .map(Profile::getId)
                .filter(id -> !inactive.contains(id))
                .toList();
        DefaultModelBuildingRequest request = new DefaultModelBuildingRequest();
        request.setPomFile(path.toFile());
        request.setLocationTracking(withPlaces);
        request.setProcessPlugins(true);
        request.setUserProperties(userProperties);
        request.setSystemProperties(systemProperties);
        request.setProfiles(settingsProfiles);
        List<String> active = new ArrayList<>(settings);
        active.add("ci");
        request.setActiveProfileIds(active);
        try {
            ModelBuildingResult result =
                    new DefaultModelBuilderFactory().newInstance().build(request);
            MavenProject project = new MavenProject(result.getEffectiveModel());
            project.setOriginalModel(result.getRawModel());
            project.setFile(path.toFile());
            project.setInjectedProfileIds("external", settings);
            return project;
        } catch (ModelBuildingException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    MavenSession session(List<MavenProject> projects) {
        return session(projects, new DefaultMavenExecutionRequest());
    }

    @SuppressWarnings("deprecation") // There is no other constructor that needs no container.
    MavenSession session(List<MavenProject> projects, MavenExecutionRequest request) {
        request.setUserProperties(userProperties);
        request.setSystemProperties(systemProperties);
        request.setProfiles(settingsProfiles);
        MavenSession session = new MavenSession(null, repositorySession, request, new DefaultMavenExecutionResult());
        projects.get(0).setExecutionRoot(true);
        session.setProjects(projects);
        session.setAllProjects(projects);
        return session;
    }

    /** The descriptor that belongs to the compiled classes. */
    static PluginDescriptor descriptor() {
        try (Reader file = Files.newBufferedReader(Path.of("target/classes/META-INF/maven/plugin.xml"))) {
            return new PluginDescriptorBuilder().build(file);
        } catch (IOException | PlexusConfigurationException e) {
            throw new IllegalStateException(e);
        }
    }

    static MojoExecution execution(PluginDescriptor descriptor, String id) {
        return new MojoExecution(
                descriptor.getMojo("publish-sbom"),
                id,
                id.equals(DIRECT_CALL) ? MojoExecution.Source.CLI : MojoExecution.Source.LIFECYCLE);
    }

    /** What the plugin reads in the only project of a build. */
    ProjectSettings settings(String executionId) {
        MavenProject project = project("pom.xml");
        return settings(project, executionId);
    }

    ProjectSettings settings(MavenProject project, String executionId) {
        return new Options(project, session(List.of(project)), execution(descriptor(), executionId), environment)
                .settings();
    }
}
