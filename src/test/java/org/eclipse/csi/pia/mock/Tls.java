package org.eclipse.csi.pia.mock;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.concurrent.Callable;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

/**
 * A throwaway key and its certificate for {@code pia.example.org} and the hosts below it. No authority has signed the
 * certificate, so only a client that uses the trust store of this class accepts it.
 */
public final class Tls {
    /** The password of the trust store. */
    public static final String PASSWORD = "changeit";

    private final KeyStore keys;
    private final KeyStore trusted;
    private final Path trustStore;

    private Tls(KeyStore keys, KeyStore trusted, Path trustStore) {
        this.keys = keys;
        this.trusted = trusted;
        this.trustStore = trustStore;
    }

    /** Creates the files in this folder and replaces those of an earlier run. */
    static Tls create(Path folder) throws IOException {
        Path key = folder.resolve("key.p12");
        Files.createDirectories(folder);
        Files.deleteIfExists(key);
        generate(key);
        try {
            KeyStore keys = KeyStore.getInstance(key.toFile(), PASSWORD.toCharArray());
            KeyStore trusted = KeyStore.getInstance("PKCS12");
            trusted.load(null, null);
            trusted.setCertificateEntry("pia", keys.getCertificate("pia"));
            Path trustStore = folder.resolve("trust.p12").toAbsolutePath();
            try (OutputStream file = Files.newOutputStream(trustStore)) {
                trusted.store(file, PASSWORD.toCharArray());
            }
            return new Tls(keys, trusted, trustStore);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void generate(Path key) throws IOException {
        Process keytool = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "keytool")
                                .toString(),
                        "-genkeypair",
                        "-alias",
                        "pia",
                        "-keyalg",
                        "EC",
                        "-groupname",
                        "secp256r1",
                        "-dname",
                        "CN=pia.example.org",
                        "-ext",
                        "SAN=dns:pia.example.org,dns:*.pia.example.org",
                        "-validity",
                        "2",
                        "-storetype",
                        "PKCS12",
                        "-keystore",
                        key.toString(),
                        "-storepass",
                        PASSWORD)
                .redirectErrorStream(true)
                .start();
        String output = new String(keytool.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            if (keytool.waitFor() != 0) {
                throw new IOException("keytool: " + output);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
    }

    /** A file for the property {@code javax.net.ssl.trustStore}. It contains only this certificate. */
    public Path trustStore() {
        return trustStore;
    }

    /** The settings of a client that trusts only this certificate. */
    public SSLContext clientContext() {
        try {
            TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trust.init(trusted);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, trust.getTrustManagers(), null);
            return context;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Runs a task while everything in this process that trusts what the JDK trusts accepts only this certificate. */
    public <T> T whileTrusted(Callable<T> task) throws Exception {
        System.setProperty("javax.net.ssl.trustStore", trustStore.toString());
        System.setProperty("javax.net.ssl.trustStorePassword", PASSWORD);
        try {
            return task.call();
        } finally {
            System.clearProperty("javax.net.ssl.trustStore");
            System.clearProperty("javax.net.ssl.trustStorePassword");
        }
    }

    SSLContext serverContext() {
        try {
            KeyManagerFactory key = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            key.init(keys, PASSWORD.toCharArray());
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(key.getKeyManagers(), null, null);
            return context;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
