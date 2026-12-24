package org.decobol.generation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.decobol.verification.VerificationReport;
import java.nio.file.Path;
import org.decobol.runtime.CobolStorageRuntime;

public final class GenerationReport {
    private static final ObjectMapper JSON = new ObjectMapper();
    private GenerationReport() {}
    public static String write(GenerationResult result, Path outputDirectory) throws JsonProcessingException {
        var root = JSON.createObjectNode();
        root.put("schemaVersion", 1); root.put("reportKind", "GENERATION");
        root.put("cobolSource", result.cobolSource()); root.put("cobolSha256", result.cobolSha256());
        root.put("irFingerprintSha256", result.irFingerprint()); root.put("referenceProfile", result.referenceProfile());
        root.put("generationStatus", result.status().name()); root.put("mainClass", result.mainClass());
        root.put("runtimeContractVersion", CobolStorageRuntime.CONTRACT_VERSION);
        root.put("outputDirectory", outputDirectory.toAbsolutePath().normalize().toString());
        var artifacts = root.putArray("artifacts");
        for (var artifact : result.artifacts()) {
            var item = artifacts.addObject(); item.put("relativePath", artifact.relativePath());
            item.put("path", outputDirectory.toAbsolutePath().normalize().resolve(artifact.relativePath()).toString());
            item.put("kind", artifact.kind()); item.put("sha256", artifact.sha256());
        }
        root.set("symbolMappings", JSON.valueToTree(result.symbols()));
        root.set("sourceMappings", JSON.valueToTree(result.sourceMappings()));
        root.set("runtimeRequirements", JSON.valueToTree(java.util.List.of(
                "Java 21", "Compile every GENERATED_MAIN and RUNTIME_SOURCE artifact together with javac --release 21")));
        root.set("diagnostics", JSON.valueToTree(result.diagnostics()));
        root.put("verificationStatus", result.verification() == null ? "NOT_RUN" : result.verification().status().name());
        root.set("verificationReport", result.verification() == null ? JSON.nullNode()
                : JSON.readTree(VerificationReport.write(result.verification())));
        root.set("coverageLimitations", JSON.valueToTree(java.util.List.of(
                "One fixed-format program; explicit printable ASCII and fitting DISPLAY decimal VALUE only",
                "Ordinary advancing DISPLAY and plain STOP RUN only",
                "Group layout, movement, arithmetic, control flow, files and external services are unsupported",
                "Verification covers only the selected test input and observations")));
        return JSON.writeValueAsString(root);
    }
}
