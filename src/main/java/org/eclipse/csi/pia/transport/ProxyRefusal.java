package org.eclipse.csi.pia.transport;

import java.util.List;
import java.util.function.UnaryOperator;

/**
 * A proxy asks for a login that it does not get, so there is no connection to the server.
 *
 * @param methods the methods of login that the proxy offers. They come from outside, so whoever shows them cleans them
 * @param reason why the plugin has stopped
 * @param hasUser whether Maven's settings name a user for this proxy
 * @param propertyIsSet whether somebody has set the property {@value ProxyLogin#PROPERTY}
 */
public record ProxyRefusal(List<String> methods, Reason reason, boolean hasUser, boolean propertyIsSet) {
    private static final String EMPTY_PROPERTY =
            "start Maven with -D" + ProxyLogin.PROPERTY + "=, with nothing behind the equals sign. Note that the"
                    + " password then travels to the proxy in readable form.";

    /** Why the plugin has stopped. The first one that fits counts. */
    public enum Reason {
        /** The plugin has sent the login, and the proxy asks again. */
        NOT_ACCEPTED,
        /** The proxy offers only methods that the plugin does not support. */
        NOT_BASIC,
        /** Maven's settings name no user. */
        NO_USER,
        /** The property forbids the method Basic. */
        FORBIDDEN,
        /** The proxy also offers a method that does not show the password, and nobody has allowed Basic. */
        SAFER_METHOD
    }

    /**
     * Says what the proxy offers and why there was no login.
     *
     * @param clean makes a text from outside fit for a message
     * @return complete sentences
     */
    public String explanation(UnaryOperator<String> clean) {
        return (methods.isEmpty()
                        ? "It names no method for a login. "
                        : "It offers " + clean.apply(String.join(", ", methods)) + ". ")
                + why();
    }

    private String why() {
        return switch (reason) {
            case NOT_ACCEPTED -> "It has not accepted the login in Maven's settings.";
            case NOT_BASIC ->
                "The plugin supports only the method Basic" + (hasUser ? ", so it has not sent the password." : ".");
            case NO_USER -> "Maven's settings name no user for this proxy.";
            case FORBIDDEN ->
                "The password was not sent, because the Java property " + ProxyLogin.PROPERTY
                        + " forbids the method Basic.";
            case SAFER_METHOD ->
                "The password was not sent. With Basic, it would travel in readable form, and the proxy also offers a"
                        + " safer method, which the plugin does not support.";
        };
    }

    /**
     * Says what helps. It names the property only where this property helps.
     *
     * @return complete sentences with words of the plugin only
     */
    public String correction() {
        return switch (reason) {
            case NOT_ACCEPTED ->
                "Correct the user and the password in Maven's settings."
                        + (propertyIsSet
                                ? ""
                                : " If they are right, another plugin of this run may have used the HTTP client of the"
                                        + " JDK before, and Java has then left out the login. In this case, "
                                        + EMPTY_PROPERTY);
            case NOT_BASIC -> "Use a proxy that offers Basic or needs no login.";
            case NO_USER ->
                "Enter the user and the password of the proxy in Maven's settings."
                        + (!propertyIsSet && ProxyLogin.offersSaferMethod(methods)
                                ? " The proxy also offers a safer method, which the plugin does not support. To allow"
                                        + " Basic, "
                                        + EMPTY_PROPERTY
                                : "");
            case FORBIDDEN -> "Set this property to nothing. For this, " + EMPTY_PROPERTY;
            case SAFER_METHOD ->
                "Use a proxy that offers only Basic or needs no login, or allow Basic. To allow it, " + EMPTY_PROPERTY;
        };
    }
}
