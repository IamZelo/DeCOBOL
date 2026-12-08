package org.decobol.cli;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.decobol.parser.*;
import java.nio.file.Path;

public final class AstReport {
    private AstReport() {}

    public static String write(Path source, AstResult result) throws JsonProcessingException {
        ObjectNode report = (ObjectNode) AnalysisReport.JSON.readTree(AnalysisReport.write(source, result.analysis()));
        report.put("reportKind", "AST");
        report.put("coverage", "Normalized syntax for selected structures and statements; opaque nodes preserve other statements. Operand roles and semantic equivalence are unverified. Typed IR is not implemented.");
        var roots = report.putArray("astRoots");
        result.roots().forEach(root -> node(roots.addObject(), root));
        return AnalysisReport.JSON.writeValueAsString(report);
    }

    private static void node(ObjectNode target, AstNode source) {
        target.put("id", source.id()); target.put("kind", source.kind().name());
        target.put("support", source.support().name()); target.put("resolution", source.resolution().name());
        target.put("symbolRef", source.symbolRef());
        var attributes = target.putObject("attributes");
        source.attributes().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey())
                .forEach(e -> attributes.put(e.getKey(), e.getValue()));
        AnalysisReport.putSpan(target, source.span());
        var children = target.putArray("children");
        source.children().forEach(child -> node(children.addObject(), child));
    }
}
