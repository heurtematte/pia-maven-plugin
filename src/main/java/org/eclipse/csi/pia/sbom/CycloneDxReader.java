package org.eclipse.csi.pia.sbom;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.eclipse.csi.pia.json.Json;
import org.eclipse.csi.pia.json.JsonProblem;

/** Reads an SBOM in the JSON format of CycloneDX. It does not compare the file with the schema, because PIA decides. */
public final class CycloneDxReader {
    private static final List<String> FORMAT = List.of("bomFormat");
    private static final List<String> SPEC_VERSION = List.of("specVersion");
    private static final List<String> NAME = List.of("metadata", "component", "name");
    private static final List<String> VERSION = List.of("metadata", "component", "version");

    /** The longest array that Java can create on every platform. */
    private static final int LARGEST = Integer.MAX_VALUE - 8;

    private CycloneDxReader() {}

    /**
     * Reads a file once and makes all checks on the bytes that it has read.
     *
     * @param file the file
     * @return its content and the values that it states
     * @throws SbomProblem if the file is no SBOM that the plugin can publish
     */
    public static CheckedSbom read(Path file) throws SbomProblem {
        byte[] content = content(file);
        Map<List<String>, String> stated;
        try {
            stated = Json.texts(content, Set.of(FORMAT, SPEC_VERSION, NAME, VERSION));
        } catch (JsonProblem e) {
            throw new SbomProblem(e.getMessage());
        }
        if (!"CycloneDX".equals(stated.get(FORMAT))) {
            throw new SbomProblem("it does not say that it is a CycloneDX SBOM (bomFormat)");
        }
        String specVersion = stated.getOrDefault(SPEC_VERSION, "");
        if (specVersion.isBlank()) {
            throw new SbomProblem("it does not state its version of CycloneDX (specVersion)");
        }
        return new CheckedSbom(
                content, sha256(content), specVersion, stated.getOrDefault(NAME, ""), stated.getOrDefault(VERSION, ""));
    }

    /**
     * Tells how large a file is, without reading it.
     *
     * @param file the file
     * @return the number of bytes
     * @throws SbomProblem if the plugin cannot read it at all
     */
    public static long size(Path file) throws SbomProblem {
        if (!Files.exists(file)) {
            throw new SbomProblem("it does not exist");
        }
        if (Files.isDirectory(file)) {
            throw new SbomProblem("it is a folder");
        }
        // Reading a named pipe would block the build.
        if (!Files.isRegularFile(file)) {
            throw new SbomProblem("it is no regular file");
        }
        try {
            return Files.size(file);
        } catch (IOException e) {
            throw new SbomProblem("it cannot be read");
        }
    }

    private static byte[] content(Path file) throws SbomProblem {
        if (size(file) > LARGEST) {
            throw new SbomProblem("it is larger than 2 GB, the limit of Java");
        }
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new SbomProblem("it cannot be read");
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java installation offers SHA-256", e);
        }
    }
}
