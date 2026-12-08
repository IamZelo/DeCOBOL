package org.decobol.cli;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.decobol.parser.ProLeapParserAdapter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class DependenciesCliTest {
    @TempDir Path temp;
    private final ObjectMapper json = new ObjectMapper();
    private record Result(int code, String out, String err) {}
    private Result run(String... args) {
        var out = new ByteArrayOutputStream(); var err = new ByteArrayOutputStream();
        int code = Decobol.run(args, new PrintStream(out), new PrintStream(err), new ProLeapParserAdapter());
        return new Result(code, out.toString(), err.toString());
    }
    private String fixture(String name) { return Path.of("src/test/resources/projects", name).toString(); }

    @Test void validGraphAndDeterministicJson() throws Exception {
        var first = run("dependencies", fixture("valid"), "--format", "FIXED");
        var second = run("dependencies", fixture("valid"), "--format", "FIXED");
        assertEquals(0, first.code(), first.err()); assertEquals(first.out(), second.out());
        var tree = json.readTree(first.out());
        assertEquals("COMPLETE", tree.path("status").asText());
        assertEquals(1, tree.path("schemaVersion").asInt());
        assertEquals(2, tree.path("sourceFiles").size());
        assertTrue(tree.path("edges").findValuesAsText("type").contains("COPY"));
    }

    @Test void incompleteCasesAndOutputFile() throws Exception {
        for (String name : new String[]{"missing", "ambiguous", "cyclic"}) {
            var result = run("dependencies", fixture(name));
            assertEquals(1, result.code(), name + ": " + result.err());
            assertEquals("INCOMPLETE", json.readTree(result.out()).path("status").asText());
        }
        Path output = temp.resolve("dependencies.json");
        var result = run("dependencies", fixture("valid"), "--output", output.toString());
        assertEquals(0, result.code()); assertEquals("", result.out());
        assertEquals("COMPLETE", json.readTree(Files.readString(output)).path("status").asText());
    }

    @Test void argumentAndWriteFailures() {
        assertEquals(2, run("dependencies").code());
        assertEquals(2, run("dependencies", fixture("valid"), "--format", "FREE").code());
        assertEquals(1, run("dependencies", temp.resolve("absent").toString()).code());
        assertEquals(3, run("dependencies", fixture("valid"), "--output", temp.toString()).code());
    }
}
