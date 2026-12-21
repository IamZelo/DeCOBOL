package org.decobol.parser;

public record WorkingStorageSymbol(String name, int level, int order, String identity, String parentIdentity,
        Kind kind, String rawPicture, Picture picture, String rawValue, String usage, SourceSpan span,
        ValueLiteral valueLiteral, java.util.List<String> unsupportedFeatures) {
    public enum Kind { GROUP, ELEMENTARY, CONDITION, OTHER }
    public WorkingStorageSymbol { unsupportedFeatures = java.util.List.copyOf(unsupportedFeatures); }
    /** Extracted from ProLeap's VALUE grammar, not reparsed from raw clause text. */
    public record ValueLiteral(Category category, String lexeme, String value) {
        public enum Category { NUMERIC, ALPHANUMERIC }
    }
    public record Picture(Category category, int length, int precision, int scale, boolean signed) {
        public enum Category { ALPHANUMERIC, NUMERIC }
    }
}
