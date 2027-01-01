package org.eclipse.csi.pia.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.http.HttpRequest.BodyPublisher;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicInteger;
import org.eclipse.csi.pia.identity.TokenFailure;
import org.eclipse.csi.pia.identity.TokenSource;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.mock.Tokens;
import org.eclipse.csi.pia.transport.Transport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** contracts/pia-sbom-upload.md, "Request"; FR-020 and, for the encoding while sending, research.md, R8. */
class SbomUploadTest {
    private static final byte[] SBOM = "{\"bomFormat\":\"CycloneDX\"}\r\n".getBytes(StandardCharsets.UTF_8);

    private static MockPia.Upload send(String test, SbomUpload upload) throws IOException, TokenFailure {
        MockPia mock = MockPia.shared();
        Transport transport = new Transport(Duration.ofSeconds(5), Duration.ofSeconds(5), any -> Optional.empty());
        String token = Tokens.token(MockPia.AUDIENCE);
        TokenSource source =
                TokenSource.choose(Optional.of("env:TOKEN"), Map.of("TOKEN", token), Path.of(""), transport, true);

        Outcome outcome = new PiaClient(mock.address(test), transport).send(source.obtain(MockPia.AUDIENCE), upload);

        assertEquals(Outcome.Result.ACCEPTED, outcome.result());
        assertEquals(1, mock.part(test).uploads().size());
        MockPia.Upload received = mock.part(test).uploads().get(0);
        assertEquals(token, received.token());
        mock.part(test).reset();
        return received;
    }

    @Test
    void sendsExactlyTheRequestOfTheContract() throws IOException, TokenFailure {
        SbomUpload upload = new SbomUpload("my-product", "1.1.0", true, SBOM);

        MockPia.Upload received = send("upload-request", upload);

        assertEquals("/upload-request/v1/upload/sbom", received.path());
        Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        headers.put("Accept", "application/json");
        headers.put("Authorization", "Bearer " + received.token());
        headers.put("Content-Length", String.valueOf(upload.body().contentLength()));
        headers.put("Content-Type", "application/json");
        headers.put("Host", "127.0.0.1:" + MockPia.shared().port());
        headers.put("User-Agent", "pia-maven-plugin");
        assertEquals(headers, received.headers());
        assertEquals(
                "{\"product_name\":\"my-product\",\"product_version\":\"1.1.0\",\"is_latest\":true,\"bom\":\""
                        + Base64.getEncoder().encodeToString(SBOM) + "\"}",
                new String(Content.of(upload.body()).bytes(), StandardCharsets.UTF_8));
    }

    @Test
    void sendsEveryNameAndTheFlagUnchanged() throws IOException, TokenFailure {
        String name = "Müller \"&\" \\ </script> 製品 \uD83D\uDE00";

        MockPia.Upload received = send("upload-names", new SbomUpload(name, "1.0+a/b", false, SBOM));

        assertEquals(
                Map.of(
                        "product_name",
                        name,
                        "product_version",
                        "1.0+a/b",
                        "is_latest",
                        false,
                        "bom",
                        Base64.getEncoder().encodeToString(SBOM)),
                received.fields());
        assertArrayEquals(SBOM, received.sbom());
    }

    /** The pieces have to fit together at each length, and the header has to state the length beforehand. */
    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 24_575, 24_576, 24_577, 49_152, 1_000_000})
    void encodesTheSbomPieceByPiece(int length) {
        byte[] sbom = new byte[length];
        new Random(length).nextBytes(sbom);
        BodyPublisher body = new SbomUpload("a", "1", true, sbom).body();

        Content content = Content.of(body);

        assertEquals(body.contentLength(), content.bytes().length);
        String text = new String(content.bytes(), StandardCharsets.US_ASCII);
        String bom = text.substring(text.indexOf("\"bom\":\"") + 7, text.length() - 2);
        assertArrayEquals(sbom, Base64.getDecoder().decode(bom));
        assertTrue(content.longestPiece() <= 32 * 1024, () -> "A piece has " + content.longestPiece() + " bytes");
    }

    /** A change of the array during the transfer is visible, so the plugin holds no encoded copy of the SBOM. */
    @Test
    void encodesNothingInAdvance() {
        byte[] sbom = new byte[1_000_000];
        AtomicInteger pieces = new AtomicInteger();
        ByteArrayOutputStream sent = new ByteArrayOutputStream();
        new SbomUpload("a", "1", true, sbom).body().subscribe(new Flow.Subscriber<>() {
            private Flow.Subscription subscription;

            @Override
            public void onSubscribe(Flow.Subscription started) {
                subscription = started;
                subscription.request(1);
            }

            @Override
            public void onNext(ByteBuffer piece) {
                if (pieces.incrementAndGet() == 5) {
                    Arrays.fill(sbom, (byte) 0xFF);
                }
                while (piece.hasRemaining()) {
                    sent.write(piece.get());
                }
                subscription.request(1);
            }

            @Override
            public void onError(Throwable problem) {
                throw new AssertionError(problem);
            }

            @Override
            public void onComplete() {}
        });

        assertTrue(sent.toString(StandardCharsets.US_ASCII).endsWith("////w==\"}"));
    }

    /** What a publisher hands out. */
    private record Content(byte[] bytes, int longestPiece) {
        static Content of(BodyPublisher publisher) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            CompletableFuture<Integer> longest = new CompletableFuture<>();
            publisher.subscribe(new Flow.Subscriber<>() {
                private int most;

                @Override
                public void onSubscribe(Flow.Subscription subscription) {
                    subscription.request(Long.MAX_VALUE);
                }

                @Override
                public void onNext(ByteBuffer piece) {
                    most = Math.max(most, piece.remaining());
                    byte[] copy = new byte[piece.remaining()];
                    piece.get(copy);
                    bytes.writeBytes(copy);
                }

                @Override
                public void onError(Throwable problem) {
                    longest.completeExceptionally(problem);
                }

                @Override
                public void onComplete() {
                    longest.complete(most);
                }
            });
            return new Content(bytes.toByteArray(), longest.join());
        }
    }
}
