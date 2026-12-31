package org.eclipse.csi.pia.publish;

/**
 * Something that is wrong before the first token is obtained. All problems of a build appear in one message, and one that
 * many modules inherit from the same place appears once.
 *
 * @param subject the option or the file
 * @param place where it was set, or an empty text
 * @param what what is wrong. This never quotes a file that is refused or a value that looks like a token
 * @param correction what to change, in complete sentences
 */
public record Problem(String subject, String place, String what, String correction) {}
