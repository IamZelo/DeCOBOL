package org.decobol.verification;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

/** Executes an argument vector, draining both streams even after the capture limit. */
public final class ProcessRunner {
    public record Result(List<String> command, byte[] stdout, byte[] stderr, Integer exitCode,
            long durationMillis, boolean timedOut, boolean stdoutTruncated, boolean stderrTruncated,
            String failure, String cleanupFailure) {
        public Result { command = List.copyOf(command); stdout = stdout.clone(); stderr = stderr.clone(); }
        @Override public byte[] stdout() { return stdout.clone(); }
        @Override public byte[] stderr() { return stderr.clone(); }
        public boolean complete() { return failure == null && cleanupFailure == null && !timedOut && !stdoutTruncated && !stderrTruncated; }
    }
    public Result run(List<String> command, Path directory, Map<String, String> environment, byte[] stdin,
                      Duration timeout, int outputLimit) {
        long start = System.nanoTime();
        Process process;
        try {
            var builder = new ProcessBuilder(command).directory(directory.toFile());
            builder.environment().clear(); builder.environment().putAll(environment);
            process = builder.start();
        } catch (IOException | RuntimeException ex) {
            return new Result(command, new byte[0], new byte[0], null, elapsed(start), false, false, false,
                    ex.getClass().getSimpleName() + ": " + ex.getMessage(), null);
        }
        var workers = Executors.newVirtualThreadPerTaskExecutor();
        try {
            Future<Capture> out = workers.submit(() -> capture(process.getInputStream(), outputLimit));
            Future<Capture> err = workers.submit(() -> capture(process.getErrorStream(), outputLimit));
            Future<?> input = workers.submit(() -> {
                try (var stream = process.getOutputStream()) { stream.write(stdin); }
                catch (IOException ignored) { /* Child may close stdin early. */ }
            });
            boolean timedOut = false;
            String cleanup = null;
            try {
                if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                    timedOut = true; cleanup = terminate(process); input.cancel(true);
                }
            } catch (InterruptedException ex) {
                cleanup = terminate(process);
                input.cancel(true);
                Thread.currentThread().interrupt();
                return new Result(command, new byte[0], new byte[0], null, elapsed(start), false, false, false,
                        "Interrupted", cleanup);
            }
            try {
                if (!timedOut) input.get(2, TimeUnit.SECONDS);
                Capture stdout = out.get(2, TimeUnit.SECONDS), stderr = err.get(2, TimeUnit.SECONDS);
                return new Result(command, stdout.bytes(), stderr.bytes(), process.exitValue(), elapsed(start),
                        timedOut, stdout.truncated(), stderr.truncated(), null, cleanup);
            } catch (Exception ex) {
                cleanup = merge(cleanup, terminate(process));
                input.cancel(true);
                if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
                return new Result(command, new byte[0], new byte[0], process.isAlive() ? null : process.exitValue(),
                        elapsed(start), timedOut, false, false, ex.getClass().getSimpleName() + ": " + ex.getMessage(), cleanup);
            }
        } finally {
            workers.shutdownNow();
        }
    }
    private record Capture(byte[] bytes, boolean truncated) {}
    private static Capture capture(InputStream stream, int limit) throws IOException {
        var output = new ByteArrayOutputStream(); byte[] buffer = new byte[8192]; boolean truncated = false;
        int read;
        while ((read = stream.read(buffer)) != -1) {
            int keep = Math.min(read, Math.max(0, limit - output.size()));
            output.write(buffer, 0, keep);
            if (keep < read) truncated = true;
        }
        return new Capture(output.toByteArray(), truncated);
    }
    private static String terminate(Process process) {
        var descendants = process.descendants().toList();
        descendants.forEach(ProcessHandle::destroy); process.destroy();
        descendants.forEach(ProcessHandle::destroyForcibly); process.destroyForcibly();
        try { process.waitFor(2, TimeUnit.SECONDS); }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); return "Interrupted during process cleanup"; }
        return process.isAlive() || descendants.stream().anyMatch(ProcessHandle::isAlive)
                ? "Process or descendant survived termination" : null;
    }
    private static String merge(String a, String b) { return a == null ? b : b == null ? a : a + "; " + b; }
    private static long elapsed(long start) { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start); }
}
