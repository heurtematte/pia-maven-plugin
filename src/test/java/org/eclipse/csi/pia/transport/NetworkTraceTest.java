package org.eclipse.csi.pia.transport;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** research.md, R17: which values print a token was measured with the JDK. */
class NetworkTraceTest {
    private static final String CLIENT = "jdk.httpclient.HttpClient.log";
    private static final String TLS = "javax.net.debug";

    @TempDir
    private Path java;

    private String realHome;

    /** A Java installation with an empty file {@code conf/net.properties}. */
    @BeforeEach
    void replaceTheInstallation() throws IOException {
        realHome = System.getProperty("java.home");
        Files.createDirectory(java.resolve("conf"));
        write("");
        System.setProperty("java.home", java.toString());
    }

    @AfterEach
    void restore() {
        System.setProperty("java.home", realHome);
        System.clearProperty(CLIENT);
        System.clearProperty(TLS);
    }

    private void write(String line) throws IOException {
        Files.writeString(java.resolve("conf/net.properties"), "# a comment\n" + line + "\n");
    }

    @Test
    void findsNothingByDefault() throws IOException {
        assertEquals(List.of(), NetworkTrace.printing());

        Files.delete(java.resolve("conf/net.properties"));
        assertEquals(List.of(), NetworkTrace.printing());
    }

    @ParameterizedTest
    @ValueSource(strings = {"headers", "all", "HEADERS", "All", "errors,headers", "requests, all ,ssl", "headers,"})
    void findsATraceOfTheHeaders(String value) throws IOException {
        System.setProperty(CLIENT, value);
        assertEquals(List.of(CLIENT), NetworkTrace.printing());

        System.clearProperty(CLIENT);
        write(CLIENT + "=" + value);
        assertEquals(List.of(CLIENT), NetworkTrace.printing());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "errors", "requests", "ssl,trace,channel", "frames:control:data", "content", "header"})
    void allowsOtherTracesOfTheClient(String value) throws IOException {
        System.setProperty(CLIENT, value);
        assertEquals(List.of(), NetworkTrace.printing());

        System.clearProperty(CLIENT);
        write(CLIENT + "=" + value);
        assertEquals(List.of(), NetworkTrace.printing());
    }

    /** The JDK reads the file only if the system property is not set. */
    @Test
    void prefersTheSystemProperty() throws IOException {
        write(CLIENT + "=all");
        System.setProperty(CLIENT, "errors");

        assertEquals(List.of(), NetworkTrace.printing());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "all", "ALL", "ssl:all", "ssl:record:plaintext", "PlainText", "ssl,plaintext"})
    void findsATraceOfTheDecryptedData(String value) {
        System.setProperty(TLS, value);

        assertEquals(List.of(TLS), NetworkTrace.printing());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ssl", "ssl:handshake", "ssl:handshake:verbose", "trustmanager", "help"})
    void allowsOtherTracesOfTls(String value) throws IOException {
        System.setProperty(TLS, value);
        // The JDK does not read this one from the file.
        write(TLS + "=all");

        assertEquals(List.of(), NetworkTrace.printing());
    }

    @Test
    void findsBoth() {
        System.setProperty(CLIENT, "all");
        System.setProperty(TLS, "all");

        assertEquals(List.of(CLIENT, TLS), NetworkTrace.printing());
    }
}
