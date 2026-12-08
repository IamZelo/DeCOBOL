# Decobol

Local-first, verifiable COBOL-to-Java migration. The long-term benchmark is [AWS CardDemo](https://github.com/aws-samples/aws-mainframe-modernization-carddemo/tree/main).

## Goal
Generate Java that preserves legacy business behaviour, with traceability and explicit unsupported-feature diagnostics. A previous LLM-first attempt hallucinated and repeated mistakes; this design makes deterministic compiler components authoritative.

## Start here
Read AGENTS.md, docs/ARCHITECTURE.md, docs/DECISIONS.md and TASKS.md. CODEX_START.md contains the initial Codex prompt. This is a documentation scaffold; no executable implementation or pinned dependencies are supplied yet.

## Phase 1 analysis CLI
```sh
./gradlew run --args='analyze src/test/resources/simple-storage.cbl --format FIXED'
./gradlew installDist
build/install/decobol/bin/decobol analyze src/test/resources/simple-storage.cbl --format FIXED --output report.json
build/install/decobol/bin/decobol --help
build/install/decobol/bin/decobol ast src/test/resources/simple-storage.cbl --format FIXED --output ast.json
```

Formats: `FIXED` (default), `VARIABLE`, `TANDEM`. `FREE` is not verified. Standard output contains one JSON report; parser logging is directed to standard error. Exit codes: `0` parsed within the limited analysis scope, `1` incomplete with diagnostics, `2` invalid arguments, `3` internal or report-writing failure. `PARSED` does not mean the source is ready to migrate or that procedure semantics are supported.

The version 1 report includes source identity, format, status, compilation units, working-storage symbols and diagnostics. Null `rawValue` means no VALUE clause. Coordinates marked `PREPROCESSED_UNVERIFIED` are parser positions in preprocessed text, not verified original-file positions; end positions may be null. PIC, VALUE and USAGE strings come from ANTLR tokens and may omit original whitespace. Selected CALL, READ, GO TO, EXEC SQL and EXEC CICS nodes produce unsupported diagnostics; other procedure constructs are not inventoried yet.

`decobol ast` exports a version 1 normalized syntax tree alongside the shared working-storage symbol inventory. Nodes have stable traversal IDs, ordered children, kinds, attributes, support and resolution status, optional symbol references and source provenance. The AST covers selected structure and statement forms; unsupported statements are opaque and unresolved references carry diagnostics. A successful AST export does not establish COBOL behavior or migration readiness.

Start with small standalone COBOL programs. Establish differential tests before adding AI or attempting CardDemo. Local inference is preferred; no cloud service is required by design.
