package org.decobol.project;

import org.decobol.parser.Diagnostic;
import org.decobol.parser.SourceFormat;
import java.util.List;

public record ProjectResult(String project, SourceFormat format, Status status, List<String> sourceFiles,
                            DependencyGraph graph, List<Diagnostic> diagnostics) {
    public enum Status { COMPLETE, INCOMPLETE }
    public enum DependencyStatus { RESOLVED, INCOMPLETE }
    public ProjectResult { sourceFiles = List.copyOf(sourceFiles); diagnostics = List.copyOf(diagnostics); }

    /** Syntax/semantic coverage errors do not by themselves make a resolved edge unresolved. */
    public DependencyStatus dependencyStatus() {
        return graph.edges().stream().allMatch(e -> e.resolution() == DependencyEdge.Resolution.RESOLVED) &&
                diagnostics.stream().allMatch(d -> semanticOnly(d.code()))
                ? DependencyStatus.RESOLVED : DependencyStatus.INCOMPLETE;
    }

    private static boolean semanticOnly(String code) {
        return switch (code) {
            case "CALL_UNSUPPORTED", "READ_UNSUPPORTED", "GO_TO_UNSUPPORTED", "EXEC_SQL_UNSUPPORTED",
                    "EXEC_CICS_UNSUPPORTED", "REDEFINES_UNSUPPORTED", "OCCURS_UNSUPPORTED",
                    "PICTURE_UNSUPPORTED", "USAGE_UNSUPPORTED", "LEVEL_UNSUPPORTED",
                    "IMPLICIT_INITIAL_VALUE_UNVERIFIED", "AST_PERFORM_VARIANT_UNVERIFIED",
                    "AST_MOVE_VARIANT_UNSUPPORTED", "AST_DISPLAY_VARIANT_UNVERIFIED",
                    "AST_STOP_VARIANT_UNVERIFIED", "AMBIGUOUS_IDENTIFIER", "UNRESOLVED_IDENTIFIER" -> true;
            default -> false;
        };
    }
}
