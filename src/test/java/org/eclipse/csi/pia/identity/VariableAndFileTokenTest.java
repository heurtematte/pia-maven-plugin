package org.eclipse.csi.pia.identity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.eclipse.csi.pia.identity.TokenFailure.Reason;
import org.eclipse.csi.pia.mock.Tokens;
import org.eclipse.csi.pia.transport.Transport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/** 001, FR-005 and FR-010. */
class VariableAndFileTokenTest {
    private static final String AUDIENCE = "pia.example.org";

    @TempDir
    private Path folder;

    private final Map<String, String> environment = new HashMap<>();

    private TokenSource source(String option) {
        Transport unused = new Transport(Duration.ofSeconds(1), Duration.ofSeconds(1), address -> Optional.empty());
        return TokenSource.choose(Optional.of(option), environment, folder, unused, false);
    }

    private Reason reason(TokenSource source) {
        return failure(source).reason();
    }

    private static TokenFailure failure(TokenSource source) {
        return assertThrows(TokenFailure.class, () -> source.obtain(AUDIENCE));
    }

    @Test
    void readsAVariableAgainForEachToken() throws TokenFailure {
        TokenSource source = source("env:MY_TOKEN");
        for (int i = 0; i < 2; i++) {
            String value = Tokens.token(AUDIENCE);
            environment.put("MY_TOKEN", " " + value + "\n");

            assertEquals(value, source.obtain(AUDIENCE).value());
        }
        assertEquals(
                "the environment variable MY_TOKEN", source.obtain(AUDIENCE).source());
    }

    @Test
    void refusesAVariableWithoutAToken() {
        TokenSource source = source("env:MY_TOKEN");

        assertEquals(Reason.NO_VARIABLE, reason(source));
        environment.put("MY_TOKEN", "");
        assertEquals(Reason.NO_VARIABLE, reason(source));
        environment.put("MY_TOKEN", " \n");
        assertEquals(Reason.NO_VARIABLE, reason(source));
        environment.put("MY_TOKEN", "a".repeat(65_537));
        assertEquals(Reason.TOO_LONG, reason(source));
        environment.put("MY_TOKEN", "password-7f3a");
        assertEquals(Reason.PARTS, reason(source));
        assertEquals("the environment variable MY_TOKEN", failure(source).source());
    }

    @Test
    void readsAFileAgainForEachTokenAndLeavesItUnchanged() throws Exception {
        Path file = Files.createDirectory(folder.resolve("run")).resolve("token");
        for (TokenSource source :
                new TokenSource[] {source("file:run/token"), source("file:" + file.toAbsolutePath())}) {
            for (int i = 0; i < 2; i++) {
                String value = Tokens.token(AUDIENCE);
                byte[] content = ("\n" + value + "\r\n").getBytes();
                Files.write(file, content);
                FileTime changed = Files.getLastModifiedTime(file);

                assertEquals(value, source.obtain(AUDIENCE).value());

                assertArrayEquals(content, Files.readAllBytes(file));
                assertEquals(changed, Files.getLastModifiedTime(file));
            }
        }
        assertEquals(
                "the file \"run/token\"",
                source("file:run/token").obtain(AUDIENCE).source());
    }

    @Test
    void refusesAFileWithoutAToken() throws IOException {
        TokenSource source = source("file:token");
        Path file = folder.resolve("token");

        assertEquals(Reason.NO_FILE, reason(source));
        Files.writeString(file, "");
        assertEquals(Reason.EMPTY_FILE, reason(source));
        Files.writeString(file, "\n \n");
        assertEquals(Reason.EMPTY_FILE, reason(source));
        Files.writeString(file, "a".repeat(65_537));
        assertEquals(Reason.TOO_LONG, reason(source));
        Files.writeString(file, "password-7f3a");
        assertEquals(Reason.PARTS, reason(source));
        assertEquals("the file \"token\"", failure(source).source());
        Files.write(file, new byte[] {(byte) 0xFF, (byte) 0xFE, 0, 1});
        assertEquals(Reason.CHARACTERS, reason(source));

        assertEquals(Reason.NO_REGULAR_FILE, reason(source("file:.")));
        assertEquals(Reason.UNREADABLE_FILE, reason(source("file:a\u0000b")));
    }

    /** A wrong path can lead to a file of any size. Reading all of it would fill the memory. */
    @Test
    @DisabledOnOs(OS.WINDOWS)
    @Timeout(20)
    void readsNoMoreThanTheLongestToken() throws IOException {
        Path file = folder.resolve("token");
        try (SeekableByteChannel hole =
                Files.newByteChannel(file, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            hole.position(100_000_000_000L).write(ByteBuffer.wrap(new byte[1]));
        }

        assertEquals(Reason.TOO_LONG, reason(source("file:token")));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    @Timeout(value = 10, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void refusesANamedPipeAndAFileThatNobodyMayRead() throws Exception {
        Path pipe = folder.resolve("pipe");
        assertEquals(0, new ProcessBuilder("mkfifo", pipe.toString()).start().waitFor());
        assertEquals(Reason.NO_REGULAR_FILE, reason(source("file:pipe")));

        Path file = Files.writeString(folder.resolve("token"), Tokens.token(AUDIENCE));
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("---------"));
        assumeFalse(Files.isReadable(file), "The user root may read every file");
        assertEquals(Reason.UNREADABLE_FILE, reason(source("file:token")));
    }
}
