package org.eclipse.csi.pia.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.eclipse.csi.pia.identity.TokenFailure.Reason;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.mock.Tokens;
import org.eclipse.csi.pia.transport.Transport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** contracts/identity-token.md, "The option tokenSource"; 001, FR-001, FR-002 and FR-006. */
class TokenSourceTest {
    private static final String AUDIENCE = "pia.example.org";
    private static final String ADDRESS = "ACTIONS_ID_TOKEN_REQUEST_URL";
    private static final String CREDENTIAL = "ACTIONS_ID_TOKEN_REQUEST_TOKEN";

    @TempDir
    private Path folder;

    private final Map<String, String> environment = new HashMap<>();
    private final String inVariable = Tokens.token(AUDIENCE);
    private final String inFile = Tokens.token(AUDIENCE);
    private MockPia.Part part;
    private String address;

    @BeforeEach
    void prepare(TestInfo test) throws IOException {
        String name = "source-" + test.getTestMethod().orElseThrow().getName();
        part = MockPia.shared().part(name);
        address = MockPia.shared().address(name) + "/token";
        Files.writeString(folder.resolve("token"), inFile);
    }

    private void offerRequest() {
        environment.put(ADDRESS, address);
        environment.put(CREDENTIAL, "credential");
    }

    private TokenSource choose(String option) {
        Transport transport = new Transport(Duration.ofSeconds(10), Duration.ofSeconds(10), any -> Optional.empty());
        return TokenSource.choose(Optional.ofNullable(option), environment, folder, transport, true);
    }

    private static Reason reason(TokenSource source) {
        return assertThrows(TokenFailure.class, () -> source.obtain(AUDIENCE)).reason();
    }

    @Test
    void requestsATokenByDefaultIfThePlatformOffersIt() throws TokenFailure {
        offerRequest();
        environment.put("PIA_ID_TOKEN", inVariable);
        for (String option : new String[] {null, "request"}) {
            TokenSource source = choose(option);
            int before = part.tokenRequests().size();

            assertEquals("requested from the CI platform, a new one for each SBOM", source.description());
            assertTrue(source.ignoresTheDefaultVariable());
            assertEquals(before, part.tokenRequests().size(), "the choice alone requests nothing");
            String value = source.obtain(AUDIENCE).value();
            assertEquals(before + 1, part.tokenRequests().size());
            assertEquals(part.tokenRequests().get(before).token(), value);
        }
    }

    @Test
    void readsTheDefaultVariableIfThePlatformOffersNoRequest() throws TokenFailure {
        TokenSource source = choose(null);

        assertEquals("read from the environment variable PIA_ID_TOKEN", source.description());
        assertEquals(Reason.NO_WAY, reason(source));
        environment.put("PIA_ID_TOKEN", inVariable);
        assertEquals(inVariable, source.obtain(AUDIENCE).value());
    }

    /** A Forgejo runner sets both variables, but leaves them empty if the job has no right. */
    @Test
    void takesARequestOnlyForOfferedIfBothVariablesHaveAValue() {
        for (String[] values : new String[][] {{address, ""}, {"", "credential"}, {" ", " "}, {address, null}}) {
            environment.put(ADDRESS, values[0]);
            environment.computeIfPresent(CREDENTIAL, (name, old) -> null);
            if (values[1] != null) {
                environment.put(CREDENTIAL, values[1]);
            }

            assertEquals(Reason.NO_WAY, reason(choose(null)));
            assertEquals(Reason.NO_RIGHT, reason(choose("request")));
        }
        assertEquals(0, part.tokenRequests().size());
    }

    @Test
    void triesNoSecondWay() {
        environment.put("PIA_ID_TOKEN", inVariable);
        assertEquals(Reason.NO_RIGHT, reason(choose("request")));
        assertEquals(
                "requested from the CI platform, but this job may not request a token",
                choose("request").description());

        offerRequest();
        assertEquals(Reason.NO_VARIABLE, reason(choose("env:MY_TOKEN")));
        assertEquals(Reason.NO_FILE, reason(choose("file:missing")));
        assertEquals(0, part.tokenRequests().size());

        environment.put(CREDENTIAL, "a\nb");
        assertEquals(Reason.CREDENTIAL, reason(choose(null)));
        assertEquals(0, part.tokenRequests().size());
    }

    @Test
    void readsTheConfiguredPlaceEvenIfThePlatformOffersARequest() throws TokenFailure {
        offerRequest();
        environment.put("PIA_ID_TOKEN", Tokens.token(AUDIENCE));
        environment.put("MY_TOKEN", inVariable);

        assertEquals(inVariable, choose("env:MY_TOKEN").obtain(AUDIENCE).value());
        assertEquals(
                "read from the environment variable MY_TOKEN",
                choose("env:MY_TOKEN").description());
        assertEquals(inFile, choose("file:token").obtain(AUDIENCE).value());
        assertEquals("read from the file \"token\"", choose("file:token").description());
        assertEquals(0, part.tokenRequests().size());
    }

    /** Only a request can leave a token unused by surprise. With another way, the project has chosen it itself. */
    @Test
    void knowsWhetherATokenInTheDefaultVariableIsIgnored() {
        environment.put("PIA_ID_TOKEN", inVariable);
        assertFalse(choose(null).ignoresTheDefaultVariable());
        offerRequest();
        assertTrue(choose(null).ignoresTheDefaultVariable());
        assertFalse(choose("env:MY_TOKEN").ignoresTheDefaultVariable());
        assertFalse(choose("file:token").ignoresTheDefaultVariable());
        for (String empty : new String[] {"", " "}) {
            environment.put("PIA_ID_TOKEN", empty);
            assertFalse(choose(null).ignoresTheDefaultVariable());
        }
        environment.remove("PIA_ID_TOKEN");
        assertFalse(choose("request").ignoresTheDefaultVariable());
    }

    @ParameterizedTest
    @ValueSource(strings = {"request", "env:A", "env:_my_Token_7", "file:a", "file:/run/secrets/a b", "file:C:\\a"})
    void acceptsThreeForms(String option) {
        assertTrue(TokenSource.isValid(option));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                " ",
                "Request",
                "request ",
                "requests",
                "env:",
                "env:7A",
                "env:A-B",
                "env:A B",
                "env: A",
                "env:${env.A}",
                "ENV:A",
                "file:",
                "file: ",
                "PIA_ID_TOKEN",
                "/run/token",
                "password-7f3a",
                "https://token.example.org"
            })
    void refusesEveryOtherForm(String option) {
        assertFalse(TokenSource.isValid(option));
    }

    @Test
    void findsATokenAtAnyPosition() {
        String token = Tokens.token(AUDIENCE);
        String cut = token.substring(0, token.indexOf('.') + 1);
        for (String value : new String[] {
            token,
            "env:" + token,
            "file:" + token,
            "file:/run/" + token + "/x",
            "file:a.b/" + token,
            "https://pia.example.org/" + token,
            "https://pia.example.org/?a=" + token,
            "x" + token,
            "xy-_z" + token,
            "Bearer " + token,
            "\n" + token + "\n",
            cut,
            "env:" + cut,
            "x" + cut,
            "xy-_z" + cut,
            token.substring(token.indexOf('.') + 1),
            Tokens.jwt(" {\"alg\":\"none\"}", ""),
        }) {
            assertTrue(TokenSource.containsToken(value));
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                ".",
                "...",
                "request",
                "env:PIA_ID_TOKEN",
                "file:/run/secrets/pia.token",
                "file:target/eyJ.txt",
                "pia.example.org",
                "https://pia.example.org:8443/base.path/",
                "urn:example:pia",
                "0b0c4a5e-0f7f-4b5e-9f0a-3c1d2e4f5a6b",
                "e30.example.org",
                "client-1234.apps.example.com",
                "eyJhbGciOiJSUzI1NiJ9"
            })
    void takesNoOrdinaryNameForAToken(String value) {
        assertFalse(TokenSource.containsToken(value));
    }
}
