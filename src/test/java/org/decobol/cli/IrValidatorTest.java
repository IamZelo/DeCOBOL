package org.decobol.cli;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.decobol.ir.*;
import org.decobol.parser.Diagnostic;
import org.junit.jupiter.api.Test;

class IrValidatorTest {
    private final IrValidator validator = new IrValidator();
    private final String source = "fixture.cbl";
    private final String programId = "program:fixture.cbl#0:FIXTURE";
    private IrOrigin origin(String node, String symbol) { return new IrOrigin(source, programId, node, symbol, null, false); }
    private IrProgram program(List<String> declarationIds, List<IrOperation> operations) {
        return new IrProgram(programId, "FIXTURE", origin("node-program", null), declarationIds, operations);
    }
    private IrDeclaration declaration(String id, String symbolId, String owner, String parent, IrType type, int order) {
        return new IrDeclaration(id, owner, symbolId, symbolId, 1, order, parent, type,
                new IrInitialization.Absent(), null, null, null, origin("node-decl-" + order, symbolId), List.of());
    }
    private List<String> codes(List<Diagnostic> issues) { return issues.stream().map(Diagnostic::code).toList(); }

    @Test void rejectsForeignOwnerBadDecimalAndMissingSymbolReference() {
        var bad = declaration("decl:BAD", "BAD", "foreign", null, new IrType.Decimal(0, 2, false, null), 0);
        var read = new IrExpression.SymbolRead("expr:missing", origin("node-read", "MISSING"),
                new IrType.Alphanumeric(1, null), "MISSING");
        var display = new IrOperation.Display("op:display", origin("node-display", null), List.of(read),
                "STANDARD_ADVANCING");
        var issues = validator.validate(source, List.of(program(List.of("decl:BAD"), List.of(display))), List.of(bad));
        assertTrue(codes(issues).contains("IR_INVALID_PROGRAM_OWNER"));
        assertTrue(codes(issues).contains("IR_INVALID_DECIMAL"));
        assertTrue(codes(issues).contains("IR_INVALID_SYMBOL_REF"));
        assertTrue(codes(issues).contains("IR_INVALID_DECLARATION_LIST"));
    }

    @Test void rejectsUnsupportedParentLeakAndDuplicateIdentity() {
        var parent = declaration("decl:GROUP", "GROUP", programId, null,
                new IrType.Unsupported(List.of("OCCURS_UNSUPPORTED"), null), 0);
        var child = declaration("decl:CHILD", "CHILD", programId, "GROUP", new IrType.Alphanumeric(1, null), 1);
        var repeated = declaration("decl:CHILD", "OTHER", programId, null, new IrType.Alphanumeric(1, null), 2);
        var issues = validator.validate(source,
                List.of(program(List.of("decl:GROUP", "decl:CHILD", "decl:CHILD"), List.of())),
                List.of(parent, child, repeated));
        assertTrue(codes(issues).contains("IR_UNSUPPORTED_PARENT_NOT_PROPAGATED"));
        assertTrue(codes(issues).contains("IR_DUPLICATE_ID"));
    }

    @Test void rejectsMissingOriginAndEmptyDisplay() {
        var display = new IrOperation.Display("op:empty", new IrOrigin("wrong.cbl", programId, null, null, null, false),
                List.of(), "STANDARD_ADVANCING");
        var issues = validator.validate(source, List.of(program(List.of(), List.of(display))), List.of());
        assertTrue(codes(issues).contains("IR_EMPTY_DISPLAY"));
        assertTrue(codes(issues).contains("IR_INVALID_PROVENANCE"));
    }
}
