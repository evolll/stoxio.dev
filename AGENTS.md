# Stoxio Project

This is a multi-module Kotlin/Java stock analysis platform with AI agent capabilities.

## Project Memory (MUST READ)

**Before starting any task, read [.agents/memory/MEMORY.md](.agents/memory/MEMORY.md) for the full index of project knowledge.** Always consult the relevant memory file for context on conventions, architecture decisions, and current state.

**Before designing or implementing production code, read [.agents/memory/code-style-conventions.md](.agents/memory/code-style-conventions.md).** The Clean Code, object-oriented design, SOLID, nullability, naming, and Java-style Kotlin rules in that file are mandatory design constraints, not optional polish.

Key memory files:

| Topic | File |
|-------|------|
| Code style & naming conventions | [.agents/memory/code-style-conventions.md](.agents/memory/code-style-conventions.md) |
| Instrument ID & Money type | [.agents/memory/instrument-id-design.md](.agents/memory/instrument-id-design.md) |
| Agent design (storage, SSE, tools) | [.agents/memory/agent-design.md](.agents/memory/agent-design.md) |
| Frontend conventions | [.agents/memory/frontend-conventions.md](.agents/memory/frontend-conventions.md) |
| Data sources & reachability | [.agents/memory/data-source-reachability.md](.agents/memory/data-source-reachability.md) |
| Build & run setup | [.agents/memory/build-setup.md](.agents/memory/build-setup.md) |
| Project structure | [.agents/memory/project-structure.md](.agents/memory/project-structure.md) |

## Quick Reference

- **Language**: Mixed Java + Kotlin, Java-style Kotlin (one class per file, no top-level funcs)
- **API base**: `/api/v1`, controllers `*Controller`, admin `@AdminApi`
- **Build**: `./gradlew compileKotlin`, `./gradlew test`
- **Frontend**: `pnpm dev` (proxies to :6800)
- **Postgres**: `docker run -d --name postgres -e POSTGRES_PASSWORD=stoxio -e POSTGRES_DB=stoxio -p 5432:5432 postgres:16`
- **Reply in Chinese** (强制性指令)
