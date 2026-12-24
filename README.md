# Decobol

Local-first, verifiable COBOL-to-Java migration. The long-term benchmark is [AWS CardDemo](https://github.com/aws-samples/aws-mainframe-modernization-carddemo/tree/main).

## Goal
Generate Java that preserves legacy business behaviour, with traceability and explicit unsupported-feature diagnostics. A previous LLM-first attempt hallucinated and repeated mistakes; this design makes deterministic compiler components authoritative.

## Start here
Read AGENTS.md, docs/ARCHITECTURE.md, docs/DECISIONS.md and TASKS.md. CODEX_START.md contains the initial Codex prompt. The Java 21/Gradle 8.14.3 CLI uses the MIT-licensed ProLeap parser v2.4.0.

## Phase 1 analysis CLI
```sh
./gradlew run --args='analyze src/test/resources/simple-storage.cbl --format FIXED'
./gradlew installDist
build/install/decobol/bin/decobol analyze src/test/resources/simple-storage.cbl --format FIXED --output report.json
build/install/decobol/bin/decobol --help
build/install/decobol/bin/decobol ast src/test/resources/simple-storage.cbl --format FIXED --output ast.json
build/install/decobol/bin/decobol dependencies src/test/resources/projects/valid --format FIXED --output dependencies.json
build/install/decobol/bin/decobol ir src/test/resources/ir-supported.cbl --format FIXED --output ir.json
```

Formats: `FIXED` (default), `VARIABLE`, `TANDEM`. `FREE` is not verified. Standard output contains one JSON report; parser logging is directed to standard error. Exit codes: `0` parsed within the limited analysis scope, `1` incomplete with diagnostics, `2` invalid arguments, `3` internal or report-writing failure. `PARSED` does not mean the source is ready to migrate or that procedure semantics are supported.

The version 2 report includes source identity, format, status, PROGRAM-ID-derived compilation-unit names, working-storage symbols and diagnostics. Symbol roots use PROGRAM-ID rather than the filename. Null `rawValue` means no VALUE clause. PIC, VALUE and USAGE clause text is sliced from ProLeap's preprocessed character stream, preserving spacing there; it is not a verified original-file slice. Coordinates marked `PREPROCESSED_UNVERIFIED` are parser positions in preprocessed text; end positions may be null. Selected CALL, READ, GO TO, EXEC SQL and EXEC CICS nodes produce unsupported diagnostics; other procedure constructs are not inventoried yet.

`decobol ast` exports a version 2 normalized syntax tree alongside the shared working-storage symbol inventory. Program-unit nodes retain nested ownership. Nodes have stable traversal IDs, ordered children, kinds, attributes, support and resolution status, optional symbol references and source provenance. The AST covers selected structure and statement forms; unsupported statements are opaque and unresolved references carry diagnostics. A successful AST export does not establish COBOL behavior or migration readiness.

`decobol dependencies <project-dir>` exports a version 2 project graph. It recursively discovers `.cbl`, `.cob` and `.cpy` files (case insensitive), with repeatable `--source-ext`, `--copybook-ext` and `--copybook-dir` options. Extension options add to the defaults; copybook directories are relative to the project unless absolute. File and program identities are project relative. Edges point from the dependent to its dependency. COPY and static CALL targets resolve only when unique; dynamic CALL targets remain unknown. Missing, ambiguous and unsupported references have null targets. The report includes nodes, edges, unresolved/ambiguous edge IDs, cycles, strongly connected components, dependency-first groups and diagnostics. COPY provenance is based on normalized original text and remains unverified; no end coordinates are claimed. Existing AST diagnostics, including `CALL_UNSUPPORTED` for translation, make the project status incomplete even when a CALL target resolves. Exit codes follow the commands above.

The dependency report additionally distinguishes `dependencyStatus` (`RESOLVED` or `INCOMPLETE`) from overall `status` and `migrationReadiness` (`UNVERIFIED`). Its `relevantCopybooks(program)` API includes copybooks of transitively called programs. A resolved CALL target does not establish migration support.

`decobol ir` exports IR schema version 1 without changing the existing analysis/AST/dependency schema versions. It uses the same AST parse pass and reports typed declarations, explicit/absent/unsupported initializers, exact decimal and text literals, resolved symbol reads, ordinary DISPLAY operands, plain STOP RUN, and unsupported operations. `structuralStatus` is independent of `semanticSupport`; `behavioralVerification` is `NOT_RUN`. The initial reference profile is `GNUCOBOL_3_2_DEFAULT_FIXED`. Non-FIXED formats remain unverified for executable IR. A supported-subset result means the IR can represent the selected constructs; it does not mean generated Java exists or that behavior has been verified.

The first executable oracle is locally installed GnuCOBOL 3.2.0 with `-std=default -fixed`. For the verified simple working-storage subset, no-VALUE alphanumeric fields start as spaces and no-VALUE numeric fields start as zero. A first executable DISPLAY of a simple no-VALUE field produces `IMPLICIT_INITIAL_VALUE_UNVERIFIED` until the source dialect is confirmed. Later reads require control/data flow analysis; this diagnostic does not claim complete read-before-write detection. See `docs/COBOL_SEMANTICS.md` and `docs/TESTING.md`.

Start with small standalone COBOL programs. Establish differential tests before adding AI or attempting CardDemo. Local inference is preferred; no cloud service is required by design.

## P2-02 differential verification

`verify` compares a fixed-format COBOL program with explicitly supplied, manually written Java source. It does not generate Java or change IR verification status.

```sh
./gradlew test installDist --no-daemon --offline
./gradlew toolchainIntegrationTest --no-daemon --offline
build/install/decobol/bin/decobol verify src/test/resources/verification/Hello.cbl \
  --java src/test/resources/verification/Hello.java --main-class Hello --output verification.json
```

Options include repeatable `--java`, `--copybook-dir`, and `--arg`, plus `--stdin-file`, `--cobc`, `--javac`, `--java-executable`, `--compile-timeout-seconds`, `--timeout-seconds`, `--output-limit-bytes`, `--case-id`, `--reference-profile`, and `--retain-artifacts`. `--format FIXED` and profile `GNUCOBOL_3_2_DEFAULT_FIXED` are the only executable choices. Output defaults to JSON on stdout, with no progress text there. Exit codes: `0` normal matching execution, `1` mismatch or unsuccessful verification, `2` invalid arguments, `3` unavailable toolchain or infrastructure failure. The `toolchainIntegrationTest` task fails if GnuCOBOL 3.2.0 or Java 21 is unavailable.

The reference profile is `GNUCOBOL_3_2_DEFAULT_FIXED`, using `cobc -x -std=default -fixed`; the harness checks the installed version before compiling. `javac --release 21 -encoding UTF-8` compiles candidates. Reports preserve raw stdout and stderr as Base64, exit codes, tool versions, compiler arguments, source hashes, mismatch offsets and escaped previews. `semanticResult` omits timing and temporary paths for deterministic comparison. A match applies only to the supplied sources, input, toolchain, and policy. The harness is for trusted local fixtures: temporary directories, ProcessBuilder and timeouts are not a security sandbox.

## P2-03 deterministic Java generation

`generate` lowers the existing typed IR into one standalone Java main class and a bundled minimal runtime source. Generation supports one fixed-format program with explicit printable ASCII and fitting DISPLAY decimal VALUE clauses, ordinary advancing DISPLAY, and plain STOP RUN. Group declarations organize supported elementary members; group storage operations remain unsupported. Incomplete IR and unsupported runtime conversions produce diagnostics and no executable artifacts.

```sh
build/install/decobol/bin/decobol generate src/test/resources/ir-supported.cbl \
  --format FIXED --output-dir /tmp/decobol-generated --verify --report /tmp/decobol-generation.json
mkdir -p /tmp/decobol-classes
javac --release 21 -encoding UTF-8 -d /tmp/decobol-classes \
  /tmp/decobol-generated/Cobol_Irsimple.java \
  /tmp/decobol-generated/org/decobol/runtime/CobolDisplayRuntime.java \
  /tmp/decobol-generated/org/decobol/runtime/CobolStorageRuntime.java
java -cp /tmp/decobol-classes Cobol_Irsimple
```

`--verify` is optional; without it, report `verificationStatus` is `NOT_RUN`. The version 1 generation report gives source and IR hashes, artifact hashes and paths, a runtime contract version, the main class, symbol mappings, source line mappings, diagnostics, and an embedded verification report when run. Repeated generation preserves source bytes. An existing artifact with different content causes `OUTPUT_COLLISION` and is not overwritten. Exit codes: `0` generated (and matched when `--verify` is used), `1` unsupported, collision or unsuccessful verification, `2` invalid arguments, `3` infrastructure failure. Generated programs need only the emitted Java sources at compile time, not the parser or DeCOBOL engine.

## P2-04 storage runtime

`CobolStorageRuntime` adds immutable elementary type descriptors and pure, profile-specific initialization, alphanumeric assignment and numeric MOVE conversion functions. These functions are available to manually written Java candidates and future P2-05 lowering; P2-04 does not generate MOVE or arithmetic operations. Descriptors cap printable-ASCII field width at 65,535 and DISPLAY decimal precision at 38. `CobolDisplayRuntime` keeps the P2-03 API and delegates storage formatting to the new component. Generated artifact sets now contain the main class plus both runtime Java sources; compile every artifact listed in the generation report. The runtime contract is `GNUCOBOL_3_2_DEFAULT_FIXED_STORAGE_V1`. See `docs/COBOL_SEMANTICS.md` for supported conversions and limits.
