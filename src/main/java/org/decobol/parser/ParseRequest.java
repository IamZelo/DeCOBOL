package org.decobol.parser;

import java.nio.file.Path;
import java.util.Objects;
import java.util.List;

public record ParseRequest(Path source, SourceFormat format, List<Path> copybookDirectories) {
    public ParseRequest(Path source, SourceFormat format) { this(source, format, List.of()); }
    public ParseRequest {
        Objects.requireNonNull(source);
        Objects.requireNonNull(format);
        copybookDirectories = List.copyOf(copybookDirectories);
    }
}
