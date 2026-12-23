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
