package org.example;

import org.apache.maven.AbstractMavenLifecycleParticipant;
import org.apache.maven.execution.MavenSession;

/** Leaves a trace if Maven loads it. */
public final class ForeignExtension extends AbstractMavenLifecycleParticipant {
    @Override
    public void afterProjectsRead(MavenSession session) {
        System.out.println("[INFO] Foreign code ran: an extension");
    }
}
