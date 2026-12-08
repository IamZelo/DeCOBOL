# Decisions and open questions

Proposed baseline from December discussion: compiler-first Java 21, Gradle, ProLeap/ANTLR4, typed IR, JavaParser, CLI-first, local optional AI, differential verification. Earlier agent-first stack is historical. Keep decisions revisable; do not treat assistant recommendations as user-approved mandates.

Open: verify parser version, licensing, dialect and copybook support; choose exact Java package namespace and CLI library; determine IR granularity and runtime representation; select GnuCOBOL dialect flags from fixtures; benchmark Granite vs Qwen and context settings; decide SQLite vs PostgreSQL when persistence is necessary; decide whether Python service is needed versus direct llama-server calls; establish CardDemo commit and execution oracle.

Initial scope assumes standalone programs, not CICS/DB2 equivalence. No dependencies or tools have been installed or tested by this starter. Record decisions with date, alternatives, rationale and consequences.

## 2026-12-08 — P1-01 foundation

- Use one Gradle Java 21 application project with a minimal CLI entry point. Separate modules can be introduced when the parser and semantic boundaries are clear; this avoids premature structure.
- Use Gradle 8.14.3, which supports running on Java 21 per Gradle's compatibility matrix. The wrapper was generated from a locally cached distribution.
- Use ProLeap `io.github.uwol:proleap-cobol-parser:v2.4.0` from JitPack. The upstream README advertises `4.0.0`, but Gradle could not resolve that coordinate from Maven Central; the JitPack POM for `v2.4.0` returned HTTP 200 and the parser smoke test passed. ProLeap is MIT licensed and its POM targets Java 17, compatible with the Java 21 project. Keep the parser behind an adapter in P1-02 because dialect coverage and source provenance remain unverified.
- Use JUnit Jupiter 5.13.4 for tests. No migration functionality is claimed by the CLI foundation.

## 2026-12-08 — P1-02 parser boundary

- `org.decobol.parser.CobolSourceParser` owns the public parse contract. Requests carry a source path and explicit format; results carry status, compilation unit names and diagnostics. ProLeap types stay inside `ProLeapParserAdapter`.
- The installed ProLeap v2.4.0 source defines `FIXED`, `TANDEM` and `VARIABLE`. Tests parse a minimal program in each. No explicit free-format enum was found; Tandem is an indicator-column format, so free-format support is not claimed.
- ProLeap's default `ThrowingErrorListener` stops on the first syntax error. It emits a preprocessed-text line and zero-based column in a string. The adapter converts the column to one-based, but marks the span `verifiedOriginal=false`; COPY expansion and preprocessing can change provenance. End positions are unavailable. Missing and empty files have null spans. Multiple syntax diagnostics and original source mapping remain unresolved.
- A parser exception produces `INCOMPLETE` with an error diagnostic. This does not establish full dialect coverage or semantic correctness. P1-03 should consume only the Decobol contract and retain unresolved provenance explicitly.
