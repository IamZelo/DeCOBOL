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
import org.antlr.v4.runtime.misc.Interval;

public final class ProLeapParserAdapter implements CobolAstParser {
    private static final Pattern SYNTAX = Pattern.compile("^syntax error in line (\\d+):(\\d+) (.*)$", Pattern.DOTALL);
    private record ProgramScope(Cobol85Parser.ProgramUnitContext ctx, String identity) {}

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
            var programUnits = units.stream().flatMap(unit -> unit.getProgramUnits().stream())
                    .sorted(Comparator.comparingInt(unit -> unit.getCtx().getStart().getTokenIndex())).toList();
            if (programUnits.isEmpty()) return new AstResult(failure(request, "NO_COMPILATION_UNIT", "No compilation unit was parsed", null), List.of());
            var symbols = new ArrayList<WorkingStorageSymbol>();
            var diagnostics = new ArrayList<Diagnostic>();
            var symbolsByToken = new java.util.HashMap<Integer, WorkingStorageSymbol>();
            var names = new ArrayList<String>();
            var seenNames = new java.util.HashMap<String, Integer>();
            var scopes = new ArrayList<ProgramScope>();
            var programIdentitiesByToken = new java.util.HashMap<Integer, String>();
            for (var unit : programUnits) {
                var ctx = (Cobol85Parser.ProgramUnitContext) unit.getCtx();
                var programId = ctx.identificationDivision() == null ? null : ctx.identificationDivision().programIdParagraph();
                String programName = programId == null || programId.programName() == null ? null : programId.programName().getText();
                if (programName == null || programName.isBlank()) {
                    issue(diagnostics, "PROGRAM_ID_UNAVAILABLE", span(path, ctx));
                    programName = "UNRESOLVED_PROGRAM_" + names.size();
                }
                names.add(programName);
                int duplicate = seenNames.merge(programName.toUpperCase(java.util.Locale.ROOT), 1, Integer::sum);
                if (duplicate > 1) issue(diagnostics, "DUPLICATE_PROGRAM_ID", span(path, programId == null ? ctx : programId));
                String programIdentity = duplicate == 1 ? programName : programName + "#" + (duplicate - 1);
                scopes.add(new ProgramScope(ctx, programIdentity));
                programIdentitiesByToken.put(ctx.getStart().getTokenIndex(), programIdentity);
                if (ctx.procedureDivision() != null) inspectProcedure(path, ctx.procedureDivision(), diagnostics);
                var data = unit.getDataDivision();
                if (data == null || data.getWorkingStorageSection() == null) continue;
                var entries = new ArrayList<>(data.getWorkingStorageSection().getDataDescriptionEntries());
                entries.sort(Comparator.comparingInt(e -> e.getCtx().getStart().getTokenIndex()));
                var identities = new IdentityHashMap<DataDescriptionEntry, String>();
                for (var entry : entries) {
                    var parent = entry.getParentDataDescriptionEntryGroup();
                    var parentId = parent == null ? programIdentity : identities.get(parent);
                    if (parentId == null) {
                        issue(diagnostics, "UNRESOLVED_PARENT", span(path, entry));
                        parentId = programIdentity + "/UNRESOLVED_PARENT";
                    }
                    String name = entry.getName() == null && entry instanceof DataDescriptionEntryGroup filler &&
                            Boolean.TRUE.equals(filler.getFiller()) ? "FILLER" : entry.getName();
                    String identity = parentId + "/" + name + "#" + symbols.size();
                    identities.put(entry, identity);
                    var group = entry instanceof DataDescriptionEntryGroup g ? g : null;
                    var condition = entry instanceof DataDescriptionEntryCondition c ? c : null;
                    String pic = group == null || group.getPictureClause() == null ? null : clauseText(group.getPictureClause().getCtx());
                    String value = group != null && group.getValueClause() != null ? clauseText(group.getValueClause().getCtx())
                            : condition != null && condition.getValueClause() != null ? clauseText(condition.getValueClause().getCtx()) : null;
                    String usage = group == null || group.getUsageClause() == null ? null : clauseText(group.getUsageClause().getCtx());
                    var kind = condition != null ? WorkingStorageSymbol.Kind.CONDITION : group == null ? WorkingStorageSymbol.Kind.OTHER
                            : group.getPictureClause() == null ? WorkingStorageSymbol.Kind.GROUP : WorkingStorageSymbol.Kind.ELEMENTARY;
                    var span = span(path, entry);
                    var unsupported = new ArrayList<String>();
                    if (group != null && group.getPictureClause() != null && pic == null) flag(diagnostics, unsupported, "CLAUSE_TEXT_UNAVAILABLE", span);
                    if ((group != null && group.getValueClause() != null || condition != null && condition.getValueClause() != null) && value == null)
                        flag(diagnostics, unsupported, "CLAUSE_TEXT_UNAVAILABLE", span);
                    if (group != null && group.getUsageClause() != null && usage == null) flag(diagnostics, unsupported, "CLAUSE_TEXT_UNAVAILABLE", span);
                    var picture = group == null || group.getPictureClause() == null ? null
                            : picture(group.getPictureClause().getPictureString());
                    if (group != null && group.getRedefinesClause() != null) flag(diagnostics, unsupported, "REDEFINES_UNSUPPORTED", span);
                    if (group != null && !group.getOccursClauses().isEmpty()) flag(diagnostics, unsupported, "OCCURS_UNSUPPORTED", span);
                    if (usage != null && !usage.toUpperCase().replaceAll("\\s+", "").matches("USAGE(IS)?DISPLAY"))
                        flag(diagnostics, unsupported, "USAGE_UNSUPPORTED", span);
                    if (pic != null && picture == null) flag(diagnostics, unsupported, "PICTURE_UNSUPPORTED", span);
                    if (kind == WorkingStorageSymbol.Kind.OTHER || entry.getLevelNumber() == null ||
                            (entry.getLevelNumber() != 77 && entry.getLevelNumber() != 88 &&
                             (entry.getLevelNumber() < 1 || entry.getLevelNumber() > 49))) flag(diagnostics, unsupported, "LEVEL_UNSUPPORTED", span);
                    var symbol = new WorkingStorageSymbol(name, entry.getLevelNumber() == null ? -1 : entry.getLevelNumber(),
                            symbols.size(), identity, parentId, kind, pic, picture, value, usage, span,
                            group != null && group.getValueClause() != null ? literalValue(group.getValueClause().getCtx())
                                    : condition != null && condition.getValueClause() != null
                                            ? literalValue(condition.getValueClause().getCtx()) : null, unsupported);
                    symbols.add(symbol);
                    symbolsByToken.put(entry.getCtx().getStart().getTokenIndex(), symbol);
                }
            }
            for (var scope : scopes) detectFirstDisplayImplicitInitialization(path, scope, symbols, diagnostics);
            var roots = ast ? new ProLeapAstExtractor(path, symbols, symbolsByToken, programIdentitiesByToken, diagnostics)
                    .extract(units.stream().map(u -> u.getCtx()).toList()) : List.<AstNode>of();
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
    private static void flag(List<Diagnostic> diagnostics, List<String> unsupported, String code, SourceSpan span) {
        issue(diagnostics, code, span);
        if (!unsupported.contains(code)) unsupported.add(code);
    }

    /** Token indexes refer to ProLeap's preprocessed input, never to verified original-source text. */
    private static String clauseText(ParserRuleContext ctx) {
        var start = ctx.getStart(); var stop = ctx.getStop();
        if (start == null || stop == null || start.getInputStream() == null ||
                start.getInputStream() != stop.getInputStream() || start.getStartIndex() < 0 ||
                stop.getStopIndex() < start.getStartIndex()) return null;
        return start.getInputStream().getText(Interval.of(start.getStartIndex(), stop.getStopIndex()));
    }

    private static WorkingStorageSymbol.ValueLiteral literalValue(ParserRuleContext ctx) {
        if (!(ctx instanceof Cobol85Parser.DataValueClauseContext clause) || clause.dataValueInterval().size() != 1) return null;
        var interval = clause.dataValueInterval(0);
        if (interval.dataValueIntervalTo() != null || interval.dataValueIntervalFrom() == null) return null;
        var literal = interval.dataValueIntervalFrom().literal();
        if (literal == null) return null;
        if (literal.numericLiteral() != null) {
            String lexeme = literal.numericLiteral().getText();
            return new WorkingStorageSymbol.ValueLiteral(WorkingStorageSymbol.ValueLiteral.Category.NUMERIC, lexeme, lexeme);
        }
        if (literal.NONNUMERICLITERAL() == null) return null;
        String lexeme = literal.NONNUMERICLITERAL().getText();
        if (lexeme.length() < 2 || !(lexeme.charAt(0) == '\'' || lexeme.charAt(0) == '"') ||
                lexeme.charAt(0) != lexeme.charAt(lexeme.length() - 1)) return null;
        char quote = lexeme.charAt(0);
        String inside = lexeme.substring(1, lexeme.length() - 1);
        String value = inside.replace("" + quote + quote, "" + quote);
        return new WorkingStorageSymbol.ValueLiteral(WorkingStorageSymbol.ValueLiteral.Category.ALPHANUMERIC, lexeme, value);
    }

    /** Proven only for a first executable DISPLAY; later reads need control/data flow analysis. */
    private static void detectFirstDisplayImplicitInitialization(java.nio.file.Path path, ProgramScope scope,
            List<WorkingStorageSymbol> symbols, List<Diagnostic> diagnostics) {
        var procedure = scope.ctx().procedureDivision();
        if (procedure == null) return;
        var first = firstStatement(procedure);
        if (first == null || first.displayStatement() == null) return;
        var identifiers = new ArrayList<Cobol85Parser.IdentifierContext>();
        collectIdentifiers(first.displayStatement(), identifiers);
        var reported = new java.util.HashSet<String>();
        for (var identifier : identifiers) {
            var candidates = symbols.stream().filter(s -> s.identity().startsWith(scope.identity() + "/") &&
                    s.name() != null && s.name().equalsIgnoreCase(identifier.getText())).toList();
            if (candidates.size() != 1) continue;
            var symbol = candidates.getFirst();
            if (symbol.kind() != WorkingStorageSymbol.Kind.ELEMENTARY || symbol.picture() == null ||
                    symbol.rawValue() != null || !reported.add(symbol.identity())) continue;
            String parent = symbol.parentIdentity();
            boolean groupValue = false;
            while (parent != null) {
                String identity = parent;
                var ancestor = symbols.stream().filter(s -> s.identity().equals(identity)).findFirst();
                if (ancestor.isEmpty()) break;
                if (ancestor.get().rawValue() != null) { groupValue = true; break; }
                parent = ancestor.get().parentIdentity();
            }
            if (!groupValue) diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR,
                    "IMPLICIT_INITIAL_VALUE_UNVERIFIED",
                    "First DISPLAY reads " + symbol.name() + " without VALUE; GnuCOBOL default initialization is the selected oracle, but source-dialect behavior is unverified",
                    span(path, identifier)));
        }
    }

    private static Cobol85Parser.StatementContext firstStatement(ParserRuleContext ctx) {
        if (ctx instanceof Cobol85Parser.StatementContext statement) return statement;
        for (int i = 0; i < ctx.getChildCount(); i++)
            if (ctx.getChild(i) instanceof ParserRuleContext child) {
                var found = firstStatement(child);
                if (found != null) return found;
            }
        return null;
    }

    private static void collectIdentifiers(ParserRuleContext ctx, List<Cobol85Parser.IdentifierContext> out) {
        if (ctx instanceof Cobol85Parser.IdentifierContext identifier) { out.add(identifier); return; }
        for (int i = 0; i < ctx.getChildCount(); i++)
            if (ctx.getChild(i) instanceof ParserRuleContext child) collectIdentifiers(child, out);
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
