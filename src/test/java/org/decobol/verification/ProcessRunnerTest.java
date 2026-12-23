package org.decobol.verification;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ProcessRunnerTest {
    static class Child {
        public static void main(String[] args) throws Exception {
            switch (args[0]) {
                case "echo" -> { System.out.write(System.in.readAllBytes()); System.err.write(new byte[]{(byte)255, 0}); }
                case "large" -> { byte[] bytes = new byte[200_000]; System.out.write(bytes); System.err.write(bytes); }
                case "hang" -> { while (true) Thread.onSpinWait(); }
                case "ignoreStdin" -> { while (true) Thread.onSpinWait(); }
            }
        }
    }
    private final ProcessRunner runner = new ProcessRunner();
    private ProcessRunner.Result run(String mode, byte[] input, int limit, Duration timeout) {
        return runner.run(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", System.getProperty("java.class.path"), Child.class.getName(), mode),
                Path.of(".").toAbsolutePath(), Map.of("PATH", System.getenv("PATH")), input, timeout, limit);
    }
    @Test void capturesBytesAndClosesStdin() {
        var result = run("echo", new byte[]{0, (byte)255, 10}, 100, Duration.ofSeconds(5));
        assertEquals(0, result.exitCode()); assertArrayEquals(new byte[]{0, (byte)255, 10}, result.stdout());
        assertArrayEquals(new byte[]{(byte)255, 0}, result.stderr()); assertTrue(result.complete());
    }
    @Test void drainsBothStreamsBeyondLimit() {
        var result = run("large", new byte[0], 128, Duration.ofSeconds(5));
        assertEquals(0, result.exitCode()); assertEquals(128, result.stdout().length); assertEquals(128, result.stderr().length);
        assertTrue(result.stdoutTruncated()); assertTrue(result.stderrTruncated());
    }
    @Test void reportsStartupFailureAndTimeout() {
        var missing = runner.run(List.of("/nonexistent/decobol-tool"), Path.of(".").toAbsolutePath(), Map.of(),
                new byte[0], Duration.ofSeconds(1), 32);
        assertNotNull(missing.failure()); assertNull(missing.exitCode());
        var timed = run("hang", new byte[0], 128, Duration.ofMillis(300));
        assertTrue(timed.timedOut()); assertNull(timed.cleanupFailure());
    }
    @Test void largeUnconsumedStdinCannotBlockTimeout() {
        var input = new byte[8_000_000];
        var result = run("ignoreStdin", input, 128, Duration.ofMillis(300));
        assertTrue(result.timedOut());
        assertNull(result.cleanupFailure());
    }
}
