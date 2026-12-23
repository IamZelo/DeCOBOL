package org.decobol.generation;

import java.util.List;
import org.decobol.parser.Diagnostic;
import org.decobol.parser.SourceSpan;
import org.decobol.verification.VerificationEngine;

public record GenerationResult(Status status, String cobolSource, String cobolSha256, String irFingerprint,
        String referenceProfile, String mainClass, List<Artifact> artifacts, List<SymbolMapping> symbols,
        List<SourceMapping> sourceMappings, List<Diagnostic> diagnostics,
        VerificationEngine.Result verification) {
    public enum Status { GENERATED, UNSUPPORTED, OUTPUT_COLLISION, INFRASTRUCTURE_ERROR }
    public record Artifact(String relativePath, String kind, String content, String sha256) {}
    public record SymbolMapping(String programId, String symbolId, String javaClass, String javaIdentifier) {}
    public record SourceMapping(String programId, String irId, String astNodeId, String symbolId,
            SourceSpan cobolSpan, String javaFile, int startLine, int endLine) {}
    public GenerationResult {
        artifacts = List.copyOf(artifacts); symbols = List.copyOf(symbols);
        sourceMappings = List.copyOf(sourceMappings); diagnostics = List.copyOf(diagnostics);
    }
    public GenerationResult withStatus(Status next, List<Diagnostic> issues) {
        return new GenerationResult(next, cobolSource, cobolSha256, irFingerprint, referenceProfile, mainClass,
                next == Status.GENERATED ? artifacts : List.of(), symbols, sourceMappings, issues, verification);
    }
    public GenerationResult withVerification(VerificationEngine.Result result) {
        return new GenerationResult(status, cobolSource, cobolSha256, irFingerprint, referenceProfile, mainClass,
                artifacts, symbols, sourceMappings, diagnostics, result);
    }
}
