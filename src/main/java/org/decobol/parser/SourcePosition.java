package org.decobol.parser;

public record SourcePosition(int line, int column) {
    public SourcePosition {
        if (line < 1 || column < 1) throw new IllegalArgumentException("Positions are one-based");
    }
}
