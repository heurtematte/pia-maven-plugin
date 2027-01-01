package org.eclipse.csi.pia.maven;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PublishSbomMojoTest {

    @Test
    void namesTheProject() {
        assertEquals("This sample publishes nothing for my-product.", PublishSbomMojo.message("my-product"));
    }
}
