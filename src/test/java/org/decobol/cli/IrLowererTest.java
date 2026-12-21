package org.decobol.cli;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.decobol.ir.*;
import org.decobol.parser.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IrLowererTest {
    @TempDir Path temp;
    private final ProLeapParserAdapter parser = new ProLeapParserAdapter();
    private final IrLowerer lowerer = new IrLowerer();
    private IrResult lower(String fixture) throws Exception {
        Path path = Path.of(getClass().getResource("/" + fixture).toURI());
        var request = new ParseRequest(path, SourceFormat.FIXED);
        return lowerer.lower(request, parser.parseAst(request));
    }
    private IrResult lowerFile(Path path) {
        var request = new ParseRequest(path, SourceFormat.FIXED);
        return lowerer.lower(request, parser.parseAst(request));
    }

    @Test void supportedProgramHasTypedDeclarationsExpressionsAndOperations() throws Exception {
        var result = lower("ir-supported.cbl");
        assertEquals(IrResult.StructuralStatus.VALID, result.structuralStatus(), result.diagnostics().toString());
        assertEquals(IrResult.SupportStatus.SUPPORTED_SUBSET, result.supportStatus(), result.diagnostics().toString());
        assertEquals(IrLowerer.FIXED_REFERENCE_PROFILE, result.referenceProfile());
        assertEquals(1, result.programs().size());
        var program = result.programs().getFirst();
        assertEquals("IRSIMPLE", program.name());
        assertEquals(3, program.declarationIds().size());
        assertEquals(2, program.operations().size());
        var group = result.declarations().getFirst();
        assertInstanceOf(IrType.Group.class, group.type());
        assertEquals(List.of(result.declarations().get(1).symbolId(), result.declarations().get(2).symbolId()),
                ((IrType.Group) group.type()).memberIdentities());
        var text = result.declarations().get(1);
        assertEquals(5, ((IrType.Alphanumeric) text.type()).width());
        var initializer = (IrExpression.TextLiteral) ((IrInitialization.ExplicitLiteral) text.initialization()).literal();
        assertEquals("ABC", initializer.value()); // Runtime padding is deliberately absent.
        assertEquals(3, initializer.type().width());
        var number = result.declarations().get(2);
        var decimal = (IrType.Decimal) number.type();
        assertEquals(5, decimal.precision()); assertEquals(2, decimal.scale()); assertTrue(decimal.signed());
        assertEquals(new BigDecimal("-12.34"), ((IrExpression.NumericLiteral)
                ((IrInitialization.ExplicitLiteral) number.initialization()).literal()).value());
        var display = (IrOperation.Display) program.operations().getFirst();
        assertEquals("STANDARD_ADVANCING", display.outputMode());
        assertEquals(List.of(IrExpression.TextLiteral.class, IrExpression.SymbolRead.class, IrExpression.NumericLiteral.class),
                display.operands().stream().map(Object::getClass).toList());
        assertEquals("WS-TEXT", result.referencedDeclarations(display).getFirst().name());
        var literal = (IrExpression.NumericLiteral) display.operands().get(2);
        assertEquals(new BigDecimal("0012.30"), literal.value());
        assertEquals(2, literal.type().scale());
        assertInstanceOf(IrOperation.StopRun.class, program.operations().get(1));
        assertFalse(display.origin().span().verifiedOriginal());
        assertNotNull(display.origin().astNodeId());
        assertEquals(result, lower("ir-supported.cbl"));
        assertEquals(IrReport.write(result), IrReport.write(lower("ir-supported.cbl")));
    }

    @Test void implicitValueChecksEveryDisplayAndPreservesAbsentState() throws Exception {
        var result = lower("ir-implicit-later.cbl");
        assertEquals(IrResult.StructuralStatus.VALID, result.structuralStatus());
        assertInstanceOf(IrInitialization.Absent.class, result.declarations().getFirst().initialization());
        assertEquals(2, result.programs().getFirst().operations().stream().filter(o -> o instanceof IrOperation.Display).count());
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals("IMPLICIT_INITIAL_VALUE_UNVERIFIED") && d.span() != null));
        assertEquals(IrResult.SupportStatus.INCOMPLETE, result.supportStatus());
    }

    @Test void unsupportedVariantsAndNestedFlowStayOpaque() throws Exception {
        for (String fixture : List.of("ir-unsupported-display.cbl", "ir-no-advancing.cbl", "ir-stop-variant.cbl")) {
            var result = lower(fixture);
            assertEquals(IrResult.StructuralStatus.VALID, result.structuralStatus());
            assertInstanceOf(IrOperation.Unsupported.class, result.programs().getFirst().operations().getFirst());
            assertEquals(IrResult.SupportStatus.INCOMPLETE, result.supportStatus());
        }
        var flow = lower("ast-flow.cbl");
        var operations = flow.programs().getFirst().operations();
        assertEquals(1, operations.stream().filter(o -> o instanceof IrOperation.Display).count());
        assertTrue(operations.stream().anyMatch(o -> o instanceof IrOperation.Unsupported u && u.statementKind().equals("IF")));
        assertTrue(operations.stream().noneMatch(o -> o instanceof IrOperation.Display d && d.operands().stream()
                .anyMatch(e -> e instanceof IrExpression.TextLiteral t && t.value().equals("YES"))));
    }

    @Test void unsupportedInitializerAndParentConstraintRemainExplicit() throws Exception {
        var value = lower("ir-unsupported-initializer.cbl");
        assertInstanceOf(IrInitialization.Unsupported.class, value.declarations().getFirst().initialization());
        Path source = temp.resolve("occurs.cbl");
        Files.writeString(source, "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. IROCCURS.\n" +
                "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n" +
                "       01 TABLE-G OCCURS 2 TIMES.\n          05 CHILD-A PIC X.\n" +
                "       PROCEDURE DIVISION.\n           STOP RUN.\n");
        var result = lowerFile(source);
        assertEquals(2, result.declarations().size(), result.diagnostics().toString());
        var child = (IrType.Unsupported) result.declarations().get(1).type();
        assertEquals(result.declarations().getFirst().symbolId(), child.inheritedFrom());
        assertTrue(child.reasons().contains("UNSUPPORTED_ANCESTOR"));
    }

    @Test void ambiguousAndMissingDisplayReferencesAreRetained() throws Exception {
        Path source = temp.resolve("bad-refs.cbl");
        Files.writeString(source, "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. IRREFS.\n" +
                "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n" +
                "       01 GROUP-A.\n          05 ITEM PIC X VALUE 'A'.\n" +
                "       01 GROUP-B.\n          05 ITEM PIC X VALUE 'B'.\n" +
                "       PROCEDURE DIVISION.\n           DISPLAY ITEM UNKNOWN-FIELD.\n           STOP RUN.\n");
        var result = lowerFile(source);
        var operation = (IrOperation.Unsupported) result.programs().getFirst().operations().getFirst();
        assertEquals("DISPLAY", operation.statementKind());
        assertEquals(2, operation.availableOperands().size());
        assertTrue(operation.availableOperands().stream().allMatch(e -> e instanceof IrExpression.Unresolved));
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals("AMBIGUOUS_IDENTIFIER")));
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals("UNRESOLVED_IDENTIFIER")));
    }

    @Test void invalidSourceDoesNotCreateAProgram() throws Exception {
        Path source = temp.resolve("broken.cbl");
        Files.writeString(source, "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. BROKEN.\n       PROCEDURE DIVISION.\n           DISPLAY .\n");
        var result = lowerFile(source);
        assertTrue(result.programs().isEmpty());
        assertEquals(IrResult.StructuralStatus.INVALID, result.structuralStatus());
        assertEquals(IrResult.SupportStatus.INCOMPLETE, result.supportStatus());
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals("SYNTAX_ERROR")));
    }

    @Test void nestedProgramsAndDuplicateNamesHaveDistinctOwners() throws Exception {
        var result = lower("ir-nested.cbl");
        assertEquals(2, result.programs().size(), result.diagnostics().toString());
        assertEquals(List.of("OUTERIR", "INNERIR"), result.programs().stream().map(IrProgram::name).toList());
        assertNotEquals(result.programs().get(0).id(), result.programs().get(1).id());
        assertEquals(List.of("OUTERIR/ITEM#0", "INNERIR/ITEM#1"),
                result.declarations().stream().map(IrDeclaration::symbolId).toList());
        for (var program : result.programs()) {
            var display = (IrOperation.Display) program.operations().getFirst();
            var read = (IrExpression.SymbolRead) display.operands().getFirst();
            assertEquals(program.id(), read.origin().programId());
            assertEquals(program.declarationIds().getFirst(), result.referencedDeclarations(display).getFirst().id());
        }
    }

    @Test void packedAndEditedPicturesDoNotBecomeSupportedTypes() throws Exception {
        var packed = lower("working-storage.cbl").declarations().stream()
                .filter(d -> d.name().equals("PACKED-N")).findFirst().orElseThrow();
        assertInstanceOf(IrType.Unsupported.class, packed.type());
        assertTrue(((IrType.Unsupported) packed.type()).reasons().contains("USAGE_UNSUPPORTED"));
        var edited = lower("complex-storage.cbl").declarations().stream()
                .filter(d -> d.name().equals("EDITED-N")).findFirst().orElseThrow();
        assertInstanceOf(IrType.Unsupported.class, edited.type());
        assertTrue(((IrType.Unsupported) edited.type()).reasons().contains("PICTURE_UNSUPPORTED"));
    }

    @Test void programIdsRemainUniqueAcrossFilesWithSameProgramName() throws Exception {
        String body = "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. SHAREDID.\n" +
                "       PROCEDURE DIVISION.\n           STOP RUN.\n";
        Path first = temp.resolve("a.cbl"); Path second = temp.resolve("b.cbl");
        Files.writeString(first, body); Files.writeString(second, body);
        var left = lowerFile(first); var right = lowerFile(second);
        assertEquals("SHAREDID", left.programs().getFirst().name());
        assertEquals("SHAREDID", right.programs().getFirst().name());
        assertNotEquals(left.programs().getFirst().id(), right.programs().getFirst().id());
    }
    @Test void duplicateProgramIdsKeepDeclarationOwnership() throws Exception {
        String source = Files.readString(Path.of(getClass().getResource("/ir-nested.cbl").toURI()))
                .replace("INNERIR", "OUTERIR");
        Path file = temp.resolve("duplicate.cbl"); Files.writeString(file, source);
        var result = lowerFile(file);
        assertEquals(2, result.programs().size(), result.diagnostics().toString());
        assertNotEquals(result.programs().get(0).id(), result.programs().get(1).id());
        assertEquals(2, result.declarations().stream().map(IrDeclaration::symbolId).distinct().count());
        for (var program : result.programs()) {
            var display = (IrOperation.Display) program.operations().getFirst();
            assertEquals(program.id(), result.referencedDeclarations(display).getFirst().programId());
        }
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals("DUPLICATE_PROGRAM_ID")));
    }

    @Test void figurativeDisplayOperandStaysUnsupported() throws Exception {
        var result = lower("ir-unsupported-expression.cbl");
        var operation = (IrOperation.Unsupported) result.programs().getFirst().operations().getFirst();
        assertEquals("DISPLAY", operation.statementKind());
        assertTrue(operation.availableOperands().stream().anyMatch(e -> e instanceof IrExpression.Unsupported));
        assertEquals(IrResult.SupportStatus.INCOMPLETE, result.supportStatus());
    }
}
