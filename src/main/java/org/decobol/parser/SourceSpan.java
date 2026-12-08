package org.decobol.parser;

import java.nio.file.Path;

public record SourceSpan(Path source, SourcePosition start, SourcePosition end, boolean verifiedOriginal) {
    public SourceSpan {
        if (source == null || start == null) throw new IllegalArgumentException("Source and start required");
        if (end != null && (end.line() < start.line() ||
                (end.line() == start.line() && end.column() < start.column())))
            throw new IllegalArgumentException("End precedes start");
    }
}
