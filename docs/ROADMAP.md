# Roadmap

1. Foundation: Gradle/Java 21, parser adapter, source spans, symbol inventory, CLI analyze. Exit: real fixture parsed and diagnostics tested; no invented symbols.
2. Deterministic migration: typed IR, basic data and statements, JavaParser, runtime. Exit: supported fixtures generate compilable Java; unsupported constructs fail explicitly.
3. Verification: GnuCOBOL and Java differential runner, boundary fixtures and regression reports. Exit: matching observable behaviour for declared supported subset; failures reproducible. Begin basic verification earlier whenever possible.
4. AI: benchmark local models, structured candidate contract, mock mode, bounded repair. Exit: measured improvement over deterministic baseline without silent failures; repeated failures stop.
5. Platform: Spring Boot, Next.js/Monaco, job persistence, reports and graph visualization. Exit: CLI capabilities accessible without duplicating compiler logic.
6. Enterprise: copybook expansion (basic support earlier), complex layouts, CICS/VSAM/JCL adapters, cross-program analysis and CardDemo benchmark. Exit: scoped, documented coverage with real verification evidence.

No phase implies full COBOL dialect support. Do not start a later phase merely because scaffolding exists.
