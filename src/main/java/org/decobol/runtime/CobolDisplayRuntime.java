package org.decobol.runtime;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/** Minimal GnuCOBOL 3.2 default/fixed DISPLAY contract for generated standalone programs. */
public final class CobolDisplayRuntime {
    public static final int MAX_DISPLAY_BYTES = 1_048_576;
    private CobolDisplayRuntime() {}

    public static String alphanumeric(String value, int width) {
        return CobolStorageRuntime.initializeAlphanumeric(value, new CobolStorageRuntime.AlphanumericType(width));
    }

    public static BigDecimal decimal(String value, int precision, int scale, boolean signed) {
        return CobolStorageRuntime.initializeDecimal(new BigDecimal(value),
                new CobolStorageRuntime.DecimalType(precision, scale, signed));
    }

    public static String decimalDisplay(BigDecimal value, int precision, int scale, boolean signed) {
        return CobolStorageRuntime.displayDecimal(value, new CobolStorageRuntime.DecimalType(precision, scale, signed));
    }

    public static String numericLiteral(String lexeme) {
        if (lexeme == null || lexeme.length() > 1024 || !lexeme.matches("[+-]?[0-9]+(\\.[0-9]+)?"))
            throw new IllegalArgumentException("Unsupported numeric literal");
        return lexeme;
    }

    public static String textLiteral(String value) {
        CobolStorageRuntime.checkAscii(value);
        if (value.length() > CobolStorageRuntime.MAX_ALPHANUMERIC_WIDTH)
            throw new IllegalArgumentException("Text literal exceeds supported limit");
        return value;
    }

    public static void display(OutputStream output, String... operands) throws IOException {
        var combined = new StringBuilder();
        for (String operand : operands) {
            CobolStorageRuntime.checkAscii(operand);
            if ((long) combined.length() + operand.length() + 1 > MAX_DISPLAY_BYTES)
                throw new IllegalArgumentException("DISPLAY output exceeds supported limit");
            combined.append(operand);
        }
        combined.append('\n');
        output.write(combined.toString().getBytes(StandardCharsets.US_ASCII));
    }

}
