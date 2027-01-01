package org.eclipse.csi.pia.publish;

/** The log of Maven. Each line is one call, so that Maven puts its level in front of every line. */
public interface Console {
    /**
     * Shows progress or a result.
     *
     * @param line one line
     */
    void info(String line);

    /**
     * Shows a warning.
     *
     * @param line one line
     */
    void warn(String line);

    /**
     * Shows a step or a size, for somebody who looks for a mistake.
     *
     * @param line one line
     */
    void debug(String line);
}
