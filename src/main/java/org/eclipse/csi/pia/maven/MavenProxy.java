package org.eclipse.csi.pia.maven;

import java.net.URI;
import java.util.Objects;
import java.util.Optional;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.repository.AuthenticationContext;
import org.eclipse.aether.repository.Proxy;
import org.eclipse.aether.repository.RemoteRepository;
import org.eclipse.csi.pia.transport.ProxySetting;

/**
 * Asks Maven for the proxy of an address, as if Maven wanted to download something from there. Maven then applies
 * {@code nonProxyHosts} and decrypts the password.
 */
final class MavenProxy {
    private MavenProxy() {}

    static Optional<ProxySetting> of(RepositorySystemSession session, URI address) {
        RemoteRepository server = new RemoteRepository.Builder("pia", "default", address.toString()).build();
        Proxy proxy = session.getProxySelector().getProxy(server);
        if (proxy == null) {
            return Optional.empty();
        }
        RemoteRepository behindProxy =
                new RemoteRepository.Builder(server).setProxy(proxy).build();
        // Without a login in Maven's settings, there is no context.
        try (AuthenticationContext login = AuthenticationContext.forProxy(session, behindProxy)) {
            return Optional.of(new ProxySetting(
                    proxy.getHost(),
                    proxy.getPort(),
                    login == null ? "" : text(login, AuthenticationContext.USERNAME),
                    login == null ? "" : text(login, AuthenticationContext.PASSWORD)));
        }
    }

    private static String text(AuthenticationContext login, String key) {
        return Objects.requireNonNullElse(login.get(key), "");
    }
}
