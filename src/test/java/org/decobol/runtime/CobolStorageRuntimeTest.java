package org.decobol.runtime;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CobolStorageRuntimeTest {
    @Test void descriptorsEnforceSupportedBoundsAndPolicies() {
        assertThrows(IllegalArgumentException.class, () -> new CobolStorageRuntime.AlphanumericType(0));
        assertThrows(IllegalArgumentException.class, () -> new CobolStorageRuntime.AlphanumericType(65_536));
        assertThrows(NullPointerException.class, () -> new CobolStorageRuntime.AlphanumericType(3, null, CobolStorageRuntime.Usage.DISPLAY));
        assertThrows(IllegalArgumentException.class, () -> new CobolStorageRuntime.DecimalType(0, 0, false));
        assertThrows(IllegalArgumentException.class, () -> new CobolStorageRuntime.DecimalType(39, 0, false));
        assertEquals("0".repeat(37) + "1", CobolStorageRuntime.displayDecimal(BigDecimal.ONE,
                new CobolStorageRuntime.DecimalType(38, 0, false)));
        assertThrows(IllegalArgumentException.class, () -> new CobolStorageRuntime.DecimalType(3, 3, false));
        assertThrows(IllegalArgumentException.class, () -> new CobolStorageRuntime.DecimalType(3, -1, false));
        assertThrows(NullPointerException.class, () -> new CobolStorageRuntime.DecimalType(3, 0, false, null));
    }
    @Test void alphanumericInitializationAndAssignmentHaveSeparateContracts() {
        var three = new CobolStorageRuntime.AlphanumericType(3);
        var five = new CobolStorageRuntime.AlphanumericType(5);
        assertEquals("ABC", CobolStorageRuntime.initializeAlphanumeric("ABC", three));
        assertEquals(" A   ", CobolStorageRuntime.initializeAlphanumeric(" A ", five));
        assertEquals(" A   ", CobolStorageRuntime.assignAlphanumeric(" A ", five));
        assertEquals("ABC", CobolStorageRuntime.assignAlphanumeric("ABCDE", three));
        assertEquals("ABCDE", CobolStorageRuntime.assignAlphanumeric("ABCDE", five));
        assertEquals(" A   ", CobolStorageRuntime.displayAlphanumeric(" A   ", five));
        assertThrows(IllegalArgumentException.class, () -> CobolStorageRuntime.initializeAlphanumeric("ABCDE", three));
        assertThrows(IllegalArgumentException.class, () -> CobolStorageRuntime.displayAlphanumeric("A", three));
        assertThrows(IllegalArgumentException.class, () -> CobolStorageRuntime.assignAlphanumeric("\u00e9", three));
        assertThrows(IllegalArgumentException.class, () -> CobolStorageRuntime.assignAlphanumeric("\n", three));
    }
    @Test void decimalInitializationAndDisplayPreserveDeclaredScaleAndSign() {
        var signed = new CobolStorageRuntime.DecimalType(5, 2, true);
        var unsigned = new CobolStorageRuntime.DecimalType(5, 2, false);
        assertEquals(new BigDecimal("12.30"), CobolStorageRuntime.initializeDecimal(new BigDecimal("12.3"), signed));
        assertEquals("+012.30", CobolStorageRuntime.displayDecimal(new BigDecimal("12.30"), signed));
        assertEquals("-012.30", CobolStorageRuntime.displayDecimal(new BigDecimal("-12.30"), signed));
        assertEquals("012.30", CobolStorageRuntime.displayDecimal(new BigDecimal("12.30"), unsigned));
        assertEquals("000.00", CobolStorageRuntime.displayDecimal(BigDecimal.ZERO, unsigned));
        assertEquals("+000.00", CobolStorageRuntime.displayDecimal(BigDecimal.ZERO, signed));
        assertThrows(IllegalArgumentException.class, () -> CobolStorageRuntime.initializeDecimal(new BigDecimal("1.234"), unsigned));
        assertThrows(IllegalArgumentException.class, () -> CobolStorageRuntime.initializeDecimal(new BigDecimal("1000"), unsigned));
        assertThrows(IllegalArgumentException.class, () -> CobolStorageRuntime.initializeDecimal(new BigDecimal("-1"), unsigned));
    }
    @Test void numericMoveMatchesObservedTruncationAndSignConversions() {
        var signed = new CobolStorageRuntime.DecimalType(5, 2, true);
        var unsigned = new CobolStorageRuntime.DecimalType(5, 2, false);
        var narrow = new CobolStorageRuntime.DecimalType(4, 2, false);
        var down = new CobolStorageRuntime.DecimalType(4, 1, false);
        var up = new CobolStorageRuntime.DecimalType(6, 3, false);
        assertEquals("-012.34", CobolStorageRuntime.displayDecimal(
                CobolStorageRuntime.assignDecimal(new BigDecimal("-12.34"), signed, signed), signed));
        assertEquals("23.45", CobolStorageRuntime.displayDecimal(
                CobolStorageRuntime.assignDecimal(new BigDecimal("123.45"), unsigned, narrow), narrow));
        assertEquals("012.3", CobolStorageRuntime.displayDecimal(
                CobolStorageRuntime.assignDecimal(new BigDecimal("12.34"), signed, down), down));
        assertEquals("012.340", CobolStorageRuntime.displayDecimal(
                CobolStorageRuntime.assignDecimal(new BigDecimal("12.34"), signed, up), up));
        assertEquals("012.34", CobolStorageRuntime.displayDecimal(
                CobolStorageRuntime.assignDecimal(new BigDecimal("-12.34"), signed, unsigned), unsigned));
        assertThrows(IllegalArgumentException.class, () -> CobolStorageRuntime.assignDecimal(
                new BigDecimal("1234.56"), signed, unsigned));
    }
}
