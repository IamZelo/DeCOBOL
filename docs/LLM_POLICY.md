# Local LLM policy

AI is opt-in and never required for deterministic supported programs. Suitable uses: explain business rules with evidence, propose bounded unsupported transformations, suggest tests, and targeted repair. No invented identifiers, APIs, fields, status values or business semantics.

Use llama-server OpenAI-compatible API on loopback; schema/grammar constrained output where supported. Proposed candidate contract: sourceNodeId, proposedPatch, referencedSymbols, assumptions, unresolvedDependencies, diagnostics. Validate schema, symbol references, allowed patch scope, Java syntax, compilation and behavioural tests. Reject unresolved assumptions; no automatic acceptance based on confidence.

Start with low temperature (~0.1), record model/quantization, prompt version, sampling settings, context size, input hash and validation results. Retrieve exact symbols and dependencies before considering embeddings. Limit context to relevant verified facts.

Maximum two repair attempts after initial candidate (configurable); feed concrete diagnostics, fingerprint normalized candidate and failure signatures, stop early on repeated failures or no progress. Keep original source immutable. Mark unresolved and require review. Provide mock inference for deterministic integration tests. Do not execute arbitrary model commands or grant network/filesystem access.

Historical configuration (not current requirement): ibm-granite/granite-8b-code-instruct-4k-GGUF, llama-server -ngl 99, flash attention, context 16384, host 127.0.0.1, port 8080. Verify flags and actual model context support before reuse; 16K was configured despite 4k model naming. Do not assume that configuration is valid or optimal.
