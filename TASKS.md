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

## Completed: P1-03
- [x] Extract ordered working-storage declarations from the same ProLeap analysis pass into immutable Decobol symbols.
- [x] Preserve name, level, parent and qualified identity, raw PIC/VALUE/USAGE text, and unverified preprocessed source position.
- [x] Recognize simple `X`, `X(n)`, `9`, `9(n)`, optional `S`, and implied `V` pictures; diagnose edited pictures, REDEFINES, OCCURS and non-DISPLAY usage as incomplete.
- [x] Run `./gradlew test --no-daemon --offline` (12 tests passed). No runtime layout or original-source mapping verified.

## Completed: P1-04
- [x] Add `analyze` CLI with FIXED, VARIABLE and TANDEM, JSON to stdout or file, help and documented exit codes.
- [x] Add version 1 deterministic JSON report, preserving all current symbol fields and explicit unverified source provenance.
- [x] Diagnose unresolved parents and selected unsupported procedure AST nodes (CALL, READ, GO TO, EXEC SQL, EXEC CICS); other procedure semantics remain unverified.
- [x] Run full Gradle tests and installed application script on parsed and incomplete fixtures; record actual results in completion report.

## Next tasks (not current scope)
- [ ] P2-01: design typed IR with source provenance and tests.
- [ ] P2-02: implement DISPLAY and minimal data initialization; Java AST generation.
- [ ] P3-01: differential test harness for first supported fixture.
- [ ] P2-03: add MOVE, arithmetic and IF incrementally with verification.

Each task requires tests, actual command results, limitations and an updated backlog. Never mark a task complete merely because code was generated.
