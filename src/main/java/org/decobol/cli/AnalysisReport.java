package org.decobol.cli;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.decobol.parser.*;
import java.nio.file.Path;

public final class AnalysisReport {
    private static final ObjectMapper JSON = new ObjectMapper();
    private AnalysisReport() {}

    public static String write(Path source, ParseResult result) throws JsonProcessingException {
        ObjectNode report = JSON.createObjectNode();
        report.put("schemaVersion", 1);
        report.put("source", source.normalize().toString());
        report.put("sourceFormat", result.format().name());
        report.put("status", result.status().name());
        report.put("scope", "Syntax and working-storage inventory; selected unsupported procedure nodes only. Migration readiness unverified.");
        var units = report.putArray("compilationUnits");
        result.compilationUnits().forEach(units::add);
        var symbols = report.putArray("workingStorageSymbols");
        for (var s : result.symbols()) {
            var node = symbols.addObject();
            node.put("name", s.name()); node.put("level", s.level()); node.put("order", s.order());
            node.put("identity", s.identity()); node.put("parentIdentity", s.parentIdentity());
            node.put("kind", s.kind().name()); node.put("rawPicture", s.rawPicture());
            node.put("rawValue", s.rawValue()); node.put("usage", s.usage());
            if (s.picture() == null) node.putNull("picture");
            else {
                var pic = node.putObject("picture");
                pic.put("category", s.picture().category().name()); pic.put("length", s.picture().length());
                pic.put("precision", s.picture().precision()); pic.put("scale", s.picture().scale());
                pic.put("signed", s.picture().signed());
            }
            putSpan(node, s.span());
        }
        var diagnostics = report.putArray("diagnostics");
        for (var d : result.diagnostics()) {
            var node = diagnostics.addObject();
            node.put("severity", d.severity().name()); node.put("code", d.code()); node.put("message", d.message());
            putSpan(node, d.span());
        }
        return JSON.writeValueAsString(report);
    }

    private static void putSpan(ObjectNode target, SourceSpan span) {
        if (span == null) { target.putNull("span"); return; }
        var node = target.putObject("span");
        node.put("source", span.source().normalize().toString());
        node.put("coordinateSystem", span.verifiedOriginal() ? "ORIGINAL" : "PREPROCESSED_UNVERIFIED");
        node.put("verifiedOriginal", span.verifiedOriginal());
        var start = node.putObject("start");
        start.put("line", span.start().line()); start.put("column", span.start().column());
        if (span.end() == null) node.putNull("end");
        else { var end = node.putObject("end"); end.put("line", span.end().line()); end.put("column", span.end().column()); }
    }
}
