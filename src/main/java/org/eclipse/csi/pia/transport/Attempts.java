package org.eclipse.csi.pia.transport;

/**
 * The result of a call that the plugin may have repeated.
 *
 * @param last the result of the last attempt
 * @param number how often the plugin has tried
 */
public record Attempts(Answer last, int number) {}
