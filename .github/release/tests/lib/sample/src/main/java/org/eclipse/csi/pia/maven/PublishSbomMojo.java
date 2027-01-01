package org.eclipse.csi.pia.maven;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/** A small goal in place of the real one, so that a build in the tests of the release is short. */
@Mojo(name = "publish-sbom", threadSafe = true)
public class PublishSbomMojo extends AbstractMojo {

    /** The name in the message. */
    @Parameter(defaultValue = "nobody")
    private String name;

    /** Creates the goal. */
    public PublishSbomMojo() {
        // nothing to prepare
    }

    @Override
    public void execute() {
        getLog().info(message(name));
    }

    static String message(String name) {
        return "This sample publishes nothing for " + name + ".";
    }
}
