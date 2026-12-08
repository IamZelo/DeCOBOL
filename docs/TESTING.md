# Verification strategy

Use unit tests for preprocessing, parsing, symbol resolution, PIC mapping, IR and lowering. Add golden IR/Java snapshots where useful, but do not equate snapshots with behavioural correctness. Use JUnit and later jqwik for boundary/property tests.

Differential runner: compile supported original COBOL with GnuCOBOL under explicit dialect/source-format settings; compile generated Java with javac; run both against identical controlled inputs, clock, locale and fixtures; compare exit status, stdout, relevant records/files and observable state. Normalize only documented platform differences. Record tool versions, inputs, commands and results. Use timeouts and restricted containers, no network or production credentials, limited resources and temporary directories. A missing oracle is an explicit unverified status, not a pass.

Test numeric limits, negative values, implied decimals, rounding, truncation, padding, initial values, branch boundaries, loop termination, missing copybooks, unknown statements and repeated AI failures. Add Payment regression only after obtaining actual source and layout. Keep CardDemo integration separate from small deterministic fixtures.

Report counts of supported/unsupported nodes, compilation outcome, differential tests passed/failed/skipped and unresolved diagnostics. Finite tests do not prove general equivalence. Never silently skip unsupported operations.
