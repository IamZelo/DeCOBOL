package org.decobol.cli;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.decobol.project.*;
import org.decobol.parser.SourceSpan;
import java.nio.file.Path;

public final class DependencyReport {
    private DependencyReport() {}

    public static String write(Path projectRoot, ProjectResult result) throws JsonProcessingException {
        ObjectNode report = AnalysisReport.JSON.createObjectNode();
        report.put("schemaVersion", 2);
        report.put("reportKind", "DEPENDENCIES");
        report.put("project", result.project());
        report.put("sourceFormat", result.format().name());
        report.put("status", result.status().name());
        report.put("dependencyStatus", result.dependencyStatus().name());
        report.put("migrationReadiness", "UNVERIFIED");
        report.put("coverage", "COPY directives and literal/dynamic CALL sites in parsed programs; no interprocedural data flow, external resource discovery, or migration readiness claim.");
        var sources = report.putArray("sourceFiles"); result.sourceFiles().forEach(sources::add);
        var nodes = report.putArray("nodes");
        for (var n : result.graph().nodes()) {
            var item = nodes.addObject(); item.put("id", n.id()); item.put("kind", n.kind().name());
            item.put("name", n.name()); item.put("path", n.path());
        }
        var edges = report.putArray("edges");
        for (var e : result.graph().edges()) {
            var item = edges.addObject(); item.put("id", e.id()); item.put("sourceId", e.sourceId());
            item.put("targetId", e.targetId()); item.put("expression", e.expression());
            item.put("type", e.type().name()); item.put("resolution", e.resolution().name());
            item.put("usingText", e.usingText()); item.put("givingText", e.givingText());
            putSpan(item, e.span(), projectRoot);
            var codes = item.putArray("diagnosticCodes"); e.diagnosticCodes().forEach(codes::add);
        }
        var unresolved = report.putArray("unresolvedDependencies");
        var ambiguous = report.putArray("ambiguousDependencies");
        for (var e : result.graph().edges()) {
            if (e.resolution() != DependencyEdge.Resolution.RESOLVED) unresolved.add(e.id());
            if (e.resolution() == DependencyEdge.Resolution.AMBIGUOUS) ambiguous.add(e.id());
        }
        groups(report, "cycles", result.graph().cycles());
        groups(report, "stronglyConnectedComponents", result.graph().stronglyConnectedComponents());
        groups(report, "dependencyFirstGroups", result.graph().dependencyFirstGroups());
        var diagnostics = report.putArray("diagnostics");
        for (var d : result.diagnostics()) {
            var item = diagnostics.addObject(); item.put("severity", d.severity().name());
            item.put("code", d.code()); item.put("message", d.message()); putSpan(item, d.span(), projectRoot);
        }
        return AnalysisReport.JSON.writeValueAsString(report);
    }

    private static void putSpan(ObjectNode item, SourceSpan span, Path projectRoot) {
        if (span == null) { item.putNull("span"); return; }
        Path root = projectRoot.toAbsolutePath().normalize();
        Path source = span.source().toAbsolutePath().normalize();
        String identity = source.startsWith(root) ? root.relativize(source).toString().replace('\\', '/') : source.toString();
        var location = item.putObject("span");
        location.put("source", identity);
        location.put("coordinateSystem", span.verifiedOriginal() ? "ORIGINAL" : "PREPROCESSED_UNVERIFIED");
        location.put("verifiedOriginal", span.verifiedOriginal());
        var start = location.putObject("start"); start.put("line", span.start().line()); start.put("column", span.start().column());
        if (span.end() == null) location.putNull("end");
        else { var end = location.putObject("end"); end.put("line", span.end().line()); end.put("column", span.end().column()); }
    }

    private static void groups(ObjectNode report, String name, java.util.List<java.util.List<String>> groups) {
        var array = report.putArray(name);
        for (var group : groups) { var members = array.addArray(); group.forEach(members::add); }
    }
}
