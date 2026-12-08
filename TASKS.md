# Initial backlog

## Current task: P1-01
- [ ] Inspect local repository and installed Java/Gradle/GnuCOBOL tools; report versions.
- [ ] Verify ProLeap dependency coordinates, license, Java compatibility and a minimal parser API from authoritative sources or installed artifacts.
- [ ] Create minimal Java 21 Gradle project and wrapper, with a small CLI entry point and JUnit test.
- [ ] Add a tiny standalone COBOL fixture and parser smoke test if dependency is available.
- [ ] Run build/tests; document actual results and blockers. Stop before implementing migration or AI.

## Next tasks (not current scope)
- [ ] P1-02: parser adapter and source-located diagnostics.
- [ ] P1-03: extract working-storage symbol metadata, PIC and VALUE.
- [ ] P1-04: analyze CLI with deterministic JSON report and unsupported-node diagnostics.
- [ ] P2-01: design typed IR with source provenance and tests.
- [ ] P2-02: implement DISPLAY and minimal data initialization; Java AST generation.
- [ ] P3-01: differential test harness for first supported fixture.
- [ ] P2-03: add MOVE, arithmetic and IF incrementally with verification.

Each task requires tests, actual command results, limitations and an updated backlog. Never mark a task complete merely because code was generated.
