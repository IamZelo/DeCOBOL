package org.decobol.parser;

import java.util.List;

public record AstResult(ParseResult analysis, List<AstNode> roots) {
    public AstResult { roots = List.copyOf(roots); }

    public java.util.Optional<AstNode> findNode(String id) {
        for (var root : roots) {
            var found = find(root, id);
            if (found != null) return java.util.Optional.of(found);
        }
        return java.util.Optional.empty();
    }

    private static AstNode find(AstNode node, String id) {
        if (node.id().equals(id)) return node;
        for (var child : node.children()) {
            var found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }
}
