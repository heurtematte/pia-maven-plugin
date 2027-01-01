package org.eclipse.csi.pia.transport;

/**
 * The proxy that Maven's settings name for an address.
 *
 * @param host its host name or IP address
 * @param port its port
 * @param user the user for a login, or an empty text
 * @param password the password of this user, or an empty text
 */
public record ProxySetting(String host, int port, String user, String password) {
    /** Shows neither the user nor the password. */
    @Override
    public String toString() {
        return host + ":" + port;
    }
}
