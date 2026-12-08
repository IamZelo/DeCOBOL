package org.decobol.cli;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.decobol.parser.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProLeapParserAdapterTest {
    @TempDir Path temp;
    private final CobolSourceParser parser = new ProLeapParserAdapter();

    @Test void fixedAndDeterministic() throws Exception {
        Path source = Path.of(getClass().getResource("/hello.cbl").toURI());
        var request = new ParseRequest(source, SourceFormat.FIXED);
        var first = parser.parse(request);
        assertEquals(ParseResult.Status.PARSED, first.status());
        assertEquals(1, first.compilationUnits().size());
        assertEquals(first, parser.parse(request));
    }

    @Test void tandemFormat() throws Exception {
        Path source = temp.resolve("tandem.cbl");
        Files.writeString(source, " IDENTIFICATION DIVISION.\n PROGRAM-ID. HELLO.\n PROCEDURE DIVISION.\n     STOP RUN.\n");
        assertEquals(ParseResult.Status.PARSED, parser.parse(new ParseRequest(source, SourceFormat.TANDEM)).status());
    }

    @Test void variableFormat() throws Exception {
        Path source = temp.resolve("variable.cbl");
        Files.writeString(source, "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. HELLO.\n       PROCEDURE DIVISION.\n           STOP RUN.\n");
        assertEquals(ParseResult.Status.PARSED, parser.parse(new ParseRequest(source, SourceFormat.VARIABLE)).status());
    }

    @Test void missingAndEmptyAreIncompleteWithoutInventedLocations() throws Exception {
        var missing = parser.parse(new ParseRequest(temp.resolve("missing.cbl"), SourceFormat.FIXED));
        assertEquals("SOURCE_NOT_FOUND", missing.diagnostics().getFirst().code());
        assertNull(missing.diagnostics().getFirst().span());
        Path empty = Files.createFile(temp.resolve("empty.cbl"));
        var result = parser.parse(new ParseRequest(empty, SourceFormat.FIXED));
        assertEquals(ParseResult.Status.INCOMPLETE, result.status());
        assertEquals("EMPTY_SOURCE", result.diagnostics().getFirst().code());
        assertNull(result.diagnostics().getFirst().span());
    }

    @Test void syntaxErrorHasExplicitlyUnverifiedOriginalLocation() throws Exception {
        Path source = temp.resolve("bad.cbl");
        Files.writeString(source, "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. HELLO.\n       PROCEDURE DIVISION.\n           DISPLAY .\n");
        var result = parser.parse(new ParseRequest(source, SourceFormat.FIXED));
        assertEquals(ParseResult.Status.INCOMPLETE, result.status());
        assertEquals("SYNTAX_ERROR", result.diagnostics().getFirst().code());
        assertFalse(result.diagnostics().getFirst().span().verifiedOriginal());
        assertEquals(4, result.diagnostics().getFirst().span().start().line());
        assertTrue(result.diagnostics().getFirst().span().start().column() > 0);
        assertNull(result.diagnostics().getFirst().span().end());
    }

    @Test void sourceSpansValidateBounds() {
        assertThrows(IllegalArgumentException.class, () -> new SourcePosition(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new SourceSpan(temp, new SourcePosition(2, 1), new SourcePosition(1, 1), false));
    }
}
