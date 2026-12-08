package org.decobol.cli;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.File;
import java.net.URISyntaxException;
import org.junit.jupiter.api.Test;
import io.proleap.cobol.asg.metamodel.Program;
import io.proleap.cobol.asg.runner.impl.CobolParserRunnerImpl;
import io.proleap.cobol.preprocessor.CobolPreprocessor.CobolSourceFormatEnum;

class ParserSmokeTest {
    @Test
    void parsesStandaloneFixedFormatProgram() throws Exception {
        File source = new File(getClass().getResource("/hello.cbl").toURI());
        Program program = new CobolParserRunnerImpl().analyzeFile(source, CobolSourceFormatEnum.FIXED);
        assertNotNull(program.getCompilationUnit("Hello"));
    }
}
