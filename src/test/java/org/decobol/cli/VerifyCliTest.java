package org.decobol.cli;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.decobol.parser.ProLeapParserAdapter;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("toolchain")
class VerifyCliTest {
    private Path fixture(String name) throws Exception { return Path.of(getClass().getResource("/verification/" + name).toURI()); }
    private Run run(String cobol, String java, String main) throws Exception {
        var out = new ByteArrayOutputStream(); var err = new ByteArrayOutputStream();
        int code = Decobol.run(new String[]{"verify", fixture(cobol).toString(), "--java", fixture(java).toString(),
                "--main-class", main}, new PrintStream(out), new PrintStream(err), new ProLeapParserAdapter());
        return new Run(code, new ObjectMapper().readTree(out.toString(StandardCharsets.UTF_8)), err.toString());
    }
    private record Run(int code, com.fasterxml.jackson.databind.JsonNode json, String stderr) {}
    @Test void emitsJsonOnlyAndCorrectExitCodes() throws Exception {
        var match = run("Hello.cbl", "Hello.java", "Hello");
        assertEquals(0, match.code()); assertEquals("MATCH", match.json().path("status").asText());
        assertEquals("VERIFICATION", match.json().path("reportKind").asText()); assertEquals("", match.stderr());
        var mismatch = run("Hello.cbl", "HelloWrong.java", "HelloWrong");
        assertEquals(1, mismatch.code()); assertEquals("MISMATCH", mismatch.json().path("status").asText());
        assertEquals(13, mismatch.json().path("comparison").path("stdout").path("firstDifference").asInt());
        assertEquals(1, run("Hello.cbl", "Invalid.java", "Invalid").code());
        assertEquals(1, run("Invalid.cbl", "Hello.java", "Hello").code());
    }
}
