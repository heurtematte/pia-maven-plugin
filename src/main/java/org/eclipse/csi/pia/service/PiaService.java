package org.eclipse.csi.pia.service;

import java.net.http.HttpRequest.BodyPublisher;
import java.util.Optional;

/** What one service of PIA adds to a call. The address, the token and the reading of a refusal are the same for all. */
public interface PiaService {
    /**
     * Names the path of the service.
     *
     * @return the path that the client adds to the address of the installation
     */
    String path();

    /**
     * Creates the body of one attempt.
     *
     * @return the JSON text of the request
     */
    BodyPublisher body();

    /**
     * Reads the body of an answer with the status 200.
     *
     * @param body the complete body
     * @return nothing if PIA does not document such a body. Otherwise, the address for following the processing, or an
     *     empty text if the service gives none
     */
    Optional<String> accepted(byte[] body);
}
