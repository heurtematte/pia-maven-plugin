package org.eclipse.csi.pia.text;

import java.util.List;
import java.util.stream.Stream;

/**
 * Describes an error that nobody has foreseen. Its text can repeat a secret, so a message shows only its class and the
 * place in the code of the plugin. This class needs only the JDK, because a missing class can be the error.
 */
public final class Unexpected {
    private static final String PLUGIN = "org.eclipse.csi.pia.";
    private static final long MEGABYTE = 1024L * 1024L;

    private Unexpected() {}

    /**
     * Writes the message for an error.
     *
     * @param step what the plugin was doing
     * @param facts what this means for the SBOMs, in complete sentences
     * @param error the error
     * @return the lines of the message
     */
    public static List<String> message(String step, List<String> facts, Throwable error) {
        return Stream.of(
                        List.of("Step \"" + step + "\" failed because of an unexpected error."),
                        facts,
                        List.of(
                                "Error: " + classAndPlace(error) + ".",
                                "Its text is not shown, because it could contain a secret.",
                                error instanceof OutOfMemoryError
                                        ? "Give Maven more memory, for example with the environment variable"
                                                + " MAVEN_OPTS=-Xmx2g. It may use "
                                                + Runtime.getRuntime().maxMemory() / MEGABYTE + " MB now."
                                        : "Report this error to the developers of the plugin."))
                .flatMap(List::stream)
                .toList();
    }

    /**
     * Names an error without its text.
     *
     * @param error the error
     * @return its class, and the place in the code of the plugin if its trace contains one
     */
    public static String classAndPlace(Throwable error) {
        return error.getClass().getName() + place(error);
    }

    /** The first line of the trace that belongs to the plugin. It contains no data. */
    private static String place(Throwable error) {
        for (StackTraceElement line : error.getStackTrace()) {
            if (line.getClassName().startsWith(PLUGIN)) {
                return " at " + line;
            }
        }
        return "";
    }
}
