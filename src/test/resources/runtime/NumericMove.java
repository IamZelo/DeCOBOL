import java.math.BigDecimal;
import org.decobol.runtime.CobolDisplayRuntime;
import org.decobol.runtime.CobolStorageRuntime;

public final class NumericMove {
    private static final CobolStorageRuntime.DecimalType SIGNED = new CobolStorageRuntime.DecimalType(5, 2, true);
    private static final CobolStorageRuntime.DecimalType UNSIGNED = new CobolStorageRuntime.DecimalType(5, 2, false);
    public static void main(String[] args) throws Exception {
        BigDecimal positive = CobolStorageRuntime.initializeDecimal(new BigDecimal("12.34"), SIGNED);
        BigDecimal negative = CobolStorageRuntime.initializeDecimal(new BigDecimal("-12.34"), SIGNED);
        BigDecimal large = CobolStorageRuntime.initializeDecimal(new BigDecimal("123.45"), UNSIGNED);
        BigDecimal zero = CobolStorageRuntime.initializeDecimal(BigDecimal.ZERO, UNSIGNED);
        var wideType = new CobolStorageRuntime.DecimalType(7, 2, false);
        var narrowType = new CobolStorageRuntime.DecimalType(4, 2, false);
        var downType = new CobolStorageRuntime.DecimalType(4, 1, false);
        var upType = new CobolStorageRuntime.DecimalType(6, 3, false);
        BigDecimal equal = CobolStorageRuntime.assignDecimal(negative, SIGNED, SIGNED);
        BigDecimal wide = CobolStorageRuntime.assignDecimal(positive, SIGNED, wideType);
        BigDecimal narrow = CobolStorageRuntime.assignDecimal(large, UNSIGNED, narrowType);
        BigDecimal down = CobolStorageRuntime.assignDecimal(positive, SIGNED, downType);
        BigDecimal up = CobolStorageRuntime.assignDecimal(positive, SIGNED, upType);
        BigDecimal negativeUnsigned = CobolStorageRuntime.assignDecimal(negative, SIGNED, UNSIGNED);
        BigDecimal positiveSigned = CobolStorageRuntime.assignDecimal(large, UNSIGNED, SIGNED);
        BigDecimal targetZero = CobolStorageRuntime.assignDecimal(zero, UNSIGNED, UNSIGNED);
        CobolDisplayRuntime.display(System.out,
                CobolStorageRuntime.displayDecimal(equal, SIGNED), "|",
                CobolStorageRuntime.displayDecimal(wide, wideType), "|",
                CobolStorageRuntime.displayDecimal(narrow, narrowType), "|",
                CobolStorageRuntime.displayDecimal(down, downType), "|",
                CobolStorageRuntime.displayDecimal(up, upType), "|",
                CobolStorageRuntime.displayDecimal(negativeUnsigned, UNSIGNED), "|",
                CobolStorageRuntime.displayDecimal(positiveSigned, SIGNED), "|",
                CobolStorageRuntime.displayDecimal(targetZero, UNSIGNED));
    }
}
