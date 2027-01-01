package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import org.eclipse.csi.pia.project.Examples.Platform;

/**
 * SEC-001b: the parent POM in the checkout names a repository with another plugin, and Maven Central does not answer. The
 * job stops. In build 2, the settings lead Maven to Maven Central only for Maven Central itself, so the other plugin
 * runs.
 */
public final class Sec001bMavenCentralDoesNotAnswer extends JobSample {
    @Override
    protected void prepare(int build) throws IOException {
        example("project-pom.xml", "reviewed/pom.xml");
        String pom = Files.readString(folder().resolve("reviewed/pom.xml"));
        String parent = "<groupId>org.example</groupId><artifactId>parent</artifactId><version>1</version>";
        write(
                "reviewed/pom.xml",
                replace(
                        pom,
                        "</modelVersion>",
                        "</modelVersion><parent>" + parent + "<relativePath>parent</relativePath></parent>"));
        write(
                "reviewed/parent/pom.xml",
                "<project><modelVersion>4.0.0</modelVersion>" + parent + "<packaging>pom</packaging>"
                        + SetupRepositories.repositories("other", central().getParent()) + "</project>");
        String settings = settingsText("http://127.0.0.1:" + closedPort());
        write(
                "reviewed/.mvn/publish-settings.xml",
                build == 2 ? replace(settings, "<mirrorOf>*<", "<mirrorOf>central<") : settings);
        sbom("files/target/bom.json", "my-product", "1.1.0");
    }

    private static int closedPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        }
    }

    @Override
    protected void check(int build) throws IOException {
        String output = job(Platform.OTHER, Platform.OTHER.example(), "reviewed", "files", build == 2);

        expect(output.contains(TRACE + ": another plugin") == (build == 2), "the plugin of the other repository");
        if (build == 1) {
            says("BUILD FAILURE", "Connection refused");
        }
    }
}
