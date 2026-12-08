# Decobol

Local-first, verifiable COBOL-to-Java migration. The long-term benchmark is [AWS CardDemo](https://github.com/aws-samples/aws-mainframe-modernization-carddemo/tree/main).

## Goal
Generate Java that preserves legacy business behaviour, with traceability and explicit unsupported-feature diagnostics. A previous LLM-first attempt hallucinated and repeated mistakes; this design makes deterministic compiler components authoritative.

## Start here
Read AGENTS.md, docs/ARCHITECTURE.md, docs/DECISIONS.md and TASKS.md. CODEX_START.md contains the initial Codex prompt. This is a documentation scaffold; no executable implementation or pinned dependencies are supplied yet.

## Planned CLI (not implemented)
```sh
decobol analyze hello.cbl
decobol migrate hello.cbl --output Hello.java
decobol verify hello.cbl Hello.java
# Later, explicitly opt in to local AI:
decobol migrate hello.cbl --ai
```

Start with small standalone COBOL programs. Establish differential tests before adding AI or attempting CardDemo. Local inference is preferred; no cloud service is required by design.
