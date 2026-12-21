package org.decobol.verification;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ObservableComparisonTest {
    private static byte[] b(String s) { return s.getBytes(StandardCharsets.ISO_8859_1); }
    @Test void exactBytesPaddingPrefixAndBinary() {
        assertTrue(ObservableComparison.stream(b(""), b(""), false, false).matches());
        var padding = ObservableComparison.stream(b("A "), b("A"), false, false);
        assertFalse(padding.matches()); assertEquals(1, padding.firstDifference());
        assertEquals(32, padding.expectedByte()); assertNull(padding.actualByte());
        assertEquals("A\\x20", padding.expectedPreview());
        var binary = ObservableComparison.stream(new byte[]{0, (byte) 255}, new byte[]{0, (byte) 254}, false, false);
        assertEquals(1, binary.firstDifference()); assertEquals(255, binary.expectedByte());
        assertEquals("\\x00\\xFF", binary.expectedPreview());
        assertFalse(ObservableComparison.stream(b("A"), b("A"), true, false).matches());
        assertEquals("\\r\\n", ObservableComparison.stream(b("\r\n"), b("x"), false, false).expectedPreview());
    }
    @Test void stderrAndExitAreStrict() {
        var a = new ProcessRunner.Result(java.util.List.of("x"), b(""), b("error"), 2, 0, false, false, false, null, null);
        var c = new ProcessRunner.Result(java.util.List.of("x"), b(""), b(""), 0, 0, false, false, false, null, null);
        var comparison = ObservableComparison.compare(a, c);
        assertTrue(comparison.stdout().matches()); assertFalse(comparison.stderr().matches());
        assertEquals(2, comparison.expectedExit()); assertEquals(0, comparison.actualExit()); assertFalse(comparison.matches());
    }
}
