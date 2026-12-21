package org.decobol.parser;

import java.util.List;
import java.util.Map;

/** Normalized syntax only; this is neither the concrete parse tree nor typed IR. */
public record AstNode(String id, Kind kind, SourceSpan span, Map<String, String> attributes,
                      String symbolRef, Resolution resolution, Support support, List<AstNode> children) {
    public enum Kind {
        COMPILATION_UNIT, PROGRAM_UNIT, IDENTIFICATION_DIVISION, PROGRAM_ID, DATA_DIVISION, WORKING_STORAGE,
        DATA_DECLARATION, PROCEDURE_DIVISION, SECTION, PARAGRAPH, SENTENCE,
        DISPLAY, MOVE, ADD, SUBTRACT, COMPUTE, IF, THEN, ELSE, STOP_RUN, GOBACK, PERFORM, CALL,
        IDENTIFIER, NUMERIC_LITERAL, STRING_LITERAL, LITERAL, ARITHMETIC_EXPRESSION,
        RELATIONAL_CONDITION, BOOLEAN_CONDITION, OPAQUE_STATEMENT
    }
    public enum Resolution { NOT_APPLICABLE, RESOLVED, UNRESOLVED, AMBIGUOUS }
    public enum Support { EXTRACTED, OPAQUE, UNSUPPORTED_VARIANT }
    public AstNode {
        attributes = Map.copyOf(attributes);
        children = List.copyOf(children);
    }
}
