package org.eclipse.csi.pia.maven;

import static org.eclipse.csi.pia.maven.Models.id;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.project.MavenProject;
import org.eclipse.csi.pia.publish.ProjectSettings.Position;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Decision R4 of research.md: a project that only could be a module does not count as a single one. */
class RootProjectTest {
    @TempDir
    private Path folder;

    private Models models;

    @BeforeEach
    void begin() throws IOException {
        folder = folder.toRealPath();
        models = new Models(folder).pom("top/app/pom.xml", id("app"));
    }

    private Position position() {
        MavenProject project = models.project("top/app/pom.xml");
        return RootProject.position(models.session(List.of(project)), project);
    }

    private void above(String xml) {
        models.pom("top/pom.xml", id("top"), "<packaging>pom</packaging>", xml);
    }

    @Test
    void knowsAProjectWithoutAnyOther() {
        assertEquals(Position.SINGLE, position());
        above("<modules><module>other</module><module>app/inner</module></modules>");
        assertEquals(Position.SINGLE, position());
    }

    @Test
    void knowsTheRootByItsModules() {
        models.pom("top/app/pom.xml", id("app"), "<packaging>pom</packaging><modules><module>a</module></modules>");

        assertEquals(Position.ROOT, position());
    }

    /** With {@code -pl}, Maven calls the first project of the limited build the top one, but without its mark. */
    @Test
    void knowsAModuleOfABuildThatLeavesOutTheRoot() {
        models.pom("b/pom.xml", id("b"));
        MavenProject root = models.project("b/pom.xml");
        MavenProject project = models.project("top/app/pom.xml");
        MavenSession session = models.session(List.of(root, project));
        session.setProjects(List.of(project));

        assertEquals(Position.MODULE, RootProject.position(session, project));
        assertEquals(
                "this build leaves out org.example:b",
                RootProject.isNotInThisBuild(session).orElseThrow());
        assertEquals(
                folder.toString() + "/b",
                RootProject.folder(session).orElseThrow().toString());
    }

    @Test
    void knowsAModuleThatIsNotAtTheTop() {
        models.pom("b/pom.xml", id("b"), "<packaging>pom</packaging><modules><module>c</module></modules>");
        MavenProject top = models.project("top/app/pom.xml");
        MavenProject other = models.project("b/pom.xml");

        assertEquals(Position.MODULE, RootProject.position(models.session(List.of(top, other)), other));
    }

    /** The folder of the modules can stand next to the one of their parent POM. */
    @Test
    void looksIntoEveryLocalParent() {
        models.pom(
                "grand/pom.xml",
                id("grand"),
                "<packaging>pom</packaging><modules><module>../top/app</module></modules>");
        models.pom(
                "parent/pom.xml", id("parent"), "<packaging>pom</packaging><modules><module>../x</module></modules>");
        MavenProject project = models.project("top/app/pom.xml");
        MavenProject parent = models.project("parent/pom.xml");
        MavenSession session = models.session(List.of(project));
        project.setParent(parent);
        assertEquals(Position.SINGLE, RootProject.position(session, project));

        parent.setParent(models.project("grand/pom.xml"));
        assertEquals(Position.MODULE, RootProject.position(session, project));
        assertEquals(
                "org.example:app is a module of another project (\"../../grand/pom.xml\")",
                RootProject.isNotInThisBuild(session).orElseThrow());

        // Maven gives no file to a parent POM from a repository.
        parent.getParent().setFile(null);
        assertEquals(Position.SINGLE, RootProject.position(session, project));
    }

    /** Only the effective model of a parent contains the values of its properties. */
    @Test
    void replacesThePropertiesInTheModulesOfAParent() {
        for (String name : List.of("app", "other")) {
            above("<properties><name>" + name + "</name></properties><modules><module>${name}</module></modules>");
            MavenProject project = models.project("top/app/pom.xml");
            project.setParent(models.project("top/pom.xml"));

            assertEquals(
                    name.equals("app") ? Position.MODULE : Position.SINGLE,
                    RootProject.position(models.session(List.of(project)), project));
        }
    }

    @Test
    void looksIntoTheInactiveProfilesOfAParent() {
        above("<profiles><profile><id>all</id><modules><module>app</module></modules></profile></profiles>");
        MavenProject project = models.project("top/app/pom.xml");
        project.setParent(models.project("top/pom.xml"));

        assertEquals(Position.MODULE, RootProject.position(models.session(List.of(project)), project));
    }

    /** A separate POM for the publication can stand in the folder of a module. */
    @Test
    void takesOnlyThePomOfAModuleForTheModule() {
        above("<modules><module>app</module></modules>");
        models.pom("top/app/publish.xml", id("publish"));
        MavenProject project = models.project("top/app/publish.xml");

        assertEquals(Position.SINGLE, RootProject.position(models.session(List.of(project)), project));

        above("<modules><module>app/publish.xml</module></modules>");
        assertEquals(Position.MODULE, RootProject.position(models.session(List.of(project)), project));
        assertEquals(Position.SINGLE, position());
    }

    /** A module in another notation than XML has no {@code pom.xml}. */
    @Test
    void comparesTheFolderOfAModuleWithoutTheUsualFile() throws IOException {
        above("<modules><module>app</module></modules>");
        MavenProject project = models.project("top/app/pom.xml");
        Path other = folder.resolve("top/app/pom.yaml");
        Files.move(folder.resolve("top/app/pom.xml"), other);
        project.setFile(other.toFile());

        assertEquals(Position.MODULE, RootProject.position(models.session(List.of(project)), project));
    }

    /** The Flatten Maven Plugin and the Maven Bundle Plugin name another file for Maven. */
    @Test
    void staysRightIfAnotherPluginMovesThePom() throws IOException {
        above("<modules><module>app</module></modules>");
        MavenProject project = models.project("top/app/pom.xml");
        Path moved = Files.createDirectories(folder.resolve("top/app/target")).resolve("reduced-pom.xml");
        Files.writeString(moved, "<project/>");
        project.setFile(moved.toFile());

        assertEquals(Position.MODULE, RootProject.position(models.session(List.of(project)), project));
        assertEquals(folder.resolve("top/app"), new OwnPom(project).folder().orElseThrow());
    }

    /** A release checkout can lie inside the build folder of another project. */
    @Test
    void doesNotTakeACheckoutInsideOfAnotherProjectForAModule() {
        above("<modules><module>core</module></modules>");
        models.pom("top/core/pom.xml", id("core"));
        models.pom("top/target/checkout/pom.xml", id("app"));
        MavenProject project = models.project("top/target/checkout/pom.xml");

        assertEquals(Position.SINGLE, RootProject.position(models.session(List.of(project)), project));
    }

    @Test
    void knowsAModuleBehindALink() throws IOException {
        above("<modules><module>link</module></modules>");
        Files.createSymbolicLink(folder.resolve("top/link"), folder.resolve("top/app"));

        assertEquals(Position.MODULE, position());
    }

    @ParameterizedTest
    @ValueSource(strings = {"app", "./app/", "app/pom.xml", "other/../app", "other\\..\\app", "${name}"})
    void knowsAModuleThatAPomAboveNames(String module) throws IOException {
        Files.createDirectories(folder.resolve("top/other"));
        String modules = "<modules><module>" + module + "</module></modules>";

        above(modules);
        assertEquals(Position.MODULE, position());

        above("<profiles><profile><id>all</id>" + modules + "</profile></profiles>");
        assertEquals(Position.MODULE, position());
    }

    @Test
    void looksInEveryFolderAbove() {
        models.pom("pom.xml", id("all"), "<packaging>pom</packaging><modules><module>top/app</module></modules>");

        assertEquals(Position.MODULE, position());
    }

    @Test
    void passesOverAFileAboveThatIsNoPom() throws IOException {
        Files.writeString(folder.resolve("top/pom.xml"), "no XML");

        assertEquals(Position.SINGLE, position());
    }

    // Modules that a limited build leaves out

    private List<String> leftOut(boolean recursive, String... goals) {
        models.pom(
                "pom.xml",
                id("all"),
                "<packaging>pom</packaging><modules><module>a</module><module>b</module></modules>");
        models.pom("a/pom.xml", id("a")).pom("b/pom.xml", id("b"));
        MavenProject root = models.project("pom.xml");
        MavenProject a = models.project("a/pom.xml");
        MavenExecutionRequest request = new DefaultMavenExecutionRequest();
        request.setGoals(List.of(goals));
        request.setRecursive(recursive);
        MavenSession session = models.session(List.of(root, a), request);
        session.setAllProjects(recursive ? List.of(root, a, models.project("b/pom.xml")) : List.of(root));
        session.setProjects(recursive ? List.of(root, a) : List.of(root));
        return RootProject.leftOutModules(session);
    }

    @Test
    void namesTheModulesThatAreLeftOut() {
        assertEquals(List.of("org.example:b"), leftOut(true, "deploy"));
        assertEquals(List.of("org.example:b"), leftOut(true));
        assertEquals(List.of("\"a\"", "\"b\""), leftOut(false, "deploy"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "pia:publish-sbom",
                "org.eclipse.csi:pia-maven-plugin:publish-sbom",
                "org.eclipse.csi:pia-maven-plugin:1.0.0:publish-sbom",
                "org.eclipse.csi:pia-maven-plugin:1.0.0:publish-sbom@release"
            })
    void saysNothingIfTheSbomsComeFromAnotherBuild(String goal) {
        assertEquals(List.of(), leftOut(true, goal));
        assertEquals(List.of(), leftOut(false, goal, goal));
        assertEquals(List.of("org.example:b"), leftOut(true, "verify", goal));
        assertEquals(List.of("org.example:b"), leftOut(true, "x" + goal));
        assertEquals(List.of("org.example:b"), leftOut(true, goal.replace("publish-sbom", "help")));
    }
}
