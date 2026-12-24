# COBOL semantic contract

## P2-02 executed storage probes

With GnuCOBOL 3.2.0 `-x -std=default -fixed`, a PIC X(5) initialized from `ABC` displayed two trailing spaces, a PIC X(5) initialized from ` X Y ` kept both edge spaces, and `VALUE SPACES` displayed three spaces. An overlength `LONG` into PIC X(3) displayed `LON` and produced a compile warning. PIC S9(3)V99 displayed `+012.30` for positive and `-012.30` for negative values; unsigned PIC 9(3)V99 displayed `012.30`, and numeric zero displayed `000.00`. The literal `0012.30` displayed exactly those bytes. The exact combined output is recorded in `docs/TESTING.md`. These observations are limited to this compiler profile and these fixtures; they are not Java formatting rules or proof of other dialects.

## P2-03 executable contract

The initial generated runtime accepts printable ASCII only. It pads explicit PIC X values on the right to declared width without trimming; overlength values are rejected. Fitting DISPLAY decimals use declared precision and scale, leading zero padding, a decimal point when scale is positive, and `+` or `-` for signed fields. Signed and unsigned zero format as observed in the fixed-format profile. Numeric DISPLAY literals use validated original lexemes, including `0012.30`, `+0012.30` and `-0012.30`. Ordinary DISPLAY concatenates operands without inserted separators and appends one LF. Plain STOP RUN returns normally from Java main. These operations do not model physical bytes, group layout, MOVE, arithmetic or dialect-general behavior.


- PIC 9, S9, V, X, USAGE, sign, scale, storage width and dialect must be represented separately. Use BigDecimal for exact decimal arithmetic, not float/double. Integer types only when range and semantics justify them.
- Each operand retains its own scale; apply destination scale at assignment, not prematurely during COMPUTE. Truncation, overflow, ON SIZE ERROR and ROUNDED must follow the selected dialect and statement. HALF_UP is not a universal default; use it only where verified appropriate.
- PIC X moves require fixed-width semantics, padding and truncation; distinguish alphanumeric, numeric and group moves. Numeric high-order truncation must follow receiving field rules. Test signed and unsigned cases.
- Preserve VALUE clauses, initialization, groups, level 88 condition names (not independent booleans), OCCURS, REDEFINES and aliasing. Do not flatten overlapping storage into unrelated fields.
- Preserve paragraph/section ordering, fall-through, PERFORM THRU, loop tests, GO TO and termination. Unsupported flow must be diagnosed.
- Resolve COPY and COPY REPLACING with provenance; missing copybooks and DCLGEN are blockers for affected semantics.
- Preserve file OPEN/READ/WRITE/CLOSE, record formats, status and EOF transitions. Never invent status 00 or simulate successful reads. Preserve SQL host variables, indicators, SQLCODE and transaction semantics; never fabricate SQL success.
- CICS, VSAM, BMS, JCL, DB2 and encoding/packed decimal require explicit adapters or unsupported status. GnuCOBOL is not a full mainframe emulator.
- Use readable Java names (lowerCamelCase where appropriate), collision-safe mapping and traceability; style is secondary to behaviour.

## First oracle dialect and implicit initialization

The first differential verification profile is GnuCOBOL 3.2.0 with `-std=default -fixed`. For the verified simple working-storage subset, an alphanumeric item with no VALUE starts as spaces and a numeric item with no VALUE starts as zero. An explicit VALUE remains distinct from this default. This profile is a test target; a program's original compiler and dialect must be confirmed separately. The local fixture `implicit-initialization.cbl` printed `[   ]00Z` under the default profile and NUL bytes in the brackets under `-std=ibm`.

Until source dialect is established, a first executable DISPLAY that reads a uniquely resolved simple no-VALUE item is diagnosed as `IMPLICIT_INITIAL_VALUE_UNVERIFIED` and marks analysis incomplete. Later reads, aliases, group initialization, condition names and control-flow-dependent writes are not inferred from this check. Add data-flow analysis before translating any case that may depend on them. The [GnuCOBOL Programmer's Guide](https://gnucobol.sourceforge.io/HTML/gnucobpg.html) describes its initialization defaults and cautions that other compilers differ.

The P2-01 IR also checks **every represented ordinary DISPLAY operand**. A symbol read with no explicit VALUE yields `IMPLICIT_INITIAL_VALUE_UNVERIFIED`, including later DISPLAY statements. This is conservative: the IR does not prove whether a preceding MOVE or branch initialized that field. Such a program remains incomplete until data-flow evidence is available. No-VALUE declarations retain an `ABSENT` initializer rather than being converted to spaces or zero. PIC X width and decimal precision/scale are semantic attributes, not verified byte layout. A literal initializer stores its exact value separately from future padding, rounding and storage rules.

## First supported subset (proposal)
Standalone fixed-format programs with simple working-storage fields, literals, DISPLAY, MOVE, arithmetic and IF, followed by basic PERFORM/EVALUATE. ProLeap v2.4.0's installed source-format enum has no verified FREE mode. Add constructs only with positive, boundary and unsupported-case tests.

## P2-04 elementary storage contract

The runtime uses immutable `CobolStorageRuntime.AlphanumericType(width, PRINTABLE_ASCII, DISPLAY)` and `DecimalType(precision, scale, signed, DISPLAY)` descriptors. The only Java value representations are `String` and `BigDecimal`. Width is limited to 1–65,535; precision to 1–38; scale must be nonnegative and below precision. These are semantic limits, not byte-layout claims. Unsupported usage, encoding, storage categories and oversized descriptors fail explicitly.

| Operation and category | Runtime contract under `GNUCOBOL_3_2_DEFAULT_FIXED_STORAGE_V1` | Automatic generation |
|---|---|---|
| PIC X VALUE initialization | Printable ASCII; exact-width copy or right padding. Overlength rejected. | Supported for eligible explicit literals. |
| PIC X elementary assignment | `assignAlphanumeric` preserves leading/trailing spaces, right pads shorter input and truncates longer input on the right. | Unsupported until P2-05. |
| DISPLAY decimal VALUE initialization | `initializeDecimal` allows exact values and scale extension with zeros. Scale reduction, overflow and negative unsigned values rejected. | Supported for eligible explicit literals. |
| Elementary numeric MOVE | `assignDecimal` accepts a valid source value and descriptor, truncates excess fractional digits toward zero and excess high integer digits, extends scale with zeros, and drops a negative sign for an unsigned target. | Unsupported until P2-05. |
| Arithmetic result storage | No runtime conversion API. ROUNDED, size-error, overflow and receiving-field rules require P2-05 semantics. | Unsupported. |
| DISPLAY | `displayAlphanumeric` requires exact declared width; `displayDecimal` pads digits and emits verified sign/scale; `CobolDisplayRuntime.display` concatenates operands and writes LF as ASCII bytes. | Supported for eligible ordinary DISPLAY. |
| Alphanumeric ↔ numeric MOVE | Probe recorded, but no runtime conversion API; Java parsing/formatting is not assumed equivalent. | Unsupported. |

`CobolDisplayRuntime.alphanumeric`, `decimal` and `decimalDisplay` remain backward-compatible entry points and delegate to these descriptors. Initialization does not use assignment truncation rules. `assignDecimal` is a MOVE-specific contract, not an arithmetic result rule. BigDecimal cannot preserve a lexical negative zero sign; generated negative-zero VALUE literals remain rejected. Edited pictures, figurative constants beyond the existing subset, JUSTIFIED RIGHT, additional SIGN clauses, national data, binary/COMP/COMP-3, group movement, REDEFINES, OCCURS and reference modification remain unsupported.

## P2-04 GnuCOBOL probe record

Each source is retained under `src/test/resources/runtime/`. The installed `cobc (GnuCOBOL) 3.2.0` compiled each with `-x -std=default -fixed` and an isolated `/tmp` output path. Every compilation exited 0 with empty stdout/stderr and no warning; each run used empty stdin, exited 0 and emitted empty stderr. Exact stdout bytes are:

| Fixture | Stdout text (LF shown as `\n`) | Hex |
|---|---|---|
| `AlphaMove.cbl` | `[ABCDE][ A    ][ABC]\n` | `5b41424344455d5b2041202020205d5b4142435d0a` |
| `NumericMove.cbl` | `-012.34\|00012.34\|23.45\|012.3\|012.340\|012.34\|+123.45\|000.00\n` | `2d3031322e33347c30303031322e33347c32332e34357c3031322e337c3031322e3334307c3031322e33347c2b3132332e34357c3030302e30300a` |
| `NumericMoveBoundary.cbl` | `99.9\|99.9\|000\|+000\n` | `39392e397c39392e397c3030307c2b3030300a` |
| `ArithmeticStore.cbl` | `SIZE-ERROR\n012.34\|001.2\|001.3\|99\|001\n` | `53495a452d4552524f520a3031322e33347c3030312e327c3030312e337c39397c3030310a` |
| `CrossCategory.cbl` | `[0012][0012]\n` | `5b303031325d5b303031325d0a` |
| `NumericPrecision.cbl` | 37 zeroes, then `1\n` | `30303030303030303030303030303030303030303030303030303030303030303030303030310a` |

The numeric probes distinguish equal pictures, greater and smaller precision, scale extension and reduction, high-digit truncation, signed-to-unsigned and unsigned-to-signed movement, negative values, and zero. `NumericMoveBoundary` shows that a negative amount truncated to signed integer zero displays `+000`. `ArithmeticStore` shows that `ON SIZE ERROR` printed a marker and left the `99` receiver unchanged, while `ROUNDED` changed `1.29` to `1.3`; its unsigned negative result displayed `001`. These observations do not establish a general arithmetic conversion algorithm. The cross-category probe is evidence only; no corresponding runtime API is claimed. None of these probes establishes IBM Enterprise COBOL behavior.

Pure descriptors and conversion functions leave room for future constant folding, value propagation and runtime elimination. A replacement is valid only when its descriptor, operation-specific conversion rule, encoding policy, input range and output behavior are proven equivalent; every optimized artifact must be differentially re-verified. Matching finite fixtures does not prove equivalence for all inputs.
