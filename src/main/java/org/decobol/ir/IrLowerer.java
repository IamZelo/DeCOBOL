package org.decobol.ir;

import java.math.BigDecimal;
import java.util.*;
import org.decobol.parser.*;

/** Converts one existing AST/semantic result; never invokes the parser. */
public final class IrLowerer {
    public static final String FIXED_REFERENCE_PROFILE = "GNUCOBOL_3_2_DEFAULT_FIXED";

    public IrResult lower(ParseRequest request, AstResult ast) {
        String source = request.source().normalize().toString();
        var diagnostics = new ArrayList<>(ast.analysis().diagnostics());
        var programs = new ArrayList<IrProgram>();
        var declarations = new ArrayList<IrDeclaration>();
        var symbols = ast.analysis().symbols();
        var symbolById = new LinkedHashMap<String, WorkingStorageSymbol>();
        symbols.forEach(s -> symbolById.put(s.identity(), s));
        var declarationAstIds = new HashMap<String, String>();
        for (var root : ast.roots()) for (var node : descendants(root))
            if (node.kind() == AstNode.Kind.DATA_DECLARATION && node.symbolRef() != null)
                declarationAstIds.put(node.symbolRef(), node.id());
        var programNodes = new ArrayList<AstNode>();
        for (var root : ast.roots()) for (var node : descendants(root))
            if (node.kind() == AstNode.Kind.PROGRAM_UNIT) programNodes.add(node);
        int ordinal = 0;
        for (var programNode : programNodes) {
            String name = programNode.attributes().get("name");
            String rootIdentity = programNode.attributes().get("identity");
            if (name == null || rootIdentity == null) {
                diagnostics.add(error("IR_PROGRAM_ID_UNRESOLVED", "Program identity unavailable", programNode.span()));
                continue;
            }
            String programId = "program:" + source + "#" + ordinal++ + ":" + rootIdentity;
            var programOrigin = origin(source, programId, programNode, null);
            var ownSymbols = symbols.stream().filter(s -> s.identity().startsWith(rootIdentity + "/")).toList();
            var ownDeclarations = new ArrayList<String>();
            for (var symbol : ownSymbols) {
                String id = "decl:" + symbol.identity();
                ownDeclarations.add(id);
                String astId = declarationAstIds.get(symbol.identity());
                var declarationOrigin = new IrOrigin(source, programId, astId, symbol.identity(), symbol.span(), false);
                IrType type = typeOf(symbol, ownSymbols, symbolById);
                IrInitialization initialization = initializationOf(symbol, declarationOrigin, type);
                if (type instanceof IrType.Unsupported)
                    diagnostics.add(error("IR_TYPE_UNSUPPORTED", "Declaration type is unsupported: " + symbol.identity(), symbol.span()));
                if (initialization instanceof IrInitialization.Unsupported || initialization instanceof IrInitialization.Unresolved)
                    diagnostics.add(error("IR_INITIALIZER_UNSUPPORTED", "Initializer is unsupported or unresolved: " + symbol.identity(), symbol.span()));
                declarations.add(new IrDeclaration(id, programId, symbol.identity(), symbol.name(), symbol.level(),
                        symbol.order(), symbol.parentIdentity().equals(rootIdentity) ? null : symbol.parentIdentity(),
                        type, initialization, symbol.rawPicture(), symbol.rawValue(), symbol.usage(),
                        declarationOrigin, symbol.unsupportedFeatures()));
            }
            var declarationsBySymbol = new HashMap<String, IrDeclaration>();
            declarations.stream().filter(d -> d.programId().equals(programId))
                    .forEach(d -> declarationsBySymbol.put(d.symbolId(), d));
            var operations = new ArrayList<IrOperation>();
            for (var node : ownedNodes(programNode)) {
                if (node.kind() == AstNode.Kind.DISPLAY) operations.add(display(source, programId, node,
                        declarationsBySymbol, diagnostics));
                else if (node.kind() == AstNode.Kind.STOP_RUN)
                    operations.add(node.support() == AstNode.Support.EXTRACTED && node.attributes().isEmpty()
                            ? new IrOperation.StopRun("op:" + node.id(), origin(source, programId, node, null))
                            : unsupported(source, programId, node, "STOP variant semantics are unverified"));
                else if (statement(node.kind())) operations.add(unsupported(source, programId, node,
                        "Execution semantics are outside the P2-01 subset"));
            }
            for (var operation : operations) if (operation instanceof IrOperation.Unsupported unsupported)
                diagnostics.add(error("IR_OPERATION_UNSUPPORTED", unsupported.statementKind() + ": " + unsupported.reason(),
                        unsupported.origin().span()));
            programs.add(new IrProgram(programId, name, programOrigin, ownDeclarations, operations));
        }
        String profile = request.format() == SourceFormat.FIXED ? FIXED_REFERENCE_PROFILE : "UNVERIFIED";
        if (request.format() != SourceFormat.FIXED)
            diagnostics.add(error("IR_REFERENCE_PROFILE_UNVERIFIED", "Executable oracle profile is verified only for FIXED", null));
        var validation = new IrValidator().validate(source, programs, declarations);
        diagnostics.addAll(validation);
        boolean supported = validation.isEmpty() && diagnostics.isEmpty() &&
                declarations.stream().allMatch(d -> !(d.type() instanceof IrType.Unsupported) &&
                        !(d.initialization() instanceof IrInitialization.Unsupported) &&
                        !(d.initialization() instanceof IrInitialization.Unresolved)) &&
                programs.stream().flatMap(p -> p.operations().stream()).noneMatch(o -> o instanceof IrOperation.Unsupported);
        return new IrResult(source, request.format(), profile, programs, declarations,
                validation.isEmpty() ? IrResult.StructuralStatus.VALID : IrResult.StructuralStatus.INVALID,
                supported ? IrResult.SupportStatus.SUPPORTED_SUBSET : IrResult.SupportStatus.INCOMPLETE,
                diagnostics);
    }

    private static IrType typeOf(WorkingStorageSymbol symbol, List<WorkingStorageSymbol> own,
                                 Map<String, WorkingStorageSymbol> all) {
        var reasons = new ArrayList<>(symbol.unsupportedFeatures());
        String parent = symbol.parentIdentity(); String inherited = null;
        while (parent != null) {
            var ancestor = all.get(parent);
            if (ancestor == null) break;
            if (!ancestor.unsupportedFeatures().isEmpty()) {
                inherited = ancestor.identity(); reasons.add("UNSUPPORTED_ANCESTOR"); break;
            }
            parent = ancestor.parentIdentity();
        }
        if (!reasons.isEmpty()) return new IrType.Unsupported(reasons, inherited);
        if (symbol.kind() == WorkingStorageSymbol.Kind.GROUP)
            return new IrType.Group(symbol.identity(), own.stream().filter(s -> symbol.identity().equals(s.parentIdentity()))
                    .map(WorkingStorageSymbol::identity).toList());
        if (symbol.kind() != WorkingStorageSymbol.Kind.ELEMENTARY || symbol.picture() == null)
            return new IrType.Unsupported(List.of("TYPE_UNVERIFIED"), null);
        var pic = symbol.picture();
        return pic.category() == WorkingStorageSymbol.Picture.Category.ALPHANUMERIC
                ? new IrType.Alphanumeric(pic.length(), symbol.usage())
                : new IrType.Decimal(pic.precision(), pic.scale(), pic.signed(), symbol.usage());
    }

    private static IrInitialization initializationOf(WorkingStorageSymbol symbol, IrOrigin origin, IrType type) {
        if (symbol.rawValue() == null) return new IrInitialization.Absent();
        if (symbol.kind() != WorkingStorageSymbol.Kind.ELEMENTARY || type instanceof IrType.Unsupported)
            return new IrInitialization.Unsupported("Declaration type or VALUE semantics are unsupported");
        var literal = symbol.valueLiteral();
        if (literal == null) return new IrInitialization.Unsupported("VALUE is not one supported literal");
        try {
            if (literal.category() == WorkingStorageSymbol.ValueLiteral.Category.NUMERIC && type instanceof IrType.Decimal) {
                BigDecimal value = literal.value().equalsIgnoreCase("ZERO") ? BigDecimal.ZERO : new BigDecimal(literal.value());
                return new IrInitialization.ExplicitLiteral(new IrExpression.NumericLiteral(
                        "expr:init:" + symbol.identity(), origin,
                        literalDecimalType(literal.lexeme(), value),
                        value, literal.lexeme()));
            }
            if (literal.category() == WorkingStorageSymbol.ValueLiteral.Category.ALPHANUMERIC && type instanceof IrType.Alphanumeric)
                return new IrInitialization.ExplicitLiteral(new IrExpression.TextLiteral("expr:init:" + symbol.identity(),
                        origin, new IrType.Alphanumeric(literal.value().codePointCount(0, literal.value().length()), null),
                        literal.value(), literal.lexeme()));
            return new IrInitialization.Unsupported("VALUE literal category does not match declared type");
        } catch (NumberFormatException ex) {
            return new IrInitialization.Unresolved("Numeric VALUE token is not a verified decimal literal");
        }
    }

    private static IrOperation display(String source, String programId, AstNode node,
                                       Map<String, IrDeclaration> declarations, List<Diagnostic> diagnostics) {
        if (node.support() != AstNode.Support.EXTRACTED || !node.attributes().isEmpty())
            return unsupported(source, programId, node, "DISPLAY destination or modifier semantics are unverified");
        var operands = new ArrayList<IrExpression>();
        for (var child : node.children()) collectOperand(source, programId, child, declarations, operands);
        if (operands.isEmpty() || operands.stream().anyMatch(e -> e instanceof IrExpression.Unsupported ||
                e instanceof IrExpression.Unresolved || e.type() instanceof IrType.Unsupported)) {
            diagnostics.add(error("IR_DISPLAY_OPERAND_UNSUPPORTED", "DISPLAY operand is unavailable or unsupported", node.span()));
            return new IrOperation.Unsupported("op:" + node.id(), origin(source, programId, node, null),
                    node.kind().name(), "DISPLAY operands are unsupported or unresolved",
                    List.of("IR_OPERATION_UNSUPPORTED"), operands);
        }
        for (var operand : operands) if (operand instanceof IrExpression.SymbolRead read) {
            var declaration = declarations.get(read.symbolId());
            if (declaration != null && declaration.initialization() instanceof IrInitialization.Absent &&
                    diagnostics.stream().noneMatch(d -> d.code().equals("IMPLICIT_INITIAL_VALUE_UNVERIFIED") &&
                            Objects.equals(d.span(), operand.origin().span())))
                diagnostics.add(error("IMPLICIT_INITIAL_VALUE_UNVERIFIED",
                        "DISPLAY reads " + declaration.name() + " without verified explicit or prior initialization",
                        operand.origin().span()));
        }
        return new IrOperation.Display("op:" + node.id(), origin(source, programId, node, null), operands,
                "STANDARD_ADVANCING");
    }

    private static void collectOperand(String source, String programId, AstNode node,
                                       Map<String, IrDeclaration> declarations, List<IrExpression> out) {
        if (node.kind() == AstNode.Kind.IDENTIFIER) {
            var provenance = origin(source, programId, node, node.symbolRef());
            var declaration = declarations.get(node.symbolRef());
            out.add(declaration == null ? new IrExpression.Unresolved("expr:" + node.id(), provenance,
                    new IrType.Unsupported(List.of("UNRESOLVED_SYMBOL"), null), node.attributes().get("text"),
                    node.resolution().name()) : new IrExpression.SymbolRead("expr:" + node.id(), provenance,
                    declaration.type(), declaration.symbolId()));
        } else if (node.kind() == AstNode.Kind.NUMERIC_LITERAL) {
            String lexeme = node.attributes().get("text");
            try {
                BigDecimal value = lexeme.equalsIgnoreCase("ZERO") ? BigDecimal.ZERO : new BigDecimal(lexeme);
                out.add(new IrExpression.NumericLiteral("expr:" + node.id(), origin(source, programId, node, null),
                        literalDecimalType(lexeme, value),
                        value, lexeme));
            } catch (RuntimeException ex) { out.add(unsupportedExpression(source, programId, node, "Unverified numeric literal")); }
        } else if (node.kind() == AstNode.Kind.STRING_LITERAL) {
            String lexeme = node.attributes().get("text");
            String value = unquote(lexeme);
            out.add(value == null ? unsupportedExpression(source, programId, node, "Unverified string literal")
                    : new IrExpression.TextLiteral("expr:" + node.id(), origin(source, programId, node, null),
                            new IrType.Alphanumeric(value.codePointCount(0, value.length()), null), value, lexeme));
        } else if (node.children().isEmpty()) {
            out.add(unsupportedExpression(source, programId, node, "Operand form is not normalized"));
        } else {
            for (var child : node.children()) collectOperand(source, programId, child, declarations, out);
        }
    }

    private static String unquote(String lexeme) {
        if (lexeme == null || lexeme.length() < 2) return null;
        char quote = lexeme.charAt(0);
        if ((quote != '\'' && quote != '"') || lexeme.charAt(lexeme.length() - 1) != quote) return null;
        return lexeme.substring(1, lexeme.length() - 1).replace("" + quote + quote, "" + quote);
    }
    private static IrType.Decimal literalDecimalType(String lexeme, BigDecimal value) {
        int digits = (int) lexeme.chars().filter(Character::isDigit).count();
        int scale = Math.max(0, value.scale());
        return new IrType.Decimal(Math.max(1, Math.max(digits, scale)), scale, lexeme.startsWith("-"), null);
    }

    private static IrExpression.Unsupported unsupportedExpression(String source, String programId, AstNode node, String reason) {
        return new IrExpression.Unsupported("expr:" + node.id(), origin(source, programId, node, null),
                new IrType.Unsupported(List.of(reason), null), node.attributes().get("text"), reason);
    }
    private static IrOperation.Unsupported unsupported(String source, String programId, AstNode node, String reason) {
        return new IrOperation.Unsupported("op:" + node.id(), origin(source, programId, node, null),
                node.kind().name(), reason, List.of("IR_OPERATION_UNSUPPORTED"));
    }
    private static IrOrigin origin(String source, String programId, AstNode node, String symbolId) {
        return new IrOrigin(source, programId, node.id(), symbolId, node.span(), false);
    }
    private static Diagnostic error(String code, String message, SourceSpan span) {
        return new Diagnostic(Diagnostic.Severity.ERROR, code, message, span);
    }
    private static boolean statement(AstNode.Kind kind) {
        return switch (kind) {
            case MOVE, ADD, SUBTRACT, COMPUTE, IF, PERFORM, CALL, GOBACK, OPAQUE_STATEMENT -> true;
            default -> false;
        };
    }
    private static List<AstNode> descendants(AstNode root) {
        var result = new ArrayList<AstNode>(); var stack = new ArrayDeque<AstNode>(); stack.push(root);
        while (!stack.isEmpty()) {
            var node = stack.pop(); result.add(node);
            for (int i = node.children().size() - 1; i >= 0; i--) stack.push(node.children().get(i));
        }
        return result;
    }
    private static List<AstNode> ownedNodes(AstNode program) {
        var result = new ArrayList<AstNode>(); var stack = new ArrayDeque<AstNode>();
        for (int i = program.children().size() - 1; i >= 0; i--) stack.push(program.children().get(i));
        while (!stack.isEmpty()) {
            var node = stack.pop();
            if (node.kind() == AstNode.Kind.PROGRAM_UNIT) continue;
            if (node.kind() == AstNode.Kind.DISPLAY || node.kind() == AstNode.Kind.STOP_RUN || statement(node.kind())) {
                result.add(node); continue;
            }
            for (int i = node.children().size() - 1; i >= 0; i--) stack.push(node.children().get(i));
        }
        return result;
    }
}
