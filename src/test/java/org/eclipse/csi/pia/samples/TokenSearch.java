package org.eclipse.csi.pia.samples;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Looks for the secrets of a sample in everything that its builds leave behind: research.md, R25. It also finds a piece
 * of 16 characters of a secret, and its forms in Base64.
 */
public final class TokenSearch {
    private static final int PIECE = 16;

    /** How Maven itself prints the configuration of a goal at the level DEBUG, before the goal starts (001, FR-007). */
    private static final Pattern CONFIGURATION =
            Pattern.compile("\\(f\\) (?:tokenSource|audience) = |<(?:tokenSource|audience)[ >]");

    private static final Pattern LEVEL = Pattern.compile("^\\[(DEBUG|INFO|WARNING|ERROR)\\]");

    private final Set<String> pieces = new HashSet<>();
    private final Set<String> shortSecrets = new HashSet<>();

    /** Looks for this secret from now on. */
    public void add(String secret) {
        addPieces(secret);
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        for (int before = 0; before < 3; before++) {
            byte[] shifted = new byte[before + bytes.length];
            System.arraycopy(bytes, 0, shifted, before, bytes.length);
            // The first and the last characters also depend on what stands next to the secret. The alphabet for
            // addresses gives the same text, because a secret contains none of the characters ">", "?" and "~".
            String encoded = Base64.getEncoder().withoutPadding().encodeToString(shifted);
            addPieces(encoded.substring(before == 0 ? 0 : 4, shifted.length / 3 * 4));
        }
    }

    /** Looks for this password from now on, and for the login that the header {@code Proxy-Authorization} contains. */
    public void addLogin(String user, String password) {
        shortSecrets.add(password);
        shortSecrets.add(Base64.getEncoder().encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8)));
    }

    private void addPieces(String text) {
        for (int i = 0; i + PIECE <= text.length(); i++) {
            pieces.add(text.substring(i, i + PIECE));
        }
    }

    /** The lines of the output of a build that contain a secret. */
    public List<String> inOutput(String output) {
        List<String> found = new ArrayList<>();
        String[] lines = output.split("\n", -1);
        boolean debug = false;
        for (int i = 0; i < lines.length; i++) {
            Matcher level = LEVEL.matcher(lines[i]);
            debug = level.find() ? level.group(1).equals("DEBUG") : debug;
            boolean printedByMaven = debug && CONFIGURATION.matcher(lines[i]).find();
            if (!printedByMaven && hasSecret(lines[i])) {
                found.add("a secret in line " + (i + 1) + " of the output");
            }
        }
        return found;
    }

    /** The files below a folder that contain a secret, also in their names, except those that the test names. */
    public List<String> inFiles(Path folder, Set<Path> exceptions) throws IOException {
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                String name = folder.relativize(file).toString();
                if (hasSecret(name)) {
                    found.add("a secret in the name of a file in "
                            + folder.relativize(file).getParent());
                }
                if (!exceptions.contains(file)) {
                    search(name, Files.readAllBytes(file), found);
                }
            }
        }
        return found;
    }

    private void search(String name, byte[] content, List<String> found) throws IOException {
        if (hasSecret(new String(content, StandardCharsets.ISO_8859_1))) {
            found.add("a secret in " + name);
        }
        if (content.length > 1 && content[0] == 'P' && content[1] == 'K') {
            try (ZipInputStream archive = new ZipInputStream(new ByteArrayInputStream(content))) {
                for (ZipEntry entry = archive.getNextEntry(); entry != null; entry = archive.getNextEntry()) {
                    search(name + "!" + entry.getName(), archive.readAllBytes(), found);
                }
            }
        }
    }

    private boolean hasSecret(String text) {
        for (int i = 0; i + PIECE <= text.length(); i++) {
            if (pieces.contains(text.substring(i, i + PIECE))) {
                return true;
            }
        }
        return shortSecrets.stream().anyMatch(text::contains);
    }
}
