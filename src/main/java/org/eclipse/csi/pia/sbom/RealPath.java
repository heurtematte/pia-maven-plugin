package org.eclipse.csi.pia.sbom;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Compares paths without links. */
public final class RealPath {
    private RealPath() {}

    /**
     * Finds the real path of a file, also of one that does not exist.
     *
     * @param path any path
     * @return the path without links, as far as the folders above exist
     */
    public static Path of(Path path) {
        Path complete = path.toAbsolutePath().normalize();
        try {
            return complete.toRealPath();
        } catch (IOException e) {
            Path above = complete.getParent();
            return above == null || Files.exists(complete)
                    ? complete
                    : of(above).resolve(complete.getFileName());
        }
    }
}
