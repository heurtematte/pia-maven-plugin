package org.eclipse.csi.pia.service;

import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/** An invented second service of PIA. It shows that another service needs no change outside of its own class. */
record ReportUpload(String report) implements PiaService {
    @Override
    public String path() {
        return "/v1/upload/report";
    }

    @Override
    public BodyPublisher body() {
        return BodyPublishers.ofString("{\"report\":\"" + report + "\"}");
    }

    @Override
    public Optional<String> accepted(byte[] body) {
        return new String(body, StandardCharsets.UTF_8).equals("{\"stored\":true}")
                ? Optional.of("")
                : Optional.empty();
    }
}
