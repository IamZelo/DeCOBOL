package org.decobol.parser;

public record Diagnostic(Severity severity, String code, String message, SourceSpan span) {
    public enum Severity { ERROR, WARNING }
    public Diagnostic {
        if (severity == null || code == null || message == null) throw new IllegalArgumentException();
    }
}
