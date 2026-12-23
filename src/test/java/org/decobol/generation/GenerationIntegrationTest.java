package org.decobol.generation;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.decobol.parser.ProLeapParserAdapter;
import org.decobol.parser.SourceFormat;
import org.decobol.verification.ProcessRunner;
import org.decobol.verification.VerificationEngine;
import org.decobol.verification.VerificationRequest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("toolchain")
class GenerationIntegrationTest {
    @TempDir Path temp;
    private Path fixture(String name) throws Exception { return Path.of(getClass().getResource("/" + name).toURI()); }
    private GenerationResult generate(String fixture, Path output) throws Exception {
        return new GenerationService(new ProLeapParserAdapter()).generate(fixture(fixture), SourceFormat.FIXED, output, true);
    }
    @Test void multipleGeneratedProgramsMatchActualGnuCobol() throws Exception {
        var expected = Map.of(
                "verification/Hello.cbl", "HELLO WORLD\nAB\n",
                "ir-supported.cbl", "BEGINABC  0012.30\n",
                "generation/Values.cbl", "[ABC  ][ X Y ][XYZ]\n+012.30|-012.30|012.30|000.00|000\n0012.30\n+0012.30|-0012.30\n",
                "generation/Escape.cbl", "A\"BC\\DE'F\n");
        for (String fixture : expected.keySet()) {
            var result = generate(fixture, temp.resolve(fixture.replace('/', '_')));
            assertEquals(GenerationResult.Status.GENERATED, result.status(), fixture + ": " + result.diagnostics());
            assertEquals(VerificationEngine.Status.MATCH, result.verification().status(), fixture + ": " + result.verification().diagnostics());
            assertArrayEquals(result.verification().cobolExecution().stdout(), result.verification().javaExecution().stdout());
            assertArrayEquals(expected.get(fixture).getBytes(StandardCharsets.US_ASCII), result.verification().cobolExecution().stdout());
            assertTrue(result.verification().sourceHashes().values().contains(result.artifacts().getFirst().sha256()));
        }
    }
    @Test void copiedArtifactsCompileAndRunWithoutEngineClasspath() throws Exception {
        var result = generate("generation/Values.cbl", temp.resolve("output"));
        assertEquals(VerificationEngine.Status.MATCH, result.verification().status());
        Path clean = Files.createDirectory(temp.resolve("clean"));
        var copied = new java.util.ArrayList<Path>();
        for (var artifact : result.artifacts()) {
            Path target = clean.resolve(artifact.relativePath()); Files.createDirectories(target.getParent());
            Files.copy(temp.resolve("output").resolve(artifact.relativePath()), target); copied.add(target);
        }
        Path classes = Files.createDirectory(clean.resolve("classes"));
        var command = new java.util.ArrayList<String>(List.of("javac", "--release", "21", "-encoding", "UTF-8", "-d", classes.toString()));
        copied.stream().map(Path::toString).forEach(command::add);
        var runner = new ProcessRunner(); var environment = Map.of("PATH", System.getenv("PATH"), "LANG", "C", "LC_ALL", "C", "TZ", "UTC");
        var compiled = runner.run(command, clean, environment, new byte[0], Duration.ofSeconds(20), 4096);
        assertEquals(0, compiled.exitCode(), new String(compiled.stderr(), StandardCharsets.UTF_8));
        var executed = runner.run(List.of("java", "-XX:-UsePerfData", "-cp", classes.toString(), result.mainClass()),
                clean, environment, new byte[0], Duration.ofSeconds(5), 4096);
        assertEquals(0, executed.exitCode(), new String(executed.stderr(), StandardCharsets.UTF_8));
        assertArrayEquals(result.verification().cobolExecution().stdout(), executed.stdout());
        assertArrayEquals(new byte[0], executed.stderr());
    }
    @Test void changedGeneratedArtifactInvalidatesPriorMatchAndMismatches() throws Exception {
        Path output = temp.resolve("output"); var result = generate("verification/Hello.cbl", output);
        assertEquals(VerificationEngine.Status.MATCH, result.verification().status());
        Path generated = output.resolve(result.mainClass() + ".java");
        Files.writeString(generated, Files.readString(generated).replace("HELLO WORLD", "HELLO WORLD!"));
        var request = VerificationRequest.defaults("modified", fixture("verification/Hello.cbl"),
                List.of(generated, output.resolve("org/decobol/runtime/CobolDisplayRuntime.java")), result.mainClass());
        var mismatch = new VerificationEngine().verify(request);
        assertEquals(VerificationEngine.Status.MISMATCH, mismatch.status());
        assertNotEquals(result.artifacts().getFirst().sha256(), mismatch.sourceHashes().get(generated.toAbsolutePath().normalize().toString()));
        assertFalse(mismatch.comparison().stdout().matches());
    }
}
