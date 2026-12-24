package org.decobol.generation;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.decobol.ir.*;
import org.decobol.parser.*;
import org.decobol.runtime.CobolDisplayRuntime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GenerationUnitTest {
    @TempDir Path temp;
    private Path fixture(String name) throws Exception { return Path.of(getClass().getResource("/" + name).toURI()); }
    private IrResult ir(String name) throws Exception {
        var source = fixture(name); var request = new ParseRequest(source, SourceFormat.FIXED);
        return new IrLowerer().lower(request, new ProLeapParserAdapter().parseAst(request));
    }
    private GenerationResult generate(String name) throws Exception {
        var result = ir(name); return new GenerationEngine().generate(result, Files.readAllBytes(fixture(name)));
    }
    @Test void runtimeFormatsOnlyVerifiedStorageCases() throws Exception {
        assertEquals("ABC  ", CobolDisplayRuntime.alphanumeric("ABC", 5));
        assertEquals(" X Y ", CobolDisplayRuntime.alphanumeric(" X Y ", 5));
        assertEquals("+012.30", CobolDisplayRuntime.decimalDisplay(new BigDecimal("12.30"), 5, 2, true));
        assertEquals("-012.30", CobolDisplayRuntime.decimalDisplay(new BigDecimal("-12.30"), 5, 2, true));
        assertEquals("012.30", CobolDisplayRuntime.decimalDisplay(new BigDecimal("12.30"), 5, 2, false));
        assertEquals("000.00", CobolDisplayRuntime.decimalDisplay(BigDecimal.ZERO, 5, 2, false));
        assertEquals("000", CobolDisplayRuntime.decimalDisplay(BigDecimal.ZERO, 3, 0, false));
        assertEquals("0012.30", CobolDisplayRuntime.numericLiteral("0012.30"));
        var output = new java.io.ByteArrayOutputStream();
        CobolDisplayRuntime.display(output, "A", " B");
        assertArrayEquals(new byte[]{'A', ' ', 'B', '\n'}, output.toByteArray());
        assertThrows(IllegalArgumentException.class, () -> CobolDisplayRuntime.alphanumeric("LONG", 3));
        assertThrows(IllegalArgumentException.class, () -> CobolDisplayRuntime.decimal("123", 2, 0, false));
        assertThrows(IllegalArgumentException.class, () -> CobolDisplayRuntime.decimal("1.234", 3, 2, false));
        assertThrows(IllegalArgumentException.class, () -> CobolDisplayRuntime.numericLiteral("1e3"));
        assertThrows(IllegalArgumentException.class, () -> CobolDisplayRuntime.textLiteral("\u00e9"));
        assertThrows(IllegalArgumentException.class, () -> CobolDisplayRuntime.textLiteral("A\tB"));
    }
    @Test void namesAreDeterministicScopedAndCollisionSafe() {
        var names = new JavaNames();
        assertEquals("Cobol_HelloWorld", JavaNames.className("HELLO-WORLD"));
        assertEquals("aB", names.allocate(declaration("P/A-B#1", "A-B")));
        assertEquals("aB_2", names.allocate(declaration("P/A_B#2", "A_B")));
        assertEquals("class_", names.allocate(declaration("P/CLASS#3", "CLASS")));
        assertEquals("item", names.allocate(declaration("P/G1/ITEM#4", "ITEM")));
        assertEquals("item_2", names.allocate(declaration("P/G2/ITEM#5", "item")));
        assertEquals("aB", names.get("P/A-B#1"));
    }
    private static IrDeclaration declaration(String symbol, String name) {
        return new IrDeclaration("decl:" + symbol, "P", symbol, name, 1, 0, null,
                new IrType.Alphanumeric(1, null), new IrInitialization.Absent(), "PIC X", null, null,
                new IrOrigin("fixture", "P", "node", symbol, null, false), List.of());
    }
    @Test void generatedSourceAndMappingsAreDeterministic() throws Exception {
        var first = generate("ir-supported.cbl"); var second = generate("ir-supported.cbl");
        assertEquals(GenerationResult.Status.GENERATED, first.status());
        assertEquals(first.artifacts(), second.artifacts()); assertEquals(first.symbols(), second.symbols());
        assertEquals(List.of("GENERATED_MAIN", "RUNTIME_SOURCE", "RUNTIME_SOURCE"),
                first.artifacts().stream().map(GenerationResult.Artifact::kind).toList());
        assertTrue(first.artifacts().stream().anyMatch(a -> a.relativePath().endsWith("CobolStorageRuntime.java")));
        assertEquals(first.sourceMappings(), second.sourceMappings());
        assertEquals(first.irFingerprint(), second.irFingerprint());
        assertEquals(first.cobolSha256(), second.cobolSha256());
        assertEquals("Cobol_Irsimple", first.mainClass());
        assertEquals("wsText", first.symbols().get(1).javaIdentifier());
        assertTrue(first.sourceMappings().stream().anyMatch(m -> m.irId().startsWith("op:") &&
                m.astNodeId() != null && m.startLine() > 0 && !m.cobolSpan().verifiedOriginal()));
        assertTrue(first.artifacts().getFirst().content().contains("numericLiteral(\"0012.30\")"));
    }
    @Test void unsupportedFixturesProduceNoExecutableArtifacts() throws Exception {
        var flow = ir("ast-flow.cbl");
        var unsupportedKinds = flow.programs().getFirst().operations().stream()
                .filter(operation -> operation instanceof IrOperation.Unsupported)
                .map(operation -> ((IrOperation.Unsupported) operation).statementKind()).toList();
        assertTrue(unsupportedKinds.containsAll(List.of("MOVE", "ADD", "COMPUTE", "IF")));
        assertTrue(ir("unsupported-procedure.cbl").programs().getFirst().operations().stream()
                .anyMatch(operation -> operation instanceof IrOperation.Unsupported unsupported &&
                        unsupported.statementKind().equals("CALL")));
        for (String fixture : List.of("ast-flow.cbl", "unsupported-procedure.cbl", "ir-no-advancing.cbl",
                "ir-stop-variant.cbl", "ir-unsupported-display.cbl", "ir-unsupported-expression.cbl",
                "ir-implicit-later.cbl", "working-storage.cbl", "ir-nested.cbl", "ast-unresolved.cbl",
                "generation/Overlength.cbl", "generation/Overflow.cbl")) {
            var result = generate(fixture);
            assertEquals(GenerationResult.Status.UNSUPPORTED, result.status(), fixture);
            assertTrue(result.artifacts().isEmpty(), fixture);
            assertFalse(result.diagnostics().isEmpty(), fixture);
        }
        assertTrue(generate("ir-nested.cbl").diagnostics().stream()
                .anyMatch(d -> d.code().equals("GEN_PROGRAM_OWNERSHIP")));
    }
    @Test void invalidStructureProfileAndParentAreRejected() throws Exception {
        var base = ir("ir-supported.cbl");
        var invalid = new IrResult(base.source(), base.format(), base.referenceProfile(), base.programs(), base.declarations(),
                IrResult.StructuralStatus.INVALID, base.supportStatus(), base.diagnostics());
        assertEquals(GenerationResult.Status.UNSUPPORTED, new GenerationEngine().generate(invalid, new byte[0]).status());
        var profile = new IrResult(base.source(), base.format(), "OTHER", base.programs(), base.declarations(),
                base.structuralStatus(), base.supportStatus(), base.diagnostics());
        assertTrue(new GenerationEligibility().check(profile).stream().anyMatch(d -> d.code().equals("GEN_PROFILE_UNSUPPORTED")));
        var broken = new ArrayList<>(base.declarations());
        var d = broken.get(1);
        broken.set(1, new IrDeclaration(d.id(), d.programId(), d.symbolId(), d.name(), d.level(), d.order(),
                "missing-parent", d.type(), d.initialization(), d.rawPicture(), d.rawValue(), d.usage(), d.origin(), d.diagnosticCodes()));
        var badParent = new IrResult(base.source(), base.format(), base.referenceProfile(), base.programs(), broken,
                base.structuralStatus(), base.supportStatus(), base.diagnostics());
        assertTrue(new GenerationEligibility().check(badParent).stream().anyMatch(diagnostic -> diagnostic.code().equals("IR_INVALID_PARENT")));
        var nonfixed = new IrResult(base.source(), SourceFormat.VARIABLE, base.referenceProfile(), base.programs(), base.declarations(),
                base.structuralStatus(), base.supportStatus(), base.diagnostics());
        assertEquals(GenerationResult.Status.UNSUPPORTED, new GenerationEngine().generate(nonfixed, new byte[0]).status());
    }
    @Test void oversizedTypesBecomeEligibilityDiagnosticsAndFingerprintTracksIrChanges() throws Exception {
        var base = ir("ir-supported.cbl");
        var altered = new ArrayList<>(base.declarations());
        var text = altered.get(1);
        altered.set(1, new IrDeclaration(text.id(), text.programId(), text.symbolId(), text.name(), text.level(),
                text.order(), text.parentSymbolId(), new IrType.Alphanumeric(65_536, null), text.initialization(),
                text.rawPicture(), text.rawValue(), text.usage(), text.origin(), text.diagnosticCodes()));
        var oversized = new IrResult(base.source(), base.format(), base.referenceProfile(), base.programs(), altered,
                base.structuralStatus(), base.supportStatus(), base.diagnostics());
        assertTrue(new GenerationEligibility().check(oversized).stream()
                .anyMatch(d -> d.code().equals("GEN_ALPHANUMERIC_CONVERSION_UNSUPPORTED")));
        assertNotEquals(IrFingerprint.hash(base), IrFingerprint.hash(oversized));
        var number = altered.get(2);
        altered.set(2, new IrDeclaration(number.id(), number.programId(), number.symbolId(), number.name(), number.level(),
                number.order(), number.parentSymbolId(), new IrType.Decimal(39, 2, true, null), number.initialization(),
                number.rawPicture(), number.rawValue(), number.usage(), number.origin(), number.diagnosticCodes()));
        var oversizedDecimal = new IrResult(base.source(), base.format(), base.referenceProfile(), base.programs(), altered,
                base.structuralStatus(), base.supportStatus(), base.diagnostics());
        assertTrue(new GenerationEligibility().check(oversizedDecimal).stream()
                .anyMatch(d -> d.code().equals("GEN_DECIMAL_CONVERSION_UNSUPPORTED")));
    }
    @Test void outputCollisionDoesNotOverwriteUnrelatedFile() throws Exception {
        Path output = temp.resolve("generated");
        var service = new GenerationService(new ProLeapParserAdapter());
        Path source = fixture("verification/Hello.cbl");
        assertEquals(GenerationResult.Status.GENERATED, service.generate(source, SourceFormat.FIXED, output, false).status());
        Path java = output.resolve("Cobol_Hello.java"); Files.writeString(java, "user content");
        var collision = service.generate(source, SourceFormat.FIXED, output, false);
        assertEquals(GenerationResult.Status.OUTPUT_COLLISION, collision.status());
        assertTrue(collision.artifacts().isEmpty());
        assertEquals("user content", Files.readString(java));
    }
    @Test void stopRunDoesNotEmitSubsequentOperations() throws Exception {
        var generated = generate("generation/StopAfter.cbl");
        assertEquals(GenerationResult.Status.GENERATED, generated.status(), generated.diagnostics().toString());
        assertTrue(generated.artifacts().getFirst().content().contains("return;"));
        assertFalse(generated.artifacts().getFirst().content().contains("AFTER"));
    }
    @Test void refusesSymlinkedOutputParent() throws Exception {
        Path outside = Files.createDirectory(temp.resolve("outside"));
        Path output = Files.createDirectory(temp.resolve("output"));
        Files.createSymbolicLink(output.resolve("org"), outside);
        var result = new GenerationService(new ProLeapParserAdapter()).generate(
                fixture("verification/Hello.cbl"), SourceFormat.FIXED, output, false);
        assertEquals(GenerationResult.Status.OUTPUT_COLLISION, result.status());
        assertTrue(result.artifacts().isEmpty());
        assertFalse(Files.exists(outside.resolve("decobol/runtime/CobolDisplayRuntime.java")));
    }
}
