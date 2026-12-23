package org.decobol.cli;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import org.decobol.parser.ProLeapParserAdapter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GenerateCliTest {
    @TempDir Path temp;
    @Test void generationUsesJsonAndRejectsUnsupportedWithoutWriting() throws Exception {
        Path hello = Path.of(getClass().getResource("/verification/Hello.cbl").toURI());
        Path unsupported = Path.of(getClass().getResource("/ast-flow.cbl").toURI());
        var out = new ByteArrayOutputStream(); var err = new ByteArrayOutputStream();
        int code = Decobol.run(new String[]{"generate", hello.toString(), "--output-dir", temp.resolve("hello").toString()},
                new PrintStream(out), new PrintStream(err), new ProLeapParserAdapter());
        var json = new ObjectMapper().readTree(out.toByteArray());
        assertEquals(0, code); assertEquals("GENERATION", json.path("reportKind").asText());
        assertEquals("GENERATED", json.path("generationStatus").asText());
        assertEquals("NOT_RUN", json.path("verificationStatus").asText());
        assertTrue(java.nio.file.Files.exists(temp.resolve("hello/Cobol_Hello.java")));
        assertEquals("", err.toString());
        out.reset(); err.reset();
        code = Decobol.run(new String[]{"generate", unsupported.toString(), "--output-dir", temp.resolve("unsupported").toString()},
                new PrintStream(out), new PrintStream(err), new ProLeapParserAdapter());
        json = new ObjectMapper().readTree(out.toByteArray());
        assertEquals(1, code); assertEquals("UNSUPPORTED", json.path("generationStatus").asText());
        assertEquals(0, json.path("artifacts").size());
        assertFalse(java.nio.file.Files.exists(temp.resolve("unsupported")));
        assertEquals(2, Decobol.run(new String[]{"generate", hello.toString()}, new PrintStream(out),
                new PrintStream(err), new ProLeapParserAdapter()));
    }
}
