package org.decobol.ir;

import java.util.List;
import java.util.Optional;
import org.decobol.parser.Diagnostic;
import org.decobol.parser.SourceFormat;

public record IrResult(String source, SourceFormat format, String referenceProfile,
                       List<IrProgram> programs, List<IrDeclaration> declarations,
                       StructuralStatus structuralStatus, SupportStatus supportStatus,
                       List<Diagnostic> diagnostics) {
    public enum StructuralStatus { VALID, INVALID }
    public enum SupportStatus { SUPPORTED_SUBSET, INCOMPLETE }
    public IrResult {
        programs = List.copyOf(programs); declarations = List.copyOf(declarations);
        diagnostics = List.copyOf(diagnostics);
    }
    public Optional<IrDeclaration> declaration(String id) {
        return declarations.stream().filter(d -> d.id().equals(id)).findFirst();
    }
    public Optional<IrOperation> operation(String id) {
        return programs.stream().flatMap(p -> p.operations().stream()).filter(o -> o.id().equals(id)).findFirst();
    }
    public List<IrDeclaration> referencedDeclarations(IrOperation operation) {
        List<IrExpression> operands = operation instanceof IrOperation.Display display ? display.operands()
                : operation instanceof IrOperation.Unsupported unsupported ? unsupported.availableOperands() : List.of();
        return operands.stream().filter(e -> e instanceof IrExpression.SymbolRead)
                .map(e -> (IrExpression.SymbolRead) e).map(e -> declarations.stream()
                        .filter(d -> d.symbolId().equals(e.symbolId())).findFirst().orElse(null))
                .filter(java.util.Objects::nonNull).distinct().toList();
    }
}
