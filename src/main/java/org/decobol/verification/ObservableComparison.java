package org.decobol.verification;

public record ObservableComparison(Stream stdout, Stream stderr, int expectedExit, int actualExit) {
    public boolean matches() { return stdout.matches() && stderr.matches() && expectedExit == actualExit; }
    public record Stream(boolean matches, int expectedLength, int actualLength, Integer firstDifference,
            Integer expectedByte, Integer actualByte, String expectedPreview, String actualPreview,
            boolean expectedTruncated, boolean actualTruncated) {}
    public static ObservableComparison compare(ProcessRunner.Result cobol, ProcessRunner.Result java) {
        return new ObservableComparison(stream(cobol.stdout(), java.stdout(), cobol.stdoutTruncated(), java.stdoutTruncated()),
                stream(cobol.stderr(), java.stderr(), cobol.stderrTruncated(), java.stderrTruncated()),
                cobol.exitCode(), java.exitCode());
    }
    public static Stream stream(byte[] expected, byte[] actual, boolean expectedTruncated, boolean actualTruncated) {
        int i = 0; while (i < Math.min(expected.length, actual.length) && expected[i] == actual[i]) i++;
        boolean equal = i == expected.length && i == actual.length && !expectedTruncated && !actualTruncated;
        if (equal) return new Stream(true, expected.length, actual.length, null, null, null, "", "", false, false);
        return new Stream(false, expected.length, actual.length, i,
                i < expected.length ? Byte.toUnsignedInt(expected[i]) : null,
                i < actual.length ? Byte.toUnsignedInt(actual[i]) : null,
                preview(expected, i), preview(actual, i), expectedTruncated, actualTruncated);
    }
    private static String preview(byte[] bytes, int offset) {
        var value = new StringBuilder();
        for (int i = Math.max(0, offset - 12); i < Math.min(bytes.length, offset + 13); i++) {
            int b = Byte.toUnsignedInt(bytes[i]);
            if (b == 32) value.append("\\x20");
            else if (b == 10) value.append("\\n");
            else if (b == 13) value.append("\\r");
            else if (b == 9) value.append("\\t");
            else if (b >= 33 && b <= 126 && b != 92) value.append((char) b);
            else value.append(String.format("\\x%02X", b));
        }
        return value.toString();
    }
}
