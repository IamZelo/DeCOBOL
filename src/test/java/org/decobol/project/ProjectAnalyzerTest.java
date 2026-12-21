package org.decobol.project;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.util.List;
import org.decobol.parser.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProjectAnalyzerTest {
    @TempDir Path root;
    private final ProjectAnalyzer analyzer = new ProjectAnalyzer(new ProLeapParserAdapter());
    private Path write(String name, String body) throws Exception {
        Path file = root.resolve(name); Files.createDirectories(file.getParent()); Files.writeString(file, body); return file;
    }
    private String source(String id, String body) {
        return "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. " + id + ".\n       PROCEDURE DIVISION.\n" + body + "           STOP RUN.\n";
    }
    private ProjectResult run() { return analyzer.analyze(ProjectAnalyzer.Options.defaults(root, SourceFormat.FIXED)); }
    private DependencyNode program(ProjectResult result, String name) {
        return result.graph().nodes().stream().filter(n -> n.kind() == DependencyNode.Kind.PROGRAM && n.name().equals(name)).findFirst().orElseThrow();
    }

    @Test void staticDynamicAndOrdering() throws Exception {
        write("A.CBL", source("ALPHA", "           CALL 'BETA'.\n"));
        write("b.cob", source("BETA", ""));
        var result = run();
        var a = program(result, "ALPHA"); var b = program(result, "BETA");
        assertEquals(List.of(b.id()), result.graph().direct(a.id()));
        assertEquals(List.of(a.id()), result.graph().reverse(b.id()));
        assertEquals(List.of(b.id()), result.graph().transitive(a.id()));
        assertTrue(result.graph().dependencyFirstGroups().indexOf(List.of(b.id())) < result.graph().dependencyFirstGroups().indexOf(List.of(a.id())));
        assertEquals(result, run());
        assertEquals(ProjectResult.Status.INCOMPLETE, result.status()); // P1-05 marks CALL semantics unsupported.
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals("CALL_UNSUPPORTED")));
    }

    @Test void dynamicAndMissingCallAreDistinct() throws Exception {
        write("d.cbl", "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. DYN.\n       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n       01 TARGET-NAME PIC X(8).\n       PROCEDURE DIVISION.\n           CALL TARGET-NAME.\n           CALL 'MISSING'.\n           STOP RUN.\n");
        var result = run();
        assertTrue(result.graph().edges().stream().anyMatch(e -> e.type() == DependencyEdge.Type.DYNAMIC_CALL && e.resolution() == DependencyEdge.Resolution.DYNAMIC && e.targetId() == null));
        assertTrue(result.graph().edges().stream().anyMatch(e -> e.type() == DependencyEdge.Type.STATIC_CALL && e.resolution() == DependencyEdge.Resolution.MISSING && e.targetId() == null));
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals("CALL_TARGET_DYNAMIC") && d.span() != null));
        assertEquals(ProjectResult.Status.INCOMPLETE, result.status());
    }

    @Test void copyCommentsNestedAndCycle() throws Exception {
        write("x.cbl", "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. X.\n       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n      *    COPY IGNORED.\n           COPY 'A'.\n       PROCEDURE DIVISION.\n           STOP RUN.\n");
        write("A.cpy", "       01 ITEM-A PIC X.\n           COPY B.\n");
        write("B.CPY", "       01 ITEM-B PIC X.\n           COPY A.\n");
        var result = run();
        assertEquals(3, result.graph().edges().stream().filter(e -> e.type() == DependencyEdge.Type.COPY).count());
        assertEquals(1, result.graph().cycles().size());
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals("COPY_CYCLE_BLOCKS_PARSE")));
    }

    @Test void missingAmbiguousAndReplacingAreIncomplete() throws Exception {
        write("x.cbl", "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. X.\n       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n           COPY DUP.\n           COPY MISSING.\n           COPY 'REP' REPLACING ==A== BY ==B==.\n       PROCEDURE DIVISION.\n           STOP RUN.\n");
        write("a/DUP.cpy", "       01 A PIC X.\n"); write("b/dup.CPY", "       01 B PIC X.\n");
        write("REP.cpy", "       01 A PIC X.\n");
        var result = run();
        assertTrue(result.graph().edges().stream().anyMatch(e -> e.type() == DependencyEdge.Type.COPY && e.resolution() == DependencyEdge.Resolution.AMBIGUOUS));
        assertTrue(result.graph().edges().stream().anyMatch(e -> e.type() == DependencyEdge.Type.COPY && e.resolution() == DependencyEdge.Resolution.MISSING));
        assertTrue(result.graph().edges().stream().anyMatch(e -> e.type() == DependencyEdge.Type.COPY && e.resolution() == DependencyEdge.Resolution.UNSUPPORTED));
    }

    @Test void duplicateProgramIdsAreReported() throws Exception {
        write("a.cbl", source("DUPID", "")); write("b.cbl", source("DUPID", ""));
        var result = run();
        assertEquals(2, result.graph().nodes().stream().filter(n -> n.kind() == DependencyNode.Kind.PROGRAM).count(), result.diagnostics().toString());
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals("DUPLICATE_PROGRAM_ID") &&
                d.span() != null && !d.span().verifiedOriginal()));
    }

    @Test void singleProgramAndCommentedCalls() throws Exception {
        write("solo.CBL", source("SOLOPROG", "      *    CALL 'GHOST'.\n"));
        var result = run();
        assertEquals(ProjectResult.Status.COMPLETE, result.status(), result.diagnostics().toString());
        assertEquals(0, result.graph().edges().stream().filter(e -> e.type() == DependencyEdge.Type.STATIC_CALL).count());
        assertTrue(result.graph().direct(program(result, "SOLOPROG").id()).isEmpty());
    }

    @Test void sharedCopybooksAndNestedTraversal() throws Exception {
        String prefix = "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. ";
        String suffix = ".\n       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n           COPY COMMON.\n       PROCEDURE DIVISION.\n           STOP RUN.\n";
        write("a.cbl", prefix + "PROGA" + suffix);
        write("b.cbl", prefix + "PROGB" + suffix);
        write("nested/COMMON.cpy", "       01 COMMON-FIELD PIC X.\n           COPY CHILD.\n");
        write("nested/CHILD.cpy", "       01 CHILD-FIELD PIC X.\n");
        var result = run();
        assertEquals(ProjectResult.Status.COMPLETE, result.status(), result.diagnostics().toString());
        assertEquals(3, result.graph().edges().stream().filter(e -> e.type() == DependencyEdge.Type.COPY).count());
        assertEquals(2, result.graph().reverse("file:nested/COMMON.cpy").size());
        assertEquals(List.of("file:nested/CHILD.cpy", "file:nested/COMMON.cpy"), result.graph().transitive("file:a.cbl"));
        assertEquals(List.of("file:nested/CHILD.cpy", "file:nested/COMMON.cpy"),
                result.graph().relevantCopybooks(program(result, "PROGA").id()));
    }

    @Test void circularProgramCallsRemainGrouped() throws Exception {
        write("a.cbl", source("PROGA", "           CALL 'PROGB'.\n"));
        write("b.cbl", source("PROGB", "           CALL 'PROGA'.\n"));
        var result = run();
        assertEquals(1, result.graph().cycles().size());
        assertEquals(2, result.graph().cycles().getFirst().size());
        assertTrue(result.graph().dependencyFirstGroups().contains(result.graph().cycles().getFirst()));
    }

    @Test void configuredExtensionsAndExternalSearchRootAreDiscovered() throws Exception {
        write("project/main.src", "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. EXTPROG.\n       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n           COPY SHARED.\n       PROCEDURE DIVISION.\n           STOP RUN.\n");
        write("library/SHARED.inc", "       01 SHARED-FIELD PIC X.\n");
        var options = new ProjectAnalyzer.Options(root.resolve("project"), SourceFormat.FIXED,
                List.of(".src"), List.of(".inc"), List.of(root.resolve("library")));
        var result = analyzer.analyze(options);
        assertEquals(List.of("file:main.src"), result.sourceFiles());
        assertTrue(result.graph().nodes().stream().anyMatch(n -> n.id().equals("search0:SHARED.inc")));
        assertTrue(result.graph().edges().stream().anyMatch(e -> e.type() == DependencyEdge.Type.COPY &&
                e.resolution() == DependencyEdge.Resolution.RESOLVED && "search0:SHARED.inc".equals(e.targetId())));
    }

    @Test void nestedProgramsOwnOnlyTheirOwnCalls() throws Exception {
        write("different-name.cbl", "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. OUTER.\n" +
                "       PROCEDURE DIVISION.\n           CALL 'INNER'.\n           STOP RUN.\n" +
                "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. INNER.\n" +
                "       PROCEDURE DIVISION.\n           STOP RUN.\n" +
                "       END PROGRAM INNER.\n       END PROGRAM OUTER.\n");
        var result = run();
        var outer = program(result, "OUTER"); var inner = program(result, "INNER");
        assertEquals(List.of(inner.id()), result.graph().direct(outer.id()));
        assertTrue(result.graph().direct(inner.id()).isEmpty());
        assertEquals(1, result.graph().edges().stream().filter(e -> e.type() == DependencyEdge.Type.STATIC_CALL).count());
        assertTrue(result.graph().nodes().stream().filter(n -> n.kind() == DependencyNode.Kind.PROGRAM)
                .allMatch(n -> n.id().contains("different-name.cbl")));
    }

    @Test void transitiveCalledProgramCopybooksAndReadinessAreDistinct() throws Exception {
        write("first.cbl", source("PROGA", "           CALL 'PROGB'.\n"));
        write("second.cbl", "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. PROGB.\n" +
                "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n           COPY SECOND-COPY.\n" +
                "       PROCEDURE DIVISION.\n           CALL 'PROGC'.\n           STOP RUN.\n");
        write("third.cbl", "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. PROGC.\n" +
                "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n           COPY THIRD-COPY.\n" +
                "       PROCEDURE DIVISION.\n           STOP RUN.\n");
        write("SECOND-COPY.cpy", "       01 SECOND-FIELD PIC X.\n");
        write("THIRD-COPY.cpy", "       01 THIRD-FIELD PIC X.\n");
        var result = run();
        assertEquals(List.of("file:SECOND-COPY.cpy", "file:THIRD-COPY.cpy"),
                result.graph().relevantCopybooks(program(result, "PROGA").id()));
        assertEquals(ProjectResult.DependencyStatus.RESOLVED, result.dependencyStatus());
        assertEquals(ProjectResult.Status.INCOMPLETE, result.status());
    }

    @Test void initializationSemanticWarningDoesNotMakeDependencyResolutionIncomplete() throws Exception {
        write("init.cbl", "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. INITPROJECT.\n" +
                "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n" +
                "       01 ITEM PIC X.\n       PROCEDURE DIVISION.\n           DISPLAY ITEM.\n           STOP RUN.\n");
        var result = run();
        assertEquals(ProjectResult.Status.INCOMPLETE, result.status());
        assertEquals(ProjectResult.DependencyStatus.RESOLVED, result.dependencyStatus());
    }
}
