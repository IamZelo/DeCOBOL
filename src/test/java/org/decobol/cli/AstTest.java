package org.decobol.cli;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.decobol.parser.*;
import org.junit.jupiter.api.Test;

class AstTest {
    private final ProLeapParserAdapter parser = new ProLeapParserAdapter();
    private Path fixture(String name) throws Exception { return Path.of(getClass().getResource("/" + name).toURI()); }
    private AstResult ast(String name) throws Exception { return parser.parseAst(new ParseRequest(fixture(name), SourceFormat.FIXED)); }
    private void walk(AstNode node, List<AstNode> out) { out.add(node); node.children().forEach(c -> walk(c, out)); }
    private List<AstNode> all(AstResult result) { var nodes = new ArrayList<AstNode>(); result.roots().forEach(r -> walk(r, nodes)); return nodes; }

    @Test void structureStatementsAndReferences() throws Exception {
        var result = ast("ast-flow.cbl");
        assertEquals(AstNode.Kind.COMPILATION_UNIT, result.roots().getFirst().kind());
        var nodes = all(result);
        assertTrue(nodes.stream().anyMatch(n -> n.kind() == AstNode.Kind.SECTION));
        assertEquals(2, nodes.stream().filter(n -> n.kind() == AstNode.Kind.PARAGRAPH).count());
        assertTrue(nodes.stream().anyMatch(n -> n.kind() == AstNode.Kind.DATA_DECLARATION && n.symbolRef() != null));
        var move = nodes.stream().filter(n -> n.kind() == AstNode.Kind.MOVE).findFirst().orElseThrow();
        assertEquals("source", move.children().getFirst().attributes().get("role"));
        assertEquals("target", move.children().getLast().attributes().get("role"));
        assertEquals(AstNode.Resolution.RESOLVED, move.children().getFirst().resolution());
        assertTrue(move.children().getFirst().symbolRef().contains("GROUP-A"));
        assertTrue(nodes.stream().anyMatch(n -> n.kind() == AstNode.Kind.IF && n.children().stream().anyMatch(c -> c.kind() == AstNode.Kind.ELSE)));
        assertTrue(nodes.stream().anyMatch(n -> n.kind() == AstNode.Kind.NUMERIC_LITERAL));
        assertTrue(nodes.stream().anyMatch(n -> n.kind() == AstNode.Kind.STRING_LITERAL));
        assertTrue(nodes.stream().anyMatch(n -> n.kind() == AstNode.Kind.ADD));
        assertTrue(nodes.stream().anyMatch(n -> n.kind() == AstNode.Kind.SUBTRACT));
        assertTrue(nodes.stream().anyMatch(n -> n.kind() == AstNode.Kind.COMPUTE));
        assertTrue(nodes.stream().anyMatch(n -> n.kind() == AstNode.Kind.PERFORM));
        assertTrue(nodes.stream().anyMatch(n -> n.kind() == AstNode.Kind.GOBACK));
        var ordered = nodes.stream().map(AstNode::kind).toList();
        assertTrue(ordered.indexOf(AstNode.Kind.DISPLAY) < ordered.indexOf(AstNode.Kind.MOVE));
        assertTrue(ordered.indexOf(AstNode.Kind.MOVE) < ordered.indexOf(AstNode.Kind.ADD));
        assertTrue(ordered.indexOf(AstNode.Kind.ADD) < ordered.indexOf(AstNode.Kind.SUBTRACT));
    }

    @Test void deterministicJsonAndUnsupportedPreserved() throws Exception {
        var source = fixture("unsupported-procedure.cbl");
        var first = parser.parseAst(new ParseRequest(source, SourceFormat.FIXED));
        var second = parser.parseAst(new ParseRequest(source, SourceFormat.FIXED));
        assertEquals(first, second);
        assertEquals(AstReport.write(source, first), AstReport.write(source, second));
        var tree = new ObjectMapper().readTree(AstReport.write(source, first));
        assertEquals("INCOMPLETE", tree.get("status").asText());
        assertTrue(all(first).stream().anyMatch(n -> n.kind() == AstNode.Kind.CALL &&
                n.children().stream().anyMatch(c -> c.kind() == AstNode.Kind.STRING_LITERAL)));
        assertTrue(first.findNode(first.roots().getFirst().id()).isPresent());
        assertEquals("PREPROCESSED_UNVERIFIED", tree.get("astRoots").get(0).get("span").get("coordinateSystem").asText());
        assertTrue(parser.parseAst(new ParseRequest(Path.of("missing.cbl"), SourceFormat.FIXED)).roots().isEmpty());
    }

    @Test void ambiguousUnresolvedOpaqueAndNestedIfAreExplicit() throws Exception {
        var result = ast("ast-unresolved.cbl");
        assertEquals(ParseResult.Status.INCOMPLETE, result.analysis().status());
        var nodes = all(result);
        assertTrue(nodes.stream().anyMatch(n -> n.kind() == AstNode.Kind.IDENTIFIER && n.resolution() == AstNode.Resolution.AMBIGUOUS));
        assertTrue(nodes.stream().anyMatch(n -> n.kind() == AstNode.Kind.IDENTIFIER && n.resolution() == AstNode.Resolution.UNRESOLVED));
        assertTrue(nodes.stream().anyMatch(n -> n.kind() == AstNode.Kind.OPAQUE_STATEMENT));
        assertTrue(nodes.stream().anyMatch(n -> n.kind() == AstNode.Kind.IF && n.children().stream().anyMatch(c -> c.kind() == AstNode.Kind.THEN && c.children().stream().anyMatch(nested -> nested.kind() == AstNode.Kind.IF))));
        assertTrue(result.analysis().diagnostics().stream().anyMatch(d -> d.code().equals("AMBIGUOUS_IDENTIFIER")));
        assertTrue(result.analysis().diagnostics().stream().anyMatch(d -> d.code().equals("UNRESOLVED_IDENTIFIER")));
        assertTrue(result.analysis().diagnostics().stream().anyMatch(d -> d.code().equals("AST_OPAQUE_STATEMENT")));
    }

    @Test void invalidSyntaxProducesNoTree() throws Exception {
        var source = java.nio.file.Files.createTempFile("decobol-bad-", ".cbl");
        try {
            java.nio.file.Files.writeString(source, "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. BAD.\n       PROCEDURE DIVISION.\n           DISPLAY .\n");
            var result = parser.parseAst(new ParseRequest(source, SourceFormat.FIXED));
            assertEquals(ParseResult.Status.INCOMPLETE, result.analysis().status());
            assertTrue(result.roots().isEmpty());
        } finally { java.nio.file.Files.deleteIfExists(source); }
    }

    @Test void inlinePerformIsPreservedAndExplicitlyUnverified() throws Exception {
        var result = ast("ast-perform-inline.cbl");
        assertEquals(ParseResult.Status.INCOMPLETE, result.analysis().status());
        assertTrue(result.analysis().diagnostics().stream().anyMatch(d -> d.code().equals("AST_PERFORM_VARIANT_UNVERIFIED")));
        assertTrue(all(result).stream().anyMatch(n -> n.kind() == AstNode.Kind.PERFORM && n.support() == AstNode.Support.UNSUPPORTED_VARIANT));
        assertTrue(all(result).stream().anyMatch(n -> n.kind() == AstNode.Kind.DISPLAY));
    }
}
