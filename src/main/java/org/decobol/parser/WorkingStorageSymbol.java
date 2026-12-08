package org.decobol.parser;

public record WorkingStorageSymbol(String name, int level, int order, String identity, String parentIdentity,
        Kind kind, String rawPicture, Picture picture, String rawValue, String usage, SourceSpan span) {
    public enum Kind { GROUP, ELEMENTARY, CONDITION, OTHER }
    public record Picture(Category category, int length, int precision, int scale, boolean signed) {
        public enum Category { ALPHANUMERIC, NUMERIC }
    }
}
