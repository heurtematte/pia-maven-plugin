package org.eclipse.csi.pia.publish;

import java.util.Optional;
import org.eclipse.csi.pia.identity.TokenSource;
import org.eclipse.csi.pia.text.Text;

/**
 * The value of an option, or of an element in the list of SBOMs, with the place where somebody has set it.
 *
 * @param name the name as in the POM
 * @param value the text after Maven has replaced the properties. Empty if there is none or if it is incomplete
 * @param origin the kind of place
 * @param place the place in words for a message
 * @param gap why there is no complete value
 */
public record OptionValue(String name, String value, Origin origin, String place, Gap gap) {
    /** When Maven names no place for the values of a project. */
    static final String WITHOUT_PLACES =
            "This happens with a POM in another notation than XML, or after another plugin has replaced the model";

    /** Kinds of places. For a product name, a version and the list of a module, the kind decides whether they count. */
    public enum Origin {
        /** A {@code -D} property that was given to Maven or to its Java process. */
        COMMAND_LINE,
        /** The POM in which the artifactId of the project is written. */
        OWN_POM,
        /** Another POM, or an active profile of {@code settings.xml}. */
        INHERITED,
        /** Maven names the place neither of the value nor of the artifactId. */
        UNKNOWN,
        /** An environment variable. */
        ENVIRONMENT,
        /** The default of the plugin, which can also be no value. */
        DEFAULT
    }

    /** Reasons why an option that somebody has set has no complete value. */
    public enum Gap {
        /** The value is complete. */
        NONE("", ""),
        /** The element or the property is there, without a content. */
        EMPTY("it is set but empty", "Set a value or remove the option."),
        /** A property in the value is not defined, or is empty itself. */
        UNDEFINED(
                "it uses a property that has no value",
                "Define this property, set another value or remove the option."),
        /** A profile of {@code settings.xml} sets the same property as a POM. */
        HIDDEN(
                "this profile hides the value that a POM sets, so Maven does not tell the plugin that value",
                "Remove the property from settings.xml, or give the value on the command line.");

        private final String what;
        private final String correction;

        Gap(String what, String correction) {
            this.what = what;
            this.correction = correction;
        }
    }

    /**
     * Tells whether there is a complete value.
     *
     * @return also true for an option that nobody has set
     */
    public boolean isComplete() {
        return gap == Gap.NONE;
    }

    /**
     * Tells whether an on/off option is on.
     *
     * @return only true for the text {@code true}
     */
    public boolean isOn() {
        return isComplete() && value.equals("true");
    }

    /**
     * Tells whether an on/off option has one of its two values.
     *
     * @return false for a value that has to be reported
     */
    public boolean isOnOrOff() {
        return isComplete() && (value.equals("true") || value.equals("false"));
    }

    /**
     * Tells whether an on/off option is on or could be meant to be on.
     *
     * @return also true for a value that has to be reported
     */
    public boolean mayBeOn() {
        return isOn() || !isOnOrOff();
    }

    /**
     * Describes an incomplete value.
     *
     * @return the problem, which only makes sense if the value is not {@linkplain #isComplete complete}
     */
    public Problem incomplete() {
        String instead = switch (name) {
            case "endpoint" -> " The plugin does not use the environment variable instead.";
            case "audience" -> " The plugin does not use the environment variable or the host of the address instead.";
            case "file" -> "";
            default -> " The plugin does not use the default instead.";
        };
        return new Problem("Option " + name, place, gap.what, gap.correction + (gap == Gap.HIDDEN ? "" : instead));
    }

    /**
     * Finds what is wrong with a text, whatever it names: it is not complete, or it contains a token. The usual mistake
     * is {@code ${env.PIA_ID_TOKEN}}, for which Maven puts in the token itself.
     *
     * @return the problem, which never shows a token
     */
    Optional<Problem> problem() {
        if (!isComplete()) {
            return Optional.of(incomplete());
        }
        if (!TokenSource.containsToken(value)) {
            return Optional.empty();
        }
        String right = switch (name) {
            case "endpoint" -> "Set the base address of the installation, such as https://pia.example.org.";
            case "audience" -> "Set the audience that the installation expects.";
            case "tokenSource" -> "Use request, env:NAME or file:PATH.";
            default -> "Set a value without a token.";
        };
        return Optional.of(wrong(
                "it contains a token, which is not shown here. Maven may already have printed it, and a token stays valid"
                        + " until it expires",
                right + " If others can read this output, delete it or limit the access to it, and tell the"
                        + " administrators of PIA."));
    }

    /** Describes a value that breaks a rule. */
    Problem wrong(String what, String correction) {
        return new Problem("Option " + name, place, what, correction);
    }

    /**
     * Describes a wrong value of an on/off option.
     *
     * @return the problem, which only makes sense if the value is neither {@linkplain #isOnOrOff on nor off}
     */
    public Problem neitherOnNorOff() {
        String valid = "Use true or false.";
        if (gap == Gap.HIDDEN) {
            return new Problem(
                    "Option " + name,
                    place,
                    gap.what,
                    "Remove the property from settings.xml, or set it to true there.");
        }
        if (!isComplete()) {
            return new Problem(
                    "Option " + name, place, gap.what, valid + " The plugin does not use the default instead.");
        }
        String shown = TokenSource.containsToken(value) ? "" : " " + Text.name(value);
        return new Problem(
                "Option " + name,
                place,
                "the value" + shown + " is not valid",
                value.equals("snapshots") ? valid + " The option skipSnapshots leaves out SNAPSHOT versions." : valid);
    }
}
