package org.decobol.cli;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.decobol.parser.ProLeapParserAdapter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IrCliTest {
    @TempDir Path temp;
    private final ObjectMapper json = new ObjectMapper();
    private record Run(int exit, String stdout, String stderr) {}
    private Run run(String... args) {
        var out = new ByteArrayOutputStream(); var err = new ByteArrayOutputStream();
        int code = Decobol.run(args, new PrintStream(out), new PrintStream(err), new ProLeapParserAdapter());
        return new Run(code, out.toString(), err.toString());
    }
    private String fixture(String name) { return Path.of("src/test/resources", name).toString(); }

    @Test void supportedJsonIsStructuredDeterministicAndWritable() throws Exception {
        var first = run("ir", fixture("ir-supported.cbl"), "--format", "FIXED");
        var second = run("ir", fixture("ir-supported.cbl"), "--format", "FIXED");
        assertEquals(0, first.exit(), first.stderr()); assertEquals(first.stdout(), second.stdout());
        var tree = json.readTree(first.stdout());
        assertEquals(1, tree.path("schemaVersion").asInt());
        assertEquals("GNUCOBOL_3_2_DEFAULT_FIXED", tree.path("referenceProfile").asText());
        assertEquals("VALID", tree.path("structuralStatus").asText());
        assertEquals("SUPPORTED_SUBSET", tree.path("semanticSupport").asText());
        assertEquals("NOT_RUN", tree.path("behavioralVerification").asText());
        assertEquals("DISPLAY", tree.path("programs").get(0).path("operations").get(0).path("kind").asText());
        assertEquals("ABC", tree.path("declarations").get(1).path("initialization").path("literal").path("value").asText());
        Path output = temp.resolve("ir.json");
        assertEquals(0, run("ir", fixture("ir-supported.cbl"), "--output", output.toString()).exit());
        assertEquals(tree, json.readTree(Files.readString(output)));
    }

    @Test void incompleteArgumentsAndOutputErrorsUseExistingExitCodes() throws Exception {
        var unsupported = run("ir", fixture("ir-unsupported-display.cbl"));
        assertEquals(1, unsupported.exit());
        assertEquals("INCOMPLETE", json.readTree(unsupported.stdout()).path("semanticSupport").asText());
        assertEquals(1, run("ir", fixture("ir-implicit-later.cbl")).exit());
        assertEquals(1, run("ir", temp.resolve("missing.cbl").toString()).exit());
        assertEquals(2, run("ir", fixture("ir-supported.cbl"), "--format", "FREE").exit());
        assertEquals(3, run("ir", fixture("ir-supported.cbl"), "--output", temp.toString()).exit());
        assertTrue(run("--help").stdout().contains("decobol ir"));
        var variable = run("ir", fixture("ir-supported.cbl"), "--format", "VARIABLE");
        assertEquals(1, variable.exit());
        assertEquals("UNVERIFIED", json.readTree(variable.stdout()).path("referenceProfile").asText());
    }
}
