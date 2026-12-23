package org.decobol.runtime;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/** Minimal GnuCOBOL 3.2 default/fixed DISPLAY contract for generated standalone programs. */
public final class CobolDisplayRuntime {
    private CobolDisplayRuntime() {}

    public static String alphanumeric(String value, int width) {
        ascii(value);
        if (width < 1 || value.length() > width) throw new IllegalArgumentException("Unsupported alphanumeric initialization");
        return value + " ".repeat(width - value.length());
    }

    public static BigDecimal decimal(String value, int precision, int scale, boolean signed) {
        BigDecimal number = new BigDecimal(value);
        checkDecimal(number, precision, scale, signed);
        return number;
    }

    public static String decimalDisplay(BigDecimal value, int precision, int scale, boolean signed) {
        checkDecimal(value, precision, scale, signed);
        String digits = value.abs().movePointRight(scale).toBigIntegerExact().toString();
        digits = "0".repeat(precision - digits.length()) + digits;
        String magnitude = scale == 0 ? digits : digits.substring(0, precision - scale) + "." + digits.substring(precision - scale);
        return signed ? (value.signum() < 0 ? "-" : "+") + magnitude : magnitude;
    }

    public static String numericLiteral(String lexeme) {
        if (!lexeme.matches("[+-]?[0-9]+(\\.[0-9]+)?")) throw new IllegalArgumentException("Unsupported numeric literal");
        return lexeme;
    }

    public static String textLiteral(String value) { ascii(value); return value; }

    public static void display(OutputStream output, String... operands) throws IOException {
        var combined = new StringBuilder();
        for (String operand : operands) { ascii(operand); combined.append(operand); }
        combined.append('\n');
        output.write(combined.toString().getBytes(StandardCharsets.US_ASCII));
    }

    private static void checkDecimal(BigDecimal value, int precision, int scale, boolean signed) {
        if (precision < 1 || scale < 0 || scale >= precision || !signed && value.signum() < 0 ||
                value.scale() > scale || value.abs().movePointRight(scale).toBigIntegerExact().toString().length() > precision)
            throw new IllegalArgumentException("Unsupported decimal initialization or storage conversion");
    }

    private static void ascii(String value) {
        if (value == null || value.codePoints().anyMatch(c -> c < 32 || c > 126))
            throw new IllegalArgumentException("Only printable ASCII text is supported");
    }
}
