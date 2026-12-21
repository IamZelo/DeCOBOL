package org.decobol.cli;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ArrayList;
import org.decobol.parser.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ParserContractTest {
    @TempDir Path temp;
    private final ProLeapParserAdapter parser = new ProLeapParserAdapter();

    @Test void rawClausesPreservePreprocessedWhitespaceAndProgramIdOwnsSymbols() throws Exception {
        var source = temp.resolve("filename-is-not-program-id.cbl");
        Files.writeString(source, "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. ACTUALID.\n" +
                "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n" +
                "       01 FIELD-A PIC  X(3) VALUE   'A B'.\n" +
                "       01 FIELD-B PIC 9 VALUE 0.\n" +
                "       01 FIELD-C PIC X.\n" +
                "       01 FIELD-D PIC 9 USAGE  DISPLAY.\n" +
                "       PROCEDURE DIVISION.\n           STOP RUN.\n");
        var result = parser.parse(new ParseRequest(source, SourceFormat.FIXED));
        assertEquals(ParseResult.Status.PARSED, result.status(), result.diagnostics().toString());
        assertEquals(List.of("ACTUALID"), result.compilationUnits());
        assertEquals("ACTUALID/FIELD-A#0", result.symbols().getFirst().identity());
        assertEquals("PIC  X(3)", result.symbols().getFirst().rawPicture());
        assertEquals("VALUE   'A B'", result.symbols().getFirst().rawValue());
        assertEquals(3, result.symbols().getFirst().picture().length());
        assertEquals("VALUE 0", result.symbols().get(1).rawValue());
        assertNull(result.symbols().get(2).rawValue());
        assertEquals("USAGE  DISPLAY", result.symbols().get(3).usage());
        assertEquals(result, parser.parse(new ParseRequest(source, SourceFormat.FIXED)));
    }

    @Test void nestedProgramUnitsKeepSeparateSymbolRoots() throws Exception {
        var source = temp.resolve("unrelated-filename.cbl");
        Files.writeString(source, "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. OUTER.\n" +
                "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n       01 FIELD-A PIC X.\n" +
                "       PROCEDURE DIVISION.\n           STOP RUN.\n" +
                "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. INNER.\n" +
                "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n       01 FIELD-B PIC X.\n" +
                "       PROCEDURE DIVISION.\n           STOP RUN.\n" +
                "       END PROGRAM INNER.\n       END PROGRAM OUTER.\n");
        var result = parser.parse(new ParseRequest(source, SourceFormat.FIXED));
        assertEquals(ParseResult.Status.PARSED, result.status(), result.diagnostics().toString());
        assertEquals(List.of("OUTER", "INNER"), result.compilationUnits());
        assertEquals(List.of("OUTER/FIELD-A#0", "INNER/FIELD-B#1"),
                result.symbols().stream().map(WorkingStorageSymbol::identity).toList());
    }

    @Test void firstDisplayOfAbsentValueIsExplicitlyUnverified() throws Exception {
        var source = Path.of(getClass().getResource("/implicit-initialization.cbl").toURI());
        var result = parser.parse(new ParseRequest(source, SourceFormat.FIXED));
        assertEquals(ParseResult.Status.INCOMPLETE, result.status());
        var diagnostics = result.diagnostics().stream().filter(d -> d.code().equals("IMPLICIT_INITIAL_VALUE_UNVERIFIED")).toList();
        assertEquals(2, diagnostics.size());
        assertTrue(diagnostics.stream().allMatch(d -> d.span() != null && !d.span().verifiedOriginal()));
        assertTrue(diagnostics.stream().noneMatch(d -> d.message().contains("EXPLICIT-FIELD")));
    }

    @Test void assignmentBeforeDisplayDoesNotClaimFirstRead() throws Exception {
        var source = temp.resolve("assigned.cbl");
        Files.writeString(source, "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. ASSIGNED.\n" +
                "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n       01 FIELD-A PIC X.\n" +
                "       PROCEDURE DIVISION.\n           MOVE 'Z' TO FIELD-A.\n           DISPLAY FIELD-A.\n           STOP RUN.\n");
        var result = parser.parse(new ParseRequest(source, SourceFormat.FIXED));
        assertTrue(result.diagnostics().stream().noneMatch(d -> d.code().equals("IMPLICIT_INITIAL_VALUE_UNVERIFIED")));
    }

    @Test void astReferencesStayWithinTheirProgram() throws Exception {
        var source = temp.resolve("nested.cbl");
        Files.writeString(source, "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. OUTER.\n" +
                "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n       01 FIELD-A PIC X VALUE 'A'.\n" +
                "       PROCEDURE DIVISION.\n           DISPLAY FIELD-A.\n" +
                "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. INNER.\n" +
                "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n       01 FIELD-A PIC X VALUE 'B'.\n" +
                "       PROCEDURE DIVISION.\n           DISPLAY FIELD-A.\n" +
                "       END PROGRAM INNER.\n       END PROGRAM OUTER.\n");
        var result = parser.parseAst(new ParseRequest(source, SourceFormat.FIXED));
        assertEquals(ParseResult.Status.PARSED, result.analysis().status(), result.analysis().diagnostics().toString());
        var nodes = new ArrayList<AstNode>();
        result.roots().forEach(root -> walk(root, nodes));
        assertEquals(List.of("OUTER/FIELD-A#0", "INNER/FIELD-A#1"), nodes.stream()
                .filter(n -> n.kind() == AstNode.Kind.IDENTIFIER).map(AstNode::symbolRef).toList());
    }

    private static void walk(AstNode node, List<AstNode> out) {
        out.add(node);
        node.children().forEach(child -> walk(child, out));
    }
}
