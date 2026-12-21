package org.decobol.project;

import org.decobol.parser.*;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

public final class ProjectAnalyzer {
    public record Options(Path root, SourceFormat format, List<String> sourceExtensions,
                          List<String> copybookExtensions, List<Path> copybookDirectories) {
        public Options {
            sourceExtensions = List.copyOf(sourceExtensions);
            copybookExtensions = List.copyOf(copybookExtensions);
            copybookDirectories = List.copyOf(copybookDirectories);
        }
        public static Options defaults(Path root, SourceFormat format) {
            return new Options(root, format, List.of(".cbl", ".cob"), List.of(".cpy"), List.of());
        }
    }

    private record FileItem(Path path, String id, DependencyNode.Kind kind) {}
    private record PendingCall(String sourceProgram, String expression, boolean dynamic, SourceSpan span,
                               String usingText, String givingText) {}
    private final CobolAstParser parser;
    private final CopyDirectiveScanner copyScanner = new CopyDirectiveScanner();

    public ProjectAnalyzer(CobolAstParser parser) { this.parser = parser; }

    public ProjectResult analyze(Options options) {
        var root = options.root().toAbsolutePath().normalize();
        var diagnostics = new ArrayList<Diagnostic>();
        var nodes = new ArrayList<DependencyNode>();
        var edges = new ArrayList<DependencyEdge>();
        var files = new ArrayList<FileItem>();
        if (!Files.isDirectory(root)) {
            issue(diagnostics, "PROJECT_NOT_FOUND", "Project directory is missing", null);
            return result(root, options, files, nodes, edges, diagnostics);
        }
        discover(root, root, "file:", options, files, diagnostics, true);
        for (int i = 0; i < options.copybookDirectories().size(); i++) {
            var dir = options.copybookDirectories().get(i).toAbsolutePath().normalize();
            if (!Files.isDirectory(dir)) { issue(diagnostics, "COPYBOOK_DIR_NOT_FOUND", "Copybook directory is missing: " + dir, null); continue; }
            if (!dir.startsWith(root)) discover(dir, dir, "search" + i + ":", options, files, diagnostics, false);
        }
        files.sort(Comparator.comparing(FileItem::id));
        for (var file : files) nodes.add(new DependencyNode(file.id(), file.kind(), file.path().getFileName().toString(),
                file.id().substring(file.id().indexOf(':') + 1)));

        var copybooks = files.stream().filter(f -> f.kind() == DependencyNode.Kind.COPYBOOK).toList();
        boolean scanFailed = false;
        for (var file : files) {
            try {
                var found = copyScanner.scan(file.path(), Files.readString(file.path()), options.format());
                for (var copy : found) {
                    String expression = copy.expression();
                    String key = unquote(expression);
                    var matches = copybooks.stream().filter(candidate -> matchesCopy(candidate.path(), key)).toList();
                    DependencyEdge.Resolution resolution = copy.qualifiedLibrary() || copy.replacing()
                            ? DependencyEdge.Resolution.UNSUPPORTED : matches.isEmpty() ? DependencyEdge.Resolution.MISSING
                            : matches.size() == 1 ? DependencyEdge.Resolution.RESOLVED : DependencyEdge.Resolution.AMBIGUOUS;
                    String target = resolution == DependencyEdge.Resolution.RESOLVED ? matches.getFirst().id() : null;
                    var codes = new ArrayList<String>();
                    if (copy.replacing()) codes.add("COPY_REPLACING_UNVERIFIED");
                    if (copy.qualifiedLibrary()) codes.add("COPY_LIBRARY_UNSUPPORTED");
                    if (matches.isEmpty()) codes.add("COPYBOOK_MISSING");
                    if (matches.size() > 1) codes.add("COPYBOOK_AMBIGUOUS");
                    for (var code : codes) issue(diagnostics, code, code.replace('_', ' ') + ": " + expression, copy.span());
                    if (resolution != DependencyEdge.Resolution.RESOLVED) unresolved(nodes, file.id(), edges.size(), expression);
                    edges.add(new DependencyEdge("edge-" + edges.size(), file.id(), target, expression,
                            DependencyEdge.Type.COPY, resolution, copy.span(), codes));
                }
            } catch (IOException | RuntimeException ex) {
                issue(diagnostics, "COPY_SCAN_FAILED", ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage(), null);
                scanFailed = true;
            }
        }

        // Do not call the recursively expanding parser for a source reaching a COPY cycle.
        var preflight = new DependencyGraph(nodes, edges);
        var cyclic = preflight.cycles().stream().flatMap(List::stream).collect(java.util.stream.Collectors.toSet());
        var pending = new ArrayList<PendingCall>();
        var programsByName = new TreeMap<String, List<String>>();
        var programSpans = new HashMap<String, SourceSpan>();
        for (var file : files) {
            if (file.kind() != DependencyNode.Kind.SOURCE_FILE) continue;
            if (scanFailed) {
                issue(diagnostics, "COPY_PREFLIGHT_INCOMPLETE", "COPY preflight incomplete; parser expansion skipped for " + file.id(), null);
                continue;
            }
            if (preflight.transitive(file.id()).stream().anyMatch(cyclic::contains)) {
                issue(diagnostics, "COPY_CYCLE_BLOCKS_PARSE", "COPY cycle reaches " + file.id(), null);
                continue;
            }
            if (edges.stream().anyMatch(e -> e.type() == DependencyEdge.Type.COPY &&
                    (e.sourceId().equals(file.id()) || preflight.transitive(file.id()).contains(e.sourceId())) &&
                    e.resolution() != DependencyEdge.Resolution.RESOLVED)) {
                issue(diagnostics, "COPY_RESOLUTION_BLOCKS_PARSE", "Unresolved COPY reaches " + file.id(), null);
                continue;
            }
            var dirs = new ArrayList<Path>();
            dirs.add(file.path().getParent());
            copybooks.stream().map(f -> f.path().getParent()).distinct().sorted().forEach(dirs::add);
            dirs.addAll(options.copybookDirectories());
            try {
                var ast = parser.parseAst(new ParseRequest(file.path(), options.format(), dirs));
                diagnostics.addAll(ast.analysis().diagnostics());
                if (ast.roots().isEmpty()) {
                    continue;
                }
                int ordinal = 0;
                for (var rootNode : ast.roots()) {
                    var programUnits = descendants(rootNode).stream().filter(n -> n.kind() == AstNode.Kind.PROGRAM_UNIT).toList();
                    for (var programUnit : programUnits) {
                        var owned = ownedDescendants(programUnit);
                        var idNode = owned.stream().filter(n -> n.kind() == AstNode.Kind.PROGRAM_ID).findFirst().orElse(null);
                        if (idNode == null) { issue(diagnostics, "PROGRAM_ID_UNRESOLVED", "PROGRAM-ID unavailable", programUnit.span()); continue; }
                        var name = idNode.attributes().get("name");
                        if (name == null || name.isBlank()) { issue(diagnostics, "PROGRAM_ID_UNRESOLVED", "PROGRAM-ID unavailable", idNode.span()); continue; }
                        String programId = "program:" + file.id() + "#" + ordinal++ + ":" + name.toUpperCase(Locale.ROOT);
                        nodes.add(new DependencyNode(programId, DependencyNode.Kind.PROGRAM, name, file.id()));
                        programSpans.put(programId, idNode.span());
                        edges.add(new DependencyEdge("edge-" + edges.size(), file.id(), programId, name,
                                DependencyEdge.Type.DECLARES_PROGRAM, DependencyEdge.Resolution.RESOLVED, idNode.span(), List.of()));
                        programsByName.computeIfAbsent(name.toUpperCase(Locale.ROOT), ignored -> new ArrayList<>()).add(programId);
                        for (var call : owned.stream().filter(n -> n.kind() == AstNode.Kind.CALL).toList()) {
                            var kind = call.attributes().get("targetKind");
                            var expression = call.attributes().getOrDefault("targetExpression", call.attributes().getOrDefault("text", ""));
                            pending.add(new PendingCall(programId, expression, !"LITERAL".equals(kind), call.span(),
                                    call.attributes().get("usingText"), call.attributes().get("givingText")));
                        }
                    }
                }
            } catch (RuntimeException ex) {
                issue(diagnostics, "PROGRAM_SCAN_FAILED", ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage(), null);
            }
        }
        for (var entry : programsByName.entrySet()) if (entry.getValue().size() > 1)
            for (int i = 1; i < entry.getValue().size(); i++)
                issue(diagnostics, "DUPLICATE_PROGRAM_ID", "Duplicate PROGRAM-ID " + entry.getKey(),
                        programSpans.get(entry.getValue().get(i)));
        for (var call : pending) {
            var targetName = unquote(call.expression());
            var candidates = programsByName.getOrDefault(targetName.toUpperCase(Locale.ROOT), List.of());
            var resolution = call.dynamic() ? DependencyEdge.Resolution.DYNAMIC : candidates.isEmpty()
                    ? DependencyEdge.Resolution.MISSING : candidates.size() == 1 ? DependencyEdge.Resolution.RESOLVED
                    : DependencyEdge.Resolution.AMBIGUOUS;
            String target = resolution == DependencyEdge.Resolution.RESOLVED ? candidates.getFirst() : null;
            String code = switch (resolution) {
                case MISSING -> "CALL_TARGET_NOT_IN_PROJECT";
                case AMBIGUOUS -> "CALL_TARGET_AMBIGUOUS";
                case DYNAMIC -> "CALL_TARGET_DYNAMIC";
                default -> null;
            };
            if (code != null) issue(diagnostics, code, resolution == DependencyEdge.Resolution.DYNAMIC
                    ? "Dynamic CALL target is unresolved: " + call.expression()
                    : targetName + " may be external or ambiguous", call.span());
            if (target == null) unresolved(nodes, call.sourceProgram(), edges.size(), call.expression());
            edges.add(new DependencyEdge("edge-" + edges.size(), call.sourceProgram(), target, call.expression(),
                    call.dynamic() ? DependencyEdge.Type.DYNAMIC_CALL : DependencyEdge.Type.STATIC_CALL,
                    resolution, call.span(), code == null ? List.of() : List.of(code),
                    call.usingText(), call.givingText()));
        }
        var graph = new DependencyGraph(nodes, edges);
        for (var cycle : graph.cycles()) issue(diagnostics, "DEPENDENCY_CYCLE", "Cycle: " + cycle, null);
        return result(root, options, files, nodes, edges, diagnostics);
    }

    private static void discover(Path root, Path dir, String prefix, Options options, List<FileItem> files,
                                 List<Diagnostic> diagnostics, boolean includeSources) {
        try (Stream<Path> stream = Files.walk(dir)) {
            for (var path : stream.sorted().toList()) {
                if (Files.isSymbolicLink(path)) { issue(diagnostics, "SYMLINK_SKIPPED", "Symbolic link skipped: " + path, null); continue; }
                if (!Files.isRegularFile(path)) continue;
                if (!Files.isReadable(path)) { issue(diagnostics, "UNREADABLE_FILE", "Unreadable file: " + path, null); continue; }
                var lower = path.getFileName().toString().toLowerCase(Locale.ROOT);
                boolean copy = options.copybookExtensions().stream().anyMatch(ext -> lower.endsWith(normalizeExt(ext)));
                boolean source = includeSources && options.sourceExtensions().stream().anyMatch(ext -> lower.endsWith(normalizeExt(ext)));
                if (copy || source) files.add(new FileItem(path, prefix + root.relativize(path).toString().replace('\\', '/'),
                        copy ? DependencyNode.Kind.COPYBOOK : DependencyNode.Kind.SOURCE_FILE));
            }
        } catch (IOException | UncheckedIOException ex) {
            issue(diagnostics, "DISCOVERY_FAILED", ex.getMessage(), null);
        }
    }

    private static String normalizeExt(String ext) { return (ext.startsWith(".") ? ext : "." + ext).toLowerCase(Locale.ROOT); }
    private static boolean matchesCopy(Path path, String key) {
        var filename = path.getFileName().toString();
        int dot = filename.lastIndexOf('.');
        return filename.equalsIgnoreCase(key) || dot > 0 && filename.substring(0, dot).equalsIgnoreCase(key);
    }
    private static String unquote(String value) {
        return value.length() >= 2 && ((value.startsWith("'") && value.endsWith("'")) ||
                (value.startsWith("\"") && value.endsWith("\""))) ? value.substring(1, value.length() - 1) : value;
    }
    private static void unresolved(List<DependencyNode> nodes, String source, int ordinal, String name) {
        nodes.add(new DependencyNode("unresolved:" + source + "#" + ordinal, DependencyNode.Kind.UNRESOLVED_DEPENDENCY, name, null));
    }
    private static void issue(List<Diagnostic> out, String code, String message, SourceSpan span) {
        out.add(new Diagnostic(Diagnostic.Severity.ERROR, code, message, span));
    }
    private static List<AstNode> descendants(AstNode root) {
        var result = new ArrayList<AstNode>(); var stack = new ArrayDeque<AstNode>(); stack.push(root);
        while (!stack.isEmpty()) {
            var node = stack.pop(); result.add(node);
            for (int i = node.children().size() - 1; i >= 0; i--) stack.push(node.children().get(i));
        }
        return result;
    }
    private static List<AstNode> ownedDescendants(AstNode programUnit) {
        var result = new ArrayList<AstNode>(); var stack = new ArrayDeque<AstNode>(); stack.push(programUnit);
        while (!stack.isEmpty()) {
            var node = stack.pop(); result.add(node);
            for (int i = node.children().size() - 1; i >= 0; i--) {
                var child = node.children().get(i);
                if (child.kind() != AstNode.Kind.PROGRAM_UNIT) stack.push(child);
            }
        }
        return result;
    }
    private static ProjectResult result(Path root, Options options, List<FileItem> files, List<DependencyNode> nodes,
                                        List<DependencyEdge> edges, List<Diagnostic> diagnostics) {
        return new ProjectResult(root.getFileName().toString(), options.format(),
                diagnostics.isEmpty() ? ProjectResult.Status.COMPLETE : ProjectResult.Status.INCOMPLETE,
                files.stream().filter(f -> f.kind() == DependencyNode.Kind.SOURCE_FILE).map(FileItem::id).toList(),
                new DependencyGraph(nodes, edges), diagnostics);
    }
}
