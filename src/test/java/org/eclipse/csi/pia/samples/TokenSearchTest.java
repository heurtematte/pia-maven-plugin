package org.eclipse.csi.pia.samples;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.eclipse.csi.pia.mock.Tokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** research.md, R25: a search that overlooks a form of a secret would make every sample worthless. */
class TokenSearchTest {
    private static final String TOKEN = Tokens.token("pia.example.org");
    private static final String CREDENTIAL = "invented-credential-of-a-job";
    private static final String PASSWORD = "short-pw";

    private final TokenSearch search = new TokenSearch();

    @TempDir
    private Path folder;

    @BeforeEach
    void rememberTheSecrets() {
        search.add(TOKEN);
        search.add(CREDENTIAL);
        search.addLogin("user", PASSWORD);
    }

    @Test
    void findsNothingInOrdinaryOutput() {
        String output = "[INFO] Scanning for projects...\n[DEBUG] org.eclipse.csi:pia-maven-plugin:1.0.0-SNAPSHOT\n"
                + "[INFO] The token comes from the variable PIA_ID_TOKEN, user\n";

        assertEquals(List.of(), search.inOutput(output));
    }

    @Test
    void findsASecretInALineOfTheOutput() {
        for (String secret : List.of(TOKEN, CREDENTIAL, PASSWORD)) {
            String output = "[INFO] first\n[DEBUG] a(" + secret + ")\n[INFO] last\n";

            assertEquals(List.of("a secret in line 2 of the output"), search.inOutput(output));
        }
    }

    @Test
    void findsAPieceOf16Characters() {
        for (int start : new int[] {0, 1, 57, TOKEN.length() - 16}) {
            String piece = TOKEN.substring(start, start + 16);

            assertEquals(1, search.inOutput("[INFO] \"" + piece + "\"").size());
            assertEquals(0, search.inOutput("[INFO] " + piece.substring(1)).size());
        }
    }

    /** The bytes in front of a secret decide which characters Base64 gives. */
    @ParameterizedTest
    @ValueSource(strings = {"", "a", "ab", "abc", "Bearer "})
    void findsASecretInBase64(String before) {
        for (String secret : List.of(TOKEN, CREDENTIAL)) {
            byte[] bytes = (before + secret + " and more").getBytes(StandardCharsets.UTF_8);

            assertEquals(1, linesWithASecret(Base64.getEncoder().encodeToString(bytes)));
            assertEquals(1, linesWithASecret(Base64.getUrlEncoder().encodeToString(bytes)));
        }
    }

    @Test
    void findsTheLoginOfAProxyInTheFormOfItsHeader() {
        byte[] login = ("user:" + PASSWORD).getBytes(StandardCharsets.UTF_8);

        assertEquals(
                1,
                linesWithASecret(
                        "Proxy-Authorization: Basic " + Base64.getEncoder().encodeToString(login)));
    }

    private int linesWithASecret(String line) {
        return search.inOutput("[DEBUG] " + line).size();
    }

    /** 001, FR-007: Maven prints the configuration of every goal at the level DEBUG before the goal starts. */
    @Test
    void passesOverOnlyTheLinesInWhichMavenPrintsTheConfiguration() {
        String allowed = "[DEBUG]   (f) tokenSource = " + TOKEN + "\n[DEBUG] Configuration: <configuration>\n"
                + "  <tokenSource default-value=\"x\">" + TOKEN + "</tokenSource>\n  <audience>" + TOKEN
                + "</audience>\n[DEBUG]   (f) audience = " + TOKEN + "\n";
        String others = "[DEBUG] PIA_ID_TOKEN: " + TOKEN + "\n[INFO]   (f) tokenSource = " + TOKEN
                + "\n[ERROR] Message\n  <audience>" + TOKEN + "\n[DEBUG]   (f) endpoint = " + TOKEN + "\n";

        assertEquals(List.of(), search.inOutput(allowed));
        assertEquals(
                List.of(
                        "a secret in line 6 of the output",
                        "a secret in line 7 of the output",
                        "a secret in line 9 of the output",
                        "a secret in line 10 of the output"),
                search.inOutput(allowed + others));
    }

    @Test
    void findsASecretInAFileAndInItsName() throws IOException {
        Files.createDirectories(folder.resolve("target/reports"));
        Files.writeString(folder.resolve("target/reports/report.xml"), "<value>" + CREDENTIAL + "</value>");
        Files.writeString(folder.resolve("target/" + CREDENTIAL + ".txt"), "nothing");
        Files.writeString(folder.resolve("settings.xml"), PASSWORD);
        Files.writeString(folder.resolve("pom.xml"), "<project/>");

        assertEquals(
                List.of("a secret in the name of a file in target", "a secret in target/reports/report.xml"),
                search.inFiles(folder, Set.of(folder.resolve("settings.xml"))));
    }

    @Test
    void findsASecretInAnArchive() throws IOException {
        byte[] inner = zip("deep/" + CREDENTIAL + ".properties", "a=b".getBytes(StandardCharsets.UTF_8));
        Files.write(folder.resolve("outer.jar"), zip("META-INF/inner.jar", inner));
        Files.write(
                folder.resolve("plain.zip"), zip("env.properties", ("t=" + TOKEN).getBytes(StandardCharsets.UTF_8)));

        assertEquals(
                List.of("a secret in outer.jar!META-INF/inner.jar", "a secret in plain.zip!env.properties"),
                search.inFiles(folder, Set.of()));
    }

    /** The archive is compressed, so its bytes do not contain the content in readable form. */
    private static byte[] zip(String name, byte[] content) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content);
        }
        return bytes.toByteArray();
    }
}
