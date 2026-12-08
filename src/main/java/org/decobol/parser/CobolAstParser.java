package org.decobol.parser;

public interface CobolAstParser extends CobolSourceParser {
    AstResult parseAst(ParseRequest request);
}
