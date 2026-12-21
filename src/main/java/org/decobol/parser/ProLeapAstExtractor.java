package org.decobol.parser;

import io.proleap.cobol.Cobol85Parser;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.TerminalNode;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Converts selected ProLeap parse contexts to Decobol syntax nodes. */
final class ProLeapAstExtractor {
    private final Path source;
    private final List<WorkingStorageSymbol> symbols;
    private final Map<Integer, WorkingStorageSymbol> symbolsByToken;
    private final Map<Integer, String> programIdentitiesByToken;
    private final List<Diagnostic> diagnostics;
    private int nextId;
    private String currentProgramIdentity;

    ProLeapAstExtractor(Path source, List<WorkingStorageSymbol> symbols,
                        Map<Integer, WorkingStorageSymbol> symbolsByToken, Map<Integer, String> programIdentitiesByToken,
                        List<Diagnostic> diagnostics) {
        this.source = source; this.symbols = symbols; this.symbolsByToken = symbolsByToken;
        this.programIdentitiesByToken = programIdentitiesByToken; this.diagnostics = diagnostics;
    }

    List<AstNode> extract(List<? extends ParserRuleContext> units) {
        var roots = new ArrayList<AstNode>();
        for (var unit : units) roots.addAll(nodes(unit));
        return List.copyOf(roots);
    }

    private List<AstNode> nodes(ParserRuleContext ctx) {
        if (ctx instanceof Cobol85Parser.ProgramUnitContext) {
            String previous = currentProgramIdentity;
            currentProgramIdentity = programIdentitiesByToken.get(ctx.getStart().getTokenIndex());
            int id = nextId++;
            var result = children(ctx);
            var attrs = currentProgramIdentity == null ? Map.<String, String>of() :
                    Map.of("identity", currentProgramIdentity, "name",
                            ctx instanceof Cobol85Parser.ProgramUnitContext program && program.identificationDivision() != null &&
                            program.identificationDivision().programIdParagraph() != null &&
                            program.identificationDivision().programIdParagraph().programName() != null
                                    ? program.identificationDivision().programIdParagraph().programName().getText()
                                    : currentProgramIdentity);
            currentProgramIdentity = previous;
            return List.of(new AstNode("node-" + id, AstNode.Kind.PROGRAM_UNIT, span(ctx), attrs, null,
                    AstNode.Resolution.NOT_APPLICABLE, AstNode.Support.EXTRACTED, result));
        }
        if (ctx instanceof Cobol85Parser.StatementContext statement) {
            for (int i = 0; i < statement.getChildCount(); i++)
                if (statement.getChild(i) instanceof ParserRuleContext child) {
                    if (kind(child) != null) return nodes(child);
                }
            diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR, "AST_OPAQUE_STATEMENT",
                    "Statement form is not normalized", span(ctx)));
            return List.of(make(ctx, AstNode.Kind.OPAQUE_STATEMENT, Map.of("text", ctx.getText()),
                    null, AstNode.Resolution.NOT_APPLICABLE, AstNode.Support.OPAQUE, List.of()));
        }
        AstNode.Kind kind = kind(ctx);
        if (kind == null) return children(ctx);
        if (kind == AstNode.Kind.IDENTIFIER) return List.of(identifier((Cobol85Parser.IdentifierContext) ctx));
        if (kind == AstNode.Kind.DATA_DECLARATION) {
            var symbol = symbolsByToken.get(ctx.getStart().getTokenIndex());
            if (symbol == null) diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR, "AST_DECLARATION_UNRESOLVED",
                    "Declaration has no matching Decobol symbol", span(ctx)));
            return List.of(make(ctx, kind, Map.of("text", ctx.getText()), symbol == null ? null : symbol.identity(),
                    symbol == null ? AstNode.Resolution.UNRESOLVED : AstNode.Resolution.RESOLVED,
                    symbol == null ? AstNode.Support.UNSUPPORTED_VARIANT : AstNode.Support.EXTRACTED, List.of()));
        }
        if (kind == AstNode.Kind.LITERAL) kind = ctx instanceof Cobol85Parser.NumericLiteralContext ? AstNode.Kind.NUMERIC_LITERAL
                : ctx.getText().startsWith("'") || ctx.getText().startsWith("\"") ? AstNode.Kind.STRING_LITERAL : AstNode.Kind.LITERAL;
        int id = nextId++;
        var children = ctx instanceof Cobol85Parser.MoveStatementContext ? List.<AstNode>of() : children(ctx);
        if (ctx instanceof Cobol85Parser.MoveStatementContext move) {
            if (move.moveToStatement() != null) {
                var assigned = new ArrayList<AstNode>();
                for (var child : nodes(move.moveToStatement().moveToSendingArea())) assigned.add(withRole(child, "source"));
                for (var target : move.moveToStatement().identifier())
                    for (var child : nodes(target)) assigned.add(withRole(child, "target"));
                children = List.copyOf(assigned);
            } else diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR, "AST_MOVE_VARIANT_UNSUPPORTED",
                    "MOVE variant is not normalized", span(ctx)));
        }
        if (ctx instanceof Cobol85Parser.PerformStatementContext perform)
            diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR, "AST_PERFORM_VARIANT_UNVERIFIED",
                    perform.performInlineStatement() != null ? "Inline PERFORM semantics unverified" : "Procedure PERFORM semantics unverified", span(ctx)));
        var attrs = switch (kind) {
            case PROGRAM_ID, SECTION, PARAGRAPH, NUMERIC_LITERAL, STRING_LITERAL, LITERAL, CALL, PERFORM -> Map.of("text", ctx.getText());
            default -> Map.<String, String>of();
        };
        if (ctx instanceof Cobol85Parser.ProgramIdParagraphContext programId && programId.programName() != null)
            attrs = Map.of("text", ctx.getText(), "name", programId.programName().getText());
        if (ctx instanceof Cobol85Parser.CallStatementContext call) {
            var callAttrs = new java.util.LinkedHashMap<String, String>();
            callAttrs.put("text", ctx.getText());
            if (call.literal() != null) { callAttrs.put("targetKind", "LITERAL"); callAttrs.put("targetExpression", call.literal().getText()); }
            else if (call.identifier() != null) { callAttrs.put("targetKind", "DYNAMIC"); callAttrs.put("targetExpression", call.identifier().getText()); }
            if (call.callUsingPhrase() != null) callAttrs.put("usingText", call.callUsingPhrase().getText());
            if (call.callGivingPhrase() != null) callAttrs.put("givingText", call.callGivingPhrase().getText());
            attrs = callAttrs;
        }
        if (ctx instanceof Cobol85Parser.DisplayStatementContext display) {
            var displayAttrs = new java.util.LinkedHashMap<String, String>();
            if (display.displayAt() != null) displayAttrs.put("at", display.displayAt().getText());
            if (display.displayUpon() != null) displayAttrs.put("upon", display.displayUpon().getText());
            if (display.displayWith() != null) displayAttrs.put("with", display.displayWith().getText());
            attrs = displayAttrs;
            if (!displayAttrs.isEmpty()) diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR,
                    "AST_DISPLAY_VARIANT_UNVERIFIED", "DISPLAY modifiers or destination are not supported", span(ctx)));
        }
        if (ctx instanceof Cobol85Parser.StopStatementContext stop && (stop.RUN() == null || stop.literal() != null)) {
            attrs = Map.of("variant", ctx.getText());
            diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR, "AST_STOP_VARIANT_UNVERIFIED",
                    "Only plain STOP RUN is supported", span(ctx)));
        }
        var support = kind == AstNode.Kind.CALL || kind == AstNode.Kind.PERFORM ||
                (kind == AstNode.Kind.DISPLAY && !attrs.isEmpty()) ||
                (kind == AstNode.Kind.STOP_RUN && !attrs.isEmpty()) ||
                (kind == AstNode.Kind.MOVE && ctx instanceof Cobol85Parser.MoveStatementContext m && m.moveToStatement() == null)
                ? AstNode.Support.UNSUPPORTED_VARIANT : AstNode.Support.EXTRACTED;
        return List.of(new AstNode("node-" + id, kind, span(ctx), attrs, null,
                AstNode.Resolution.NOT_APPLICABLE, support, children));
    }

    private AstNode withRole(AstNode node, String role) {
        var attrs = new java.util.HashMap<>(node.attributes());
        attrs.put("role", role);
        return new AstNode(node.id(), node.kind(), node.span(), attrs, node.symbolRef(), node.resolution(), node.support(), node.children());
    }

    private AstNode identifier(Cobol85Parser.IdentifierContext ctx) {
        var tokens = new ArrayList<String>();
        terminals(ctx, tokens);
        var names = tokens.stream().filter(t -> !t.equalsIgnoreCase("OF") && !t.equalsIgnoreCase("IN")).toList();
        String name = names.isEmpty() ? ctx.getText() : names.getFirst();
        var candidates = symbols.stream().filter(s -> currentProgramIdentity != null &&
                s.identity().startsWith(currentProgramIdentity + "/") && s.name() != null && s.name().equalsIgnoreCase(name)).toList();
        if (names.size() > 1) candidates = candidates.stream().filter(s -> {
            String identity = s.parentIdentity().toUpperCase(Locale.ROOT);
            for (int i = 1; i < names.size(); i++) if (!identity.contains("/" + names.get(i).toUpperCase(Locale.ROOT) + "#")) return false;
            return true;
        }).toList();
        var resolution = candidates.size() == 1 ? AstNode.Resolution.RESOLVED
                : candidates.isEmpty() ? AstNode.Resolution.UNRESOLVED : AstNode.Resolution.AMBIGUOUS;
        if (resolution != AstNode.Resolution.RESOLVED) diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR,
                resolution == AstNode.Resolution.AMBIGUOUS ? "AMBIGUOUS_IDENTIFIER" : "UNRESOLVED_IDENTIFIER",
                "Identifier " + ctx.getText() + " is " + resolution.name().toLowerCase(Locale.ROOT), span(ctx)));
        return make(ctx, AstNode.Kind.IDENTIFIER, Map.of("text", ctx.getText(), "name", name),
                candidates.size() == 1 ? candidates.getFirst().identity() : null, resolution,
                resolution == AstNode.Resolution.RESOLVED ? AstNode.Support.EXTRACTED : AstNode.Support.UNSUPPORTED_VARIANT,
                List.of());
    }

    private void terminals(ParserRuleContext ctx, List<String> out) {
        for (int i = 0; i < ctx.getChildCount(); i++) {
            var child = ctx.getChild(i);
            if (child instanceof TerminalNode terminal) out.add(terminal.getText());
            else if (child instanceof ParserRuleContext rule) terminals(rule, out);
        }
    }

    private List<AstNode> children(ParserRuleContext ctx) {
        var result = new ArrayList<AstNode>();
        for (int i = 0; i < ctx.getChildCount(); i++)
            if (ctx.getChild(i) instanceof ParserRuleContext child) result.addAll(nodes(child));
        return List.copyOf(result);
    }

    private AstNode make(ParserRuleContext ctx, AstNode.Kind kind, Map<String, String> attrs,
                         String symbol, AstNode.Resolution resolution, AstNode.Support support, List<AstNode> children) {
        return new AstNode("node-" + nextId++, kind, span(ctx), attrs, symbol, resolution, support, children);
    }

    private SourceSpan span(ParserRuleContext ctx) {
        var token = ctx.getStart();
        return token == null || token.getLine() < 1 || token.getCharPositionInLine() < 0 ? null
                : new SourceSpan(source, new SourcePosition(token.getLine(), token.getCharPositionInLine() + 1), null, false);
    }

    private AstNode.Kind kind(ParserRuleContext c) {
        if (c instanceof Cobol85Parser.CompilationUnitContext) return AstNode.Kind.COMPILATION_UNIT;
        if (c instanceof Cobol85Parser.IdentificationDivisionContext) return AstNode.Kind.IDENTIFICATION_DIVISION;
        if (c instanceof Cobol85Parser.ProgramIdParagraphContext) return AstNode.Kind.PROGRAM_ID;
        if (c instanceof Cobol85Parser.DataDivisionContext) return AstNode.Kind.DATA_DIVISION;
        if (c instanceof Cobol85Parser.WorkingStorageSectionContext) return AstNode.Kind.WORKING_STORAGE;
        if (c instanceof Cobol85Parser.DataDescriptionEntryContext) return AstNode.Kind.DATA_DECLARATION;
        if (c instanceof Cobol85Parser.ProcedureDivisionContext) return AstNode.Kind.PROCEDURE_DIVISION;
        if (c instanceof Cobol85Parser.ProcedureSectionContext) return AstNode.Kind.SECTION;
        if (c instanceof Cobol85Parser.ParagraphContext) return AstNode.Kind.PARAGRAPH;
        if (c instanceof Cobol85Parser.SentenceContext) return AstNode.Kind.SENTENCE;
        if (c instanceof Cobol85Parser.DisplayStatementContext) return AstNode.Kind.DISPLAY;
        if (c instanceof Cobol85Parser.MoveStatementContext) return AstNode.Kind.MOVE;
        if (c instanceof Cobol85Parser.AddStatementContext) return AstNode.Kind.ADD;
        if (c instanceof Cobol85Parser.SubtractStatementContext) return AstNode.Kind.SUBTRACT;
        if (c instanceof Cobol85Parser.ComputeStatementContext) return AstNode.Kind.COMPUTE;
        if (c instanceof Cobol85Parser.IfStatementContext) return AstNode.Kind.IF;
        if (c instanceof Cobol85Parser.IfThenContext) return AstNode.Kind.THEN;
        if (c instanceof Cobol85Parser.IfElseContext) return AstNode.Kind.ELSE;
        if (c instanceof Cobol85Parser.StopStatementContext) return AstNode.Kind.STOP_RUN;
        if (c instanceof Cobol85Parser.GobackStatementContext) return AstNode.Kind.GOBACK;
        if (c instanceof Cobol85Parser.PerformStatementContext) return AstNode.Kind.PERFORM;
        if (c instanceof Cobol85Parser.CallStatementContext) return AstNode.Kind.CALL;
        if (c instanceof Cobol85Parser.IdentifierContext) return AstNode.Kind.IDENTIFIER;
        if (c instanceof Cobol85Parser.NumericLiteralContext || c instanceof Cobol85Parser.LiteralContext) return AstNode.Kind.LITERAL;
        if (c instanceof Cobol85Parser.ArithmeticExpressionContext) return AstNode.Kind.ARITHMETIC_EXPRESSION;
        if (c instanceof Cobol85Parser.RelationConditionContext) return AstNode.Kind.RELATIONAL_CONDITION;
        if (c instanceof Cobol85Parser.ConditionContext) return AstNode.Kind.BOOLEAN_CONDITION;
        return null;
    }
}
