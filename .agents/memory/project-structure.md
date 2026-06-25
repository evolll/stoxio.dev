# Project Structure

Multi-module Gradle build with convention plugins:
- `:common` — shared base types (DataEntity, ErrorCode, StoxioException, HttpResponse, Money)
- `:common-data` — CommonRepository base, JPA pattern
- `:config` — layered config (TOML + env + database)
- `:user` (user-api, user-service) — registration, auth, roles, user preferences
- `:security` — JWT, password hashing, rate limiting, invitation codes
- `:market` (market-api, market-service) — **core financial data module** (instruments, quotes, candles, funds, news, macro, exchange rates, trading calendar, boards)
- `:portfolio` (portfolio-api, portfolio-service) — virtual holdings, P&L analysis, watchlist, daily PnL backfill
- `:agent` (agent-api, agent-service) — LangChain4j AI advisor, conversation history, memory index, model catalog, scheduling, tools
- `:push` — push channels
  - `:push:push-api` — mail config, push message strategies
  - `:push:notification-api` — Announcement/UserNotification interfaces, providers
  - `:push:notification-service` — entities, repositories, provider implementations
- `:server` — Spring Boot app, REST controllers, Liquibase migrations, admin endpoints
- `frontend/` — Vue 3 + TypeScript SPA (shadcn-vue, lightweight-charts, markdown-it)

## Key patterns
- **Collector pattern**: `MarketDataCollector` interface with per-source implementations, resolved by `CollectorRegistry` via `@Order` priority. Multi-source fallback chain.
- **Provider pattern**: domain-facing interface (e.g. `HoldingProvider`, `AiModelProvider`) + `*Impl` in service module. Server never injects repositories directly.
- **Dual-id entities**: external entities have both `Long id` (PK) and `resourceId` (ULID unique, for external references). Internal entities use single `Long id`. See instrument-id-design.md.
- **Config system**: `ConfigSpecificationSupplier` + database-stored config, TOML fallback at `conf/stoxio.toml`
- **Persistence**: JPA entities extending `DataEntity`/`TimeAttributed` interfaces (no Entity base class), Liquibase migrations, `CommonRepository` base, `@Dao` + `*Repository` pattern
- **Scheduling**: self-arming `TaskSchedulerService` for agent tasks, `@Scheduled` for collectors. `IsolatedCollection` abstraction per collector task.
- **Idempotent writes**: `saveCandle()` checks (symbol, date) before insert; `saveQuote()` checks (symbol, day)
- **Circuit breaker**: `SourceHealthMonitor` — 3 consecutive failures marks source unavailable, 5 min auto-recovery

## Agent sub-modules
- `agent-api`: domain models (Trade, MemoryEntryType, AiModelTier, ScheduledAgentTask), provider interfaces, tool definitions
- `agent-service`: JPA entities, repositories, advisory service, tool implementations, memory store, model catalog, scheduling engine, headless runner

## API base path
`/api/v1` (literal `@Path`). Admin: `/api/v1/admin`.

## Web layer
`*Controller` classes, `*Request`/`*View` in `model/` subpackage. `@Api` = `@RestController` + `@RequestMapping`. `@AdminApi` = `@RolesAllowed("ADMIN")`.
