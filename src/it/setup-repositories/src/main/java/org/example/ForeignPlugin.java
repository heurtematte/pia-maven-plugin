package org.example;

import org.apache.maven.plugin.AbstractMojo;

/** Leaves a trace if it runs in the place of the right plugin. */
public final class ForeignPlugin extends AbstractMojo {
    @Override
    public void execute() {
        System.out.println("[INFO] Foreign code ran: another plugin");
    }
}
