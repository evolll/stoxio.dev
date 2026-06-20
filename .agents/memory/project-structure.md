# Project Structure

Multi-module Gradle build with convention plugins:
- `:common` — shared base types (DataEntity, ErrorCode, StoxioException, HttpResponse)
- `:common-data` — CommonRepository base
- `:config` — layered config (TOML + env + database)
- `:user` — registration, auth, roles
- `:security` — JWT, password hashing, rate limiting
- `:market` — **core financial data module** (instruments, quotes, candles, funds, news, macro)
- `:portfolio` — virtual holdings, P&L analysis, watchlist
- `:agent` — LangChain4j AI advisor, conversation history, memory, tools
- `:push` — push channels (outbound email + in-app notification)
  - `:push:push-api` — mail config, push message strategies
  - `:push:notification-api` — Announcement/UserNotification interfaces, providers
  - `:push:notification-service` — entities, repositories, provider implementations
- `:server` — Spring Boot app, REST controllers, Liquibase migrations
- `frontend/` — Vue 3 + TypeScript SPA

## Key patterns
- **Collector pattern**: `MarketDataCollector` interface with EastMoney implementations, resolved by `CollectorRegistry`
- **Config system**: `ConfigSpecificationSupplier` + database-stored config, TOML fallback at `conf/stoxio.toml`
- **Persistence**: JPA entities extending `DataEntity<String>`, Liquibase migrations, `CommonRepository` base
- **Scheduling**: `@Scheduled` cron-based, reads from instrument table for what to collect
- **Idempotent writes**: `saveCandle()` checks (symbol, date) before insert; `saveQuote()` checks (symbol, day)
- **Unified instrument model**: `Instrument` with type, market, currency, meta map
- **Quote**: unified snapshot with optional OHLCV fields (null for types where not applicable)

## API base path
`/api/v1` (literal `@Path`). Admin: `/api/v1/admin`.

## Web layer
`*Controller` classes, `*Request`/`*View` in `model/` subpackage. `@Api` = `@RestController` + `@RequestMapping`. `@AdminApi` = `@RolesAllowed("ADMIN")`.
