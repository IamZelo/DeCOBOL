package org.decobol.project;

import java.util.*;

/** Edges point from the dependent to its dependency. DECLARES_PROGRAM is metadata, not a dependency edge. */
public record DependencyGraph(List<DependencyNode> nodes, List<DependencyEdge> edges) {
    public DependencyGraph { nodes = List.copyOf(nodes); edges = List.copyOf(edges); }

    private boolean dependency(DependencyEdge edge) {
        return edge.targetId() != null && (edge.type() == DependencyEdge.Type.COPY || edge.type() == DependencyEdge.Type.STATIC_CALL);
    }

    public List<String> direct(String id) {
        return edges.stream().filter(e -> dependency(e) && e.sourceId().equals(id))
                .map(DependencyEdge::targetId).distinct().sorted().toList();
    }

    public List<String> reverse(String id) {
        return edges.stream().filter(e -> dependency(e) && e.targetId().equals(id))
                .map(DependencyEdge::sourceId).distinct().sorted().toList();
    }

    public List<String> transitive(String id) {
        var seen = new TreeSet<String>();
        var queue = new ArrayDeque<>(direct(id));
        while (!queue.isEmpty()) {
            var next = queue.removeFirst();
            if (seen.add(next)) queue.addAll(direct(next));
        }
        seen.remove(id);
        return List.copyOf(seen);
    }

    /** Copybooks of this program and every transitively called program. */
    public List<String> relevantCopybooks(String programId) {
        var programs = new TreeSet<String>(); programs.add(programId);
        for (var dependency : transitive(programId))
            if (nodes.stream().anyMatch(n -> n.id().equals(dependency) && n.kind() == DependencyNode.Kind.PROGRAM))
                programs.add(dependency);
        var declaringFiles = edges.stream().filter(e -> e.type() == DependencyEdge.Type.DECLARES_PROGRAM &&
                programs.contains(e.targetId())).map(DependencyEdge::sourceId).distinct().sorted().toList();
        var copyIds = new TreeSet<String>();
        for (var file : declaringFiles) for (var id : transitive(file))
            if (nodes.stream().anyMatch(n -> n.id().equals(id) && n.kind() == DependencyNode.Kind.COPYBOOK)) copyIds.add(id);
        return List.copyOf(copyIds);
    }

    public List<List<String>> stronglyConnectedComponents() {
        var ids = nodes.stream().filter(n -> n.kind() == DependencyNode.Kind.PROGRAM || n.kind() == DependencyNode.Kind.COPYBOOK)
                .map(DependencyNode::id).sorted().toList();
        var index = new HashMap<String,Integer>(); var low = new HashMap<String,Integer>();
        var stack = new ArrayDeque<String>(); var onStack = new HashSet<String>();
        var result = new ArrayList<List<String>>(); int[] counter = {0};
        for (var id : ids) if (!index.containsKey(id)) visit(id, index, low, stack, onStack, counter, result);
        result.sort(Comparator.comparing(group -> group.getFirst()));
        return List.copyOf(result);
    }

    private void visit(String id, Map<String,Integer> index, Map<String,Integer> low, Deque<String> stack,
                       Set<String> onStack, int[] counter, List<List<String>> result) {
        index.put(id, counter[0]); low.put(id, counter[0]++); stack.push(id); onStack.add(id);
        for (var next : direct(id)) {
            if (!index.containsKey(next)) {
                visit(next, index, low, stack, onStack, counter, result);
                low.put(id, Math.min(low.get(id), low.get(next)));
            } else if (onStack.contains(next)) low.put(id, Math.min(low.get(id), index.get(next)));
        }
        if (low.get(id).equals(index.get(id))) {
            var group = new ArrayList<String>(); String member;
            do { member = stack.pop(); onStack.remove(member); group.add(member); } while (!member.equals(id));
            group.sort(String::compareTo); result.add(List.copyOf(group));
        }
    }

    public List<List<String>> cycles() {
        return stronglyConnectedComponents().stream().filter(group -> group.size() > 1 ||
                edges.stream().anyMatch(e -> dependency(e) && e.sourceId().equals(group.getFirst()) &&
                        e.targetId().equals(group.getFirst()))).toList();
    }

    /** Dependency-first SCC groups; cycle members remain grouped and are never given a false individual order. */
    public List<List<String>> dependencyFirstGroups() {
        var components = stronglyConnectedComponents();
        var done = new HashSet<String>(); var result = new ArrayList<List<String>>();
        while (result.size() < components.size()) {
            boolean progress = false;
            for (var group : components) {
                if (done.contains(group.getFirst())) continue;
                var members = new HashSet<>(group);
                boolean ready = group.stream().flatMap(id -> direct(id).stream())
                        .allMatch(dep -> members.contains(dep) || components.stream()
                                .filter(c -> c.contains(dep)).allMatch(c -> done.contains(c.getFirst())));
                if (ready) { result.add(group); done.add(group.getFirst()); progress = true; }
            }
            if (!progress) throw new IllegalStateException("SCC condensation graph should be acyclic");
        }
        return List.copyOf(result);
    }
}
