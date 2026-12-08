# Decisions and open questions

Proposed baseline from December discussion: compiler-first Java 21, Gradle, ProLeap/ANTLR4, typed IR, JavaParser, CLI-first, local optional AI, differential verification. Earlier agent-first stack is historical. Keep decisions revisable; do not treat assistant recommendations as user-approved mandates.

Open: verify parser version, licensing, dialect and copybook support; choose exact Java package namespace and CLI library; determine IR granularity and runtime representation; select GnuCOBOL dialect flags from fixtures; benchmark Granite vs Qwen and context settings; decide SQLite vs PostgreSQL when persistence is necessary; decide whether Python service is needed versus direct llama-server calls; establish CardDemo commit and execution oracle.

Initial scope assumes standalone programs, not CICS/DB2 equivalence. No dependencies or tools have been installed or tested by this starter. Record decisions with date, alternatives, rationale and consequences.
