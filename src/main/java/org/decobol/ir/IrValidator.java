package org.decobol.ir;

import java.util.*;
import org.decobol.parser.Diagnostic;
import org.decobol.parser.SourceSpan;

/** Structural checks only. A valid IR is not necessarily supported or behaviorally verified. */
public final class IrValidator {
    public List<Diagnostic> validate(String source, List<IrProgram> programs, List<IrDeclaration> declarations) {
        var issues = new ArrayList<Diagnostic>();
        var ids = new HashSet<String>();
        var programIds = new HashSet<String>();
        var declarationsBySymbol = new HashMap<String, IrDeclaration>();
        for (var program : programs) {
            if (program.id() == null || !ids.add(program.id()) || !programIds.add(program.id()))
                issue(issues, "IR_DUPLICATE_ID", "Program identity is missing or repeated", program.origin());
            checkOrigin(source, program.id(), program.origin(), issues);
        }
        if (programs.isEmpty()) issue(issues, "IR_NO_PROGRAM", "No program was lowered", null);
        for (var declaration : declarations) {
            if (declaration.id() == null || !ids.add(declaration.id()) || declaration.symbolId() == null ||
                    declarationsBySymbol.putIfAbsent(declaration.symbolId(), declaration) != null)
                issue(issues, "IR_DUPLICATE_ID", "Declaration or symbol identity is missing or repeated", declaration.origin());
            if (!programIds.contains(declaration.programId())) issue(issues, "IR_INVALID_PROGRAM_OWNER",
                    "Declaration has no owning program", declaration.origin());
            checkOrigin(source, declaration.programId(), declaration.origin(), issues);
            if (declaration.origin() == null || !Objects.equals(declaration.origin().symbolId(), declaration.symbolId()) ||
                    declaration.origin().astNodeId() == null)
                issue(issues, "IR_INVALID_PROVENANCE", "Declaration origin lacks AST or symbol identity", declaration.origin());
            if (declaration.type() instanceof IrType.Alphanumeric text && text.width() < 1)
                issue(issues, "IR_INVALID_WIDTH", "Alphanumeric width must be positive", declaration.origin());
            if (declaration.type() instanceof IrType.Decimal number &&
                    (number.precision() < 1 || number.scale() < 0 || number.scale() > number.precision()))
                issue(issues, "IR_INVALID_DECIMAL", "Decimal precision or scale is invalid", declaration.origin());
        }
        for (var declaration : declarations) {
            if (declaration.parentSymbolId() != null) {
                var parent = declarationsBySymbol.get(declaration.parentSymbolId());
                if (parent == null || !parent.programId().equals(declaration.programId()) || parent.order() >= declaration.order())
                    issue(issues, "IR_INVALID_PARENT", "Declaration parent is missing, foreign or out of order", declaration.origin());
                else if (parent.type() instanceof IrType.Unsupported && !(declaration.type() instanceof IrType.Unsupported))
                    issue(issues, "IR_UNSUPPORTED_PARENT_NOT_PROPAGATED", "Unsupported parent type did not propagate", declaration.origin());
                else if (declaration.level() != 88 && declaration.level() <= parent.level())
                    issue(issues, "IR_INVALID_LEVEL_HIERARCHY", "Child level does not follow its parent", declaration.origin());
            }
            if (declaration.type() instanceof IrType.Unsupported unsupported && unsupported.reasons().isEmpty())
                issue(issues, "IR_UNSUPPORTED_REASON_MISSING", "Unsupported type has no reason", declaration.origin());
            if (declaration.rawValue() == null && !(declaration.initialization() instanceof IrInitialization.Absent) ||
                    declaration.rawValue() != null && declaration.initialization() instanceof IrInitialization.Absent)
                issue(issues, "IR_INVALID_INITIALIZER_STATE", "VALUE presence and initializer state disagree", declaration.origin());
            if (declaration.type() instanceof IrType.Group group) {
                if (!Objects.equals(group.groupIdentity(), declaration.symbolId()))
                    issue(issues, "IR_INVALID_GROUP", "Group identity differs from declaration", declaration.origin());
                var expected = declarations.stream().filter(d -> declaration.symbolId().equals(d.parentSymbolId()))
                        .map(IrDeclaration::symbolId).toList();
                if (!group.memberIdentities().equals(expected))
                    issue(issues, "IR_INVALID_GROUP", "Group member order or identities differ", declaration.origin());
            }
            if (declaration.initialization() instanceof IrInitialization.ExplicitLiteral explicit) {
                checkExpression(source, declaration.programId(), explicit.literal(), declarationsBySymbol, ids, issues);
                if (declaration.type() instanceof IrType.Unsupported ||
                        declaration.type() instanceof IrType.Decimal && !(explicit.literal() instanceof IrExpression.NumericLiteral) ||
                        declaration.type() instanceof IrType.Alphanumeric && !(explicit.literal() instanceof IrExpression.TextLiteral))
                    issue(issues, "IR_INVALID_INITIALIZER_TYPE", "Initializer category differs from declared type", declaration.origin());
            }
        }
        for (var program : programs) {
            var actual = declarations.stream().filter(d -> program.id().equals(d.programId())).map(IrDeclaration::id).toList();
            if (!program.declarationIds().equals(actual)) issue(issues, "IR_INVALID_DECLARATION_LIST",
                    "Program declaration list differs from owned declarations", program.origin());
            for (var operation : program.operations()) {
                if (operation.id() == null || !ids.add(operation.id()))
                    issue(issues, "IR_DUPLICATE_ID", "Operation identity is missing or repeated", operation.origin());
                checkOrigin(source, program.id(), operation.origin(), issues);
                if (operation.origin() == null || operation.origin().astNodeId() == null)
                    issue(issues, "IR_INVALID_PROVENANCE", "Operation has no AST origin", operation.origin());
                if (operation instanceof IrOperation.Display display) {
                    if (display.operands().isEmpty()) issue(issues, "IR_EMPTY_DISPLAY", "DISPLAY has no operands", operation.origin());
                    if (!"STANDARD_ADVANCING".equals(display.outputMode()))
                        issue(issues, "IR_INVALID_DISPLAY_MODE", "DISPLAY output mode is unsupported", operation.origin());
                    for (var expression : display.operands())
                        checkExpression(source, program.id(), expression, declarationsBySymbol, ids, issues);
                } else if (operation instanceof IrOperation.Unsupported unsupported) {
                    if (unsupported.diagnosticCodes().isEmpty())
                        issue(issues, "IR_UNSUPPORTED_UNDIAGNOSED", "Unsupported operation lacks diagnostic reference", operation.origin());
                    for (var expression : unsupported.availableOperands())
                        checkExpression(source, program.id(), expression, declarationsBySymbol, ids, issues);
                }
            }
        }
        return List.copyOf(issues);
    }

    private static void checkExpression(String source, String programId, IrExpression expression,
            Map<String, IrDeclaration> declarations, Set<String> ids, List<Diagnostic> issues) {
        if (expression == null) { issue(issues, "IR_MISSING_EXPRESSION", "Expression is missing", null); return; }
        if (expression.id() == null || !ids.add(expression.id()))
            issue(issues, "IR_DUPLICATE_ID", "Expression identity is missing or repeated", expression.origin());
        checkOrigin(source, programId, expression.origin(), issues);
        if (expression.origin() == null ||
                expression.origin().astNodeId() == null && expression.origin().symbolId() == null)
            issue(issues, "IR_INVALID_PROVENANCE", "Expression lacks AST or symbol origin", expression.origin());
        if (expression instanceof IrExpression.SymbolRead read) {
            var declaration = declarations.get(read.symbolId());
            if (declaration == null || !declaration.programId().equals(programId))
                issue(issues, "IR_INVALID_SYMBOL_REF", "Read refers to a missing or foreign declaration", expression.origin());
            else if (!declaration.type().equals(read.type()))
                issue(issues, "IR_INVALID_EXPRESSION_TYPE", "Read type differs from declaration", expression.origin());
        }
        if (expression instanceof IrExpression.NumericLiteral number &&
                (number.value() == null || number.type().precision() < 1 || number.type().scale() < 0 ||
                        number.type().scale() > number.type().precision() || number.value() != null &&
                        (number.type().scale() != Math.max(0, number.value().scale()) ||
                                number.type().precision() < number.value().precision())))
            issue(issues, "IR_INVALID_DECIMAL", "Numeric literal type or value is invalid", expression.origin());
        if (expression instanceof IrExpression.TextLiteral text &&
                (text.value() == null || text.type().width() < 0 || text.value() != null &&
                        text.type().width() != text.value().codePointCount(0, text.value().length())))
            issue(issues, "IR_INVALID_WIDTH", "Text literal width is invalid", expression.origin());
    }

    private static void checkOrigin(String source, String programId, IrOrigin origin, List<Diagnostic> issues) {
        if (origin == null || !Objects.equals(source, origin.source()) || !Objects.equals(programId, origin.programId()) ||
                origin.synthetic() && (origin.astNodeId() != null || origin.span() != null) ||
                origin.span() != null && !Objects.equals(source, origin.span().source().normalize().toString()))
            issue(issues, "IR_INVALID_PROVENANCE", "Source, program or synthetic provenance is inconsistent", origin);
    }
    private static void issue(List<Diagnostic> issues, String code, String message, IrOrigin origin) {
        SourceSpan span = origin == null ? null : origin.span();
        issues.add(new Diagnostic(Diagnostic.Severity.ERROR, code, message, span));
    }
}
