package org.decobol.parser;

import java.nio.file.Path;
import java.util.Objects;

public record ParseRequest(Path source, SourceFormat format) {
    public ParseRequest {
        Objects.requireNonNull(source);
        Objects.requireNonNull(format);
    }
}
