package org.decobol.verification;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import com.fasterxml.jackson.databind.ObjectMapper;

@Tag("toolchain")
class ToolchainIntegrationTest {
    @TempDir Path temp;
    private Path fixture(String name) throws Exception { return Path.of(getClass().getResource("/verification/" + name).toURI()); }
    private VerificationRequest request(String cobol, String java, String main) throws Exception {
        return VerificationRequest.defaults(cobol + ":" + main, fixture(cobol), List.of(fixture(java)), main);
    }
    @Test void matchingFixturesAndSemanticReport() throws Exception {
        for (var spec : List.of(new String[]{"Hello.cbl", "Hello.java", "Hello"},
                new String[]{"Storage.cbl", "Storage.java", "Storage"},
                new String[]{"Empty.cbl", "Empty.java", "Empty"})) {
            var result = new VerificationEngine().verify(request(spec[0], spec[1], spec[2]));
            assertEquals(VerificationEngine.Status.MATCH, result.status(), result.diagnostics().toString());
            assertTrue(result.comparison().matches()); assertNull(result.artifacts());
            assertEquals("AVAILABLE", result.toolStatuses().get("cobc"));
            assertFalse(result.cobolExecution().stdoutTruncated());
            assertTrue(VerificationReport.write(result).contains("stdoutBase64"));
        }
        var ir = new VerificationEngine().verify(new VerificationRequest("ir-supported", Path.of(getClass().getResource("/ir-supported.cbl").toURI()),
                List.of(fixture("IrSupported.java")), "IrSupported", new byte[0], List.of(), List.of(), java.util.Map.of(),
                Duration.ofSeconds(20), Duration.ofSeconds(5), 1024, Path.of("cobc"), Path.of("javac"), Path.of("java"), false));
        assertEquals(VerificationEngine.Status.MATCH, ir.status(), ir.diagnostics().toString());
        assertArrayEquals("BEGINABC  0012.30\n".getBytes(), ir.cobolExecution().stdout());
    }
    @Test void mismatchCompileFailureTimeoutLimitAndMissingTool() throws Exception {
        var engine = new VerificationEngine();
        var mismatch = engine.verify(request("Hello.cbl", "HelloWrong.java", "HelloWrong"));
        assertEquals(VerificationEngine.Status.MISMATCH, mismatch.status(), mismatch.diagnostics().toString());
        assertEquals(0, mismatch.javaCompilation().exitCode());
        assertEquals(13, mismatch.comparison().stdout().firstDifference());
        assertEquals(VerificationEngine.Status.JAVA_COMPILATION_FAILED,
                engine.verify(request("Hello.cbl", "Invalid.java", "Invalid")).status());
        assertEquals(VerificationEngine.Status.COBOL_COMPILATION_FAILED,
                engine.verify(request("Invalid.cbl", "Hello.java", "Hello")).status());
        var base = request("Hello.cbl", "Hang.java", "Hang");
        var timeout = new VerificationRequest("timeout", base.cobolSource(), base.javaSources(), base.mainClass(),
                new byte[0], List.of(), List.of(), java.util.Map.of(), Duration.ofSeconds(20), Duration.ofMillis(300),
                1024, base.cobc(), base.javac(), base.java(), false);
        assertEquals(VerificationEngine.Status.TIMEOUT, engine.verify(timeout).status());
        assertEquals("JAVA_EXECUTION", new ObjectMapper().readTree(VerificationReport.write(engine.verify(timeout)))
                .path("failureStage").asText());
        var limit = new VerificationRequest("limit", base.cobolSource(), List.of(fixture("Hello.java")), "Hello",
                new byte[0], List.of(), List.of(), java.util.Map.of(), Duration.ofSeconds(20), Duration.ofSeconds(5),
                2, base.cobc(), base.javac(), base.java(), false);
        assertEquals(VerificationEngine.Status.OUTPUT_LIMIT_EXCEEDED, engine.verify(limit).status());
        var missing = new VerificationRequest("missing", base.cobolSource(), base.javaSources(), base.mainClass(),
                new byte[0], List.of(), List.of(), java.util.Map.of(), Duration.ofSeconds(20), Duration.ofSeconds(5),
                1024, Path.of("/nonexistent/cobc"), base.javac(), base.java(), false);
        var missingResult = engine.verify(missing);
        assertEquals(VerificationEngine.Status.TOOLCHAIN_UNAVAILABLE, missingResult.status());
        assertEquals("MISSING", missingResult.toolStatuses().get("cobc"));
    }
    @Test void pathsWithSpacesRetentionAndStableSemanticResult() throws Exception {
        Path spaced = Files.createDirectory(temp.resolve("source with spaces"));
        Path cobol = Files.copy(fixture("Hello.cbl"), spaced.resolve("Hello copy.cbl"));
        Path javaSource = Files.copy(fixture("Hello.java"), spaced.resolve("Hello.java"));
        var request = VerificationRequest.defaults("spaced", cobol, List.of(javaSource), "Hello");
        var engine = new VerificationEngine();
        var first = engine.verify(request); var second = engine.verify(request);
        assertEquals(VerificationEngine.Status.MATCH, first.status(), first.diagnostics().toString());
        var mapper = new ObjectMapper();
        assertEquals(mapper.readTree(VerificationReport.write(first)).path("semanticResult"),
                mapper.readTree(VerificationReport.write(second)).path("semanticResult"));
        var retained = new VerificationRequest("retained", cobol, List.of(javaSource), "Hello", new byte[0],
                List.of(), List.of(), java.util.Map.of(), Duration.ofSeconds(20), Duration.ofSeconds(5),
                1024, Path.of("cobc"), Path.of("javac"), Path.of("java"), true);
        var result = engine.verify(retained);
        assertEquals(VerificationEngine.Status.MATCH, result.status());
        assertTrue(Files.exists(result.artifacts().resolve("cobol/program")));
        assertTrue(Files.exists(result.artifacts().resolve("java/classes/Hello.class")));
        try (var paths = Files.walk(result.artifacts())) {
            for (var path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
        assertFalse(Files.exists(result.artifacts()));
    }
    @Test void detectsObservableDefectsAfterSuccessfulCompilation() throws Exception {
        var base = request("Storage.cbl", "Variant.java", "Variant");
        for (String variant : List.of("padding", "zero", "decimal", "sign", "newline", "prefix", "empty", "binary", "stderr", "exit")) {
            var request = new VerificationRequest(variant, base.cobolSource(), base.javaSources(), base.mainClass(),
                    new byte[0], List.of(variant), List.of(), java.util.Map.of(), Duration.ofSeconds(20),
                    Duration.ofSeconds(5), 1024, base.cobc(), base.javac(), base.java(), false);
            var result = new VerificationEngine().verify(request);
            assertEquals(VerificationEngine.Status.MISMATCH, result.status(), variant + ": " + result.diagnostics());
            assertEquals(0, result.javaCompilation().exitCode(), variant);
            if (variant.equals("stderr")) assertFalse(result.comparison().stderr().matches());
            else if (variant.equals("exit")) assertEquals(7, result.comparison().actualExit());
            else assertFalse(result.comparison().stdout().matches(), variant);
        }
    }
    @Test void suppliesIdenticalStdinToBothRuntimes() throws Exception {
        var base = request("Input.cbl", "Input.java", "Input");
        var request = new VerificationRequest("stdin", base.cobolSource(), base.javaSources(), base.mainClass(),
                new byte[]{'Z', '\n'}, List.of(), List.of(), java.util.Map.of(), Duration.ofSeconds(20),
                Duration.ofSeconds(5), 1024, base.cobc(), base.javac(), base.java(), false);
        var result = new VerificationEngine().verify(request);
        assertEquals(VerificationEngine.Status.MATCH, result.status(), result.diagnostics().toString());
        assertArrayEquals("[Z  ]\n".getBytes(), result.cobolExecution().stdout());
        assertArrayEquals(result.cobolExecution().stdout(), result.javaExecution().stdout());
    }
}
