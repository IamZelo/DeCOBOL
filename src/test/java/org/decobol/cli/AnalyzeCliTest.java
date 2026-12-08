package org.decobol.cli;

import static org.junit.jupiter.api.Assertions.*;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.decobol.parser.ProLeapParserAdapter;
import org.decobol.parser.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AnalyzeCliTest {
    @TempDir Path temp;
    private final ObjectMapper json = new ObjectMapper();
    private record Run(int code, String out, String err) {}

    private Run run(String... args) {
        var out = new ByteArrayOutputStream(); var err = new ByteArrayOutputStream();
        int code = Decobol.run(args, new PrintStream(out), new PrintStream(err), new ProLeapParserAdapter());
        return new Run(code, out.toString(), err.toString());
    }

    private String fixture(String name) throws Exception {
        return Path.of(getClass().getResource("/" + name).toURI()).toString();
    }

    @Test void validReportIsStructuredAndDeterministic() throws Exception {
        var first = run("analyze", fixture("simple-storage.cbl"), "--format", "FIXED");
        assertEquals(0, first.code());
        assertEquals("", first.err());
        var tree = json.readTree(first.out());
        assertEquals(1, tree.get("schemaVersion").asInt());
        assertEquals("PARSED", tree.get("status").asText());
        assertEquals(3, tree.get("workingStorageSymbols").size());
        assertTrue(tree.get("workingStorageSymbols").get(2).get("rawValue").isNull());
        assertEquals("PREPROCESSED_UNVERIFIED", tree.get("workingStorageSymbols").get(0).get("span").get("coordinateSystem").asText());
        assertEquals(first.out(), run("analyze", fixture("simple-storage.cbl"), "--format", "FIXED").out());
    }

    @Test void formatsAndIncompleteCases() throws Exception {
        assertEquals(0, run("analyze", fixture("hello.cbl"), "--format", "VARIABLE").code());
        Path tandem = temp.resolve("tandem.cbl");
        Files.writeString(tandem, " IDENTIFICATION DIVISION.\n PROGRAM-ID. HELLO.\n PROCEDURE DIVISION.\n     STOP RUN.\n");
        assertEquals(0, run("analyze", tandem.toString(), "--format", "TANDEM").code());
        assertEquals(1, run("analyze", fixture("complex-storage.cbl")).code());
        var unsupported = run("analyze", fixture("unsupported-procedure.cbl"));
        assertEquals(1, unsupported.code());
        assertEquals("CALL_UNSUPPORTED", json.readTree(unsupported.out()).get("diagnostics").get(0).get("code").asText());
        assertEquals(1, run("analyze", temp.resolve("missing.cbl").toString()).code());
        Path empty = Files.createFile(temp.resolve("empty.cbl"));
        assertEquals("EMPTY_SOURCE", json.readTree(run("analyze", empty.toString()).out()).get("diagnostics").get(0).get("code").asText());
        Path bad = temp.resolve("bad.cbl");
        Files.writeString(bad, "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. BAD.\n       PROCEDURE DIVISION.\n           DISPLAY .\n");
        assertEquals("SYNTAX_ERROR", json.readTree(run("analyze", bad.toString()).out()).get("diagnostics").get(0).get("code").asText());
    }

    @Test void helpArgumentsAndOutputFailures() throws Exception {
        assertEquals(0, run("--help").code());
        assertEquals(2, run("analyze", fixture("hello.cbl"), "--format", "FREE").code());
        assertEquals(2, run("analyze").code());
        Path file = temp.resolve("report.json");
        assertEquals(0, run("analyze", fixture("hello.cbl"), "--output", file.toString()).code());
        assertEquals("PARSED", json.readTree(Files.readString(file)).get("status").asText());
        assertEquals(3, run("analyze", fixture("hello.cbl"), "--output", temp.toString()).code());
    }

    @Test void jsonEscapesLiteralAndMessage() throws Exception {
        Path source = temp.resolve("quote.cbl");
        Files.writeString(source, "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. QTEST.\n       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n       01 TXT PIC X(5) VALUE 'A" + '"' + "B'.\n       PROCEDURE DIVISION.\n           STOP RUN.\n");
        var result = run("analyze", source.toString());
        assertEquals(0, result.code());
        assertTrue(json.readTree(result.out()).get("workingStorageSymbols").get(0).get("rawValue").asText().contains("\""));
        var out = new ByteArrayOutputStream();
        CobolSourceParser diagnosticParser = request -> new ParseResult(ParseResult.Status.INCOMPLETE,
                request.format(), java.util.List.of(), java.util.List.of(new Diagnostic(
                Diagnostic.Severity.ERROR, "TEST", "bad \"quote\" and \\ slash", null)), java.util.List.of());
        assertEquals(1, Decobol.run(new String[]{"analyze", "x.cbl"}, new PrintStream(out),
                new PrintStream(new ByteArrayOutputStream()), diagnosticParser));
        assertEquals("bad \"quote\" and \\ slash", json.readTree(out.toString()).get("diagnostics").get(0).get("message").asText());
    }
}
