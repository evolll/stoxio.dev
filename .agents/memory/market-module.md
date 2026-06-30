# Market Module Capabilities

## Instrument types
`STOCK`, `FUND`, `ETF`, `INDEX`, `BOND`, `FUTURES`, `CURRENCY`, `CRYPTO`

## Unified instrument model
`Instrument(id, code, name, type, region, currency?)` — canonical `TYPE.REGION.code` computed id. Currency derived from `type + region` via `InstrumentCurrency.of()` — NOT stored in DB.

## Unified quote model
`Quote(symbol, name, last, changePercent, timestamp, open?, high?, low?, volume?)` — optional fields null for types where not applicable.

## Collectors (multi-source, fallback chain)

**Primary source — EastMoney:**
- `EastMoneyMarketCollector` — unified collector for STOCK/INDEX/ETF/BOND (replaces old separate collectors)
- `EastMoneyFundCollector` — FUND quotes via JSONP net-value estimate endpoint (no OHLCV)
- `EastMoneyInstrumentDiscovery` — browse upstream via clist/get API, 1-hour cache per type, search with pagination

**Fallback sources (ordered by @Order):**
- `TencentMarketCollector` — STOCK/INDEX/ETF quote (qt.gtimg.cn GBK protocol)
- `SinaMarketCollector` — STOCK/INDEX/ETF/FUTURES quote + kline, A-share history kline with adjust factors
- `EastMoneyFundCollector` — FUND quotes only

**Overseas sources (since 2026-06-14):**
- `YahooMarketCollector` — US stock/crypto quote + candles (keyless chart API), no INDEX
- `FinnHubMarketCollector` — STOCK_US quote only (candle API turned premium)
- `StooqMarketCollector` — US daily candles fallback
- `CoinGeckoMarketCollector` — CRYPTO quotes + candles

**Macro / News:**
- `EastMoneyMacroCollector` — GDP/CPI/PPI/PMI/M2/LPR via datacenter API
- `FREDMacroCollector` — US macro data (since 2026-06-14)
- Multiple news collectors: EastMoney, FinnHub, Google News, Yahoo, SEC EDGAR, GDELT, CNBC/MarketWatch/Nasdaq RSS

## CollectorRegistry
Routes `quoteCollectors(type, region)`, `candleCollectors(type, region)`, `newsCollectors()`. Returns ordered list; caller iterates with fallback on failure. `@Order` annotation controls priority.

`SourceHealthMonitor` — circuit breaker per collector: 3 consecutive failures marks source unavailable, auto-recovers after 5 min cool-down.

## Scheduler

`MarketCollectScheduler` reads from instrument table (only `watched=true` instruments). `IsolatedCollection` abstraction per collection task. Cron from `market.collect.cron` config.

`@EnableScheduling` added (was missing — collectors had never actually run before).

## Candle periods
`CandlePeriod` enum: MIN_1, MIN_5, MIN_15, MIN_30, MIN_60, DAILY, WEEKLY, MONTHLY. Maps to source-specific parameters.

## REST endpoints

Current paths — instrument-related:
- `GET /instruments/{instrumentId}` — instrument detail
- `GET /instruments/quotes?instrumentIds=...` — latest quotes for multiple instruments
- `GET /instruments/{instrumentId}/quote` — latest quote
- `GET /instruments/candles?instrumentIds=...&limit=30` — candles for multiple instruments
- `GET /instruments/{instrumentId}/candles?limit=30` — daily candles
- `GET /instruments/search` — browse upstream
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
- `market.collect.cron` (default `0 0 9 * * ?`)
- `market.macro.collect.cron` (default `0 0 6 * * ?`)
- `market.macro.enabled-indicators` (default all 6)
- News collection runs on a fixed 2-hour scheduler; there is no runtime cron config key.
- `market.news.categories` (default all 7)
- `market.source.*` — per-source API keys (empty → auto-disable)
- `market.source.fund.catalog-cache-file` — local file cache for EastMoney `fundcode_search.js`
- `market.social.collect.cron` / `market.social.platforms` — social sources (deferred)

## Dual-id entity pattern

All market entities use the project-wide dual-id convention:
- Internal entities: single `Long PK (id)`
- External-facing entities: `Long PK (id)` + `resourceId` (ULID, unique index)
- Cross-entity references use `resourceId` (ULID string), not Long FK
- See `instrument-id-design.md` for full design
