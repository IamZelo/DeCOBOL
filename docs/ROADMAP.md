# Roadmap

1. Foundation: Gradle/Java 21, parser adapter, source spans, symbol inventory, CLI analyze. P1-05 added Decobol-owned AST extraction and deterministic JSON export. P1-06 added project-level program and copybook dependency analysis. Exit: real fixtures parsed, nodes and dependencies traced, unresolved facts diagnosed; no invented symbols.
2. Typed semantics: P2-01 Decobol-owned typed IR with source provenance, explicit unsupported facts, structural validation and semantic support status. This does not claim behavioral verification.
3. Oracle before generation: P2-02 builds GnuCOBOL differential testing infrastructure using the installed 3.2.0 `-std=default -fixed` profile. It captures exact COBOL behavior and required initialization facts before Java generation.
4. Deterministic generation: P2-03 creates the first Java program and any compatibility runtime behavior needed for correctness. P2-04 expands that runtime. P2-05 adds movement and arithmetic; P2-06 adds control flow analysis and translation; P2-07 adds data flow analysis; P2-08 adds multi-program migration; P2-09 evaluates declared coverage and differential results. Required control/data flow checks precede the translation that uses them.
5. AI: benchmark local models, dependency-aware bounded context from verified AST, symbols, control flow and data flow facts, structured candidate contract, mock mode, bounded repair. Exit: measured improvement over deterministic baseline without silent failures; repeated failures stop.
6. Platform: Spring Boot, Next.js/Monaco, job persistence, reports and graph visualization. Exit: CLI capabilities accessible without duplicating compiler logic.
7. Enterprise: copybook expansion (basic support earlier), complex layouts, CICS/VSAM/JCL adapters, cross-program analysis and CardDemo benchmark. Exit: scoped, documented coverage with real verification evidence.

The former P3-01 oracle harness is now P2-02, before Java generation. The former P2-02 first generator is P2-03; former P2-03 MOVE/arithmetic/IF work is split across P2-05 and P2-06. Historical task entries remain in TASKS.md.

Before any LLM integration, add semantic task partitioning, dependency-aware context assembly, context deduplication and compression, model-specific token budget management, controlled context retrieval tools, and context efficiency plus migration accuracy benchmarking. Retrieve verified graph relationships for symbols, statements and programs; embeddings are not assumed necessary. Internal AST, symbol, graph and IR structures are not mandatory prompt content.

No phase implies full COBOL dialect support. Do not start a later phase merely because scaffolding exists.
# P2-02 status

Differential verification for trusted fixed-format local fixtures was implemented before Java generation. The engine compares exact stdout, stderr and exit codes, and keeps compilation, timeout, toolchain and output-limit failures separate. P2-03 links generated artifact hashes to their verification cases.

## P2-03 status

The initial deterministic generator is complete for one fixed-format DISPLAY/STOP RUN program with supported explicit VALUE clauses. Generated artifacts include independently compilable runtime sources, and optional verification links exact artifact hashes to a GnuCOBOL comparison. Automatic MOVE, arithmetic, flow and group layout operations remain outside this milestone.

## P2-04 status and future optimization

The compatibility runtime now has bounded elementary descriptors and independently verified alphanumeric and numeric MOVE conversion functions. P2-05 can use those functions after adding typed MOVE semantics and eligibility rules. Arithmetic result storage, size error, ROUNDED and cross-category movement remain unresolved.

A future **verified Java optimization and modernization** milestone follows broader deterministic coverage and differential evidence. Potential compatibility, optimized and modernized modes may constant-fold initialization and formatting, propagate known values, specialize conversions, remove dead declarations and unused runtime sources, and replace runtime calls with equivalent native Java. Each replacement needs proven semantic preconditions and differential re-verification. P2-04 implements none of these modes.
