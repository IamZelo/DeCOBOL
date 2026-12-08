package org.decobol.project;

import io.proleap.cobol.Cobol85PreprocessorLexer;
import io.proleap.cobol.Cobol85PreprocessorParser;
import io.proleap.cobol.Cobol85PreprocessorBaseListener;
import io.proleap.cobol.asg.params.impl.CobolParserParamsImpl;
import io.proleap.cobol.preprocessor.CobolPreprocessor.CobolSourceFormatEnum;
import io.proleap.cobol.preprocessor.sub.line.reader.impl.CobolLineReaderImpl;
import io.proleap.cobol.preprocessor.sub.line.rewriter.impl.CobolLineIndicatorProcessorImpl;
import io.proleap.cobol.preprocessor.sub.line.rewriter.impl.CobolInlineCommentEntriesNormalizerImpl;
import io.proleap.cobol.preprocessor.sub.line.rewriter.impl.CobolCommentEntriesMarkerImpl;
import io.proleap.cobol.preprocessor.sub.line.writer.impl.CobolLineWriterImpl;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.tree.ParseTreeWalker;
import org.decobol.parser.SourceFormat;
import org.decobol.parser.SourcePosition;
import org.decobol.parser.SourceSpan;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Reads original COPY directives with ProLeap's own line normalization and preprocessor grammar, without expansion. */
final class CopyDirectiveScanner {
    record Directive(String expression, boolean replacing, boolean qualifiedLibrary, SourceSpan span) {}

    List<Directive> scan(Path path, String source, SourceFormat format) {
        var params = new CobolParserParamsImpl();
        var parserFormat = CobolSourceFormatEnum.valueOf(format.name());
        var lines = new CobolLineReaderImpl().processLines(source, parserFormat, params);
        lines = new CobolLineIndicatorProcessorImpl().processLines(lines);
        lines = new CobolInlineCommentEntriesNormalizerImpl().processLines(lines);
        lines = new CobolCommentEntriesMarkerImpl().processLines(lines);
        var normalized = new CobolLineWriterImpl().serialize(lines);
        var lexer = new Cobol85PreprocessorLexer(CharStreams.fromString(normalized));
        var parser = new Cobol85PreprocessorParser(new CommonTokenStream(lexer));
        var found = new ArrayList<Directive>();
        var tree = parser.startRule();
        if (parser.getNumberOfSyntaxErrors() > 0) throw new IllegalArgumentException("COPY preprocessor syntax errors: " + parser.getNumberOfSyntaxErrors());
        ParseTreeWalker.DEFAULT.walk(new Cobol85PreprocessorBaseListener() {
            @Override public void enterCopyStatement(Cobol85PreprocessorParser.CopyStatementContext ctx) {
                var copy = ctx.copySource();
                var token = ctx.getStart();
                SourceSpan span = token == null || token.getLine() < 1 ? null : new SourceSpan(path,
                        new SourcePosition(token.getLine(), token.getCharPositionInLine() + 1), null, false);
                String expression = copy.literal() != null ? copy.literal().getText()
                        : copy.cobolWord() != null ? copy.cobolWord().getText()
                        : copy.filename() != null ? copy.filename().getText() : copy.getText();
                found.add(new Directive(expression, !ctx.replacingPhrase().isEmpty(), copy.copyLibrary() != null, span));
            }
        }, tree);
        return List.copyOf(found);
    }
}
