package org.decobol.runtime;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import org.decobol.verification.VerificationEngine;
import org.decobol.verification.VerificationRequest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("toolchain")
class RuntimeIntegrationTest {
    private Path fixture(String name) throws Exception { return Path.of(getClass().getResource("/runtime/" + name).toURI()); }
    private List<Path> sources(String candidate) throws Exception {
        return List.of(fixture(candidate + ".java"),
                Path.of("src/main/java/org/decobol/runtime/CobolDisplayRuntime.java").toAbsolutePath(),
                Path.of("src/main/java/org/decobol/runtime/CobolStorageRuntime.java").toAbsolutePath());
    }
    @Test void manuallyWrittenJavaMatchesAlphanumericAndNumericMoveProbes() throws Exception {
        var expected = java.util.Map.of(
                "AlphaMove", "[ABCDE][ A    ][ABC]\n",
                "NumericMove", "-012.34|00012.34|23.45|012.3|012.340|012.34|+123.45|000.00\n",
                "NumericMoveBoundary", "99.9|99.9|000|+000\n",
                "NumericPrecision", "0".repeat(37) + "1\n");
        for (String name : List.of("AlphaMove", "NumericMove", "NumericMoveBoundary", "NumericPrecision")) {
            var request = VerificationRequest.defaults("runtime:" + name, fixture(name + ".cbl"), sources(name), name);
            var result = new VerificationEngine().verify(request);
            assertEquals(VerificationEngine.Status.MATCH, result.status(), name + ": " + result.diagnostics());
            assertArrayEquals(expected.get(name).getBytes(StandardCharsets.US_ASCII), result.cobolExecution().stdout());
            assertArrayEquals(result.cobolExecution().stdout(), result.javaExecution().stdout());
            assertArrayEquals(new byte[0], result.cobolExecution().stderr());
            assertArrayEquals(new byte[0], result.javaExecution().stderr());
        }
    }
    @Test void missingRuntimeSourceFailsCompilationRatherThanPassingVerification() throws Exception {
        var incomplete = List.of(fixture("AlphaMove.java"),
                Path.of("src/main/java/org/decobol/runtime/CobolDisplayRuntime.java").toAbsolutePath());
        var result = new VerificationEngine().verify(VerificationRequest.defaults(
                "missing-storage-runtime", fixture("AlphaMove.cbl"), incomplete, "AlphaMove"));
        assertEquals(VerificationEngine.Status.JAVA_COMPILATION_FAILED, result.status());
        assertNull(result.javaExecution());
    }
}
