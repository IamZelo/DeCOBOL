# Project history and lessons

## September 2026 — earlier DeCOBOL attempt
Earlier design used specialized parser/converter/optimizer/validator/documenter agents, LangGraph, Flask, React/TypeScript/Vite, Click CLI, llama.cpp, JDK 17+, Docker Compose and in-memory jobs before SQLite. It included low temperature, JSON constraints, Jinja fallback, MOCK_LLM and MAX_RETRIES=2. These are historical choices, not current architecture requirements. Earlier repository was described as specification/placeholders at one point; its current state is not verified.

The local model hallucinated and repeated mistakes. Deterministic FIELD_MAPPINGS and JAVA_SKELETON were intended to own fields and types. Lessons: preserve operand scale, VALUE clauses, groups, level 88 conditions, section ranges, SQL nodes and copybook provenance; never invent status codes or missing fields.

### Payment regression case
Known historical facts: COPY PAYRECIN, DB2 KALA12.PAYMENT, four-field validation and date-only-today behaviour. Exact copybook layout was unavailable; prior Java used a CSV placeholder. Observed migration issues included reversed EOF condition, infinite loop/no reads, missing independent field validation and missing real JDBC insert. Do not reconstruct missing source or layout from this summary. Recover original fixtures before implementing this regression; verify each rule against source. Never claim CSV is equivalent to the original record layout.

## December 2026 — restart
User wants a local-first COBOL-to-Java platform, using AWS CardDemo as eventual benchmark, after failed vibe-coded attempt. New direction: compiler-first Java core, typed IR, deterministic generation, differential verification, optional bounded AI. Build CLI first; web platform later. Previous agent-first stack is superseded as the proposed direction, subject to user confirmation.
