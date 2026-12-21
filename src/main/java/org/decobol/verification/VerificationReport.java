package org.decobol.verification;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Base64;

/** Versioned report. semanticResult omits duration and temporary artifact paths. */
public final class VerificationReport {
    private static final ObjectMapper JSON = new ObjectMapper();
    private VerificationReport() {}
    public static String write(VerificationEngine.Result result) throws JsonProcessingException {
        var root = JSON.createObjectNode(); var request = result.request();
        root.put("schemaVersion", 1); root.put("reportKind", "VERIFICATION"); root.put("caseId", request.caseId());
        root.put("status", result.status().name()); root.put("referenceProfile", request.referenceProfile());
        root.put("failureStage", failureStage(result));
        root.put("sourceFormat", "FIXED"); root.put("comparisonPolicy", request.comparisonPolicy().name());
        root.put("cobolSource", request.cobolSource().toAbsolutePath().normalize().toString());
        root.set("javaSources", JSON.valueToTree(request.javaSources().stream().map(p -> p.toAbsolutePath().normalize().toString()).toList()));
        root.put("javaMainClass", request.mainClass()); root.set("sourceSha256", JSON.valueToTree(result.sourceHashes()));
        root.set("toolVersions", JSON.valueToTree(result.toolVersions())); root.set("toolStatuses", JSON.valueToTree(result.toolStatuses()));
        root.set("environment", JSON.valueToTree(request.environment()));
        var policy = root.putObject("environmentPolicy"); policy.put("locale", "C"); policy.put("timezone", "UTC");
        policy.put("javaEncoding", "UTF-8"); policy.put("inheritedVariables", "PATH, LD_LIBRARY_PATH when present");
        root.put("stdinBase64", Base64.getEncoder().encodeToString(request.stdin()));
        root.set("programArguments", JSON.valueToTree(request.arguments()));
        root.put("compilationTimeoutMillis", request.compilationTimeout().toMillis());
        root.put("executionTimeoutMillis", request.executionTimeout().toMillis()); root.put("outputLimitBytesPerStream", request.outputLimit());
        var semantic = root.putObject("semanticResult"); semantic.put("status", result.status().name());
        semantic.put("failureStage", failureStage(result));
        process(semantic, "cobolCompilation", result.cobolCompilation(), false);
        process(semantic, "javaCompilation", result.javaCompilation(), false);
        process(semantic, "cobolExecution", result.cobolExecution(), false);
        process(semantic, "javaExecution", result.javaExecution(), false);
        semantic.set("comparison", result.comparison() == null ? JSON.nullNode() : JSON.valueToTree(result.comparison()));
        process(root, "cobolCompilation", result.cobolCompilation(), true);
        process(root, "javaCompilation", result.javaCompilation(), true);
        process(root, "cobolExecution", result.cobolExecution(), true);
        process(root, "javaExecution", result.javaExecution(), true);
        root.set("comparison", result.comparison() == null ? JSON.nullNode() : JSON.valueToTree(result.comparison()));
        root.set("diagnostics", JSON.valueToTree(result.diagnostics()));
        root.put("artifacts", result.artifacts() == null ? null : result.artifacts().toString());
        root.set("coverageLimitations", JSON.valueToTree(java.util.List.of(
                "Exact observations for this input only; not full semantic equivalence",
                "Fixed-format trusted local fixtures only; no untrusted-code sandbox",
                "Stdout, stderr and exit code only; files and external services are not compared")));
        return JSON.writeValueAsString(root);
    }
    private static String failureStage(VerificationEngine.Result result) {
        if (result.status() == VerificationEngine.Status.MATCH || result.status() == VerificationEngine.Status.MATCHING_FAILURE
                || result.status() == VerificationEngine.Status.MISMATCH) return null;
        if (result.status() == VerificationEngine.Status.TOOLCHAIN_UNAVAILABLE) return "TOOLCHAIN_DISCOVERY";
        if (result.cobolCompilation() == null) return "SOURCE_OR_SETUP";
        if (!result.cobolCompilation().complete() || result.status() == VerificationEngine.Status.COBOL_COMPILATION_FAILED) return "COBOL_COMPILATION";
        if (result.javaCompilation() == null) return "JAVA_COMPILATION";
        if (!result.javaCompilation().complete() || result.status() == VerificationEngine.Status.JAVA_COMPILATION_FAILED) return "JAVA_COMPILATION";
        if (result.cobolExecution() == null) return "COBOL_EXECUTION";
        if (!result.cobolExecution().complete()) return "COBOL_EXECUTION";
        return "JAVA_EXECUTION";
    }
    private static void process(ObjectNode target, String key, ProcessRunner.Result result, boolean metadata) {
        if (result == null) { target.putNull(key); return; }
        var node = target.putObject(key);
        if (metadata) node.set("arguments", JSON.valueToTree(result.command()));
        node.put("stdoutBase64", Base64.getEncoder().encodeToString(result.stdout()));
        node.put("stderrBase64", Base64.getEncoder().encodeToString(result.stderr()));
        node.put("exitCode", result.exitCode()); node.put("timedOut", result.timedOut());
        node.put("stdoutTruncated", result.stdoutTruncated()); node.put("stderrTruncated", result.stderrTruncated());
        node.put("failure", result.failure()); node.put("cleanupFailure", result.cleanupFailure());
        if (metadata) node.put("durationMillis", result.durationMillis());
    }
}
