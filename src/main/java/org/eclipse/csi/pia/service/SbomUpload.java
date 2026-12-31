package org.eclipse.csi.pia.service;

import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.eclipse.csi.pia.json.Json;
import org.eclipse.csi.pia.json.JsonProblem;

/**
 * The upload of an SBOM, as the code of PIA defines it.
 *
 * @see <a href="https://github.com/eclipse-csi/pia/blob/main/pia/main.py">upload_sbom in pia/main.py</a>
 * @see <a href="https://github.com/eclipse-csi/pia/blob/main/pia/models.py">PiaUploadPayload and PiaUploadResponse in
 *     pia/models.py</a>
 * @param productName the name of the product in PIA
 * @param productVersion the version of the product
 * @param latest whether this is the latest version
 * @param bom the unchanged content of the SBOM
 */
public record SbomUpload(String productName, String productVersion, boolean latest, byte[] bom) implements PiaService {
    /** The path of the service, below the address of the installation. */
    public static final String PATH = "/v1/upload/sbom";

    /** A multiple of 3, so that the encoded pieces form one Base64 text. */
    private static final int PIECE = 3 * 8192;

    private static final Pattern WEB_ADDRESS = Pattern.compile("(?i)https?://[^/\\s]\\S*");

    @Override
    public String path() {
        return PATH;
    }

    /** Encodes the SBOM while it is sent, because the complete text would need several times the memory. */
    @Override
    public BodyPublisher body() {
        byte[] start = ("{\"product_name\":" + Json.text(productName)
                        + ",\"product_version\":" + Json.text(productVersion)
                        + ",\"is_latest\":" + latest
                        + ",\"bom\":\"")
                .getBytes(StandardCharsets.UTF_8);
        byte[] end = "\"}".getBytes(StandardCharsets.UTF_8);
        long encoded = (bom.length + 2L) / 3 * 4;
        // Unlike concat, flatMap would encode the complete SBOM for the first piece.
        Iterable<byte[]> pieces = () -> Stream.concat(Stream.of(start), Stream.concat(encodedPieces(), Stream.of(end)))
                .iterator();
        return BodyPublishers.fromPublisher(BodyPublishers.ofByteArrays(pieces), start.length + encoded + end.length);
    }

    private Stream<byte[]> encodedPieces() {
        return IntStream.rangeClosed(0, (bom.length - 1) / PIECE)
                .map(number -> number * PIECE)
                .mapToObj(from -> Base64.getEncoder()
                        .encode(Arrays.copyOfRange(bom, from, from + Math.min(PIECE, bom.length - from))));
    }

    @Override
    public Optional<String> accepted(byte[] body) {
        try {
            return Json.object(body).get("polling_url") instanceof String address
                            && WEB_ADDRESS.matcher(address).matches()
                    ? Optional.of(address)
                    : Optional.empty();
        } catch (JsonProblem e) {
            return Optional.empty();
        }
    }
}
