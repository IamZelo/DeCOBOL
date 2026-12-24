# Verification strategy

## P2-02 required tests

Run `./gradlew test installDist --no-daemon --offline` for unit, process and existing regression tests. Run `./gradlew toolchainIntegrationTest --no-daemon --offline` for real GnuCOBOL/Java cases; this task fails explicitly when the selected toolchain is missing or incompatible. Integration tests cover normal matches, identical stdin delivery, compile failures, compiling but incorrect Java candidates, timeout, output limit and CLI JSON. Unit tests cover exact stream differences, padding, prefix, binary bytes, stderr and exit codes. Process tests cover startup failure, closed stdin, timeout and concurrent large-stream draining.

The local probe used `cobc (GnuCOBOL) 3.2.0`, `javac 21.0.13.1`, and `openjdk 21.0.13.1`. The `Storage.cbl` compile flags were `-x -std=default -fixed`; compilation succeeded with an overlength VALUE warning. Exact stdout hex was `5b41424320205d5b20582059205d5b2020205d5b4c4f4e5d0a2b3031322e33307c2d3031322e33307c3031322e33307c3030302e30300a303031322e33300a`, stderr empty, exit 0. This corresponds to `[ABC  ][ X Y ][   ][LON]`, followed by `+012.30|-012.30|012.30|000.00`, then literal `0012.30`, each line terminated by LF. These bytes come from executing GnuCOBOL, not BigDecimal formatting assumptions. The `ir-supported.cbl` oracle produced `BEGINABC  0012.30\n` (hex `424547494e4142432020303031322e33300a`). Overlength initialization is a compiler warning and probe only; it does not expand the supported IR subset.

## P2-03 generation and independent execution

Generated `Hello.cbl`, `ir-supported.cbl`, `generation/Values.cbl` and `generation/Escape.cbl` fixtures were compiled and compared through the P2-02 verifier using GnuCOBOL 3.2.0 `-x -std=default -fixed`, javac 21 `--release 21 -encoding UTF-8`, and Java 21; all matched exact stdout, empty stderr and exit 0. `Values.cbl` output bytes decode as `[ABC  ][ X Y ][XYZ]\n+012.30|-012.30|012.30|000.00|000\n0012.30\n+0012.30|-0012.30\n`. `Escape.cbl` validates double quotes, backslashes and COBOL doubled single quotes. The overlength and decimal-overflow fixtures remain unsupported even though the IR can represent their literals.

For an independent check, generated `ir-supported.cbl` artifacts were copied to `/tmp/decobol-p2-03-clean-final` and run with no DeCOBOL engine classpath:

```sh
javac --release 21 -encoding UTF-8 -d /tmp/decobol-p2-03-clean-final/classes /tmp/decobol-p2-03-clean-final/Cobol_Irsimple.java /tmp/decobol-p2-03-clean-final/org/decobol/runtime/CobolDisplayRuntime.java
java -XX:-UsePerfData -cp /tmp/decobol-p2-03-clean-final/classes Cobol_Irsimple
cobc -x -std=default -fixed src/test/resources/ir-supported.cbl -o /tmp/decobol-p2-03-oracle
/tmp/decobol-p2-03-oracle
```

All four commands exited 0. Both programs produced hex `42 45 47 49 4e 41 42 43 20 20 30 30 31 32 2e 33 30 0a`; `cmp` on redirected stdout files exited 0. The generation integration test also copies artifacts into a clean temporary directory, compiles with only those two source files, executes them, and compares exact bytes with GnuCOBOL.

Final P2-03 checks: `./gradlew test installDist --no-daemon --offline` passed 74 standard tests; `./gradlew toolchainIntegrationTest --no-daemon --offline` passed 9 toolchain tests. Installed `generate` returned exit 0 with `GENERATED`/`MATCH` for `ir-supported.cbl` and `Values.cbl`, and exit 1 with `UNSUPPORTED`/`NOT_RUN` for `ast-flow.cbl` and an overlength initializer. Two independent installed generations of `ir-supported.cbl` produced identical Java and runtime source files; main source SHA-256 was `90f96d501c1e5e6cbe43fe83fab021a3b4c2a96c1c72da61099c33c9b9583a18`. Installed `analyze`, `ast`, `ir`, `dependencies` and `verify` commands all returned exit 0 on their supported fixtures.

## P2-04 storage runtime probes and tests

The retained fixtures are `runtime/AlphaMove.cbl`, `NumericMove.cbl`, `NumericMoveBoundary.cbl`, `NumericPrecision.cbl`, `ArithmeticStore.cbl` and `CrossCategory.cbl`. Each was compiled with installed GnuCOBOL 3.2.0 using `cobc -x -std=default -fixed src/test/resources/runtime/<name>.cbl -o /tmp/decobol-p2-04-<name>`. All six compilations exited 0 with no warning or stderr. Runs used empty stdin, exited 0 with empty stderr; exact stdout text and hex are recorded in `docs/COBOL_SEMANTICS.md`. The arithmetic and cross-category fixtures remain observational probes, not supported automatic translations.

`RuntimeIntegrationTest` passes the three supported assignment probes and the 38-digit precision boundary to the P2-02 verifier with manually written Java candidates. Candidates call `CobolStorageRuntime` and `CobolDisplayRuntime` rather than printing expected output. Verification compiles the candidate and both runtime source files explicitly, checks GnuCOBOL/Java exact stdout, stderr and exit codes, and expects `MATCH`. Omitting `CobolStorageRuntime.java` produces `JAVA_COMPILATION_FAILED`. `CobolStorageRuntimeTest` covers descriptor bounds, initialization versus assignment, padding, truncation, sign and decimal formatting, scale and precision boundaries, and explicit rejection. Existing P2-03 generation integration tests compile every bundled artifact independently and still compare generated programs with GnuCOBOL.

The preflight removed 170 compiled `bin/` files from Git tracking with `git rm --cached -r bin`, leaving local files intact, and added `bin/` to `.gitignore`. Standard and toolchain suites were run before changes. Final `./gradlew test installDist --no-daemon --offline` passed 79 standard tests; `./gradlew toolchainIntegrationTest --no-daemon --offline` passed 11 toolchain tests. Installed `verify` returned MATCH for `AlphaMove`, `NumericMove` and `NumericMoveBoundary` manual Java candidates, and installed `generate --verify` returned GENERATED/MATCH for `ir-supported.cbl` and `Values.cbl`. Installed `analyze`, `ast`, `ir`, `dependencies` and the existing `verify` fixture returned exit 0. The three generated Java sources were copied to a clean directory; plain `javac --release 21 -encoding UTF-8` exited 0, Java exited 0, and `cmp` against separately compiled GnuCOBOL stdout exited 0. Exact independent stdout hex was `424547494e4142432020303031322e33300a`. Repeated generation yielded byte-identical main and runtime sources in separate output directories.

The additional installed `NumericPrecision` verification also returned MATCH for 38-digit PIC 9 formatting.


Use unit tests for preprocessing, parsing, symbol resolution, PIC mapping, IR and lowering. Add golden IR/Java snapshots where useful, but do not equate snapshots with behavioural correctness. Use JUnit and later jqwik for boundary/property tests.

Differential runner: compile supported original COBOL with GnuCOBOL under explicit dialect/source-format settings; compile generated Java with javac; run both against identical controlled inputs, clock, locale and fixtures; compare exit status, stdout, relevant records/files and observable state. Normalize only documented platform differences. Record tool versions, inputs, commands and results. Use timeouts and restricted containers, no network or production credentials, limited resources and temporary directories. A missing oracle is an explicit unverified status, not a pass.

For the first fixed-format fixtures, the installed oracle is GnuCOBOL 3.2.0 with `-std=default -fixed`. Compile and run the isolated initialization probe with:

```sh
cobc -x -std=default -fixed -o /tmp/decobol-init-probe src/test/resources/implicit-initialization.cbl
timeout 5s /tmp/decobol-init-probe
```

The verified stdout bytes are `b'[   ]00Z\n'`. With `-std=ibm` on the same fixture, the alphanumeric field instead contains three NUL bytes. Record compiler version, flags and raw bytes; do not normalize away this difference.
The oracle harness is now P2-02 and precedes P2-03 Java generation. P2-01 performed one bounded probe on `ir-supported.cbl`: `cobc -x -std=default -fixed -o /tmp/decobol-ir-supported src/test/resources/ir-supported.cbl` compiled with exit 0; a 5-second limited run exited 0 with exact stdout bytes `b'BEGINABC  0012.30\n'` and empty stderr. This is COBOL reference evidence only; no Java comparison has run.

Test numeric limits, negative values, implied decimals, rounding, truncation, padding, initial values, branch boundaries, loop termination, missing copybooks, unknown statements and repeated AI failures. Add Payment regression only after obtaining actual source and layout. Keep CardDemo integration separate from small deterministic fixtures.

Report counts of supported/unsupported nodes, compilation outcome, differential tests passed/failed/skipped and unresolved diagnostics. Finite tests do not prove general equivalence. Never silently skip unsupported operations.
