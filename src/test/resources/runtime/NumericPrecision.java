import java.math.BigDecimal;
import org.decobol.runtime.CobolDisplayRuntime;
import org.decobol.runtime.CobolStorageRuntime;

public final class NumericPrecision {
    public static void main(String[] args) throws Exception {
        var type = new CobolStorageRuntime.DecimalType(38, 0, false);
        BigDecimal value = CobolStorageRuntime.initializeDecimal(BigDecimal.ONE, type);
        CobolDisplayRuntime.display(System.out, CobolStorageRuntime.displayDecimal(value, type));
    }
}
