package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;
import org.eclipse.csi.pia.mock.MockAnswer;

/** Story 4, scenario 8: the CI platform stops the job while the plugin waits for the second answer. The log alone has to say enough. */
public final class S408StoppedJob extends Sample {
    /** Ends only the Maven process that builds in the folder of this sample. */
    private void stopTheJob() {
        try {
            while (mock().uploads().size() < 2) {
                Thread.sleep(50);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        String folder = "-Dmaven.multiModuleProjectDirectory=" + folder();
        ProcessHandle.current()
                .descendants()
                .filter(process ->
                        process.info().arguments().stream().flatMap(Stream::of).anyMatch(folder::equals))
                .forEach(ProcessHandle::destroy);
    }

    @Override
    protected void prepare(int build) throws IOException {
        for (String each : List.of("a", "b", "c")) {
            sbom("sbom/" + each + ".json", each, "1.1.0");
        }
        mock().answerUploads(
                        MockAnswer.of(200, "{\"polling_url\": \"https://sbom.example.org/x\"}"),
                        MockAnswer.of(200, "{}").after(Duration.ofSeconds(20)));
        Thread platform = new Thread(this::stopTheJob);
        platform.setDaemon(true);
        platform.start();
    }

    @Override
    protected void check(int build) throws IOException {
        sent("a", "1.1.0", "sbom/a.json");
        sent("b", "1.1.0", "sbom/b.json");
        saysInOrder(
                "Sending SBOM 1 of 3: \"a\" \"1.1.0\"",
                "Accepted by PIA: \"a\" \"1.1.0\"",
                "Sending SBOM 2 of 3: \"b\" \"1.1.0\"");
        saysNot("Accepted by PIA: \"b\"", "Sending SBOM 3", "Result of each selected SBOM", "BUILD");
    }
}
