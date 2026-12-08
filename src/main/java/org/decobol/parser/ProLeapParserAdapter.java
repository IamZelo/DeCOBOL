package org.decobol.parser;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.proleap.cobol.asg.runner.impl.CobolParserRunnerImpl;
import io.proleap.cobol.preprocessor.CobolPreprocessor.CobolSourceFormatEnum;
import io.proleap.cobol.asg.metamodel.data.datadescription.*;
import io.proleap.cobol.asg.params.impl.CobolParserParamsImpl;
import io.proleap.cobol.Cobol85Parser;
import org.antlr.v4.runtime.ParserRuleContext;

public final class ProLeapParserAdapter implements CobolAstParser {
    private static final Pattern SYNTAX = Pattern.compile("^syntax error in line (\\d+):(\\d+) (.*)$", Pattern.DOTALL);

    @Override
    public ParseResult parse(ParseRequest request) {
        return parseInternal(request, false).analysis();
    }

    @Override
    public AstResult parseAst(ParseRequest request) {
        return parseInternal(request, true);
    }

    private AstResult parseInternal(ParseRequest request, boolean ast) {
        var path = request.source();
        if (!Files.isRegularFile(path)) return new AstResult(failure(request, "SOURCE_NOT_FOUND", "Source file is missing or not a regular file", null), List.of());
        try {
            if (Files.size(path) == 0) return new AstResult(failure(request, "EMPTY_SOURCE", "Source file is empty", null), List.of());
            var format = CobolSourceFormatEnum.valueOf(request.format().name());
            var runner = new CobolParserRunnerImpl();
            var program = request.copybookDirectories().isEmpty() ? runner.analyzeFile(path.toFile(), format)
                    : analyzeWithCopybooks(runner, request, format);
            var units = new ArrayList<>(program.getCompilationUnits());
            units.sort(Comparator.comparingInt(u -> u.getCtx().getStart().getTokenIndex()));
            var names = units.stream().map(unit -> unit.getName()).toList();
            if (names.isEmpty()) return new AstResult(failure(request, "NO_COMPILATION_UNIT", "No compilation unit was parsed", null), List.of());
            var symbols = new ArrayList<WorkingStorageSymbol>();
            var diagnostics = new ArrayList<Diagnostic>();
            var symbolsByToken = new java.util.HashMap<Integer, WorkingStorageSymbol>();
            for (var unit : units) {
                inspectProcedure(path, unit.getCtx(), diagnostics);
                var data = unit.getProgramUnit().getDataDivision();
                if (data == null || data.getWorkingStorageSection() == null) continue;
                var entries = new ArrayList<>(data.getWorkingStorageSection().getDataDescriptionEntries());
                entries.sort(Comparator.comparingInt(e -> e.getCtx().getStart().getTokenIndex()));
                var identities = new IdentityHashMap<DataDescriptionEntry, String>();
                for (var entry : entries) {
                    var parent = entry.getParentDataDescriptionEntryGroup();
                    var parentId = parent == null ? unit.getName() : identities.get(parent);
                    if (parentId == null) {
                        issue(diagnostics, "UNRESOLVED_PARENT", span(path, entry));
                        parentId = unit.getName() + "/UNRESOLVED_PARENT";
                    }
                    String name = entry.getName() == null && entry instanceof DataDescriptionEntryGroup filler &&
                            Boolean.TRUE.equals(filler.getFiller()) ? "FILLER" : entry.getName();
                    String identity = parentId + "/" + name + "#" + symbols.size();
                    identities.put(entry, identity);
                    var group = entry instanceof DataDescriptionEntryGroup g ? g : null;
                    var condition = entry instanceof DataDescriptionEntryCondition c ? c : null;
                    String pic = group == null || group.getPictureClause() == null ? null : group.getPictureClause().getCtx().getText();
                    String value = group != null && group.getValueClause() != null ? group.getValueClause().getCtx().getText()
                            : condition != null && condition.getValueClause() != null ? condition.getValueClause().getCtx().getText() : null;
                    String usage = group == null || group.getUsageClause() == null ? null : group.getUsageClause().getCtx().getText();
                    var kind = condition != null ? WorkingStorageSymbol.Kind.CONDITION : group == null ? WorkingStorageSymbol.Kind.OTHER
                            : pic == null ? WorkingStorageSymbol.Kind.GROUP : WorkingStorageSymbol.Kind.ELEMENTARY;
                    var span = span(path, entry);
                    var picture = picture(pic);
                    if (group != null && group.getRedefinesClause() != null) issue(diagnostics, "REDEFINES_UNSUPPORTED", span);
                    if (group != null && !group.getOccursClauses().isEmpty()) issue(diagnostics, "OCCURS_UNSUPPORTED", span);
                    if (usage != null && !usage.toUpperCase().matches("USAGE(IS)?DISPLAY"))
                        issue(diagnostics, "USAGE_UNSUPPORTED", span);
                    if (pic != null && picture == null) issue(diagnostics, "PICTURE_UNSUPPORTED", span);
                    if (kind == WorkingStorageSymbol.Kind.OTHER || entry.getLevelNumber() == null ||
                            (entry.getLevelNumber() != 77 && entry.getLevelNumber() != 88 &&
                             (entry.getLevelNumber() < 1 || entry.getLevelNumber() > 49))) issue(diagnostics, "LEVEL_UNSUPPORTED", span);
                    var symbol = new WorkingStorageSymbol(name, entry.getLevelNumber() == null ? -1 : entry.getLevelNumber(),
                            symbols.size(), identity, parentId, kind, pic, picture, value, usage, span);
                    symbols.add(symbol);
                    symbolsByToken.put(entry.getCtx().getStart().getTokenIndex(), symbol);
                }
            }
            var roots = ast ? new ProLeapAstExtractor(path, symbols, symbolsByToken, diagnostics).extract(units.stream().map(u -> u.getCtx()).toList()) : List.<AstNode>of();
            return new AstResult(new ParseResult(diagnostics.isEmpty() ? ParseResult.Status.PARSED : ParseResult.Status.INCOMPLETE,
                    request.format(), names, diagnostics, symbols), roots);
        } catch (IOException e) {
            return new AstResult(failure(request, "SOURCE_IO", e.getMessage(), null), List.of());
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
            return new AstResult(failure(request, match.matches() ? "SYNTAX_ERROR" : "PARSER_ERROR", message, span), List.of());
        }
    }

    private static io.proleap.cobol.asg.metamodel.Program analyzeWithCopybooks(CobolParserRunnerImpl runner,
            ParseRequest request, CobolSourceFormatEnum format) throws IOException {
        var params = new CobolParserParamsImpl();
        var dirs = new ArrayList<java.io.File>();
        dirs.add(request.source().toAbsolutePath().getParent().toFile());
        request.copybookDirectories().forEach(dir -> dirs.add(dir.toFile()));
        params.setCopyBookDirectories(dirs);
        return runner.analyzeFile(request.source().toFile(), format, params);
    }

    private static ParseResult failure(ParseRequest request, String code, String message, SourceSpan span) {
        return new ParseResult(ParseResult.Status.INCOMPLETE, request.format(), List.of(),
                List.of(new Diagnostic(Diagnostic.Severity.ERROR, code, message, span)), List.of());
    }

    private static void issue(List<Diagnostic> diagnostics, String code, SourceSpan span) {
        diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR, code, code.replace('_', ' '), span));
    }

    private static void inspectProcedure(java.nio.file.Path path, ParserRuleContext ctx, List<Diagnostic> diagnostics) {
        if (ctx instanceof Cobol85Parser.CallStatementContext) issue(diagnostics, "CALL_UNSUPPORTED", span(path, ctx));
        else if (ctx instanceof Cobol85Parser.ReadStatementContext) issue(diagnostics, "READ_UNSUPPORTED", span(path, ctx));
        else if (ctx instanceof Cobol85Parser.GoToStatementContext) issue(diagnostics, "GO_TO_UNSUPPORTED", span(path, ctx));
        else if (ctx instanceof Cobol85Parser.ExecSqlStatementContext) issue(diagnostics, "EXEC_SQL_UNSUPPORTED", span(path, ctx));
        else if (ctx instanceof Cobol85Parser.ExecCicsStatementContext) issue(diagnostics, "EXEC_CICS_UNSUPPORTED", span(path, ctx));
        for (int i = 0; i < ctx.getChildCount(); i++)
            if (ctx.getChild(i) instanceof ParserRuleContext child) inspectProcedure(path, child, diagnostics);
    }

    private static SourceSpan span(java.nio.file.Path path, ParserRuleContext ctx) {
        var token = ctx.getStart();
        if (token == null || token.getLine() < 1 || token.getCharPositionInLine() < 0) return null;
        return new SourceSpan(path, new SourcePosition(token.getLine(), token.getCharPositionInLine() + 1), null, false);
    }

    private static SourceSpan span(java.nio.file.Path path, DataDescriptionEntry entry) {
        return span(path, entry.getCtx());
    }

    private static WorkingStorageSymbol.Picture picture(String raw) {
        if (raw == null) return null;
        String text = raw.toUpperCase().replaceFirst("^PIC(TURE)?(IS)?", "");
        boolean signed = text.startsWith("S");
        if (signed) text = text.substring(1);
        int[] counts = new int[2];
        int side = 0;
        char category = 0;
        for (int i = 0; i < text.length();) {
            char c = text.charAt(i++);
            if (c == 'V' && category == '9' && side == 0) { side = 1; continue; }
            if (c != 'X' && c != '9') return null;
            if (category == 0) category = c;
            if (c != category || (c == 'X' && (signed || side != 0))) return null;
            int count = 1;
            if (i < text.length() && text.charAt(i) == '(') {
                int end = text.indexOf(')', i);
                if (end < 0) return null;
                try { count = Integer.parseInt(text.substring(i + 1, end)); } catch (NumberFormatException e) { return null; }
                i = end + 1;
            }
            if (count < 1 || count > 10000) return null;
            counts[side] += count;
        }
        if (category == 0) return null;
        return new WorkingStorageSymbol.Picture(category == 'X' ? WorkingStorageSymbol.Picture.Category.ALPHANUMERIC
                : WorkingStorageSymbol.Picture.Category.NUMERIC, counts[0] + counts[1],
                category == '9' ? counts[0] + counts[1] : 0, counts[1], signed);
    }
}
