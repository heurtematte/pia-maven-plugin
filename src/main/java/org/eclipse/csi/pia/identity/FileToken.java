package org.eclipse.csi.pia.identity;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import org.eclipse.csi.pia.identity.TokenFailure.Reason;
import org.eclipse.csi.pia.text.Text;

/** Takes the token from a file, which it only reads. */
final class FileToken extends TokenSource {
    private final Path folder;
    private final String path;

    FileToken(Path folder, String path) {
        this.folder = folder;
        this.path = path;
    }

    @Override
    public String description() {
        return "read from the file " + Text.name(path);
    }

    @Override
    public IdentityToken obtain(String audience) throws TokenFailure {
        String source = "the file " + Text.name(path);
        String value = read(source);
        if (value.isBlank()) {
            throw new TokenFailure(Reason.EMPTY_FILE, source, "");
        }
        return TokenCheck.check(value, source, audience);
    }

    private String read(String source) throws TokenFailure {
        try {
            Path file = folder.resolve(path);
            if (!Files.exists(file)) {
                throw new TokenFailure(Reason.NO_FILE, source, "");
            }
            // Reading a named pipe would block the build.
            if (!Files.isRegularFile(file)) {
                throw new TokenFailure(Reason.NO_REGULAR_FILE, source, "");
            }
            try (InputStream content = Files.newInputStream(file)) {
                byte[] bytes = content.readNBytes(TokenCheck.LONGEST + 1);
                if (bytes.length > TokenCheck.LONGEST) {
                    throw new TokenFailure(Reason.TOO_LONG, source, "");
                }
                return new String(bytes, StandardCharsets.UTF_8);
            }
        } catch (IOException | InvalidPathException e) {
            throw new TokenFailure(Reason.UNREADABLE_FILE, source, "");
        }
    }
}
