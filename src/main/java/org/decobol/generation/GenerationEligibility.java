package org.decobol.generation;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import org.decobol.ir.*;
import org.decobol.parser.Diagnostic;
import org.decobol.parser.SourceFormat;
import org.decobol.parser.SourceSpan;
import org.decobol.verification.VerificationRequest;
import org.decobol.runtime.CobolStorageRuntime;
import org.decobol.runtime.CobolDisplayRuntime;

/** A stricter executable gate than IR structural and subset status. */
public final class GenerationEligibility {
    public List<Diagnostic> check(IrResult ir) {
        var issues = new ArrayList<Diagnostic>();
        issues.addAll(new IrValidator().validate(ir.source(), ir.programs(), ir.declarations()));
        if (ir.structuralStatus() != IrResult.StructuralStatus.VALID || ir.supportStatus() != IrResult.SupportStatus.SUPPORTED_SUBSET)
            issue(issues, "GEN_IR_INCOMPLETE", "IR is invalid or semantically incomplete", null);
        if (ir.format() != SourceFormat.FIXED || !VerificationRequest.PROFILE.equals(ir.referenceProfile()))
            issue(issues, "GEN_PROFILE_UNSUPPORTED", "Only GnuCOBOL 3.2 default fixed is supported", null);
        if (ir.programs().size() != 1) issue(issues, "GEN_PROGRAM_OWNERSHIP", "Exactly one executable program is required", null);
        issues.addAll(ir.diagnostics());
        var declarations = new HashMap<String, IrDeclaration>();
        for (var declaration : ir.declarations()) {
            declarations.put(declaration.symbolId(), declaration);
            if (ir.programs().size() == 1 && !ir.programs().getFirst().id().equals(declaration.programId()))
                issue(issues, "GEN_PROGRAM_OWNERSHIP", "Foreign declaration", span(declaration.origin()));
            if (declaration.type() instanceof IrType.Group) {
                if (!(declaration.initialization() instanceof IrInitialization.Absent))
                    issue(issues, "GEN_GROUP_VALUE_UNSUPPORTED", "Group VALUE or layout is unsupported", span(declaration.origin()));
                if (ir.declarations().stream().anyMatch(d -> declaration.symbolId().equals(d.parentSymbolId()) && d.type() instanceof IrType.Group))
                    issue(issues, "GEN_NESTED_GROUP_UNSUPPORTED", "Nested group layout is unsupported", span(declaration.origin()));
                continue;
            }
            if (declaration.type() instanceof IrType.Unsupported) {
                issue(issues, "GEN_STORAGE_UNSUPPORTED", "Storage type is unsupported", span(declaration.origin())); continue;
            }
            if (!(declaration.initialization() instanceof IrInitialization.ExplicitLiteral init)) {
                issue(issues, "GEN_INITIALIZER_UNSUPPORTED", "Explicit supported VALUE is required", span(declaration.origin())); continue;
            }
            if (declaration.type() instanceof IrType.Alphanumeric alpha) {
                if (!displayUsage(alpha.usage()) || !(init.literal() instanceof IrExpression.TextLiteral text)
                        || !ascii(text.value()) || !validAlpha(text.value(), alpha.width()))
                    issue(issues, "GEN_ALPHANUMERIC_CONVERSION_UNSUPPORTED", "Text value, width, encoding or usage is unsupported", span(declaration.origin()));
            } else if (declaration.type() instanceof IrType.Decimal decimal) {
                if (!displayUsage(decimal.usage()) || !(init.literal() instanceof IrExpression.NumericLiteral number)
                        || !fits(number.value(), decimal) || negativeZero(init.literal()))
                    issue(issues, "GEN_DECIMAL_CONVERSION_UNSUPPORTED", "Decimal VALUE requires unimplemented conversion or usage", span(declaration.origin()));
            }
        }
        for (var program : ir.programs()) for (var operation : program.operations()) {
            if (operation instanceof IrOperation.Unsupported)
                issue(issues, "GEN_OPERATION_UNSUPPORTED", "Unsupported operation cannot be omitted", span(operation.origin()));
            else if (operation instanceof IrOperation.Display display) {
                if (!"STANDARD_ADVANCING".equals(display.outputMode()))
                    issue(issues, "GEN_DISPLAY_UNSUPPORTED", "Only ordinary advancing DISPLAY is supported", span(operation.origin()));
                long outputBytes = 1;
                for (var operand : display.operands()) {
                    if (operand instanceof IrExpression.SymbolRead read) {
                        var declaration = declarations.get(read.symbolId());
                        if (declaration == null || !declaration.programId().equals(program.id()))
                            issue(issues, "GEN_SYMBOL_UNRESOLVED", "DISPLAY read is unresolved or foreign", span(operand.origin()));
                        else {
                            if (!(declaration.initialization() instanceof IrInitialization.ExplicitLiteral))
                                issue(issues, "GEN_INITIALIZER_UNSUPPORTED", "DISPLAY read lacks explicit VALUE", span(operand.origin()));
                            if (declaration.type() instanceof IrType.Alphanumeric alpha) outputBytes += alpha.width();
                            else if (declaration.type() instanceof IrType.Decimal decimal)
                                outputBytes += decimal.precision() + (decimal.scale() > 0 ? 1 : 0) + (decimal.signed() ? 1 : 0);
                        }
                    } else if (operand instanceof IrExpression.TextLiteral text) {
                        if (!ascii(text.value())) issue(issues, "GEN_LITERAL_UNSUPPORTED", "Only printable ASCII text literals are supported", span(operand.origin()));
                        if (text.value() != null) outputBytes += text.value().length();
                    } else if (operand instanceof IrExpression.NumericLiteral number) {
                        if (!numericLexeme(number.lexeme(), number.value()))
                            issue(issues, "GEN_LITERAL_UNSUPPORTED", "Numeric literal lexeme is unsupported", span(operand.origin()));
                        if (number.lexeme() != null) outputBytes += number.lexeme().length();
                    } else issue(issues, "GEN_OPERAND_UNSUPPORTED", "DISPLAY operand is unsupported", span(operand.origin()));
                }
                if (outputBytes > CobolDisplayRuntime.MAX_DISPLAY_BYTES)
                    issue(issues, "GEN_DISPLAY_LIMIT", "DISPLAY output exceeds supported capture limit", span(operation.origin()));
            } else if (!(operation instanceof IrOperation.StopRun))
                issue(issues, "GEN_OPERATION_UNSUPPORTED", "Operation has no deterministic lowering", span(operation.origin()));
        }
        return List.copyOf(issues);
    }
    private static boolean displayUsage(String usage) {
        return usage == null || usage.strip().toUpperCase(Locale.ROOT).matches("(USAGE( IS)? )?DISPLAY");
    }
    private static boolean ascii(String value) { return value != null && value.length() <= CobolStorageRuntime.MAX_ALPHANUMERIC_WIDTH
            && value.codePoints().allMatch(c -> c >= 32 && c <= 126); }
    private static boolean validAlpha(String value, int width) {
        try { CobolStorageRuntime.initializeAlphanumeric(value, new CobolStorageRuntime.AlphanumericType(width)); return true; }
        catch (IllegalArgumentException ex) { return false; }
    }
    private static boolean numericLexeme(String lexeme, BigDecimal value) {
        if (lexeme == null || lexeme.length() > 1024 || value == null || !lexeme.matches("[+-]?[0-9]+(\\.[0-9]+)?")) return false;
        try { return new BigDecimal(lexeme).compareTo(value) == 0; }
        catch (NumberFormatException ex) { return false; }
    }
    private static boolean fits(BigDecimal value, IrType.Decimal type) {
        if (value == null) return false;
        try { CobolStorageRuntime.initializeDecimal(value,
                new CobolStorageRuntime.DecimalType(type.precision(), type.scale(), type.signed())); return true; }
        catch (IllegalArgumentException | ArithmeticException ex) { return false; }
    }
    private static boolean negativeZero(IrExpression expression) {
        return expression instanceof IrExpression.NumericLiteral number && number.value().signum() == 0
                && number.lexeme() != null && number.lexeme().startsWith("-");
    }
    private static SourceSpan span(IrOrigin origin) { return origin == null ? null : origin.span(); }
    private static void issue(List<Diagnostic> issues, String code, String message, SourceSpan span) {
        issues.add(new Diagnostic(Diagnostic.Severity.ERROR, code, message, span));
    }
}
