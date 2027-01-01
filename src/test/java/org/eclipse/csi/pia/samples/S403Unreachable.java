package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;

/** Story 4, scenario 3 (FR-022 to FR-024): a server that nobody can reach, and a proxy that does not reach it. */
public final class S403Unreachable extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("sbom/a.json", "a", "1.1.0");
        sbom("sbom/b.json", "b", "1.1.0");
        if (build == 1) {
            // Nobody listens at this port any more.
            try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
                property("address", "http://127.0.0.1:" + socket.getLocalPort());
            }
        } else {
            property("address", "https://s4-03-unreachable.pia.example.org");
            proxy().refuse(403);
        }
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 1) {
            tokenRequests(1);
        } else {
            String host = "s4-03-unreachable.pia.example.org:443";
            proxyRequests(host, host, host);
            matches("It has used the proxy \"127\\.0\\.0\\.1:\\d+\", which may have refused the connection\\.$");
        }
        saysInOrder(
                "Sending SBOM 1 of 2: \"a\" \"1.1.0\"",
                "Result: not published.",
                "There is no complete answer: there was no connection.",
                "The plugin has tried 3 times.",
                "No server has received the token.",
                "What to do next: Check the address, the network and the proxy. Then start the job again.",
                "\"a\" \"1.1.0\": not published",
                "\"b\" \"1.1.0\": not attempted");
        saysNot("may have been stored", "Sending SBOM 2");
    }
}
