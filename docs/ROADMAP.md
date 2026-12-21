# Roadmap

1. Foundation: Gradle/Java 21, parser adapter, source spans, symbol inventory, CLI analyze. P1-05 added Decobol-owned AST extraction and deterministic JSON export. P1-06 added project-level program and copybook dependency analysis. Exit: real fixtures parsed, nodes and dependencies traced, unresolved facts diagnosed; no invented symbols.
2. Typed semantics: P2-01 typed IR with source provenance. Preserve unknown initialization and unsupported facts. Add the control flow and data flow analysis required by each translation before claiming it supported.
3. Oracle before generation: P3-01 pins the installed GnuCOBOL compiler, `-std=default -fixed` baseline and isolated fixture runner; capture exact behavior before P2-02 writes Java. Extend read-before-write analysis beyond the first DISPLAY. Exit: every initial translation fixture has a reproducible COBOL oracle result.
4. Deterministic generation and differential verification: P2-02 adds basic data/DISPLAY lowering, JavaParser and runtime; compare Java against the already captured COBOL oracle. Then add MOVE, arithmetic and IF incrementally. Exit: supported fixtures generate compilable Java and match observable COBOL behavior; unsupported constructs fail explicitly.
5. AI: benchmark local models, dependency-aware bounded context from verified AST, symbols, control flow and data flow facts, structured candidate contract, mock mode, bounded repair. Exit: measured improvement over deterministic baseline without silent failures; repeated failures stop.
6. Platform: Spring Boot, Next.js/Monaco, job persistence, reports and graph visualization. Exit: CLI capabilities accessible without duplicating compiler logic.
7. Enterprise: copybook expansion (basic support earlier), complex layouts, CICS/VSAM/JCL adapters, cross-program analysis and CardDemo benchmark. Exit: scoped, documented coverage with real verification evidence.

No phase implies full COBOL dialect support. Do not start a later phase merely because scaffolding exists.
