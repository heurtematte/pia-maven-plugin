package org.eclipse.csi.pia.transport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** contracts/maven-goal.md, {@code endpoint} and {@code allowHttpOnLoopback}; 001, FR-014. */
class AddressTest {
    private static final String NO_HOST = "it has no usable host name";
    private static final String NOT_HTTPS = "it has to begin with https://";

    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://pia.example.org",
                "https://pia.example.org/",
                "HTTPS://PIA.Example.ORG/base/path",
                "https://pia.example.org.:8443/base",
                "https://xn--bcher-kva.example",
                "https://intranet",
                "https://3com.example",
                "https://pia.example.org:1",
                "https://pia.example.org:65535",
                "https://192.0.2.7/base",
                "https://[2001:db8::7]:8443",
                "https://127.0.0.1:8443",
                "https://pia.example.org/a%20b"
            })
    void acceptsHttps(String address) {
        assertEquals("", Address.problem(address, false, false));
        assertEquals("", Address.problem(address, true, true));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "''                                | it has to begin with https://",
                "pia.example.org                   | it has to begin with https://",
                "//pia.example.org                 | it has to begin with https://",
                "ftp://pia.example.org             | it has to begin with https://",
                "mailto:pia@example.org            | it has to begin with https://",
                "pia.example.org:8443              | it has to begin with https://",
                "https://pia.example.org/a b       | it is not a valid address",
                "https://pia.example.org/${path}   | it is not a valid address",
                "https:/pia.example.org            | it has no usable host name",
                "https:pia.example.org             | it has no usable host name",
                "https:///base                     | it has no usable host name",
                "https://pia_test.example.org      | it has no usable host name",
                "https://-pia.example.org          | it has no usable host name",
                "https://127.1                     | it has no usable host name",
                "https://256.0.0.1                 | it has no usable host name",
                "https://:8443                     | it has no usable host name",
                "https://pia.example.org:0         | its port is not between 1 and 65535",
                "https://pia.example.org:65536     | its port is not between 1 and 65535",
                "https://pia.example.org:          | its port is not between 1 and 65535",
                "https://pia.example.org?a=b       | it contains a query",
                "https://pia.example.org/base?     | it contains a query",
                "https://pia.example.org/base#part | it contains a fragment",
                "https://pia.example.org/base#     | it contains a fragment"
            })
    void saysWhatIsWrong(String address, String problem) {
        assertEquals(problem, Address.problem(address, true, false));
    }

    @Test
    void explainsHowToWriteInternationalCharacters() {
        assertEquals(
                NO_HOST + ". Write an international name in its ASCII form, which begins with xn--",
                Address.problem("https://bücher.example", false, false));
        assertEquals(
                "it contains characters that have to be percent-encoded",
                Address.problem("https://pia.example.org/é", false, false));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://user:pass-7f3a@pia.example.org",
                "https://user@pia.example.org/base?a=b",
                "http://user:pass-7f3a@127.0.0.1",
                "https://user:pass-7f3a@pia_test.example.org",
                "https://@pia.example.org"
            })
    void refusesALoginWithoutShowingIt(String address) {
        String problem = Address.problem(address, true, true);

        assertEquals("it contains a user name or a password, which must not be there", problem);
    }

    /** The token service of a CI platform names its parameters there (contracts/identity-token.md). */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://token.example.org//path/idtoken/123?api-version=2.0",
                "https://token.example.org/path?",
                "https://token.example.org/path?a=b&c=%C3%A9"
            })
    void acceptsAQueryIfTheCallerAllowsIt(String address) {
        assertEquals("", Address.problem(address, false, true));
        assertEquals("it contains a query", Address.problem(address, false, false));
        assertEquals("it contains a fragment", Address.problem(address + "#part", false, true));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://127.0.0.1:8080/base",
                "http://127.255.3.4",
                "http://localhost:8080",
                "HTTP://LocalHost",
                "http://[::1]:8080",
                "http://[0:0:0:0:0:0:0:1]"
            })
    void allowsPlainHttpOnlyOnThisMachineAndOnlyWithTheOption(String address) {
        assertTrue(Address.isLoopback(URI.create(address)));
        assertEquals("", Address.problem(address, true, false));
        assertEquals(
                "it has to begin with https://. For a test with a server on the same machine, the option"
                        + " allowHttpOnLoopback allows http://",
                Address.problem(address, false, false));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://pia.example.org",
                "http://localhost.example.org",
                "http://127.0.0.1.example.org",
                "http://localhost.",
                "http://128.0.0.1",
                "http://0.0.0.0",
                "http://192.168.0.1",
                "http://[::]",
                "http://[::ffff:127.0.0.1]",
                "http://[2001:db8::1]"
            })
    void refusesPlainHttpToEveryOtherHost(String address) {
        assertFalse(Address.isLoopback(URI.create(address)));
        assertEquals(
                NOT_HTTPS + ", because the token must not be sent without encryption",
                Address.problem(address, true, false));
        assertEquals(
                NOT_HTTPS + ", because the token must not be sent without encryption",
                Address.problem(address, false, false));
    }
}
