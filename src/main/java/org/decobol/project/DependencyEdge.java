package org.decobol.project;

import org.decobol.parser.SourceSpan;
import java.util.List;

public record DependencyEdge(String id, String sourceId, String targetId, String expression,
                             Type type, Resolution resolution, SourceSpan span, List<String> diagnosticCodes,
                             String usingText, String givingText) {
    public enum Type { DECLARES_PROGRAM, COPY, STATIC_CALL, DYNAMIC_CALL, EXTERNAL_REFERENCE }
    public enum Resolution { RESOLVED, MISSING, AMBIGUOUS, DYNAMIC, UNSUPPORTED }
    public DependencyEdge { diagnosticCodes = List.copyOf(diagnosticCodes); }
    public DependencyEdge(String id, String sourceId, String targetId, String expression, Type type,
                          Resolution resolution, SourceSpan span, List<String> diagnosticCodes) {
        this(id, sourceId, targetId, expression, type, resolution, span, diagnosticCodes, null, null);
    }
}
