package org.decobol.parser;

import java.util.List;

public record ParseResult(Status status, SourceFormat format, List<String> compilationUnits,
                          List<Diagnostic> diagnostics, List<WorkingStorageSymbol> symbols) {
    public enum Status { PARSED, INCOMPLETE }
    public ParseResult {
        compilationUnits = List.copyOf(compilationUnits);
        diagnostics = List.copyOf(diagnostics);
        symbols = List.copyOf(symbols);
        if (status == Status.INCOMPLETE && diagnostics.stream().noneMatch(d -> d.severity() == Diagnostic.Severity.ERROR))
            throw new IllegalArgumentException("Incomplete result requires an error");
    }
}
