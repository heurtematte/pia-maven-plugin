package org.eclipse.csi.pia.sbom;

/**
 * The content of a file that has passed the checks. The plugin sends exactly these bytes, also if the file changes later.
 *
 * @param content the bytes of the file
 * @param sha256 their checksum, as hexadecimal digits
 * @param specVersion the version of CycloneDX that the file states
 * @param statedName the name of the product in the file, or an empty text
 * @param statedVersion the version of the product in the file, or an empty text
 */
public record CheckedSbom(byte[] content, String sha256, String specVersion, String statedName, String statedVersion) {
    /**
     * The size of the file.
     *
     * @return the number of bytes
     */
    public int size() {
        return content.length;
    }
}
