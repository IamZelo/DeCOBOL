package org.decobol.project;

import org.decobol.parser.Diagnostic;
import org.decobol.parser.SourceFormat;
import java.util.List;

public record ProjectResult(String project, SourceFormat format, Status status, List<String> sourceFiles,
                            DependencyGraph graph, List<Diagnostic> diagnostics) {
    public enum Status { COMPLETE, INCOMPLETE }
    public ProjectResult { sourceFiles = List.copyOf(sourceFiles); diagnostics = List.copyOf(diagnostics); }
}
