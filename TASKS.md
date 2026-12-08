# Initial backlog

## Completed: P1-01
- [x] Inspect local repository and installed Java/Gradle/GnuCOBOL tools; Java and javac 21.0.13.1 installed, Gradle 8.14.3 cached (not on PATH), GnuCOBOL absent.
- [x] Verify ProLeap coordinates, MIT license, Java 17 target and `analyzeFile` API; JitPack `v2.4.0` resolves, while upstream README's `4.0.0` did not resolve from Maven Central.
- [x] Create minimal Java 21 Gradle project and wrapper, with a small CLI entry point and JUnit test.
- [x] Add a tiny standalone fixed-format COBOL fixture and parser smoke test.
- [x] Run `./gradlew test --no-daemon` (passed, 2 tests). GnuCOBOL execution remains unavailable; migration and AI are out of scope.

## Completed: P1-02
- [x] Add Decobol-owned parse request/result, format, diagnostic and source span types; ProLeap remains internal to the adapter.
- [x] Verify FIXED, TANDEM and VARIABLE with installed parser source and tests. No free-format mode exists in this version.
- [x] Return explicit incomplete status for syntax, missing file and empty file; mark preprocessed coordinates as unverified against original source.
- [x] Run `./gradlew test --no-daemon --offline` (all tests passed). ProLeap stops at the first syntax error, so multiple syntax diagnostics are unavailable.

## Next tasks (not current scope)
- [ ] P1-03: extract working-storage symbol metadata, PIC and VALUE.
- [ ] P1-04: analyze CLI with deterministic JSON report and unsupported-node diagnostics.
- [ ] P2-01: design typed IR with source provenance and tests.
- [ ] P2-02: implement DISPLAY and minimal data initialization; Java AST generation.
- [ ] P3-01: differential test harness for first supported fixture.
- [ ] P2-03: add MOVE, arithmetic and IF incrementally with verification.

Each task requires tests, actual command results, limitations and an updated backlog. Never mark a task complete merely because code was generated.
