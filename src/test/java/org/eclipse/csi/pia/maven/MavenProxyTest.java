package org.eclipse.csi.pia.maven;

import static org.eclipse.csi.pia.maven.Models.id;
import static org.eclipse.csi.pia.maven.Models.inExecution;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpRequest.BodyPublishers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import org.apache.maven.artifact.repository.ArtifactRepository;
import org.apache.maven.artifact.repository.MavenArtifactRepository;
import org.apache.maven.artifact.repository.layout.DefaultRepositoryLayout;
import org.apache.maven.execution.BuildSuccess;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.internal.aether.DefaultRepositorySystemSessionFactory;
import org.apache.maven.project.MavenProject;
import org.apache.maven.settings.Proxy;
import org.codehaus.plexus.DefaultContainerConfiguration;
import org.codehaus.plexus.DefaultPlexusContainer;
import org.codehaus.plexus.PlexusConstants;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.csi.pia.samples.Sample;
import org.eclipse.csi.pia.transport.ProxySetting;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;

/** R16. The session comes from the classes of a real Maven, so that they select the proxy and decrypt its password. */
class MavenProxyTest {
    private static final String PROPERTY = "jdk.http.auth.tunneling.disabledSchemes";
    private static final URI PIA = URI.create("https://pia.example.org/base");

    /** The file with the key for the passwords in {@code settings.xml}. */
    private static final String SECURITY = "settings.security";

    private final Properties before = System.getProperties();

    @TempDir
    private Path folder;

    /** The names of all properties of which the test has seen a change. */
    private final List<String> changes = new ArrayList<>();

    /** Every change of a property goes through one of these two methods. */
    private final class Watched extends Properties {
        private static final long serialVersionUID = 1L;

        @Override
        public synchronized Object setProperty(String name, String value) {
            changes.add(name + "=" + value);
            return super.setProperty(name, value);
        }

        @Override
        public synchronized Object remove(Object name) {
            changes.add("without " + name);
            return super.remove(name);
        }
    }

    @BeforeEach
    void watchTheProperties() {
        BodyPublishers.ofString(""); // The JDK reads the property now, and never again.
        Watched watched = new Watched();
        before.stringPropertyNames().stream()
                .filter(name -> !name.equals(PROPERTY))
                .forEach(name -> watched.put(name, before.getProperty(name)));
        System.setProperties(watched);
    }

    @AfterEach
    void restoreTheProperties() {
        System.setProperties(before);
    }

    private static Proxy proxy(String protocol, String user, String password) {
        Proxy proxy = new Proxy();
        proxy.setId(protocol);
        proxy.setProtocol(protocol);
        proxy.setHost(protocol + "-proxy.example.org");
        proxy.setPort(3128);
        proxy.setUsername(user);
        proxy.setPassword(password);
        return proxy;
    }

    private RepositorySystemSession session(Proxy... proxies) throws Exception {
        DefaultPlexusContainer container = new DefaultPlexusContainer(new DefaultContainerConfiguration()
                .setClassPathScanning(PlexusConstants.SCANNING_INDEX)
                .setAutoWiring(true));
        try {
            ArtifactRepository local = new MavenArtifactRepository(
                    "local",
                    folder.resolve("repository").toUri().toString(),
                    new DefaultRepositoryLayout(),
                    null,
                    null);
            DefaultMavenExecutionRequest request = new DefaultMavenExecutionRequest();
            request.setLocalRepository(local);
            request.setLocalRepositoryPath(folder.resolve("repository").toFile());
            request.setProxies(List.of(proxies));
            return container.lookup(DefaultRepositorySystemSessionFactory.class).newRepositorySession(request);
        } finally {
            container.dispose();
        }
    }

    @Test
    void takesTheProxyForThisKindOfAddress() throws Exception {
        RepositorySystemSession session = session(proxy("http", null, null), proxy("https", "somebody", "secret"));

        assertEquals(
                Optional.of(new ProxySetting("https-proxy.example.org", 3128, "somebody", "secret")),
                MavenProxy.of(session, PIA));
        assertEquals(Optional.empty(), MavenProxy.of(session(), PIA));
    }

    @Test
    void appliesTheHostsWithoutAProxy() throws Exception {
        Proxy proxy = proxy("https", null, null);
        proxy.setNonProxyHosts("localhost|*.example.org");
        RepositorySystemSession session = session(proxy);

        assertEquals(Optional.empty(), MavenProxy.of(session, PIA));
        assertEquals(
                Optional.of(new ProxySetting("https-proxy.example.org", 3128, "", "")),
                MavenProxy.of(session, URI.create("https://pia.example.com:8443/token?x=1")));
    }

    @Test
    void takesAUserWithoutAPassword() throws Exception {
        assertEquals(
                Optional.of(new ProxySetting("https-proxy.example.org", 3128, "somebody", "")),
                MavenProxy.of(session(proxy("https", "somebody", null)), PIA));
    }

    @Test
    void getsThePasswordAfterMavenHasDecryptedIt() throws Exception {
        DefaultPlexusCipher cipher = new DefaultPlexusCipher();
        Path key = Files.writeString(
                folder.resolve("security.xml"),
                "<settingsSecurity><master>" + cipher.encryptAndDecorate("the key", SECURITY)
                        + "</master></settingsSecurity>");
        System.setProperty(SECURITY, key.toString());
        String encrypted = cipher.encryptAndDecorate("secret", "the key");
        assertFalse(encrypted.contains("secret"));

        assertEquals(
                "secret",
                MavenProxy.of(session(proxy("https", "somebody", encrypted)), PIA)
                        .orElseThrow()
                        .password());
    }

    @Test
    void ignoresTheProxyOfTheJavaProcess() throws Exception {
        System.setProperty("https.proxyHost", "other.example.org");
        System.setProperty("https.proxyPort", "3129");
        assertTrue(ProxySelector.getDefault().select(PIA).toString().contains("other.example.org"));

        assertEquals(Optional.empty(), MavenProxy.of(session(), PIA));
    }

    // The property of the JDK

    /**
     * Runs a publication up to the token, which does not exist. The columns: the address of PIA, the user of the proxy,
     * whether this is a dry run, the property before, and what happens to it.
     */
    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            nullValues = "-",
            value = {
                "https://pia.example.org | somebody | false | -     | true",
                "https://pia.example.org | somebody | true  | -     | false",
                "https://pia.example.org | -        | false | -     | false",
                "https://pia.example.org | somebody | false | Basic | false",
                "https://pia.example.net | somebody | false | -     | false",
                "https://127.0.0.1       | somebody | false | -     | false"
            })
    void allowsBasicOnlyIfThisIsNeeded(String endpoint, String user, boolean dryRun, String property, boolean allowed)
            throws Exception {
        Proxy proxy = proxy("https", user, user == null ? null : "secret");
        proxy.setNonProxyHosts("*.example.net");
        Files.createDirectories(folder.resolve("target"));
        Files.writeString(folder.resolve("target/bom.json"), Sample.sbomText("my-product", "1.1.0", "1.6"));
        Models models = new Models(folder)
                .pom(
                        "pom.xml",
                        id("my-product"),
                        inExecution("<enabled>true</enabled><audience>pia</audience>"
                                + "<tokenSource>env:NOBODY_SETS_THIS</tokenSource><endpoint>" + endpoint
                                + "</endpoint><dryRun>" + dryRun + "</dryRun>"));
        MavenProject project = models.project("pom.xml");
        MavenSession session = models.repositorySession(session(proxy)).session(List.of(project));
        session.getResult().addBuildSummary(new BuildSuccess(project, 1));
        Goal.Lines lines = new Goal.Lines();
        Goal.in(PublishSbomMojo.class, Models.descriptor(), "publish", session, project, lines)
                .execute();
        if (property != null) {
            System.setProperty(PROPERTY, property);
        }
        changes.clear();

        session.getRequest().getExecutionListener().sessionEnded(null);

        List<String> ofTheProperty =
                changes.stream().filter(change -> change.contains(PROPERTY)).toList();
        assertEquals(allowed ? List.of(PROPERTY + "=", "without " + PROPERTY) : List.of(), ofTheProperty);
        assertEquals(property, System.getProperty(PROPERTY));
        List<Throwable> failures = session.getResult().getExceptions();
        assertEquals(dryRun ? 0 : 1, failures.size(), failures::toString);
        if (!dryRun) {
            assertTrue(failures.get(0).getMessage().startsWith("Step \"obtain a token\" failed."), failures::toString);
        }
    }
}
