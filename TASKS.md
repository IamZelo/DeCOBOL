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

## Completed: P1-05
- [x] Extract immutable, Decobol-owned normalized AST nodes from the same ProLeap parse/ASG pass as symbol inventory.
- [x] Add deterministic AST JSON CLI, source provenance, node IDs, selected statement/operand structure and explicit opaque/unresolved diagnostics.
- [x] Verify structure, qualified and ambiguous references, nested IF, PERFORM variants, unsupported statement, invalid syntax, CLI and deterministic export with tests.

## Completed: P1-06
- [x] Discover source and copybook files deterministically, including uppercase extensions and optional search roots; retain project-relative graph identities.
- [x] Extract original COPY directives with ProLeap's preprocessor grammar before expansion; resolve nested references, report missing/ambiguous/REPLACING cases, and block expansion on reachable COPY cycles.
- [x] Extract literal and dynamic CALL targets from the existing AST; resolve literal targets against actual PROGRAM-ID declarations without guessing dynamic or external targets.
- [x] Add immutable dependency graph, reverse/transitive lookup, strongly connected components, cycles, dependency-first component groups, JSON CLI and fixtures.
- [x] Run full Gradle tests and distribution, then execute valid, missing, ambiguous and cyclic CLI fixtures twice to verify stable JSON and exit codes.

## Completed: P1-07 parser contract and oracle baseline (before P2-01)
- [x] Preserve PIC, VALUE and USAGE clause spacing from ProLeap's preprocessed character stream; use its picture string for supported simple PIC interpretation. Keep absent VALUE null.
- [x] Derive compilation-unit names and symbol roots from parsed PROGRAM-ID, including nested programs; retain AST program-unit ownership so CALL edges do not leak between programs. Bump analysis, AST and dependency report schemas to version 2.
- [x] Select GnuCOBOL 3.2 `-std=default -fixed` as the first verification profile. Compile and run an isolated fixture: no-VALUE PIC X(3) yielded three spaces and no-VALUE PIC 9(2) yielded 00; `-std=ibm` yielded NUL bytes for the X field. Add an error diagnostic for a first executable DISPLAY that reads a simple no-VALUE item. This is bounded detection, not full data flow.
- [x] Run complete regression suite and installed CLI; record the dialect rule and unsupported scope.

## Next tasks (not current scope)
- [ ] P2-01: typed intermediate representation with source provenance and tests.
- [ ] P3-01: build the GnuCOBOL oracle/differential harness **before Java generation**. Pin compiler version and flags, run isolated fixtures with time/resource limits, capture exact stdout, stderr, exit status and relevant files. Extend read-before-write analysis beyond the first DISPLAY before translating any such reference.
- [ ] P2-02: implement DISPLAY and minimal data initialization; Java AST generation only after P3-01 supplies an executable oracle for each supported fixture.
- [ ] P2-03: add MOVE, arithmetic and IF incrementally with verification.
- [ ] Add control flow and data flow analysis before claiming translations that require them.
- [ ] Build dependency-aware bounded context for optional local LLMs after verified project dependencies and semantic analysis exist.

Each task requires tests, actual command results, limitations and an updated backlog. Never mark a task complete merely because code was generated.
