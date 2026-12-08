# Roadmap

1. Foundation: Gradle/Java 21, parser adapter, source spans, symbol inventory, CLI analyze. P1-05 added Decobol-owned AST extraction and deterministic JSON export. P1-06 added project-level program and copybook dependency analysis. Exit: real fixtures parsed, nodes and dependencies traced, unresolved facts diagnosed; no invented symbols.
2. Deterministic migration: P2-01 typed IR with source provenance, then basic data and statements, JavaParser and runtime. Add the control flow and data flow analysis required by each translation before claiming it supported. Exit: supported fixtures generate compilable Java; unsupported constructs fail explicitly.
3. Verification: GnuCOBOL and Java differential runner, boundary fixtures and regression reports. Exit: matching observable behaviour for declared supported subset; failures reproducible. Begin basic verification earlier whenever possible.
4. AI: benchmark local models, dependency-aware bounded context from verified AST, symbols, control flow and data flow facts, structured candidate contract, mock mode, bounded repair. Exit: measured improvement over deterministic baseline without silent failures; repeated failures stop.
5. Platform: Spring Boot, Next.js/Monaco, job persistence, reports and graph visualization. Exit: CLI capabilities accessible without duplicating compiler logic.
6. Enterprise: copybook expansion (basic support earlier), complex layouts, CICS/VSAM/JCL adapters, cross-program analysis and CardDemo benchmark. Exit: scoped, documented coverage with real verification evidence.

No phase implies full COBOL dialect support. Do not start a later phase merely because scaffolding exists.
