# Market Module Capabilities

## Instrument types
`STOCK`, `FUND`, `ETF`, `INDEX`, `BOND`, `FUTURES`, `CURRENCY`, `CRYPTO`

## Unified instrument model
`Instrument(id, code, name, type, region, currency?)` — canonical `TYPE.REGION.code` computed id. Currency derived from `type + region` via `InstrumentCurrency.of()` — NOT stored in DB.

## Unified quote model
`Quote(symbol, name, last, changePercent, timestamp, open?, high?, low?, volume?)` — optional fields null for types where not applicable.

## Collectors (multi-source, fallback chain)

**Exchange-traded source chain (ordered by @Order):**
- `TencentPriceCollector` — STOCK/INDEX/ETF/BOND quotes and DAILY candles (qt.gtimg.cn GBK protocol); supports
  `FORWARD_ADJUSTED` through `qfqday` and `RAW` through `day`
- `SinaPriceCollector` — STOCK/INDEX/ETF/BOND/FUTURES quote + kline, A-share history kline with adjust factors
- `EastMoneyPriceCollector` — unified STOCK/INDEX/ETF/BOND fallback at @Order 20

**Fund and discovery sources:**
- `EastMoneyFundCollector` — FUND quotes and candle history via EastMoney fund endpoints
- `EastMoneyInstrumentDiscovery` — browse upstream via clist/get API, 1-hour cache per type, search with pagination

**Overseas sources (since 2026-06-14):**
- `YahooPriceCollector` — US stock/ETF/crypto quote + candles (keyless chart API), no INDEX
- `FinnHubPriceCollector` — STOCK_US quote only (candle API turned premium)
- `StooqPriceCollector` — US daily candles fallback
- `CoinGeckoPriceCollector` — CRYPTO quotes + candles

**Macro / News:**
- `EastMoneyMacroCollector` — GDP/CPI/PPI/PMI/M2/LPR via datacenter API
- `FREDMacroCollector` — US macro data (since 2026-06-14)
- Multiple news collectors: EastMoney, FinnHub, Google News, Yahoo, SEC EDGAR, GDELT, CNBC/MarketWatch/Nasdaq RSS

## PriceDataCollectorRegistry
Routes `quoteCollectors(id)` and `candleCollectors(id, adjustmentBasis)`. Returns ordered lists; callers iterate
with fallback on failure. `@Order` annotation controls priority.

`SourceHealthMonitor` — circuit breaker per collector: 3 consecutive failures marks source unavailable, auto-recovers after 5 min cool-down.

## Analysis and instrument facts

- `TechnicalAnalysisQuery` calculates fixed-policy MA/EMA, MACD, RSI, KDJ, Bollinger Bands, and volatility signals
  from available forward-adjusted daily candles. Insufficient history is an explicit status, not a zero value.
- `InstrumentPerformanceQuery` reads persisted total-return series and reports performance metrics with coverage and
  risk-free-rate status. `TotalReturnSeriesProvisioner` requests RAW source candles for non-fund instruments.
- `InstrumentFactsQuery` exposes typed snapshots for valuation, financial reports, and fund subscription rules. Each
  snapshot carries source, observed time, freshness/status, and typed payload rather than an unstructured map.
- `InstrumentCatalog` and `InstrumentRecallQuery` separate catalog observations and candidate recall from the canonical
  instrument table. EastMoney fund ranking is currently access-denied in the live probe; Sina index constituents remain
  the available exchange-traded recall fallback.
- Board composition has a generic source/synchronizer/snapshot-writer path with SWS and Sina composition sources;
  incomplete full snapshots are rejected rather than partially replacing stored membership.

## Scheduler

`MarketCollectScheduler` reads from instrument table (only `watched=true` instruments). `IsolatedCollection` abstraction per collection task. Spring scheduler cron expressions are fixed in code, not externally configurable.

`@EnableScheduling` added (was missing — collectors had never actually run before).

## Candle periods
`CandlePeriod` enum: MIN_1, MIN_5, MIN_15, MIN_30, MIN_60, DAILY, WEEKLY, MONTHLY. Maps to source-specific parameters.

## REST endpoints

Current paths — instrument-related:
- `GET /instruments/{instrumentId}` — instrument detail
- `GET /instruments/quotes?instrumentIds=...` — latest quotes for multiple instruments
- `GET /instruments/{instrumentId}/quote` — latest quote
- `GET /instruments/{instrumentId}/profiles` — available typed instrument profiles
- `GET /instruments/{instrumentId}/profiles/{profileType}` — one typed profile
- `GET /instruments/candles?instrumentIds=...&limit=30` — candles for multiple instruments
- `GET /instruments/{instrumentId}/candles?limit=30` — daily candles
- `GET /instruments/{instrumentId}/technical-indicators` — fixed-policy technical analysis
- `GET /instruments/{instrumentId}/performance` — instrument performance metrics
- `GET /instruments/search` — browse upstream
- `GET /instruments/{instrumentId}/constituents` — fund/ETF constituents
- `GET /instruments/{instrumentId}/boards` — board classification
- `GET /instruments/{instrumentId}/holdings` — fund holdings
- `GET /instruments/{instrumentId}/valuation` — fund NAV history
- `GET /instruments/{instrumentId}/calendar` — trading calendar for instrument
- `GET /trading-day` — global trading day check
- `GET /boards/ranking` — board ranking
- `GET /boards/{boardId}/daily` — board daily data
- `GET /boards/{boardId}/members` — board members

Current paths — macro:
- `GET /macro/{region}` — latest macro values
- `GET /macro/{region}/indicators/{indicator}` — macro indicator
- `GET /macro/{region}/indicators/{indicator}/history` — macro history

## Config
- Scheduler cron expressions are fixed in code and must not be exposed as runtime config.
- `market.macro.enabled-indicators` (default all 6)
- `market.news.categories` (default all 7)
- `market.source.*` — per-source API keys (empty → auto-disable)
- `market.source.fund.catalog-cache-file` — local file cache for EastMoney `fundcode_search.js`
- `market.social.platforms` — social sources (deferred)

## Dual-id entity pattern

All market entities use the project-wide dual-id convention:
- Internal entities: single `Long PK (id)`
- External-facing entities: `Long PK (id)` + `resourceId` (ULID, unique index)
- Cross-entity references use `resourceId` (ULID string), not Long FK
- See `instrument-id-design.md` for full design
