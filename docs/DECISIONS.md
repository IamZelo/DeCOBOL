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

## 2026-12-08 — P1-03 working-storage inventory

- Extend `ParseResult` with immutable `WorkingStorageSymbol` records. The adapter walks ProLeap's working-storage `DataDescriptionEntryContainer` after one `analyzeFile` call, orders entries by start token index, and copies only Decobol-owned values. Identity includes compilation unit, parent identity and declaration ordinal, keeping duplicate names and separate FILLER entries distinct.
- Preserve parser clause text for PIC, VALUE and USAGE, with null meaning absent. ProLeap's `getText()` removes whitespace; this is parser text, not a byte-for-byte source slice. Conditions are distinct from groups and elementary entries. Source positions come from preprocessed tokens, have no verified original mapping or end position, and are marked accordingly.
- Interpret only unedited `X`/`X(n)` and `9`/`9(n)` repetitions, optional leading `S` for numeric, and `V` implied decimal. Length is picture character count, numeric precision is digit count, and scale is digits after `V`; none is physical byte size. No storage conversion is performed.
- REDEFINES, OCCURS, edited or other unrecognized pictures, non-DISPLAY usage including COMP-3, and unsupported levels produce error diagnostics and `INCOMPLETE`, while retaining available symbols. Group layout, packed-decimal size, condition evaluation, copybook provenance and full dialect support are unresolved. The tests verify metadata extraction, not COBOL execution equivalence.

## 2026-12-08 — P1-04 analysis report and CLI

- Add Jackson Databind `2.20.1` for JSON serialization. Maven Central returned its POM, which declares Apache 2.0. Tree construction fixes field order and handles escaping; no timestamps or generated IDs enter the report. The source identity is the caller-supplied normalized path, so callers seeking byte-identical reports must use identical path arguments and options.
- Schema version 1 reports `PARSED` or `INCOMPLETE`, format, compilation-unit names, every P1-03 symbol field and diagnostics. Null denotes absent clauses and unavailable spans. A scope statement explicitly limits interpretation: `PARSED` means only the inspected parsing and inventory work completed, not migration readiness.
- Order compilation units by parse-tree start token and declarations by their start tokens. If a parent ASG entry cannot be resolved to an identity, emit `UNRESOLVED_PARENT` and retain the child under a visibly unresolved identity. This branch is defensive; no fixture has yet triggered it.
- Traverse installed ProLeap parse-tree context classes for CALL, READ, GO TO, EXEC SQL and EXEC CICS only. These are explicit unsupported-node errors. This is not a complete procedure inventory; other statements, nested semantics and dialect extensions remain unverified. Coordinates are preprocessed and unverified against original source. Clause strings use ANTLR `getText()` and may differ from the original source whitespace.
- CLI parsing stays separate from the parser adapter. `run` returns an exit code for tests; the executable entry point exits with that code. Log4j warning output goes to stderr so JSON stdout stays parseable. Application scripts are generated by Gradle.

## 2026-12-08 — P1-05 normalized AST

- The installed ProLeap v2.4.0 `CompilationUnitContext`, division, section, paragraph, sentence, statement, identifier, literal and condition contexts are traversed after the same `analyzeFile` call used for working-storage symbols. No second parser or dependency was introduced. Decobol's immutable `AstNode` is a normalized syntax tree, separate from the concrete grammar tree, ASG symbol model and future typed IR.
- IDs are `node-N` in deterministic depth-first traversal order. Nodes retain ordered children, token-derived attributes, source spans marked `PREPROCESSED_UNVERIFIED`, support and resolution status. Shared symbols remain in the report once; declaration and uniquely resolved identifier nodes reference their identities. `AstResult.findNode` retrieves an immutable subtree by ID.
- Initial extraction covers compilation units, identification/program ID, data/working-storage declarations, procedure divisions, sections, paragraphs, sentences, DISPLAY, MOVE, ADD, SUBTRACT, COMPUTE, IF/THEN/ELSE, STOP RUN, GOBACK, PERFORM and CALL. Literals, identifiers, arithmetic expressions and relation/boolean conditions are extracted where ProLeap exposes corresponding contexts. MOVE source and target roles are verified for the ordinary TO variant. CALL remains unsupported for translation, and PERFORM variants are explicitly unverified. Unknown statement contexts become opaque nodes with errors.
- Unqualified duplicate names are ambiguous; missing names are unresolved; simple qualified names are matched against parent identity. This is bounded working-storage reference resolution, not a full ProLeap ASG reference resolver. Subscripts, function calls, external symbols, COPY provenance and broader qualification semantics remain unverified. No arbitrary first-match selection is made. `PARSED` for AST means only this extraction scope completed; it does not imply migration readiness.
- Declaration AST nodes are linked to the shared semantic inventory by ProLeap token index within the same parse pass, rather than by potentially colliding preprocessed line/column pairs. The public node and symbol types remain independent of ProLeap.
