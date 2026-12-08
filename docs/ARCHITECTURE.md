# Architecture

## Pipeline
Source inventory → preprocessing → COBOL parse tree/semantic graph → symbol and layout analysis → typed IR → deterministic lowering → Java AST → Java source → compile → differential verification → report.

Preprocessing handles source format, COPY/REPLACE, include resolution and source maps. Parser adapter isolates ProLeap/ANTLR APIs. Semantic analysis resolves qualified names, scopes, PIC/USAGE, VALUE, group hierarchy, condition names, paragraph/section ranges and external dependencies. Preserve unsupported nodes rather than dropping them.

IR should represent typed expressions, operations, storage references, control flow, external calls and source spans. Distinguish syntax AST from semantic IR. Build CFG and call/dependency graphs when needed. Preserve PERFORM ranges and fall-through; do not blindly map every paragraph to an independent method. Use explicit control flow or a state machine when structured lowering is not safe.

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
