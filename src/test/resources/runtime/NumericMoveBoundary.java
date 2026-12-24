import java.math.BigDecimal;
import org.decobol.runtime.CobolDisplayRuntime;
import org.decobol.runtime.CobolStorageRuntime;

public final class NumericMoveBoundary {
    public static void main(String[] args) throws Exception {
        var source = new CobolStorageRuntime.DecimalType(5, 2, true);
        var narrow = new CobolStorageRuntime.DecimalType(3, 1, false);
        var integer = new CobolStorageRuntime.DecimalType(3, 0, false);
        var signedInteger = new CobolStorageRuntime.DecimalType(3, 0, true);
        BigDecimal high = CobolStorageRuntime.initializeDecimal(new BigDecimal("999.99"), source);
        BigDecimal negativeHigh = CobolStorageRuntime.initializeDecimal(new BigDecimal("-999.99"), source);
        BigDecimal smallNegative = CobolStorageRuntime.initializeDecimal(new BigDecimal("-0.01"), source);
        CobolDisplayRuntime.display(System.out,
                CobolStorageRuntime.displayDecimal(CobolStorageRuntime.assignDecimal(high, source, narrow), narrow), "|",
                CobolStorageRuntime.displayDecimal(CobolStorageRuntime.assignDecimal(negativeHigh, source, narrow), narrow), "|",
                CobolStorageRuntime.displayDecimal(CobolStorageRuntime.assignDecimal(smallNegative, source, integer), integer), "|",
                CobolStorageRuntime.displayDecimal(CobolStorageRuntime.assignDecimal(smallNegative, source, signedInteger), signedInteger));
    }
}
