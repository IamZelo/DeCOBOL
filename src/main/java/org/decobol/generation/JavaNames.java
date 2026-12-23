package org.decobol.generation;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.decobol.ir.IrDeclaration;

/** Allocates names by qualified symbol identity, never by unqualified COBOL name. */
public final class JavaNames {
    private static final Set<String> RESERVED = Set.of("abstract", "assert", "boolean", "break", "byte", "case",
            "catch", "char", "class", "const", "continue", "default", "do", "double", "else", "enum", "extends",
            "final", "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int", "interface",
            "long", "native", "new", "package", "private", "protected", "public", "return", "short", "static",
            "strictfp", "super", "switch", "synchronized", "this", "throw", "throws", "transient", "try", "void",
            "volatile", "while", "true", "false", "null", "var", "yield", "record", "sealed", "permits", "non-sealed");
    private final Map<String, String> byIdentity = new HashMap<>();
    private final Set<String> used = new HashSet<>();

    public static String className(String cobolName) {
        String base = normalize(cobolName);
        return "Cobol_" + Character.toUpperCase(base.charAt(0)) + base.substring(1);
    }
    public String allocate(IrDeclaration declaration) {
        return byIdentity.computeIfAbsent(declaration.symbolId(), ignored -> {
            String base = normalize(declaration.name());
            if (RESERVED.contains(base)) base += "_";
            String candidate = base;
            for (int suffix = 2; used.contains(candidate); suffix++) candidate = base + "_" + suffix;
            used.add(candidate); return candidate;
        });
    }
    public String get(String symbolId) { return byIdentity.get(symbolId); }
    private static String normalize(String value) {
        if (value == null || value.isBlank()) return "item";
        var out = new StringBuilder(); boolean upper = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (!Character.isLetterOrDigit(c) || c > 127) { upper = true; continue; }
            char lower = Character.toLowerCase(c);
            if (out.isEmpty() && !Character.isJavaIdentifierStart(lower)) out.append('_');
            out.append(upper && !out.isEmpty() ? Character.toUpperCase(lower) : lower); upper = false;
        }
        return out.isEmpty() ? "item" : out.toString();
    }
}
