package org.decobol.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DecobolTest {
    @Test
    void hasCliEntryPoint() {
        assertEquals("org.decobol.cli.Decobol", Decobol.class.getName());
    }
}
