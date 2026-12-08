# Technology choices

| Area | Proposed choice | Timing |
|---|---|---|
| Core | Java 21, Gradle wrapper | Now |
| Parser | ProLeap, ANTLR4 | Now; verify dialect and API coverage |
| Java generation | JavaParser | Phase 2 |
| Graph analysis | JGraphT | When graph needs justify dependency |
| Verification | GnuCOBOL, javac, JUnit 5, jqwik | Incrementally |
| Isolation | Docker or equivalent restricted runner | Before executing untrusted programs |
| Inference | llama.cpp llama-server | Phase 4 |
| AI adapter | Python 3.12, FastAPI, Pydantic | Phase 4, only if needed |
| Platform API | Spring Boot | Later |
| UI | Next.js, TypeScript, Monaco | Later |
| Persistence | SQLite for local metadata if needed; PostgreSQL for multi-user platform | Deferred |

Local hardware baseline: RTX 4060 laptop, 8 GiB VRAM, Arch Linux. Start benchmarking Qwen2.5-Coder 7B Instruct Q4_K_M; 3B is a faster baseline, 14B may require CPU offload. Previously used IBM Granite 8B code instruct GGUF; retain as comparison. Weight sizes are not total VRAM use; context cache and buffers matter. Do not assume any model is best without tests.

Avoid LangChain/LangGraph/CrewAI, vector databases, Kubernetes, Kafka, fine-tuning and distributed microservices initially. Exact symbol lookup and deterministic state machines are preferred. No versions beyond language baselines have been verified or pinned.
