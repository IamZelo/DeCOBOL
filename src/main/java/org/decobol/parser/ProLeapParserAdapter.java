package org.decobol.parser;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.proleap.cobol.asg.runner.impl.CobolParserRunnerImpl;
import io.proleap.cobol.preprocessor.CobolPreprocessor.CobolSourceFormatEnum;

public final class ProLeapParserAdapter implements CobolSourceParser {
    private static final Pattern SYNTAX = Pattern.compile("^syntax error in line (\\d+):(\\d+) (.*)$", Pattern.DOTALL);

    @Override
    public ParseResult parse(ParseRequest request) {
        var path = request.source();
        if (!Files.isRegularFile(path)) return failure(request, "SOURCE_NOT_FOUND", "Source file is missing or not a regular file", null);
        try {
            if (Files.size(path) == 0) return failure(request, "EMPTY_SOURCE", "Source file is empty", null);
            var format = CobolSourceFormatEnum.valueOf(request.format().name());
            var program = new CobolParserRunnerImpl().analyzeFile(path.toFile(), format);
            var names = program.getCompilationUnits().stream().map(unit -> unit.getName()).sorted().toList();
            if (names.isEmpty()) return failure(request, "NO_COMPILATION_UNIT", "No compilation unit was parsed", null);
            return new ParseResult(ParseResult.Status.PARSED, request.format(), names, List.of());
        } catch (IOException e) {
            return failure(request, "SOURCE_IO", e.getMessage(), null);
        } catch (RuntimeException e) {
            var message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            Matcher match = SYNTAX.matcher(message);
            SourceSpan span = null;
            if (match.matches()) {
                // ProLeap reports a zero-based column in preprocessed text. Original mapping is unverified.
                span = new SourceSpan(path, new SourcePosition(Integer.parseInt(match.group(1)),
                        Integer.parseInt(match.group(2)) + 1), null, false);
                message = match.group(3);
            }
            return failure(request, match.matches() ? "SYNTAX_ERROR" : "PARSER_ERROR", message, span);
        }
    }

    private static ParseResult failure(ParseRequest request, String code, String message, SourceSpan span) {
        return new ParseResult(ParseResult.Status.INCOMPLETE, request.format(), List.of(),
                List.of(new Diagnostic(Diagnostic.Severity.ERROR, code, message, span)));
    }
}
