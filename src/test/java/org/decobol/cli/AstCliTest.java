package org.decobol.cli;

import static org.junit.jupiter.api.Assertions.*;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.decobol.parser.ProLeapParserAdapter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AstCliTest {
    @TempDir Path temp;
    private final ObjectMapper json = new ObjectMapper();
    private String fixture(String name) throws Exception { return Path.of(getClass().getResource("/" + name).toURI()).toString(); }
    private record Run(int exit, String stdout, String stderr) {}
    private Run run(String... args) {
        var out = new ByteArrayOutputStream(); var err = new ByteArrayOutputStream();
        int exit = Decobol.run(args, new PrintStream(out), new PrintStream(err), new ProLeapParserAdapter());
        return new Run(exit, out.toString(), err.toString());
    }

    @Test void astJsonStdoutAndFileAreDeterministic() throws Exception {
        var first = run("ast", fixture("simple-storage.cbl"), "--format", "FIXED");
        assertEquals(0, first.exit());
        assertEquals("", first.stderr());
        var tree = json.readTree(first.stdout());
        assertEquals("AST", tree.get("reportKind").asText());
        assertEquals(2, tree.get("schemaVersion").asInt());
        assertEquals("COMPILATION_UNIT", tree.get("astRoots").get(0).get("kind").asText());
        assertEquals(first.stdout(), run("ast", fixture("simple-storage.cbl"), "--format", "FIXED").stdout());
        Path output = temp.resolve("ast.json");
        assertEquals(0, run("ast", fixture("simple-storage.cbl"), "--output", output.toString()).exit());
        assertEquals(tree, json.readTree(Files.readString(output)));
    }

    @Test void incompleteAndInvalidExitCodes() throws Exception {
        var unsupported = run("ast", fixture("unsupported-procedure.cbl"));
        assertEquals(1, unsupported.exit());
        assertEquals("INCOMPLETE", json.readTree(unsupported.stdout()).get("status").asText());
        assertEquals(2, run("ast", fixture("hello.cbl"), "--format", "FREE").exit());
        assertEquals(3, run("ast", fixture("hello.cbl"), "--output", temp.toString()).exit());
        assertTrue(run("--help").stdout().contains("decobol ast"));
    }
}
