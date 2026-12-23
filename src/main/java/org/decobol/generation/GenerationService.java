package org.decobol.generation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.decobol.ir.IrLowerer;
import org.decobol.parser.CobolAstParser;
import org.decobol.parser.Diagnostic;
import org.decobol.parser.ParseRequest;
import org.decobol.parser.SourceFormat;
import org.decobol.verification.VerificationEngine;
import org.decobol.verification.VerificationRequest;

/** In-memory parser/IR/generator pipeline with optional P2-02 verification. */
public final class GenerationService {
    private final CobolAstParser parser;
    public GenerationService(CobolAstParser parser) { this.parser = parser; }
    public GenerationResult generate(Path cobol, SourceFormat format, Path outputDirectory, boolean verify) {
        String source = cobol.normalize().toString();
        byte[] bytes;
        try { bytes = Files.readAllBytes(cobol); }
        catch (IOException ex) { return failure(source, "GEN_SOURCE_UNAVAILABLE", ex.getMessage()); }
        GenerationResult result;
        try {
            var request = new ParseRequest(cobol, format);
            var ir = new IrLowerer().lower(request, parser.parseAst(request));
            result = new GenerationEngine().generate(ir, bytes);
        } catch (Exception ex) { return failure(source, "GEN_PIPELINE_FAILURE", ex.getMessage()); }
        if (result.status() != GenerationResult.Status.GENERATED) return result;
        Path root = outputDirectory.toAbsolutePath().normalize();
        try {
            if (Files.isSymbolicLink(root)) return reject(result, GenerationResult.Status.OUTPUT_COLLISION,
                    "GEN_OUTPUT_COLLISION", "Output directory is a symbolic link");
            for (var artifact : result.artifacts()) {
                Path target = root.resolve(artifact.relativePath()).normalize();
                if (!target.startsWith(root) || symlinkInPath(root, target) ||
                        Files.exists(target) && (!Files.isRegularFile(target) || !Files.readString(target).equals(artifact.content())))
                    return reject(result, GenerationResult.Status.OUTPUT_COLLISION,
                            "GEN_OUTPUT_COLLISION", "Existing output differs: " + target);
            }
            var created = new ArrayList<Path>();
            try {
                for (var artifact : result.artifacts()) {
                    Path target = root.resolve(artifact.relativePath()).normalize();
                    if (Files.exists(target)) continue;
                    Files.createDirectories(target.getParent());
                    Files.writeString(target, artifact.content(), StandardCharsets.UTF_8);
                    created.add(target);
                }
            } catch (IOException ex) {
                for (Path path : created) Files.deleteIfExists(path);
                throw ex;
            }
            if (verify) {
                List<Path> sources = result.artifacts().stream().map(a -> root.resolve(a.relativePath())).toList();
                var request = VerificationRequest.defaults("generated:" + result.cobolSha256().substring(0, 12),
                        cobol, sources, result.mainClass());
                result = result.withVerification(new VerificationEngine().verify(request));
            }
            return result;
        } catch (Exception ex) { return reject(result, GenerationResult.Status.INFRASTRUCTURE_ERROR,
                "GEN_ARTIFACT_FAILURE", ex.getMessage()); }
    }
    private static boolean symlinkInPath(Path root, Path target) {
        for (Path ancestor = root; ancestor != null; ancestor = ancestor.getParent())
            if (Files.isSymbolicLink(ancestor)) return true;
        Path current = root;
        for (Path component : root.relativize(target)) {
            if (Files.isSymbolicLink(current)) return true;
            current = current.resolve(component);
        }
        return Files.isSymbolicLink(current);
    }
    private static GenerationResult reject(GenerationResult result, GenerationResult.Status status, String code, String message) {
        var issues = new ArrayList<>(result.diagnostics());
        issues.add(new Diagnostic(Diagnostic.Severity.ERROR, code, message == null ? code : message, null));
        return result.withStatus(status, issues);
    }
    private static GenerationResult failure(String source, String code, String message) {
        return new GenerationResult(GenerationResult.Status.INFRASTRUCTURE_ERROR, source, null, null, null,
                null, List.of(), List.of(), List.of(),
                List.of(new Diagnostic(Diagnostic.Severity.ERROR, code, message == null ? code : message, null)), null);
    }
}
