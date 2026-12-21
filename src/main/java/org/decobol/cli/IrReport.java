package org.decobol.cli;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.decobol.ir.*;

/** Version 1 of the Decobol-owned typed IR report. */
public final class IrReport {
    private IrReport() {}

    public static String write(IrResult result) throws JsonProcessingException {
        ObjectNode root = AnalysisReport.JSON.createObjectNode();
        root.put("schemaVersion", 1); root.put("reportKind", "IR");
        root.put("source", result.source()); root.put("sourceFormat", result.format().name());
        root.put("referenceProfile", result.referenceProfile());
        root.put("structuralStatus", result.structuralStatus().name());
        root.put("semanticSupport", result.supportStatus().name());
        root.put("behavioralVerification", "NOT_RUN");
        root.put("coverage", "Simple PIC X/9 declarations, literal initializers, ordinary DISPLAY and plain STOP RUN only. No Java generation, runtime storage semantics, full data flow or behavioral verification.");
        var declarations = root.putArray("declarations");
        for (var d : result.declarations()) {
            var item = declarations.addObject(); item.put("id", d.id()); item.put("programId", d.programId());
            item.put("symbolId", d.symbolId()); item.put("name", d.name()); item.put("level", d.level());
            item.put("order", d.order()); item.put("parentSymbolId", d.parentSymbolId());
            type(item.putObject("type"), d.type());
            var init = item.putObject("initialization");
            if (d.initialization() instanceof IrInitialization.ExplicitLiteral explicit) {
                init.put("kind", "EXPLICIT_LITERAL"); expression(init.putObject("literal"), explicit.literal());
            } else if (d.initialization() instanceof IrInitialization.Absent) init.put("kind", "ABSENT");
            else if (d.initialization() instanceof IrInitialization.Unsupported unsupported) {
                init.put("kind", "UNSUPPORTED"); init.put("reason", unsupported.reason());
            } else if (d.initialization() instanceof IrInitialization.Unresolved unresolved) {
                init.put("kind", "UNRESOLVED"); init.put("reason", unresolved.reason());
            }
            item.put("rawPicture", d.rawPicture()); item.put("rawValue", d.rawValue()); item.put("usage", d.usage());
            origin(item.putObject("origin"), d.origin());
            var codes = item.putArray("diagnosticCodes"); d.diagnosticCodes().forEach(codes::add);
        }
        var programs = root.putArray("programs");
        for (var p : result.programs()) {
            var item = programs.addObject(); item.put("id", p.id()); item.put("name", p.name());
            origin(item.putObject("origin"), p.origin());
            var references = item.putArray("declarationIds"); p.declarationIds().forEach(references::add);
            var operations = item.putArray("operations");
            for (var operation : p.operations()) {
                var op = operations.addObject(); op.put("id", operation.id()); origin(op.putObject("origin"), operation.origin());
                if (operation instanceof IrOperation.Display display) {
                    op.put("kind", "DISPLAY"); op.put("outputMode", display.outputMode());
                    var operands = op.putArray("operands");
                    display.operands().forEach(e -> expression(operands.addObject(), e));
                } else if (operation instanceof IrOperation.StopRun) op.put("kind", "STOP_RUN");
                else if (operation instanceof IrOperation.Unsupported unsupported) {
                    op.put("kind", "UNSUPPORTED"); op.put("statementKind", unsupported.statementKind());
                    op.put("reason", unsupported.reason());
                    var codes = op.putArray("diagnosticCodes"); unsupported.diagnosticCodes().forEach(codes::add);
                    var available = op.putArray("availableOperands");
                    unsupported.availableOperands().forEach(e -> expression(available.addObject(), e));
                }
            }
        }
        var diagnostics = root.putArray("diagnostics");
        for (var d : result.diagnostics()) {
            var item = diagnostics.addObject(); item.put("severity", d.severity().name());
            item.put("code", d.code()); item.put("message", d.message()); AnalysisReport.putSpan(item, d.span());
        }
        return AnalysisReport.JSON.writeValueAsString(root);
    }

    private static void type(ObjectNode target, IrType type) {
        if (type instanceof IrType.Alphanumeric alpha) {
            target.put("kind", "FIXED_ALPHANUMERIC"); target.put("width", alpha.width()); target.put("usage", alpha.usage());
            target.put("byteWidth", (String) null);
        } else if (type instanceof IrType.Decimal decimal) {
            target.put("kind", "FIXED_DECIMAL"); target.put("precision", decimal.precision());
            target.put("scale", decimal.scale()); target.put("signed", decimal.signed());
            target.put("usage", decimal.usage()); target.put("byteWidth", (String) null);
        } else if (type instanceof IrType.Group group) {
            target.put("kind", "GROUP"); target.put("groupIdentity", group.groupIdentity());
            var members = target.putArray("memberIdentities"); group.memberIdentities().forEach(members::add);
            target.put("layoutVerified", false);
        } else if (type instanceof IrType.Unsupported unsupported) {
            target.put("kind", "UNSUPPORTED"); target.put("inheritedFrom", unsupported.inheritedFrom());
            var reasons = target.putArray("reasons"); unsupported.reasons().forEach(reasons::add);
        }
    }
    private static void expression(ObjectNode target, IrExpression expression) {
        target.put("id", expression.id()); origin(target.putObject("origin"), expression.origin());
        type(target.putObject("type"), expression.type());
        if (expression instanceof IrExpression.NumericLiteral number) {
            target.put("kind", "NUMERIC_LITERAL"); target.put("value", number.value().toPlainString());
            target.put("lexeme", number.lexeme());
        } else if (expression instanceof IrExpression.TextLiteral text) {
            target.put("kind", "ALPHANUMERIC_LITERAL"); target.put("value", text.value()); target.put("lexeme", text.lexeme());
        } else if (expression instanceof IrExpression.SymbolRead read) {
            target.put("kind", "SYMBOL_READ"); target.put("symbolId", read.symbolId());
        } else if (expression instanceof IrExpression.Unresolved unresolved) {
            target.put("kind", "UNRESOLVED_REFERENCE"); target.put("expression", unresolved.expression());
            target.put("reason", unresolved.reason());
        } else if (expression instanceof IrExpression.Unsupported unsupported) {
            target.put("kind", "UNSUPPORTED_EXPRESSION"); target.put("expression", unsupported.expression());
            target.put("reason", unsupported.reason());
        }
    }
    private static void origin(ObjectNode target, IrOrigin origin) {
        target.put("source", origin.source()); target.put("programId", origin.programId());
        target.put("astNodeId", origin.astNodeId()); target.put("symbolId", origin.symbolId());
        target.put("synthetic", origin.synthetic()); AnalysisReport.putSpan(target, origin.span());
    }
}
