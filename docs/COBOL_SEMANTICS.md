# COBOL semantic contract

- PIC 9, S9, V, X, USAGE, sign, scale, storage width and dialect must be represented separately. Use BigDecimal for exact decimal arithmetic, not float/double. Integer types only when range and semantics justify them.
- Each operand retains its own scale; apply destination scale at assignment, not prematurely during COMPUTE. Truncation, overflow, ON SIZE ERROR and ROUNDED must follow the selected dialect and statement. HALF_UP is not a universal default; use it only where verified appropriate.
- PIC X moves require fixed-width semantics, padding and truncation; distinguish alphanumeric, numeric and group moves. Numeric high-order truncation must follow receiving field rules. Test signed and unsigned cases.
- Preserve VALUE clauses, initialization, groups, level 88 condition names (not independent booleans), OCCURS, REDEFINES and aliasing. Do not flatten overlapping storage into unrelated fields.
- Preserve paragraph/section ordering, fall-through, PERFORM THRU, loop tests, GO TO and termination. Unsupported flow must be diagnosed.
- Resolve COPY and COPY REPLACING with provenance; missing copybooks and DCLGEN are blockers for affected semantics.
- Preserve file OPEN/READ/WRITE/CLOSE, record formats, status and EOF transitions. Never invent status 00 or simulate successful reads. Preserve SQL host variables, indicators, SQLCODE and transaction semantics; never fabricate SQL success.
- CICS, VSAM, BMS, JCL, DB2 and encoding/packed decimal require explicit adapters or unsupported status. GnuCOBOL is not a full mainframe emulator.
- Use readable Java names (lowerCamelCase where appropriate), collision-safe mapping and traceability; style is secondary to behaviour.

## First supported subset (proposal)
Standalone fixed/free-format programs with simple working-storage fields, literals, DISPLAY, MOVE, arithmetic and IF, followed by basic PERFORM/EVALUATE. Add constructs only with positive, boundary and unsupported-case tests.
