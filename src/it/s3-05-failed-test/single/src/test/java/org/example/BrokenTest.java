package org.example;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class BrokenTest {
    @Test
    void fails() {
        Assertions.fail("This test always fails.");
    }
}
