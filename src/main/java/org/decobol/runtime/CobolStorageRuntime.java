package org.decobol.runtime;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Objects;

/** Pure elementary DISPLAY-storage operations for GNUCOBOL_3_2_DEFAULT_FIXED. */
public final class CobolStorageRuntime {
    public static final String CONTRACT_VERSION = "GNUCOBOL_3_2_DEFAULT_FIXED_STORAGE_V1";
    public static final int MAX_ALPHANUMERIC_WIDTH = 65_535;
    public static final int MAX_DECIMAL_PRECISION = 38;
    public enum CharacterPolicy { PRINTABLE_ASCII }
    public enum Usage { DISPLAY }

    public record AlphanumericType(int width, CharacterPolicy characters, Usage usage) {
        public AlphanumericType(int width) { this(width, CharacterPolicy.PRINTABLE_ASCII, Usage.DISPLAY); }
        public AlphanumericType {
            if (width < 1 || width > MAX_ALPHANUMERIC_WIDTH) throw new IllegalArgumentException("Alphanumeric width outside supported limits");
            Objects.requireNonNull(characters); Objects.requireNonNull(usage);
            if (characters != CharacterPolicy.PRINTABLE_ASCII || usage != Usage.DISPLAY)
                throw new IllegalArgumentException("Unsupported alphanumeric policy or usage");
        }
    }
    public record DecimalType(int precision, int scale, boolean signed, Usage usage) {
        public DecimalType(int precision, int scale, boolean signed) { this(precision, scale, signed, Usage.DISPLAY); }
        public DecimalType {
            if (precision < 1 || precision > MAX_DECIMAL_PRECISION || scale < 0 || scale >= precision)
                throw new IllegalArgumentException("Decimal precision or scale outside supported limits");
            Objects.requireNonNull(usage);
            if (usage != Usage.DISPLAY) throw new IllegalArgumentException("Unsupported decimal usage");
        }
    }
    private CobolStorageRuntime() {}

    /** VALUE initialization: pad short text, reject overlength text. */
    public static String initializeAlphanumeric(String value, AlphanumericType type) {
        checkAscii(value); Objects.requireNonNull(type);
        if (value.length() > type.width()) throw new IllegalArgumentException("Overlength alphanumeric VALUE is unsupported");
        return value + " ".repeat(type.width() - value.length());
    }

    /** Elementary alphanumeric MOVE: preserve source bytes, truncate right or pad right. */
    public static String assignAlphanumeric(String value, AlphanumericType target) {
        checkAscii(value); Objects.requireNonNull(target);
        if (value.length() >= target.width()) return value.substring(0, target.width());
        return value + " ".repeat(target.width() - value.length());
    }

    /** VALUE initialization: exact value and scale extension only; no overflow or scale reduction. */
    public static BigDecimal initializeDecimal(BigDecimal value, DecimalType type) {
        Objects.requireNonNull(value); Objects.requireNonNull(type);
        if (!type.signed() && value.signum() < 0 || value.scale() > type.scale())
            throw new IllegalArgumentException("Unsupported decimal VALUE conversion");
        BigDecimal result = value.setScale(type.scale(), RoundingMode.UNNECESSARY);
        if (result.abs().movePointRight(type.scale()).toBigIntegerExact().toString().length() > type.precision())
            throw new IllegalArgumentException("Decimal VALUE exceeds receiving capacity");
        return result;
    }

    /** Elementary numeric MOVE under the selected profile: truncate excess fractional and high integer digits. */
    public static BigDecimal assignDecimal(BigDecimal value, DecimalType source, DecimalType target) {
        initializeDecimal(value, source); Objects.requireNonNull(target);
        BigDecimal magnitude = value.abs().setScale(target.scale(), RoundingMode.DOWN);
        BigInteger units = magnitude.movePointRight(target.scale()).toBigIntegerExact();
        units = units.mod(BigInteger.TEN.pow(target.precision()));
        BigDecimal stored = new BigDecimal(units, target.scale());
        return target.signed() && value.signum() < 0 ? stored.negate() : stored;
    }

    public static String displayAlphanumeric(String stored, AlphanumericType type) {
        checkAscii(stored); Objects.requireNonNull(type);
        if (stored.length() != type.width()) throw new IllegalArgumentException("Alphanumeric storage width differs from descriptor");
        return stored;
    }

    public static String displayDecimal(BigDecimal stored, DecimalType type) {
        BigDecimal value = initializeDecimal(stored, type);
        String digits = value.abs().movePointRight(type.scale()).toBigIntegerExact().toString();
        digits = "0".repeat(type.precision() - digits.length()) + digits;
        String magnitude = type.scale() == 0 ? digits
                : digits.substring(0, type.precision() - type.scale()) + "." + digits.substring(type.precision() - type.scale());
        return type.signed() ? (value.signum() < 0 ? "-" : "+") + magnitude : magnitude;
    }

    public static void checkAscii(String value) {
        if (value == null || value.length() > MAX_ALPHANUMERIC_WIDTH ||
                value.codePoints().anyMatch(c -> c < 32 || c > 126))
            throw new IllegalArgumentException("Only printable ASCII text is supported");
    }
}
