package org.eclipse.csi.pia.publish;

import static org.eclipse.csi.pia.publish.Values.byDefault;
import static org.eclipse.csi.pia.publish.Values.connection;
import static org.eclipse.csi.pia.publish.Values.incomplete;
import static org.eclipse.csi.pia.publish.Values.own;
import static org.eclipse.csi.pia.publish.Values.value;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.eclipse.csi.pia.mock.Tokens;
import org.eclipse.csi.pia.publish.OptionValue.Gap;
import org.eclipse.csi.pia.publish.OptionValue.Origin;
import org.eclipse.csi.pia.publish.Values.Settings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The rules for the connection to PIA (data-model.md, "Connection settings"). */
class ConnectionSettingsTest {
    private static Problem only(ConnectionSettings connection) {
        List<Problem> problems = connection.problems().toList();
        assertEquals(1, problems.size(), problems::toString);
        return problems.get(0);
    }

    @Test
    void acceptsAnAddressWithAPathAndASlashAtTheEnd() {
        for (String address : List.of(
                "https://pia.example.org",
                "https://pia.example.org/",
                "https://pia.example.org:8443/security/pia/",
                "https://192.0.2.1",
                "https://[2001:db8::7]")) {
            assertEquals(
                    List.of(), connection(own("endpoint", address)).problems().toList(), address);
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
                    http://pia.example.org             | begin with https://
                    http://127.0.0.1:8080              | allowHttpOnLoopback
                    pia.example.org                    | begin with https://
                    https:/pia.example.org             | no usable host name
                    https:///pia                       | no usable host name
                    https://pia_test.example.org       | no usable host name
                    https://pia.example.org:0          | port
                    https://pia.example.org:65536      | port
                    https://pia.example.org?a=b        | query
                    https://pia.example.org#a          | fragment
                    not an address                     | not a valid address
                    """)
    void refusesAnAddressThatCannotBeUsed(String address, String what) {
        Problem problem = only(connection(own("endpoint", address)));

        assertEquals("Option endpoint", problem.subject());
        assertEquals("POM org.example:my-product, line 7", problem.place());
        assertTrue(problem.what().contains(what), problem::what);
        assertTrue(problem.correction().contains("https://pia.example.org"), problem::correction);
    }

    @Test
    void neverRepeatsAPasswordInTheAddress() {
        Problem problem = only(connection(own("endpoint", "https://user:hunter2@pia.example.org")));

        assertTrue(problem.what().contains("a user name or a password"), problem::what);
        assertFalse(problem.toString().contains("hunter2"));
        assertFalse(problem.toString().contains("user:"));
    }

    @Test
    void namesTheRightAddressInsteadOfThatOfTheService() {
        Problem problem = only(connection(own("endpoint", "https://pia.example.org/pia/v1/upload/sbom")));

        assertTrue(problem.what().contains("Use \"https://pia.example.org/pia\""), problem::what);
    }

    @Test
    void acceptsHttpOnlyForThisMachineAndOnlyIfAllowed() {
        OptionValue allowed = own("allowHttpOnLoopback", "true");

        assertEquals(
                List.of(),
                connection(own("endpoint", "http://127.0.0.1:8080"), allowed)
                        .problems()
                        .toList());
        assertTrue(only(connection(own("endpoint", "http://pia.example.org"), allowed))
                .what()
                .contains("without encryption"));
    }

    @Test
    void saysWhoCanSupplyAMissingAddress() {
        ConnectionSettings nothing = connection(byDefault("endpoint", ""), byDefault("audience", ""));

        assertEquals(List.of(), nothing.problems().toList());
        List<Problem> missing = nothing.missing().toList();
        assertEquals(1, missing.size(), missing::toString);
        assertEquals("Option endpoint", missing.get(0).subject());
        assertTrue(missing.get(0).correction().contains("<endpoint>"));
        assertTrue(missing.get(0).correction().contains("PIA_ENDPOINT"));
        assertEquals(List.of(), connection().missing().toList());
    }

    // The audience that nobody has set (FR-006)

    @ParameterizedTest
    @CsvSource({
        "https://pia.example.org,                     pia.example.org",
        "https://PIA.Example.ORG:8443/security/pia/,  pia.example.org",
        "https://pia.example.org.,                    pia.example.org",
        "https://xn--bcher-kva.example,               xn--bcher-kva.example",
        "https://192.0.2.1:8443,                      192.0.2.1",
        "https://[2001:DB8::7]:8443/,                 [2001:db8::7]"
    })
    void takesTheHostOfTheAddressAsTheAudience(String address, String host) {
        ConnectionSettings settings = connection(own("endpoint", address), byDefault("audience", ""));

        assertEquals(
                new OptionValue("audience", host, Origin.DEFAULT, "host of the endpoint", Gap.NONE),
                settings.audience());
        assertTrue(settings.audienceFromAddress());
        assertEquals(List.of(), settings.problems().toList());
        assertEquals(List.of(), settings.missing().toList());
    }

    @Test
    void keepsAnAudienceThatIsSet() {
        for (Origin origin : List.of(Origin.OWN_POM, Origin.INHERITED, Origin.UNKNOWN, Origin.ENVIRONMENT)) {
            OptionValue audience = value("audience", "urn:example:pia", origin);

            assertEquals(audience, connection(audience).audience());
            assertFalse(connection(audience).audienceFromAddress());
        }
    }

    /** The address is the mistake. Nothing is taken from it, and there is no second message. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://pia.example.org",
                "https://user:hunter2@pia.example.org",
                "https://pia.example.org/v1/upload/sbom",
                "https://pia_test.example.org",
                "not an address"
            })
    void takesNothingFromAnAddressThatCannotBeUsed(String address) {
        ConnectionSettings settings = connection(own("endpoint", address), byDefault("audience", ""));

        assertEquals("Option endpoint", only(settings).subject());
        assertEquals("", settings.audience().value());
        assertFalse(settings.audienceFromAddress());
        assertEquals(List.of(), settings.missing().toList());
    }

    @Test
    void takesNothingFromTheAddressIfTheAudienceIsIncomplete() {
        for (Gap gap : List.of(Gap.EMPTY, Gap.UNDEFINED, Gap.HIDDEN)) {
            ConnectionSettings settings = connection(incomplete("audience", Origin.OWN_POM, gap));

            Problem problem = only(settings);
            assertEquals("Option audience", problem.subject());
            assertEquals(
                    gap != Gap.HIDDEN,
                    problem.correction()
                            .contains("does not use the environment variable or the host of the address instead"),
                    problem::correction);
            assertEquals("", settings.audience().value());
        }
    }

    /** An option that is there but empty is no missing one, and appears once. */
    @Test
    void reportsAnIncompleteAddressOnlyOnce() {
        ConnectionSettings empty = connection(Values.incomplete("endpoint", Origin.OWN_POM, Gap.EMPTY));

        assertTrue(only(empty).what().contains("empty"));
        assertEquals(List.of(), empty.missing().toList());
    }

    @ParameterizedTest
    @ValueSource(strings = {"endpoint", "audience", "tokenSource"})
    void neverShowsATokenInThePlaceOfAName(String option) {
        String token = Tokens.token("pia.example.org");
        for (String text : List.of(token, "https://pia.example.org/" + token, "x " + token + " y")) {
            Problem problem = only(connection(value(option, text, Origin.ENVIRONMENT)));

            assertEquals("Option " + option, problem.subject());
            assertFalse(problem.toString().contains(token.substring(0, 12)), option);
            assertTrue(problem.what().contains("until it expires"), problem::what);
            assertTrue(problem.correction().contains("administrators of PIA"), problem::correction);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "00", "-1", "+5", "1.5", "10s", "ten", "1e3", " 5", "٣"})
    void refusesATimeLimitThatIsNoWholeNumberGreaterThanZero(String text) {
        for (String option : List.of("connectTimeoutSeconds", "answerTimeoutSeconds")) {
            Problem problem = only(connection(own(option, text)));

            assertEquals("Option " + option, problem.subject());
            assertTrue(problem.correction().contains("whole number greater than 0"), problem::correction);
        }
    }

    @Test
    void readsTheTimeLimits() {
        ConnectionSettings limits =
                connection(own("connectTimeoutSeconds", "007"), own("answerTimeoutSeconds", "99999999999999999999"));

        assertEquals(List.of(), limits.problems().toList());
        assertEquals(Duration.ofSeconds(7), limits.connectLimit());
        assertTrue(limits.answerLimit().toDays() > 365, "a limit that is too large for Java is a very long one");
        assertEquals(Duration.ofSeconds(120), connection().answerLimit());
    }

    @ParameterizedTest
    @ValueSource(strings = {"request", "env:MY_TOKEN", "file:target/token"})
    void acceptsEachWayToGetAToken(String way) {
        assertEquals(List.of(), connection(own("tokenSource", way)).problems().toList());
    }

    /** The value could be a secret, so the message does not show it. */
    @ParameterizedTest
    @ValueSource(strings = {"variable", "env:", "env:1A", "file:", "REQUEST", "s3cret"})
    void refusesEveryOtherWay(String way) {
        Problem problem = only(connection(own("tokenSource", way)));

        assertEquals("Option tokenSource", problem.subject());
        assertTrue(problem.correction().contains("request, env:NAME or file:PATH"), problem::correction);
        assertFalse(problem.what().contains(way), problem::what);
    }

    @Test
    void refusesAWrongSwitchForTests() {
        assertTrue(only(connection(own("allowHttpOnLoopback", "yes"))).what().contains("\"yes\""));
    }

    // Several projects

    /** With different settings, an SBOM could go to the wrong installation. */
    @ParameterizedTest
    @CsvSource({
        "endpoint, https://other.example.org",
        "audience, other",
        "tokenSource, request",
        "connectTimeoutSeconds, 11",
        "answerTimeoutSeconds, 121",
        "allowHttpOnLoopback, true"
    })
    void findsEachSettingThatDiffers(String option, String text) {
        Path folder = Path.of("my-product");
        ProjectSettings first = new Settings(folder).build();
        ProjectSettings second = new Settings(folder)
                .connection(value(option, text, Origin.INHERITED))
                .build();

        List<Problem> problems =
                ConnectionSettings.differences(List.of(first, first, second)).toList();

        assertEquals(1, problems.size(), problems::toString);
        assertEquals("Option " + option, problems.get(0).subject());
        assertTrue(problems.get(0).what().contains("(POM org.example:parent, line 9)"), problems::toString);
        assertFalse(problems.toString().contains(text + " "), problems::toString);
    }

    @Test
    void doesNotCompareAValueThatIsAProblemAlready() {
        Path folder = Path.of("my-product");
        ProjectSettings incomplete = new Settings(folder)
                .connection(incomplete("endpoint", Origin.OWN_POM, Gap.EMPTY))
                .build();

        assertEquals(
                List.of(),
                ConnectionSettings.differences(List.of(new Settings(folder).build(), incomplete))
                        .toList());
    }

    @Test
    void acceptsTheSameValueFromDifferentPlaces() {
        Path folder = Path.of("my-product");
        ProjectSettings inherited = new Settings(folder)
                .connection(value("audience", Values.AUDIENCE, Origin.INHERITED))
                .build();

        assertEquals(
                List.of(),
                ConnectionSettings.differences(List.of(new Settings(folder).build(), inherited))
                        .toList());
    }

    private static List<String> differences(ProjectSettings... projects) {
        return ConnectionSettings.differences(List.of(projects))
                .map(Problem::subject)
                .toList();
    }

    @Test
    void comparesAnAudienceFromTheAddressByItsValue() {
        Path folder = Path.of("my-product");
        ProjectSettings derived =
                new Settings(folder).connection(byDefault("audience", "")).build();
        ProjectSettings same = new Settings(folder).build();
        ProjectSettings other =
                new Settings(folder).connection(own("audience", "other")).build();

        assertEquals(List.of(), differences(derived, same));
        assertEquals(List.of("Option audience"), differences(derived, other));
        assertTrue(ConnectionSettings.differences(List.of(derived, other))
                .findFirst()
                .orElseThrow()
                .what()
                .contains("(host of the endpoint)"));
    }

    /** The audience differs only because the address does. */
    @Test
    void reportsAnotherAddressOnlyOnce() {
        Path folder = Path.of("my-product");
        OptionValue none = byDefault("audience", "");
        ProjectSettings first = new Settings(folder).connection(none).build();
        ProjectSettings second = new Settings(folder)
                .connection(own("endpoint", "https://other.example.org"), none)
                .build();
        ProjectSettings complete = new Settings(folder).build();
        ProjectSettings wrong = new Settings(folder)
                .connection(incomplete("endpoint", Origin.OWN_POM, Gap.EMPTY), none)
                .build();

        assertEquals(List.of("Option endpoint"), differences(first, second));
        assertEquals(List.of("Option endpoint"), differences(complete, second));
        assertEquals(List.of(), differences(complete, wrong));
    }
}
