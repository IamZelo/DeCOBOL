package org.decobol.project;

public record DependencyNode(String id, Kind kind, String name, String path) {
    public enum Kind { SOURCE_FILE, PROGRAM, COPYBOOK, UNRESOLVED_DEPENDENCY, EXTERNAL_RESOURCE }
}
