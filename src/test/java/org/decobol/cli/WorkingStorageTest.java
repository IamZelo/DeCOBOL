package org.decobol.cli;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.List;
import org.decobol.parser.*;
import org.junit.jupiter.api.Test;

class WorkingStorageTest {
    private ParseResult parse(String resource) throws Exception {
        return new ProLeapParserAdapter().parse(new ParseRequest(
                Path.of(getClass().getResource(resource).toURI()), SourceFormat.FIXED));
    }

    private WorkingStorageSymbol symbol(List<WorkingStorageSymbol> symbols, String name, int occurrence) {
        return symbols.stream().filter(s -> s.name().equals(name)).skip(occurrence).findFirst().orElseThrow();
    }

    @Test void simpleDeclarationsAreCompleteAndPreserveAbsentValue() throws Exception {
        var result = parse("/simple-storage.cbl");
        assertEquals(ParseResult.Status.PARSED, result.status(), result.diagnostics().toString());
        assertEquals(3, result.symbols().size());
        assertNull(symbol(result.symbols(), "EMPTY-FIELD", 0).rawValue());
        assertTrue(symbol(result.symbols(), "ZERO-FIELD", 0).rawValue().contains("0"));
    }

    @Test void extractsOrderedHierarchyAndSimplePictures() throws Exception {
        var result = parse("/working-storage.cbl");
        assertEquals(ParseResult.Status.INCOMPLETE, result.status());
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals("USAGE_UNSUPPORTED")));
        var symbols = result.symbols();
        assertEquals(10, symbols.size());
        for (int i = 0; i < symbols.size(); i++) assertEquals(i, symbols.get(i).order());
        var left = symbol(symbols, "LEFT-GROUP", 0);
        var right = symbol(symbols, "RIGHT-GROUP", 0);
        assertEquals(WorkingStorageSymbol.Kind.GROUP, left.kind());
        var item1 = symbol(symbols, "ITEM", 0);
        var item2 = symbol(symbols, "ITEM", 1);
        assertEquals(left.identity(), item1.parentIdentity());
        assertEquals(right.identity(), item2.parentIdentity());
        assertNotEquals(item1.identity(), item2.identity());
        assertEquals(4, item1.picture().length());
        assertEquals(WorkingStorageSymbol.Picture.Category.ALPHANUMERIC, item1.picture().category());
        assertTrue(item1.rawValue().contains("'AB'"));
        assertEquals(3, item2.picture().precision());
        assertTrue(item2.rawValue().contains("0"));
        var signed = symbol(symbols, "COUNT-N", 0).picture();
        assertTrue(signed.signed());
        assertEquals(6, signed.precision());
        assertEquals(2, signed.scale());
        assertNull(symbol(symbols, "FLAG", 0).rawValue());
        assertEquals(WorkingStorageSymbol.Kind.CONDITION, symbol(symbols, "ENABLED", 0).kind());
        assertEquals(symbol(symbols, "FLAG", 0).identity(), symbol(symbols, "ENABLED", 0).parentIdentity());
        assertEquals(77, symbol(symbols, "SOLO", 0).level());
        assertEquals(1, symbols.stream().filter(s -> s.name().equals("FILLER")).count());
        assertTrue(symbol(symbols, "PACKED-N", 0).usage().contains("COMP-3"));
        assertFalse(item1.span().verifiedOriginal());
        assertEquals(6, item1.span().start().line());
        assertNull(item1.span().end());
    }

    @Test void complexDeclarationsRemainVisibleAndIncomplete() throws Exception {
        var result = parse("/complex-storage.cbl");
        assertEquals(ParseResult.Status.INCOMPLETE, result.status());
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals("REDEFINES_UNSUPPORTED")));
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals("OCCURS_UNSUPPORTED")));
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals("PICTURE_UNSUPPORTED")));
        assertNotNull(symbol(result.symbols(), "EDITED-N", 0).rawPicture());
    }

    @Test void invalidSourceHasNoSymbolsAndRepeatIsDeterministic() throws Exception {
        var first = parse("/working-storage.cbl");
        assertEquals(first, parse("/working-storage.cbl"));
        assertTrue(new ProLeapParserAdapter().parse(new ParseRequest(Path.of("missing.cbl"), SourceFormat.FIXED)).symbols().isEmpty());
    }
}
