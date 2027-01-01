package org.eclipse.csi.pia.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** contracts/identity-token.md, "The warning about the audience"; 001, FR-003. */
class AudienceHostTest {
    private static final String ADDRESS = "https://pia.example.org:8443/base";

    @ParameterizedTest
    @CsvSource({
        "https://staging.example.org,             staging.example.org",
        "https://staging.example.org:8443/base,   staging.example.org",
        "HTTP://Staging.example.org?a=b,          Staging.example.org",
        "//staging.example.org#part,              staging.example.org",
        "https://intranet/pia,                    intranet",
        "https://[2001:db8::7]:8443/,             [2001:db8::7]",
        "staging.example.org,                     staging.example.org",
        "staging.example.org:8443/base,           staging.example.org",
        "staging.example.org.,                    staging.example.org.",
        "staging.example.org/pia.example.org,     staging.example.org",
        "pia.example.org.evil.example,            pia.example.org.evil.example",
        "example.org,                             example.org",
        "192.0.2.7,                               192.0.2.7",
        "192.0.2.7:8443,                          192.0.2.7",
        "[2001:db8::7]:8443,                      [2001:db8::7]",
        "2001:db8::7,                             [2001:db8::7]",
        "2001:db8:0:0:0:0:0:7/base,               [2001:db8:0:0:0:0:0:7]",
        "localhost,                               localhost",
        "LOCALHOST:8080,                          LOCALHOST",
        "bücher.example,                          bücher.example",
        "client-1234.apps,                        client-1234.apps"
    })
    void findsAnotherHost(String audience, String host) {
        assertEquals(host, AudienceHost.other(audience, ADDRESS));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "pia.example.org",
                "PIA.Example.ORG",
                "pia.example.org.",
                "pia.example.org:443",
                "https://pia.example.org",
                "http://pia.example.org:8080/other?a=b#c",
                "//PIA.example.org./"
            })
    void acceptsTheSameHost(String audience) {
        assertEquals("", AudienceHost.other(audience, ADDRESS));
    }

    @Test
    void comparesInternationalNamesAndOtherAddresses() {
        assertEquals("", AudienceHost.other("BÜCHER.example", "https://xn--bcher-kva.example/"));
        assertEquals("", AudienceHost.other("xn--bcher-kva.example", "https://XN--BCHER-KVA.example."));
        assertEquals("", AudienceHost.other("[2001:DB8::7]:80", "https://[2001:db8::7]"));
        assertEquals("", AudienceHost.other("2001:DB8::7", "https://[2001:db8::7]"));
        assertEquals("", AudienceHost.other("localhost", "http://localhost:8080"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "pia",
                "PIA production",
                "urn:example:pia",
                "api://pia",
                "0b0c4a5e-0f7f-4b5e-9f0a-3c1d2e4f5a6b",
                "pia/1.2",
                "1.2.3",
                "v1.2",
                "https://",
                "https:///base",
                "/base/pia.example.org",
                "?a=staging.example.org",
                "somebody@example.org",
                "a..b",
                ".example",
                "pia.example.org is the audience",
                "line\nbreak.example.org"
            })
    void warnsAboutNoTextWithoutAHost(String audience) {
        assertEquals("", AudienceHost.other(audience, ADDRESS));
    }
}
