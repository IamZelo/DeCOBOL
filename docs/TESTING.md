# Verification strategy

## P2-02 required tests

Run `./gradlew test installDist --no-daemon --offline` for unit, process and existing regression tests. Run `./gradlew toolchainIntegrationTest --no-daemon --offline` for real GnuCOBOL/Java cases; this task fails explicitly when the selected toolchain is missing or incompatible. Integration tests cover normal matches, identical stdin delivery, compile failures, compiling but incorrect Java candidates, timeout, output limit and CLI JSON. Unit tests cover exact stream differences, padding, prefix, binary bytes, stderr and exit codes. Process tests cover startup failure, closed stdin, timeout and concurrent large-stream draining.

The local probe used `cobc (GnuCOBOL) 3.2.0`, `javac 21.0.13.1`, and `openjdk 21.0.13.1`. The `Storage.cbl` compile flags were `-x -std=default -fixed`; compilation succeeded with an overlength VALUE warning. Exact stdout hex was `5b41424320205d5b20582059205d5b2020205d5b4c4f4e5d0a2b3031322e33307c2d3031322e33307c3031322e33307c3030302e30300a303031322e33300a`, stderr empty, exit 0. This corresponds to `[ABC  ][ X Y ][   ][LON]`, followed by `+012.30|-012.30|012.30|000.00`, then literal `0012.30`, each line terminated by LF. These bytes come from executing GnuCOBOL, not BigDecimal formatting assumptions. The `ir-supported.cbl` oracle produced `BEGINABC  0012.30\n` (hex `424547494e4142432020303031322e33300a`). Overlength initialization is a compiler warning and probe only; it does not expand the supported IR subset.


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
