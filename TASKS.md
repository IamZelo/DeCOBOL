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

## Completed: P2-01 typed intermediate representation
- [x] Preflight fixes: transitive called-program copybooks in migration context; distinct dependency resolution and migration-readiness fields; nested CALL ownership and cross-file identities verified.
- [x] Lower one AST/semantic result into immutable, parser-independent typed declarations, expressions, DISPLAY, STOP RUN and explicit unsupported operations. Preserve provenance and stable references. Add structural validator distinct from semantic support.
- [x] Record `GNUCOBOL_3_2_DEFAULT_FIXED` as the first IR reference profile; keep no-VALUE initializers absent and diagnose every supported DISPLAY read without a verified explicit initializer. No data-flow or behavioral verification claim.
- [x] Add `ir` CLI and version 1 IR JSON report. Verify supported and incomplete fixtures, deterministic output, full Gradle suite and installed distribution.

## Revised Phase 2 milestones (next tasks)
- [x] P2-02: differential testing infrastructure using GnuCOBOL. The trusted-local-fixture harness checks GnuCOBOL 3.2.0 and Java 21, compiles and runs in separate temporary directories, compares exact stdout/stderr/exit, and reports stage failures. Existing conservative initialization diagnostics remain in force; no unsupported read is translated.
- [x] P2-03: initial deterministic Java generation. Typed-IR eligibility, deterministic names and source emission, a bundled minimal DISPLAY runtime, source mappings, versioned report, CLI and optional differential verification are implemented for one supported fixed-format program. Independent javac/java execution matched GnuCOBOL for the first generated fixture; P2-04 remains separate.
- [x] P2-04: COBOL compatibility runtime expansion. Add bounded immutable DISPLAY-storage descriptors, separate VALUE and elementary MOVE conversion functions, exact formatting, multi-source runtime packaging and differential probes. Automatic MOVE/arithmetic lowering remains P2-05.
- [ ] P2-05: data movement and arithmetic. This expands the former P2-03 MOVE/arithmetic work.
- [ ] P2-06: control flow analysis and translation. This separates the former P2-03 IF work and broader flow requirements.
- [ ] P2-07: data flow analysis. Implement required portions before translations that depend on them; P2-02 includes the initialization checks needed for its first fixtures.
- [ ] P2-08: multi-program migration.
- [ ] P2-09: Phase 2 evaluation and coverage review.
- [ ] Before LLM integration: semantic task partitioning; dependency-aware context assembly; context deduplication/compression; model-specific token budgets; controlled retrieval tools; context efficiency and migration-accuracy benchmarks.

Each task requires tests, actual command results, limitations and an updated backlog. Never mark a task complete merely because code was generated.
