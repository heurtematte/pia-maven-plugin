package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import org.eclipse.csi.pia.mock.MockAnswer;
import org.eclipse.csi.pia.mock.Tokens;

/** Story 2, scenario 2: the token comes from a variable or a file, as the POM or the command line says. */
public final class S202VariableAndFile extends Sample {
    private static final String FILE = "ci/token";

    @Override
    protected void prepare(int build) throws IOException {
        sbom("sbom/server.json", "my-server", "1.1.0");
        sbom("sbom/client.json", "my-client", "1.1.0");
        if (build >= 4) {
            String token = Tokens.token("pia.example.org");
            secretFile(FILE, token, token);
        }
        if (build == 5) {
            // While PIA works on the first SBOM, the job gets a new token.
            mock().answerUploads(MockAnswer.of(200, "{\"polling_url\": \"https://sbom.example.org/x\"}")
                    .after(Duration.ofSeconds(3)));
            Thread job = new Thread(this::replaceTheToken);
            job.setDaemon(true);
            job.start();
        }
    }

    private void replaceTheToken() {
        try {
            while (mock().uploads().isEmpty()) {
                Thread.sleep(50);
            }
            String token = Tokens.token("pia.example.org");
            secretFile(FILE, token, token);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-server", "1.1.0", "sbom/server.json");
        sent("my-client", "1.1.0", "sbom/client.json");
        says("  Token:    read from the "
                + switch (build) {
                    case 1 -> "environment variable PIA_ID_TOKEN";
                    case 2, 3 -> "environment variable MY_TOKEN";
                    default -> "file \"ci/token\"";
                });
        boolean same =
                mock().uploads().get(0).token().equals(mock().uploads().get(1).token());
        if (same == (build == 5)) {
            problem(same ? "the file was not read again" : "the uploads contain different tokens");
        }
    }
}
