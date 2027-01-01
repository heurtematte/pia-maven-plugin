package org.eclipse.csi.pia.publish;

import static org.eclipse.csi.pia.publish.Values.entry;
import static org.eclipse.csi.pia.publish.Values.own;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.http.HttpRequest.BodyPublishers;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.stream.Stream;
import org.eclipse.csi.pia.mock.MockAnswer;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.publish.ProjectSettings.Position;
import org.eclipse.csi.pia.publish.Values.Settings;
import org.eclipse.csi.pia.transport.ProxySetting;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * messages.md, "Failure of a call to PIA" and "A proxy that asks for a login"; FR-026 to FR-030 and SC-008. Each test
 * runs a complete publication to the mock.
 */
class FailureMessagesTest extends CompletePublication {
    private static final String PROPERTY = "jdk.http.auth.tunneling.disabledSchemes";
    private static final String EMPTY_PROPERTY = "-D" + PROPERTY + "=, with nothing behind the equals sign";
    private static final String READABLE = "the password then travels to the proxy in readable form";
    private static final String ID = "0123456789abcdef";

    private static final String OTHER_SERVER = "may come from another server, such as a proxy";
    private static final String STORED = "The SBOM may have been stored. Publishing it again may duplicate it, and"
            + " another file under this name and version may replace it.";
    private static final String VERSION = "it may have created the version all the same, without an SBOM and marked as"
            + " the latest one. Publishing again does not remove this mark.";
    private static final String VALID = "The token stays valid until it expires. If this is not the address of your PIA"
            + " installation, tell the administrators of PIA. They can see what was uploaded for the project.";
    private static final String NO_SERVER = "No server has received the token.";
    private static final String ASK = "whether the SBOM has been stored. To publish again, send the same file.";

    @AfterEach
    void restoreTheProperty() {
        System.setProperty(PROPERTY, "");
    }

    private String after(MockAnswer answer) throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        pia.answerUploads(answer);
        String message = failure(project());
        assertEquals(1, pia.begunUploads());
        return message;
    }

    /** FR-015. A project that selects nothing sends nothing, so its settings are of no interest. */
    @Test
    void comparesTheConnectionOnlyOfProjectsThatSelectAnSbom() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
        OptionValue http = own("allowHttpOnLoopback", "true");
        Settings module = new Settings(folder.resolve("api"))
                .named("api")
                .position(Position.MODULE)
                .connection(endpoint, http, own("audience", "other.example.org"));

        publish(project(), module);
        assertEquals(1, pia.uploads().size());

        String message = failure(project(), module.entries(Values.entry(2, own("file", "target/bom.json"))));
        assertContains(message, "Option audience: this build has different values for it");
        assertEquals(1, pia.uploads().size());
    }

    private String received() {
        return "The address " + endpoint.value() + " has received the token or may have received it. " + VALID;
    }

    private void checkBeginning(Path file, String message, String category, String result) throws Exception {
        List<String> lines = message.lines().toList();
        assertEquals("Step \"send the SBOM to PIA\" failed.", lines.get(0));
        assertEquals(
                "SBOM: \"target/bom.json\" (" + java.nio.file.Files.size(file)
                        + " bytes), \"my-product\" \"1.1.0\". Result: " + result + ".",
                lines.get(1));
        assertTrue(lines.get(2).startsWith("Category: " + category + ". "), lines.get(2));
        assertContains(message, "\"target/bom.json\", \"my-product\" \"1.1.0\": " + result);
        assertEquals(1, message.split("What to do next: ", -1).length - 1, message);
    }

    /** Every row of FR-025 with an answer, and what the message says for it. */
    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "400 | refusal by PIA, the service behind it or a server in between | not published",
                "401 | authentication or authorization                              | not published",
                "404 | refusal by PIA, the service behind it or a server in between | not published",
                "407 | refusal by PIA, the service behind it or a server in between | not published",
                "413 | refusal by PIA, the service behind it or a server in between | not published",
                "422 | invalid request                                              | not published",
                "302 | redirect                                                     | not published",
                "500 | server error                                                 | unknown",
                "502 | server error                                                 | unknown",
                "503 | server error                                                 | unknown",
                "200 | unexpected answer                                            | unknown",
                "202 | unexpected answer                                            | unknown"
            })
    void saysWhatAnAnswerMeans(int status, String category, String result) throws Exception {
        String message =
                after(MockAnswer.of(status, "{\"detail\": \"some words\"}").header("X-Request-ID", ID));

        checkBeginning(folder.resolve("target/bom.json"), message, category, result);
        assertContains(
                message,
                "The server answered with the status " + status + ".",
                "Request: \"" + ID + "\".",
                "Explanation of the server: \"some words\"",
                received());
        assertLacks(message, OTHER_SERVER, NO_SERVER, "The plugin has tried", "First check the option <endpoint>");
        boolean unknown = result.equals("unknown");
        assertEquals(unknown, message.contains(STORED), message);
        assertEquals(status >= 400, message.contains(VERSION), message);
        assertEquals(status >= 400, message.contains("(CycloneDX \"1.6\")"), message);
        assertEquals(status == 401, message.contains("Possible causes:"), message);
        assertContains(
                message,
                "What to do next: "
                        + (unknown
                                ? "Ask the administrators of PIA, with the request ID, " + ASK
                                : switch (status) {
                                    case 401 ->
                                        "Check each cause, and ask the administrators of PIA with the request ID.";
                                    case 422 -> "Correct the value that the explanation names.";
                                    case 302 -> "Check the option <endpoint>.";
                                    default ->
                                        "Read the explanation. The option <endpoint> may be wrong, the service behind"
                                                + " PIA may not accept this version of CycloneDX, or a server in"
                                                + " between may not accept the size.";
                                }));
    }

    /** PIA itself has refused the request, so the service behind it was not called. */
    @Test
    void doesNotSuspectTheServiceBehindPiaWithoutAReason() throws Exception {
        String message = after(MockAnswer.of(
                422, "{\"detail\": [{\"loc\": [\"body\", \"product_name\"], \"msg\": \"must be printable\"}]}"));

        assertContains(message, "Explanation of the server: \"body.product_name: must be printable\"");
        assertLacks(message, VERSION);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            nullValues = "-",
            value = {
                "-                 | The answer has no request ID, so it",
                "4711-another-form | Request: \"4711-another-form\". PIA uses another form, so the answer"
            })
    void saysThatAnotherServerMayHaveAnswered(String requestId, String words) throws Exception {
        for (int status : List.of(500, 401, 302, 404)) {
            // Without a value, the answer has no such header.
            String message = after(MockAnswer.of(status, "{}").header("X-Request-ID", requestId));

            assertContains(message, words + " " + OTHER_SERVER + ".");
            assertEquals(
                    status == 500,
                    message.contains("What to do next: First check the option <endpoint>. If it is right, ask the"
                            + " administrators of PIA" + (requestId == null ? "" : ", with the request ID,") + " "
                            + ASK),
                    message);
            pia.reset();
        }
    }

    @Test
    void hidesARequestIdThatRepeatsTheToken() throws Exception {
        String message = after(MockAnswer.of(500, "{}").header("X-Request-ID", TOKEN.substring(0, 30)));

        assertContains(message, "Request: not shown, because it repeats a part of the token.", OTHER_SERVER);
        assertLacks(message, "with the request ID", TOKEN.substring(0, 12));
    }

    @Test
    void showsWhereARedirectLeads() throws Exception {
        assertContains(
                after(MockAnswer.redirect(302, "https://login.example.org/")),
                "The server redirects to \"https://login.example.org/\". The plugin has not followed it.");
        pia.reset();
        assertContains(after(MockAnswer.of(302, "")), "The server redirects, but it names no address.");
    }

    // Without a complete answer

    @Test
    void saysThatALostAnswerIsNoProofOfAnything() throws Exception {
        String message = after(MockAnswer.cutAfterTheRequest());

        checkBeginning(folder.resolve("target/bom.json"), message, "transport error", "unknown");
        assertContains(
                message,
                "There is no complete answer: the connection was lost before the answer was complete.",
                STORED,
                received(),
                "What to do next: Ask the administrators of PIA " + ASK);
        assertLacks(message, OTHER_SERVER, "Request:", "The plugin has tried", VERSION, NO_SERVER, "proxy");
    }

    /** The two real pauses take 13 seconds. */
    @Test
    void saysHowOftenItHasTriedAndNamesTheProxy() throws Exception {
        Path file = sbom("target/bom.json", "my-product", "1.1.0");
        useProxy("somebody", "secret");
        MockPia.shared().proxy().host(name).refuse(403);

        String message = failure(project());

        checkBeginning(file, message, "transport error", "not published");
        assertContains(
                message,
                "There is no complete answer: there was no connection.",
                "The plugin has tried 3 times.",
                "It has used the proxy \"127.0.0.1:" + MockPia.shared().proxyPort()
                        + "\", which may have refused the connection.",
                NO_SERVER,
                "What to do next: Check the address, the network and the proxy. Then start the job again.");
        assertLacks(message, STORED, VALID, VERSION, "somebody", "secret");
        assertEquals(3, MockPia.shared().proxy().host(name).requests().size());
    }

    /** SEC-023a and 001, FR-014. */
    @Test
    void namesEveryReasonForARefusedCertificate() throws Exception {
        Path file = sbom("target/bom.json", "my-product", "1.1.0");
        endpoint = own("endpoint", "https://localhost:" + MockPia.shared().tlsPort() + "/" + name);

        String message = failure(project());

        checkBeginning(file, message, "transport error", "not published");
        assertContains(
                message,
                "the identity of the server cannot be verified.",
                "Possible causes:",
                "  - the address is wrong, or another server answers in the place of PIA;",
                "  - the certificate has expired or is for another host;",
                "  - this Java installation does not know the authority that has issued the certificate, or cannot read"
                        + " its trust store.",
                NO_SERVER,
                "What to do next: First check the option <endpoint>. Add a certificate authority to the Java"
                        + " installation only if it belongs to your own organization or to the operator of this server,"
                        + " and get its certificate from them, never from this connection.");
        assertLacks(message, STORED, VALID, "The plugin has tried", "proxy");
        assertEquals(0, pia.begunUploads());
    }

    // The summary

    @Test
    void summarizesWhatHasBecomeOfEachSbom() throws Exception {
        for (String each : List.of("a", "b", "c")) {
            sbom(each + ".json", each, "1.1.0");
        }
        sbom("s.json", "s", "1-SNAPSHOT");
        pia.answerUploads(
                MockAnswer.of(200, "{\"polling_url\": \"https://sbom.example.org/x\"}"), MockAnswer.of(400, "{}"));
        Settings project = project().with(own("skipSnapshots", "true"));
        project.entries(Stream.of("a", "b", "c", "s")
                .map(each -> entry(
                        each.charAt(0),
                        own("file", each + ".json"),
                        own("productName", each),
                        own("productVersion", each.equals("s") ? "1-SNAPSHOT" : "1.1.0")))
                .toArray(SbomEntry[]::new));

        List<String> message = failure(project).lines().toList();

        assertEquals(
                List.of(
                        "Result of each selected SBOM:",
                        "  \"a.json\", \"a\" \"1.1.0\": accepted",
                        "  \"b.json\", \"b\" \"1.1.0\": not published",
                        "  \"c.json\", \"c\" \"1.1.0\": not attempted",
                        "  \"s.json\", \"s\" \"1-SNAPSHOT\": left out (skipSnapshots)",
                        "A new run sends the accepted SBOMs again."),
                message.subList(message.size() - 6, message.size()));
    }

    // A proxy that asks for a login

    private void useProxy(String user, String password) throws IOException {
        endpoint = own("endpoint", "https://" + name + ".pia.example.org/" + name);
        proxy = Optional.of(new ProxySetting("127.0.0.1", MockPia.shared().proxyPort(), user, password));
    }

    /**
     * The rows of the table, once for a proxy in front of PIA and once for one in front of the token service. The
     * columns: the headers of the proxy; the property, or {@code -} if it is not set; the user in Maven's settings, if there is one; the
     * methods in the message; the reason; what to do; whether the message names the property.
     */
    @ParameterizedTest(name = "{0} | {1} | {2}")
    @CsvSource(
            delimiter = '|',
            quoteCharacter = '\0',
            nullValues = "-",
            value = {
                "Basic r=\"x\"             | - | somebody | Basic         | It has not accepted the login in Maven's settings. | Correct the user and the password in Maven's settings. If they are right, another plugin of this run may have used the HTTP client of the JDK before, and Java has then left out the login. | true",
                "Basic r=\"x\"             | empty | somebody | Basic         | It has not accepted the login in Maven's settings. | Correct the user and the password in Maven's settings. | false",
                "Digest r=\"x\"            | - | somebody | Digest        | The plugin supports only the method Basic, so it has not sent the password. | Use a proxy that offers Basic or needs no login. | false",
                "Digest r=\"x\"            | - | -        | Digest        | The plugin supports only the method Basic. | Use a proxy that offers Basic or needs no login. | false",
                "Basic r=\"x\"             | - | -        | Basic         | Maven's settings name no user for this proxy. | Enter the user and the password of the proxy in Maven's settings. | false",
                "Digest r=\"x\"; Basic     | - | -        | Digest, Basic | Maven's settings name no user for this proxy. | Enter the user and the password of the proxy in Maven's settings. | true",
                "Digest r=\"x\"; Basic     | empty | -        | Digest, Basic | Maven's settings name no user for this proxy. | Enter the user and the password of the proxy in Maven's settings. | false",
                "Basic r=\"x\"             | Basic | somebody | Basic     | The password was not sent, because the Java property jdk.http.auth.tunneling.disabledSchemes forbids the method Basic. | Set this property to nothing. | true",
                "Digest r=\"x\"; Basic     | - | somebody | Digest, Basic | The password was not sent. With Basic, it would travel in readable form, and the proxy also offers a safer method, which the plugin does not support. | Use a proxy that offers only Basic or needs no login, or allow Basic. | true"
            })
    void saysWhyItHasNotLoggedIn(
            String offers,
            String property,
            String user,
            String methods,
            String why,
            String correction,
            boolean namesTheProperty)
            throws Exception {
        Path file = sbom("target/bom.json", "my-product", "1.1.0");
        for (boolean tokenService : List.of(false, true)) {
            useProxy(user == null ? "" : user, user == null ? "" : "wrong-7f3a");
            if (tokenService) {
                String service = "https://" + name + ".pia.example.org/" + name + "/token";
                environment.put("ACTIONS_ID_TOKEN_REQUEST_URL", service);
                environment.put("ACTIONS_ID_TOKEN_REQUEST_TOKEN", "credential-7f3a");
            }
            var host = MockPia.shared().proxy().host(name);
            host.reset();
            host.requireLogin("somebody:secret");
            host.offer(List.of(offers.split(";")).stream()
                    .map(offer -> "Proxy-Authenticate: " + offer.strip())
                    .toArray(String[]::new));
            BodyPublishers.ofString(""); // The JDK reads the property now, and never again.
            if (property == null) {
                System.clearProperty(PROPERTY);
            } else {
                System.setProperty(PROPERTY, property.equals("empty") ? "" : property);
            }

            String message = trusted(() -> failure(project()));

            String shownProxy = "\"127.0.0.1:" + MockPia.shared().proxyPort() + "\"";
            if (tokenService) {
                assertContains(
                        message,
                        "Step \"obtain a token\" failed.",
                        "This SBOM was not sent to PIA.",
                        "The token service " + name + ".pia.example.org: the proxy " + shownProxy
                                + " asks for a login before it connects, so the credential was not sent (status 407).");
            } else {
                checkBeginning(file, message, "transport error", "not published");
                assertContains(
                        message,
                        "There is no complete answer: the proxy asks for a login.",
                        "The proxy " + shownProxy + " has answered with the status 407.",
                        NO_SERVER);
            }
            assertContains(message, "It offers \"" + methods + "\". " + why, "What to do next: " + correction);
            assertEquals(namesTheProperty, message.contains(EMPTY_PROPERTY), message);
            assertEquals(namesTheProperty, message.contains(READABLE), message);
            assertLacks(message, "7f3a", "somebody", "The plugin has tried", STORED);
            assertEquals(0, pia.begunUploads());
            assertEquals(0, pia.tokenRequests().size());
        }
    }

    /** The names of the methods come from outside too. */
    @Test
    void cleansTheMethods() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        useProxy("", "");
        var host = MockPia.shared().proxy().host(name);
        host.requireLogin("somebody:secret");
        host.offer("Proxy-Authenticate: ##vso" + "a".repeat(300));

        assertContains(failure(project()), "It offers \"#\\u0023vso", " (cut, it has 305 characters).");

        host.offer();
        assertContains(
                failure(project()), "It names no method for a login. The plugin supports only the method Basic.");
    }

    private static <T> T trusted(Callable<T> task) throws Exception {
        return MockPia.shared().tls().whileTrusted(task);
    }
}
