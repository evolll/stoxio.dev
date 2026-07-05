# Architecture Refactor Implementation Plan

## Goal

This refactor tightens module boundaries and simplifies public query APIs while keeping the codebase readable and
extensible.

Primary objectives:

- Keep persistence classes inside their owning feature.
- Prevent controllers, schedulers, jobs, tools, and cross-feature services from using repositories or entities directly.
- Reduce oversized services by extracting role-specific domain collaborators only where they remove real coupling.
- Consolidate duplicate market query methods into one clear entry per data kind.
- Use non-null public query contracts for required domain data, with explicit domain errors on missing or invalid data.
- Avoid creating parameter-object shells or excessive small interfaces.
- Keep `Admin` as a web/API access context only, not as an internal service or domain role.

## Non-Goals

- Do not perform a broad market package relocation before the query and persistence boundaries are stable.
- Do not preserve obsolete compatibility aliases unless a task explicitly requires compatibility.
- Do not split every query into tiny public interfaces.
- Do not introduce request or command objects whose only role is to reduce parameter count.
- Do not introduce internal `AdminQuery`, `AdminService`, or similar admin-shaped capabilities.

## Final MarketQuery Shape

`MarketQuery` remains the public market read facade. It should be small, stable, and explicit:

```kotlin
fun resolveInstrument(query: String): InstrumentId

fun findInstrument(id: InstrumentId): Instrument

fun searchInstruments(
    keyword: String,
    type: InstrumentType?,
    region: Region?,
    offset: Int,
    limit: Int,
): List<Instrument>

fun quote(id: InstrumentId): Quote

fun quote(id: InstrumentId, date: LocalDate): Quote

fun quotes(ids: List<InstrumentId>): Map<String, Quote>

fun quotes(ids: List<InstrumentId>, date: LocalDate): Map<String, Quote>

fun candles(
    id: InstrumentId,
    period: CandlePeriod,
    startDate: LocalDate,
    endDate: LocalDate,
    adjustmentBasis: CandleAdjustmentBasis,
): List<Candle>
```

Removed public API:

- `instrumentName(id)`
- `latestQuote(id)`
- `latestQuotes(ids)`
- `quoteOnDate(id, date)`
- `dailyCandles(id, limit, adjustmentBasis)`
- `dailyChanges(id, limit)`
- `closePriceOnDate(id, date, adjustmentBasis)`
- `fetchQuoteOnDemand(id)`
- `fetchDailyCandlesOnDemand(id, limit)`
- overloads or nullable parameters that make candle date semantics implicit

Public query methods return non-null domain data when the caller asks for a specific object. Missing data is represented
by a domain exception, not by `null`.

Allowed nullable or empty results:

- Internal private readers may still use nullable results for fallback probing.
- Search methods return an empty list when no candidate matches.
- Candle range queries return an empty list when no bars exist in the requested valid range.

## Market Error Semantics

Target market error names:

- `ERROR_INSTRUMENT_NOT_FOUND`: an instrument id or resolved query does not map to a known instrument.
- `ERROR_MARKET_DATA_NOT_FOUND`: the requested quote or candle-backed data is unavailable.
- `ERROR_NON_TRADING_DAY`: a single-day quote request targets a day that is not a trading day for the instrument.
- `ERROR_INVALID_DATE_RANGE`: start date is after end date, or the requested range is otherwise invalid.
- `ERROR_SOURCE_UNAVAILABLE`: upstream source failure.
- `ERROR_MACRO_SOURCE_UNAVAILABLE`: macro upstream source failure.
- `ERROR_INVALID_INSTRUMENT_ID`: instrument id syntax is invalid.

Single-day historical quote behavior:

- `quote(id, date)` validates the instrument first.
- If `date` is not a trading day for that instrument, throw `ERROR_NON_TRADING_DAY`.
- If it is a trading day but data cannot be read or collected, throw `ERROR_MARKET_DATA_NOT_FOUND`.

Batch quote behavior:

- `quotes(ids)` and `quotes(ids, date)` are strict.
- Returned maps must contain every requested canonical id.
- If any item cannot be resolved, throw the corresponding domain exception.

## Candle Query Rule

Every public candle query must include `startDate` and `endDate`.

There is no public "latest N candles" API. Callers that need a default chart range must choose dates at the boundary:

- UI daily chart: choose an explicit date window.
- Agent tools: derive a date window from the user's request or ask for clarification.
- Portfolio P/L: use first affected portfolio date through today.
- Trade price resolution: use the exact market date.

REST must follow the same rule:

- Keep one candle resource entry: `GET /instruments/candles`.
- Require `instrumentIds`, `start`, and `end`.
- Single-instrument client helpers may call the same resource with one id, but the server should not keep a second
  single-instrument candle path.
- Do not accept `limit` on candle resources.

## Collected Market Data Browser

The admin web layer must not access repositories directly from the server module.

Use a market-facing capability named `CollectedMarketDataBrowser`, but it must only compose child readers. It must not
operate on repositories itself. This is a general collected-data browsing capability owned by the market module; the
admin controller is only one web entry point that uses it.

Shape:

```kotlin
interface CollectedMarketDataBrowser {
    fun instruments(pageRequest: PageRequest): Page<CollectedInstrument>
    fun quotes(pageRequest: PageRequest): Page<CollectedQuoteSnapshot>
    fun news(pageRequest: PageRequest): Page<CollectedNewsArticle>
    fun macro(pageRequest: PageRequest): Page<CollectedMacroData>

    interface Instruments {
        fun browse(pageRequest: PageRequest): Page<CollectedInstrument>
    }

    interface Quotes {
        fun browse(pageRequest: PageRequest): Page<CollectedQuoteSnapshot>
    }

    interface News {
        fun browse(pageRequest: PageRequest): Page<CollectedNewsArticle>
    }

    interface Macro {
        fun browse(pageRequest: PageRequest): Page<CollectedMacroData>
    }
}
```

Rules:

- `CollectedMarketDataBrowserImpl` delegates only to the child interfaces.
- Each child implementation lives in the owning market feature and may use that feature's repository.
- Server admin controllers depend only on the facade.
- Server admin view models are built from domain/read models, not JPA entities.
- No internal market, portfolio, agent, user, or server service should be named `Admin*`.
- Existing admin use cases must be expressed as extensions of existing module capabilities, for example collected data
  browsing, model catalog maintenance, configuration editing, or notification publishing.

## Persistence Boundary Rules

Hard rules:

- `server` must not import `*.persistence.*`, `*Entity`, or `*Repository`.
- A feature must not import another feature's `persistence` package.
- Repositories and entities are only injected into owning feature stores/readers.
- Controllers, schedulers, jobs, agent tools, and cross-feature services depend on role interfaces or domain models.
- Public API modules must not expose JPA entities, Spring Data pages, or repository types.

Recommended internal role names:

- `TradeStore`: trade writes.
- `SettledTradeQuery`: settled trade read model access.
- `TradedInstrumentQuery`: instruments with settled trade history.
- `PortfolioEventLog`: portfolio event reads and writes.
- `HoldingSnapshotStore`: holding snapshot persistence.
- `CollectedMarketDataBrowser`: admin browsing facade.
- `SystemOperationsFacade`: server-side composition of existing module capabilities.

## System Operations Facade

The server module may expose a small facade for dashboard and maintenance endpoints, but it must not read repositories
directly.

Rules:

- `SystemOperationsFacadeImpl` composes module capabilities only.
- User counts come from `UserAccountStatistics`.
- Conversation counts and token totals come from `ConversationActivityStatsProvider`.
- Holding counts come from `HoldingStatistics`.
- Market collection counts, freshness, and manual collection trigger come from `MarketCollectionOperations`.
- `MarketCollectionOperations` follows the child-interface pattern:
    - `Quotes`
    - `News`
    - `Macro`
- The market collection facade delegates to child interfaces and does not import repositories.

## Admin Extension Capabilities

Admin endpoints may extend existing module capabilities, but the internal capability name must describe the business
role rather than the access context.

Current patterns:

- AI model editing uses `AiModelCatalog`.
- Runtime model resolution still uses `AiModelProvider`.
- Model configuration uses the full `AiModelConfiguration` value object.
- Secret changes use `changeApiKey(tier, apiKey)`, separate from public configuration.
- Invitation code operations use `InvitationCodeProvider` from `security-api`; service-layer entities stay in
  `security-service`.

Avoid:

- `Admin*Query`, `Admin*Service`, and similar internal names.
- Nullable `*Update` shells that only hide a long parameter list.
- Server admin views built from JPA entities.

## Current Integration Status

Completed in the current integration pass:

- `MarketQuery` duplicate methods were removed.
- Candle REST is consolidated to `GET /instruments/candles` with explicit dates.
- Frontend candle callers now provide explicit date windows.
- Instrument calendar REST now requires an explicit date window.
- `CollectedMarketDataBrowserImpl` delegates to child readers and does not use repositories.
- Server admin data views no longer depend on market JPA entities.
- Internal admin-named services and queries were renamed to business capabilities.
- AI model catalog and invitation code admin endpoints no longer depend on repositories or entities.
- Market persistence classes were moved out of the flat root `persistence` package into feature-owned packages:
    - `instrument.persistence`
    - `quote.persistence`
    - `candle.persistence`
    - `board.persistence`
- Shared storage helpers live in `market.storage`.
- `BoardQueryImpl` and `FundQueryImpl` now live under `board.query` and `fund.query`; the root `query` package keeps the
  aggregate `MarketQueryImpl`.
- `FundQueryImpl` no longer depends on EastMoney fund client/parser implementations directly. It depends on
  `FundNavReader`; `EastMoneyFundNavReader` owns the EastMoney client/parser details.
- Fund valuation naming now separates `publishedNav`, `upstreamEstimate`, and `selfEstimate` instead of using ambiguous
  `official*` internal names.
- `market-api` root now keeps only base language and module entry points:
    - `Instrument`
    - `InstrumentId`
    - `InstrumentType`
    - `Region`
    - `MarketQuery`
    - `MarketErrorCode`
- Concrete market API capabilities and models moved into feature packages:
    - `instrument`
    - `quote`
    - `candle`
    - `fund`
    - `currency`
    - `calendar`
    - `corporate`
    - `browse`
    - `collection`
- `WatchlistService` was renamed to `InstrumentWatchlist`, and its implementation moved from the generic `service`
  package to `instrument`.
- Shared collector runtime helpers moved from the flat `collector` root to `market.config`:
    - `RateLimiter`
    - `SourceHealthMonitor`
    - `MarketSourceConfigKeys`
- Board collector implementations moved from `collector.board` to feature-owned packages:
    - `board.collect.eastmoney`
    - `board.collect.sina`
- `CollectorRegistry` was renamed to `PriceDataCollectorRegistry` and reduced to price-data collector candidate lookup.
- `MarketDataCollector` was renamed to `PriceDataCollector`.
- `PriceDataCollector` now returns `Quote` directly; the old `CollectedQuote` wrapper was removed.
- Price-data candle collection requires explicit `startDate`, `endDate`, and `adjustmentBasis`; the old
  `fetchDailyCandles(limit)` convenience was removed.
- `MarketCollectScheduler` depends on narrow collection roles instead of repositories:
    - `WatchedInstrumentQuery` pages collection targets from the instrument feature.
    - `CollectedQuoteWriter` writes quote snapshots in the quote feature.
    - `CollectedCandleWriter` writes candle bars in the candle feature.
- Watched instruments are processed in stable pages instead of being loaded as one full list.
- Market collection packages were moved out of the retired flat `collector` tree:
    - `quote.collector.{provider}`
    - `fund.collect.{provider}`
    - `forex.collector`
    - `macro.collector`
    - `corporate.collector`
    - `profile.collector`
    - `upstream.eastmoney`
    - `upstream.finnhub`
    - `exchange.cn`
    - `instrument.discovery.{provider}`
- Provider-specific client/parser classes now live with their collector when they are single-use; shared provider
  clients live under `market.upstream`.
- Concrete `*MarketCollector` names were replaced with price-specific collector names such as `EastMoneyPriceCollector`,
  `SinaPriceCollector`, and `YahooFallbackPriceCollector`.
- Provider extension points that used `*Source` names were renamed to `*Collector`; the fund holding orchestration role
  is now `FundHoldingCollectionService`.
- Parser classes are no longer Spring components; collectors and clients own their parser instances directly.
- `MarketArchitectureGuardTest` pins the retired package, parser-bean, `market.share`, and mixed collection-store
  boundaries.
- Portfolio persistence isolation main slice is complete:
    - `InstrumentEventSyncJob` depends on `InstrumentEventPortfolioScope` and corporate-action mapper strategies.
    - `InstrumentEventImpactJob` depends on `DueInstrumentEventQuery`.
    - `InstrumentEventImpactRecorderImpl`, `HoldingSnapshotRefresherImpl`, `DailyPnlRefresherImpl`, and
      `PortfolioEventRecorderImpl` consume `SettledTradeQuery`, `PortfolioEventLog`, and/or `ActiveHoldingQuery`
      instead of cross-feature repositories.
    - `TradeProviderImpl` no longer writes holdings directly; it only validates sell availability and lets
      `HoldingSnapshotRefresherImpl` rebuild the holding snapshot.
- `ConversationHistory` was removed as a mixed interface. Callers now depend on:
    - `ConversationWriter`
    - `ConversationReader`
    - `ConversationOrganizer`
  The shared persistence implementation is `ConversationHistoryStore`, and snapshot capture is writer-only through
  `SnapshotAwareConversationWriter`.
- Agent task-runner fallback semantics are explicit:
    - `UnavailableTaskAgentRunner` throws `TaskAgentUnavailableException`.
    - `HeadlessTaskAgentRunner` fails with the same domain exception when a tier has no headless advisor.
    - `TaskExecutor` logs unavailable agent actions distinctly and marks the task failed.
- Agent schedule OCP cleanup is complete for action/trigger dispatch:
    - `TaskExecutor` executes registered `ScheduledTaskActionRunner` implementations.
    - `TaskScheduleCalculator` delegates first/next fire, event key, and default expiry behavior to
      `TaskTriggerScheduleRule` implementations.
    - `ScheduledTaskServiceImpl` no longer branches on `TaskTriggerType`.
- Directive snapshot fetchers are no longer placeholder-null contracts; `fetch` is non-null and per-occurrence failures
  are isolated by the capturer.
- Portfolio event payload dispatch was moved into payload behavior:
    - `InstrumentEventPayload.isValid()` / `portfolioImpacts(quantity)`
    - `PortfolioEventPayload.isValid()` / `cashAdjustments()` / `quantityChange()`
- Portfolio fee/date OCP cleanup is complete for the reviewed helper paths:
    - `TradeFeeScheduleEstimatorImpl` delegates rule estimation to `InstrumentFeeRuleEstimator` implementations.
    - `TradeDateResolverImpl` and `PriceDateResolverImpl` reuse `market.calendar.MarketRegion`.
- `MarketRegion` moved to `market-api` under `market.calendar`, so module consumers can share the region-to-zone rule
  without depending on `market-service`.
- Market non-Board OCP cleanup is complete for the reviewed paths:
    - `TradingCalendarImpl` delegates region behavior to `MarketRegionTradingCalendar` implementations.
    - `NewsDeduplicationStage` and `NewsContentQualityStage` delegate source priority and short-summary trust to
      `NewsSourceReputation`.
- Service-layer nullable cleanup main slice is complete:
    - `ExchangeRateProvider.latestRate`, `rateOnDate`, `convert`, and `sum` are non-null and throw market data errors
      on missing rates.
    - partial-conversion callers catch missing exchange rates locally and mark projection status explicitly.
    - `PortfolioAnalyzer.findPosition` expresses optional position lookup without technical null naming.

Known remaining work to continue:

- Board-related dispatch and daily refresh stay deferred until the user reopens that area.
- Service-layer nullable cleanup should continue as a follow-up scan, using clear business names for optional lookups or
  replacing nullable results with domain exceptions where callers require data.
- Documentation state cleanup for this workflow is complete.

Deferred for now:

- Board daily refresh (`BoardDailyScheduler` and `BoardQueryImpl.refresh()`) is intentionally not in the next work queue.
- `CollectedQuoteSnapshot` remains valid: it is an admin browsing read model for stored quote rows, not the removed
  `CollectedQuote` upstream wrapper.

## Handoff Checkpoint

Paused on 2026-07-04 after portfolio isolation, ConversationHistory split, agent runner cleanup, portfolio event OCP
cleanup, agent schedule OCP cleanup, portfolio fee/date cleanup, market non-Board OCP cleanup, and service-layer
nullable cleanup.

Last verified command:

```bash
cmd.exe /c gradlew.bat compileKotlin :agent:agent-service:test :portfolio:portfolio-service:test :market:market-service:test
```

Result: passed.

Important scans performed after the latest pass:

- No `MarketDataCollector` references remain.
- No `CollectedQuote` upstream wrapper remains.
- No `fetchDailyCandles(limit)` collector convenience remains.
- No old `market.collector.board` package references remain.
- No old `market.collector.RateLimiter`, `SourceHealthMonitor`, `MarketSourceConfigKeys`, or `CollectorRegistry` imports
  remain.
- No `ConversationHistory` interface or `SnapshotAwareConversationHistory` references remain.
- `cmd.exe /c gradlew.bat compileKotlin :agent:agent-service:test :portfolio:portfolio-service:test :market:market-service:test`
  passes after the latest integration.

Current behavior note:

- Price collectors no longer parse or return instrument display names. Instrument naming should come from instrument
  discovery, watchlist registration, or profile/instrument capabilities, not from quote collection.

Recommended next implementation order:

1. Continue service-layer nullable cleanup where public APIs still return nullable without clear business naming.
2. Keep Board daily refresh deferred until the user explicitly brings it back.

## Implementation Slices

### Slice 1: Market Query Surface

Owner: backend market worker.

Scope:

- Update `MarketQuery`.
- Update `MarketQueryImpl`.
- Update market error codes.
- Update backend callers in server market controller, portfolio services, and agent tools.
- Remove limit-based public candle calls.

Acceptance:

- No public market candle method accepts `limit`.
- `Instrument` and single `Quote` public reads are non-null.
- Backend code compiles against the new API shape.

### Slice 2: Collected Data Browsing Boundary

Owner: admin boundary worker.

Scope:

- Add `CollectedMarketDataBrowser` read models and child interfaces.
- Add market-service implementations per owning feature.
- Update `AdminDataController` to use the facade.
- Remove JPA entity imports from admin data view models.
- Keep all internal capability names admin-free. `AdminDataController` may keep the web-layer name.

Acceptance:

- `AdminDataController` injects no repository.
- Server admin data models import no market persistence entity.
- Browser facade delegates to child interfaces rather than repositories.

### Slice 3: Frontend Candle Date Migration

Owner: frontend worker.

Scope:

- Update frontend market API client.
- Replace numeric candle window calls with explicit start/end dates.
- Choose view-level default date ranges.

Acceptance:

- Frontend no longer calls candle APIs with a numeric limit.
- Chart and chat instrument cards still request explicit date ranges.

### Slice 4: Architecture Guard

Owner: integration follow-up.

Scope:

- Add a lightweight architecture check task after the first code slices stabilize.
- Start with the no-new-violations rule if existing unrelated violations remain.

Acceptance:

- The build can detect forbidden server and cross-feature persistence imports.
- The check can be wired into `check` once current planned violations are cleaned.

## Verification

Minimum verification after integration:

- `./gradlew compileKotlin`
- focused frontend type check or build if frontend files changed
- search for forbidden imports:
    - server persistence imports
    - cross-feature persistence imports
    - limit-based candle API calls
