package org.decobol.generation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.decobol.ir.*;

/** Deterministic typed-IR lowering into a small structured Java source artifact set. */
public final class GenerationEngine {
    public GenerationResult generate(IrResult ir, byte[] cobolBytes) {
        String sourceHash = sha256(cobolBytes);
        String irHash = IrFingerprint.hash(ir);
        var issues = new GenerationEligibility().check(ir);
        if (!issues.isEmpty()) return new GenerationResult(GenerationResult.Status.UNSUPPORTED, ir.source(), sourceHash,
                irHash, ir.referenceProfile(), null, List.of(), List.of(), List.of(), issues, null);
        var program = ir.programs().getFirst();
        String className = JavaNames.className(program.name()), file = className + ".java";
        var names = new JavaNames(); var symbols = new ArrayList<GenerationResult.SymbolMapping>();
        var mappings = new ArrayList<GenerationResult.SourceMapping>();
        var source = new JavaSource();
        source.line("import java.math.BigDecimal;");
        source.line("import org.decobol.runtime.CobolDisplayRuntime;");
        source.line("");
        source.line("public final class " + className + " {");
        mappings.add(mapping(program.id(), program.id(), program.origin(), file, 4, 4));
        for (var declaration : ir.declarations()) {
            String javaName = declaration.type() instanceof IrType.Group ? null : names.allocate(declaration);
            symbols.add(new GenerationResult.SymbolMapping(program.id(), declaration.symbolId(), className, javaName));
            if (javaName == null) continue;
            var initializer = ((IrInitialization.ExplicitLiteral) declaration.initialization()).literal();
            if (declaration.type() instanceof IrType.Alphanumeric alpha) {
                String value = ((IrExpression.TextLiteral) initializer).value();
                source.line("    private static final String " + javaName + " = CobolDisplayRuntime.alphanumeric(" + quote(value)
                        + ", " + alpha.width() + ");");
            } else {
                var number = (IrType.Decimal) declaration.type();
                String value = ((IrExpression.NumericLiteral) initializer).value().toPlainString();
                source.line("    private static final BigDecimal " + javaName + " = CobolDisplayRuntime.decimal(" + quote(value)
                        + ", " + number.precision() + ", " + number.scale() + ", " + number.signed() + ");");
            }
            mappings.add(mapping(program.id(), declaration.id(), declaration.origin(), file, source.number(), source.number()));
        }
        source.line(""); source.line("    public static void main(String[] args) throws Exception {");
        for (var operation : program.operations()) {
            int line = source.number() + 1;
            if (operation instanceof IrOperation.Display display) {
                var operands = new ArrayList<String>();
                for (var expression : display.operands()) operands.add(operand(expression, ir, names));
                source.line("        CobolDisplayRuntime.display(System.out, " + String.join(", ", operands) + ");");
            } else if (operation instanceof IrOperation.StopRun) source.line("        return;");
            mappings.add(mapping(program.id(), operation.id(), operation.origin(), file, line, line));
            if (operation instanceof IrOperation.StopRun) break;
        }
        source.line("    }"); source.line("}");
        var artifacts = new ArrayList<GenerationResult.Artifact>();
        artifacts.add(artifact(file, "GENERATED_MAIN", source.toString()));
        for (String runtimeFile : List.of("CobolDisplayRuntime.java", "CobolStorageRuntime.java"))
            artifacts.add(artifact("org/decobol/runtime/" + runtimeFile, "RUNTIME_SOURCE", runtimeSource(runtimeFile)));
        return new GenerationResult(GenerationResult.Status.GENERATED, ir.source(), sourceHash, irHash,
                ir.referenceProfile(), className, artifacts, symbols, mappings, List.of(), null);
    }
    private String runtimeSource(String name) {
        try (var stream = getClass().getResourceAsStream("/decobol-runtime/" + name)) {
            if (stream == null) throw new IllegalStateException("Bundled runtime source is unavailable: " + name);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) { throw new IllegalStateException("Unable to read bundled runtime source: " + name, ex); }
    }
    private static String operand(IrExpression expression, IrResult ir, JavaNames names) {
        if (expression instanceof IrExpression.TextLiteral text)
            return "CobolDisplayRuntime.textLiteral(" + quote(text.value()) + ")";
        if (expression instanceof IrExpression.NumericLiteral number)
            return "CobolDisplayRuntime.numericLiteral(" + quote(number.lexeme()) + ")";
        var read = (IrExpression.SymbolRead) expression;
        var declaration = ir.declarations().stream().filter(d -> d.symbolId().equals(read.symbolId())).findFirst().orElseThrow();
        String javaName = names.get(read.symbolId());
        if (declaration.type() instanceof IrType.Alphanumeric) return javaName;
        var decimal = (IrType.Decimal) declaration.type();
        return "CobolDisplayRuntime.decimalDisplay(" + javaName + ", " + decimal.precision() + ", "
                + decimal.scale() + ", " + decimal.signed() + ")";
    }
    private static GenerationResult.SourceMapping mapping(String programId, String irId, IrOrigin origin,
            String file, int first, int last) {
        return new GenerationResult.SourceMapping(programId, irId, origin.astNodeId(), origin.symbolId(),
                origin.span(), file, first, last);
    }
    private static GenerationResult.Artifact artifact(String path, String kind, String content) {
        return new GenerationResult.Artifact(path, kind, content, sha256(content.getBytes(StandardCharsets.UTF_8)));
    }
    public static String sha256(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (Exception ex) { throw new IllegalStateException(ex); }
    }
    private static String quote(String value) {
        var result = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\') result.append("\\\\");
            else if (c == '"') result.append("\\\"");
            else if (c < 32 || c > 126) result.append(String.format("\\u%04X", (int) c));
            else result.append(c);
        }
        return result.append('"').toString();
    }
    private static final class JavaSource {
        private final StringBuilder text = new StringBuilder(); private int lines;
        void line(String value) { text.append(value).append('\n'); lines++; }
        int number() { return lines; }
        @Override public String toString() { return text.toString(); }
    }
}
