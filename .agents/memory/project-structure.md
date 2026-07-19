# Project Structure

Multi-module Gradle build with convention plugins:
- `:common` — shared base types (DataEntity, ErrorCode, StoxioException, HttpResponse, Money)
- `:common-data` — CommonRepository base, JPA pattern
- `:network` — shared external HTTP egress, source health and request permit infrastructure
- `:config` — layered config (TOML + env + database)
- `:user` (user-api, user-service) — registration, auth, roles, user preferences
- `:security` — JWT, password hashing, rate limiting, invitation codes
- `:market` (market-api, market-service) — **core financial data module** (instruments, quotes, candles, funds, news, macro, exchange rates, trading calendar, boards)
- `:portfolio` (portfolio-api, portfolio-service) — virtual holdings, trade/event projections, daily PnL, performance/risk analysis, watchlist, and investment plans
- `:recommendation` (recommendation-api, recommendation-service) — candidate recall, scoring, publication, personalization, evaluation, and capacity guard
- `:agent` (agent-api, agent-service) — LangChain4j AI advisor, conversation history, memory index, model catalog, scheduling, tools
- `:job` (job-api, job-service) — persistent job definitions, schedules, executions, triggers, and admin-run support
- `:push` — push channels
  - `:push:push-api` — mail config, push message strategies
  - `:push:notification-api` — Announcement/UserNotification interfaces, providers
  - `:push:notification-service` — entities, repositories, provider implementations
- `:server` — Spring Boot app, REST controllers, Liquibase migrations, admin endpoints, runtime state store
- `frontend/` — Vue 3 + TypeScript SPA (shadcn-vue, lightweight-charts, markdown-it), including market, portfolio performance, recommendations, model profiles, and job administration

## Key patterns
- **Collector pattern**: `PriceDataCollector` interface with per-source implementations, resolved by `PriceDataCollectorRegistry` via `@Order` priority. Multi-source fallback chain.
- **Provider pattern**: domain-facing interface (e.g. `HoldingProvider`, `AiModelProvider`) + `*Impl` in service module. Server never injects repositories directly.
- **Dual-id entities**: external entities have both `Long id` (PK) and `resourceId` (ULID unique, for external references). Internal entities use single `Long id`. See instrument-id-design.md.
- **Config system**: `ConfigSpecificationSupplier` + database-stored config, TOML fallback at `conf/stoxio.toml`
- **Persistence**: JPA entities extending `DataEntity`/`TimeAttributed` interfaces (no Entity base class), Liquibase migrations, `CommonRepository` base, `@Dao` + `*Repository` pattern
- **Scheduling**: generic persistent `JobRunner`/`JobScheduleContributor` execution for domain jobs, self-arming `TaskSchedulerService` for agent tasks, and `IsolatedCollection` for source collection boundaries.
- **Idempotent writes**: `saveCandle()` checks (code, period, barAt, adjustmentBasis) before insert/update;
  `saveQuote()` checks (instrument, day)
- **Circuit breaker**: `SourceHealthMonitor` — 3 consecutive failures marks source unavailable, 5 min auto-recovery

## Current status (2026-07-19)

The committed codebase has moved beyond the original market-and-chat baseline:

- `market` now includes multi-source quotes/candles, instrument catalog and recall, technical indicators, instrument performance, typed instrument facts, total-return series, risk-free-rate handling, board composition synchronization, macro, news, and trading-calendar support.
- `portfolio` includes lot/trade projections, transaction-driven daily P/L rebuilding, cash-flow-correct portfolio performance (Modified Dietz and XIRR), risk contributors, correlations, FX-aware status reporting, and the core trade-fee/profile boundaries.
- `recommendation` includes source recall, scoring, publication snapshots, personalization, forward-return evaluation, and capacity protection; REST and frontend surfaces are present.
- `agent` includes tiered database-backed model profiles, scheduled/headless agent runs, structured tool renderers, web search, and constrained public-page fetch. `server` and `push` also provide file-backed runtime state and persistent mail-delivery quota handling.
- `job` and the admin console expose schedule metadata, execution history, enable/disable controls, manual runs, and background runs.

The current workspace is dirty and contains implementation in progress beyond the last commit:

- Investment-plan API/domain/persistence/migration/scheduler/controller code is present in the workspace, together with trade-placement preparation changes, the read-only Agent tools, and the `/portfolio/plans` frontend page. Backend and frontend compilation pass; focused tests were intentionally not added for v1.
- Market source reliability fixes and portfolio persistence/projection refactors are also uncommitted. They must not be treated as a stable baseline until compiled and tested.

Known deferred or blocked work includes the credit-accounting post-turn hook, a productized daily brief, commercial-safe social sources, web-search parser fixtures and a source-health admin view, and the current EastMoney fund-ranking access denial. The local shell currently has no JDK; CI expects JDK 25, so build verification must run in a provisioned Java environment.

## Agent sub-modules
- `agent-api`: domain models (Trade, MemoryEntryType, AiModelTier, ScheduledAgentTask), provider interfaces, tool definitions
- `agent-service`: JPA entities, repositories, advisory service, tool implementations, memory store, model catalog, scheduling engine, headless runner

## API base path
`/api/v1` (literal `@Path`). Admin: `/api/v1/admin`.

## Web layer
`*Controller` classes, `*Request`/`*View` in `model/` subpackage. `@Api` = `@RestController` + `@RequestMapping`. `@AdminApi` = `@RolesAllowed("ADMIN")`.
