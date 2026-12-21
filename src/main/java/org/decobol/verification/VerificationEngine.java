package org.decobol.verification;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Local, independent differential oracle for explicitly supplied Java candidates. */
public final class VerificationEngine {
    public enum Status { MATCH, MATCHING_FAILURE, MISMATCH, COBOL_COMPILATION_FAILED, JAVA_COMPILATION_FAILED,
        COBOL_EXECUTION_FAILED, JAVA_EXECUTION_FAILED, TIMEOUT, TOOLCHAIN_UNAVAILABLE, OUTPUT_LIMIT_EXCEEDED,
        INFRASTRUCTURE_ERROR }
    public record Result(VerificationRequest request, Status status, Map<String, String> sourceHashes,
            Map<String, String> toolVersions, Map<String, String> toolStatuses,
            ProcessRunner.Result cobolCompilation, ProcessRunner.Result javaCompilation,
            ProcessRunner.Result cobolExecution, ProcessRunner.Result javaExecution,
            ObservableComparison comparison, List<String> diagnostics, Path artifacts) {
        public Result { sourceHashes = Map.copyOf(sourceHashes); toolVersions = Map.copyOf(toolVersions);
            toolStatuses = Map.copyOf(toolStatuses); diagnostics = List.copyOf(diagnostics); }
    }
    private final ProcessRunner runner = new ProcessRunner();
    public Result verify(VerificationRequest request) {
        var hashes = new LinkedHashMap<String, String>(); var versions = new LinkedHashMap<String, String>();
        var toolStatuses = new LinkedHashMap<String, String>(); var diagnostics = new ArrayList<String>();
        ProcessRunner.Result cobolCompile = null, javaCompile = null, cobolRun = null, javaRun = null;
        ObservableComparison comparison = null; Path root = null; Status status = Status.INFRASTRUCTURE_ERROR;
        try {
            for (Path source : sources(request)) hashes.put(source.toAbsolutePath().normalize().toString(), hash(source));
            Map<String, String> env = environment(request);
            for (var tool : List.of(new Tool("cobc", request.cobc(), "-V"),
                    new Tool("javac", request.javac(), "-version"), new Tool("java", request.java(), "-version"))) {
                var versionCommand = tool.name().equals("java")
                        ? List.of(tool.executable().toString(), "-XX:-UsePerfData", tool.versionFlag())
                        : List.of(tool.executable().toString(), tool.versionFlag());
                var check = runner.run(versionCommand,
                        Path.of(".").toAbsolutePath(), env, new byte[0], Duration.ofSeconds(5), 8192);
                String versionOutput = new String(check.stdout(), java.nio.charset.StandardCharsets.UTF_8) + "\n"
                        + new String(check.stderr(), java.nio.charset.StandardCharsets.UTF_8);
                String version = versionOutput.lines().filter(line -> compatible(tool.name(), line))
                        .findFirst().orElse(versionOutput.lines().filter(line -> !line.isBlank()).findFirst().orElse(""));
                versions.put(tool.name(), version);
                String state = check.failure() != null && check.failure().contains("No such file") ? "MISSING"
                        : check.failure() != null ? "CANNOT_EXECUTE"
                        : check.timedOut() || check.exitCode() == null || check.exitCode() != 0 ? "CANNOT_EXECUTE"
                        : !compatible(tool.name(), version) ? "INCOMPATIBLE" : "AVAILABLE";
                toolStatuses.put(tool.name(), state);
                if (!state.equals("AVAILABLE")) diagnostics.add(tool.name() + ": " + state + (check.failure() == null ? " (" + version + ")" : " (" + check.failure() + ")"));
            }
            if (!diagnostics.isEmpty()) status = Status.TOOLCHAIN_UNAVAILABLE;
            else {
                root = Files.createTempDirectory("decobol-verify-");
                Path cobolDir = Files.createDirectory(root.resolve("cobol"));
                Path javaDir = Files.createDirectory(root.resolve("java"));
                Path classes = Files.createDirectory(javaDir.resolve("classes"));
                Path executable = cobolDir.resolve("program");
                var cobolArgs = new ArrayList<String>(List.of(request.cobc().toString(), "-x", "-std=default", "-fixed"));
                for (Path dir : request.copybookDirectories()) cobolArgs.add("-I" + dir.toAbsolutePath().normalize());
                cobolArgs.add(request.cobolSource().toAbsolutePath().normalize().toString());
                cobolArgs.add("-o"); cobolArgs.add(executable.toString());
                cobolCompile = runner.run(cobolArgs, cobolDir, env, new byte[0], request.compilationTimeout(), request.outputLimit());
                status = stage(cobolCompile, Status.COBOL_COMPILATION_FAILED);
                if (status == null && !Files.isRegularFile(executable)) {
                    status = Status.COBOL_COMPILATION_FAILED; diagnostics.add("cobc exited 0 without producing the expected executable");
                }
                if (status == null) {
                    var javaArgs = new ArrayList<String>(List.of(request.javac().toString(), "--release", "21", "-encoding", "UTF-8", "-d", classes.toString()));
                    for (Path source : request.javaSources()) javaArgs.add(source.toAbsolutePath().normalize().toString());
                    javaCompile = runner.run(javaArgs, javaDir, env, new byte[0], request.compilationTimeout(), request.outputLimit());
                    status = stage(javaCompile, Status.JAVA_COMPILATION_FAILED);
                    if (status == null && !Files.isRegularFile(classes.resolve(request.mainClass().replace('.', '/') + ".class"))) {
                        status = Status.JAVA_EXECUTION_FAILED; diagnostics.add("Compiled main class was not produced: " + request.mainClass());
                    }
                }
                if (status == null) {
                    var args = new ArrayList<String>(); args.add(executable.toString()); args.addAll(request.arguments());
                    cobolRun = runner.run(args, cobolDir, env, request.stdin(), request.executionTimeout(), request.outputLimit());
                    status = stage(cobolRun, null);
                }
                if (status == null) {
                    var args = new ArrayList<String>(List.of(request.java().toString(), "-XX:-UsePerfData", "-Dfile.encoding=UTF-8", "-cp", classes.toString(), request.mainClass()));
                    args.addAll(request.arguments());
                    javaRun = runner.run(args, javaDir, env, request.stdin(), request.executionTimeout(), request.outputLimit());
                    status = stage(javaRun, null);
                }
                if (status == null) {
                    comparison = ObservableComparison.compare(cobolRun, javaRun);
                    status = comparison.matches() ? (cobolRun.exitCode() == 0 ? Status.MATCH : Status.MATCHING_FAILURE) : Status.MISMATCH;
                }
            }
        } catch (Exception ex) { status = Status.INFRASTRUCTURE_ERROR; diagnostics.add(ex.getClass().getSimpleName() + ": " + ex.getMessage()); }
        Path artifacts = request.retainArtifacts() ? root : null;
        if (root != null && !request.retainArtifacts()) try { deleteTree(root); }
        catch (IOException ex) { diagnostics.add("Artifact cleanup failed: " + ex.getMessage()); status = Status.INFRASTRUCTURE_ERROR; artifacts = root; }
        return new Result(request, status, hashes, versions, toolStatuses, cobolCompile, javaCompile,
                cobolRun, javaRun, comparison, diagnostics, artifacts);
    }
    private record Tool(String name, Path executable, String versionFlag) {}
    private static Status stage(ProcessRunner.Result result, Status failed) {
        if (result.timedOut()) return Status.TIMEOUT;
        if (result.stdoutTruncated() || result.stderrTruncated()) return Status.OUTPUT_LIMIT_EXCEEDED;
        if (result.failure() != null || result.cleanupFailure() != null) return Status.INFRASTRUCTURE_ERROR;
        return result.exitCode() == 0 || failed == null ? null : failed;
    }
    private static boolean compatible(String name, String version) {
        return switch (name) {
            case "cobc" -> version.matches(".*GnuCOBOL\\) 3\\.2\\.0.*");
            case "javac" -> version.matches("javac 21(\\..*)?");
            case "java" -> version.matches("openjdk version \"21(\\..*)?\".*") || version.matches("java version \"21(\\..*)?\".*");
            default -> false;
        };
    }
    private static List<Path> sources(VerificationRequest request) {
        var result = new ArrayList<Path>(); result.add(request.cobolSource()); result.addAll(request.javaSources()); return result;
    }
    private static String hash(Path source) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source)));
    }
    private static Map<String, String> environment(VerificationRequest request) {
        var env = new LinkedHashMap<String, String>();
        String path = System.getenv("PATH"); if (path != null) env.put("PATH", path);
        String library = System.getenv("LD_LIBRARY_PATH"); if (library != null) env.put("LD_LIBRARY_PATH", library);
        env.put("LANG", "C"); env.put("LC_ALL", "C"); env.put("TZ", "UTC");
        env.putAll(request.environment()); return env;
    }
    private static void deleteTree(Path root) throws IOException {
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
    }
}
