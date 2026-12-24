# Architecture

## Pipeline
Source inventory → preprocessing → COBOL parse tree/semantic graph → symbol and layout analysis → typed IR → deterministic lowering → Java AST → Java source → compile → differential verification → report.

P1-05 adds a Decobol-owned normalized syntax tree between the ProLeap concrete parse tree and typed IR. It preserves ordered program-unit, division, declaration, sentence and selected statement nodes with deterministic identities and preprocessed-source provenance. Program-unit boundaries retain nested ownership; program and symbol identities use parsed PROGRAM-ID. Clause text is sliced from the preprocessed parser stream and remains unverified against original source. The AST references the shared working-storage symbol inventory rather than copying it into each node. `AstResult.findNode` supports node lookup; subtrees are immutable. The AST describes extracted syntax, not control flow, data flow or translation semantics.

Preprocessing handles source format, COPY/REPLACE, include resolution and source maps. Parser adapter isolates ProLeap/ANTLR APIs. Semantic analysis resolves qualified names, scopes, PIC/USAGE, VALUE, group hierarchy, condition names, paragraph/section ranges and external dependencies. Preserve unsupported nodes rather than dropping them.

P1-06 inventories project programs and copybooks in `org.decobol.project`. Its graph edges point from a dependent to its dependency. `DECLARES_PROGRAM` links a file to a program but is metadata, not a dependency edge. COPY directives are read from the original file using ProLeap's line normalization and preprocessor grammar before expansion; CALL targets come from the existing AST. Cyclic COPY paths are detected before recursive parser expansion. Missing, ambiguous and unsupported references retain null targets and diagnostics. SCCs remain grouped in dependency-first ordering. This graph does not establish external library identity, control flow, data flow or migration readiness.

Later control flow and data flow passes must be built before translations that depend on their facts are considered supported. Future LLM context construction should select bounded AST subtrees, referenced symbols, dependency facts and diagnostics from verified analysis; it must not treat unverified AST syntax as semantic proof.

IR should represent typed expressions, operations, storage references, control flow, external calls and source spans. Distinguish syntax AST from semantic IR. Build CFG and call/dependency graphs when needed. Preserve PERFORM ranges and fall-through; do not blindly map every paragraph to an independent method. Use explicit control flow or a state machine when structured lowering is not safe.

P2-01 implements `org.decobol.ir` as immutable records and sealed type, expression, initialization and operation families. One `parseAst` result supplies program-owned symbols and AST nodes; lowering never reparses source. Shared declarations carry PIC/VALUE/USAGE metadata and symbol IDs. Operations hold only operand expressions and references, plus an AST origin; an unsupported IF retains its subtree by AST ID and is not flattened into unconditional steps. The current executable subset is ordinary DISPLAY and plain STOP RUN. A structural validator checks identities, owners, parent hierarchy, references, types and provenance independently of semantic support. The IR report labels behavioral verification `NOT_RUN` until P2-02 provides a differential harness. `SUPPORTED_SUBSET` means representable within P2-01 only.

Project dependency reports now separate resolved dependency facts from overall analysis status and report migration readiness as unverified. `relevantCopybooks(program)` includes copybooks of transitively called programs. A resolved CALL can still leave migration semantics incomplete.

P2-02 adds `org.decobol.verification` independently of IR lowering and Java generation. `VerificationRequest` fixes source, candidate, input, arguments, tool paths, timeouts and byte limits. `ProcessRunner` starts argument vectors with a minimal explicit environment, closes stdin, concurrently drains both streams, terminates descendants on timeout and reports truncation. `VerificationEngine` checks tool versions, compiles COBOL and Java into separate per-case temporary trees, runs them independently, compares exact stdout/stderr/exit bytes, and removes artifacts unless retention is requested. `VerificationReport` emits a version 1 JSON document with stable `semanticResult` and separate timing/path metadata. Compiler diagnostics are separate from execution observations. A manually written Java candidate matching a fixture does not change any IR report's `NOT_RUN` status.

P2-03 adds `org.decobol.generation` as an in-memory pipeline from `CobolAstParser` through `IrLowerer` to a separate `GenerationEligibility` gate and typed-IR emitter. The gate revalidates IR structure, then requires one fixed-format program, explicit fitting supported initializers, supported declarations and operands, and no unsupported operation. `JavaNames` allocates fields by symbol identity. The small structured emitter selects fixed Java constructs from typed IR; it never inserts raw COBOL text as Java code. `GenerationService` writes checked artifacts and optionally calls the P2-02 `VerificationEngine`. `GenerationReport` keeps deterministic generation hashes and line mappings separate from volatile verification timings and temporary paths. Group nodes are metadata only; their members become independent Java fields, and group layout semantics are not claimed.

The `org.decobol.runtime` sources live in `src/main/java` and are bundled as source resources in the distribution. Generated artifacts copy the runtime sources and compile them with the generated main class using plain `javac`; neither ProLeap nor DeCOBOL is needed at runtime. `CobolDisplayRuntime` preserves the P2-03 API and delegates elementary storage rules to `CobolStorageRuntime`. The latter uses immutable width/precision/scale/usage descriptors, native `String` and `BigDecimal` values, and pure operation-specific functions. P2-04 adds verified alphanumeric and numeric assignment functions without changing IR or generated operation coverage. The generation report identifies the runtime contract version and every runtime source artifact. A versioned canonical JSON fingerprint replaces reliance on Java record `toString()` formatting.

Rule registry maps supported IR operations to Java AST via JavaParser. A Java compatibility runtime handles fixed-width storage, numeric semantics, record layout and later file/transaction adapters. Do not confuse JavaParser syntax validity with semantic equivalence.

Optional AI service receives a bounded unresolved IR fragment, verified symbols, source, runtime API contracts and diagnostics. It returns a structured candidate, never an unrestricted repository rewrite. Validate candidate against the same pipeline; unsupported remains unresolved if verification fails.

## Proposed repository layout
```
engine/       # parser, semantic, ir, analysis, transformer, generator
runtime/      # COBOL compatibility types and operations
cli/          # analyze, migrate, verify
benchmarks/   # fixtures and expected results
ai-service/   # later Python inference adapter
backend/      # later Spring Boot
frontend/     # later Next.js + Monaco
infra/        # later sandbox/deployment configuration
```
Start as a modular monorepo; create modules only as needed. Keep compiler core independent of web, database and inference. Reports should distinguish parsed, supported, generated, compiled, tested and unresolved; include source-to-target mapping and diagnostics. Passing finite tests is evidence, not proof of equivalence.
