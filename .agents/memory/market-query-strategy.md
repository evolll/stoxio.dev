---
name: market-query-strategy
description: Quote/candle/forex query priority, caching, batch fetch, and concurrency strategy
metadata:
  type: project
---

## Query strategy

### Missing-data invariant

Refresh cadence applies only when storage already contains data suitable for the requested scope,
type, and range. When a read has no corresponding stored data, or the requested range is incomplete,
it must attempt the upstream source immediately before returning unavailable. Missing data is not a
freshness state: market-closed, low-frequency, TTL, and scheduled-refresh rules must never suppress
first collection or gap filling.

Unified three-tier data read architecture: **L1 in-process Caffeine cache → L2 Postgres → L3 real-time upstream collector**.
All reads orchestrated by `MarketQueryImpl`. Cache keys are always based on `id.canonical` (`TYPE.code`),
**naturally covering all InstrumentTypes** (STOCK/CURRENCY/FUND/INDEX/ETF/BOND/FUTURES) — no per-type branching.

### Quote — L2-fresh prefers DB (not real-time first)
1. L1 quoteCache (TTL 45s) hit → return immediately
2. L2: DB has a snapshot with non-zero price and fresh (≤ `QUOTE_STALE_SECONDS`=300s) → use directly
3. L3: otherwise fetch real-time, persist to DB + write cache on success
4. L3 failure: stale DB value as fallback

**Why:** Although quotes are real-time, push2 blocking is triggered by request frequency. Real-time
priority would increase request volume, conflicting with the rate-reduction goal. "DB-fresh-first" is
a deliberate trade-off (user decision), using 45s cache + 300s DB freshness threshold to suppress
penetration. `fetchQuoteOnDemand` also reuses quoteCache (same canonical key) to avoid agent
round-trip penetration.

### Candle — L2 first, backfill on missing
1. L1 caches: `dailyCandlesCache` (key `canonical#limit`, 10min) / `candleSeriesCache` (default daily,
   10min) / `rangeCandleCache` (weekly/monthly/minute with range, key `canonical#klt#start#end`, 5min)
2. L2 first: `hasUsableSeries` checks sufficiency (enough bars + latest bar within 5 days) → return
   directly
3. L3: fetch real-time only when missing/insufficient/stale, **append to DB**.
   `CandleRepository.saveCandle` deduplicates by code+period+barAt+adjustmentBasis (`existsByCodeAndDate`),
   so RAW and forward-adjusted series coexist and forward-adjusted revisions do not overwrite RAW data
- `closePriceOnDate`: historical close price is immutable, `closePriceCache` key `canonical#date`,
  TTL 12h
- After persisting, call `invalidateCandleCaches()` to invalidate related caches
- `dailyChanges` reuses `dailyCandles`, no separate cache
- `dailyChangesInRange(symbol, start, end)`: calendar browsing fetches historical months by range
  **real-time + persist**. First queries `findByCodeAndDateRange`; only if no bars in range does it
  call `collector.fetchCandles(DAILY, fetchStart, end)` and `persistCandle` one by one, then
  `invalidateCandleCaches` + re-query DB (DB is the single source of truth). **Skips L1 cache**
  (range semantics differ from `canonical#limit`, and DB query is fast enough). To compute the
  range-start daily change, the query window extends forward by `BASELINE_LOOKBACK_DAYS`=14d to
  pick a baseline trading day, then `filter { !it.date.isBefore(start) }` after `toDailyChanges`.
  Non-trading days naturally produce no upstream bars, so "no zero-placeholders for non-trading days"
  is satisfied. Backend `GET /instruments/{instrumentId}/calendar?start&end` triggers this path; without
  start/end it falls back to `dailyChanges(limit)`. Frontend `CalendarCard`/`InstrumentView`
  accumulate paginated results by date Map.

**Why:** Candles are historical data, unchanged once stored (except the current day). DB is faster
and more reliable than real-time fetching.

### Currency (CURRENCY) and Fund (FUND)
- Forex uses the same push2 endpoint as stocks (`EastMoneyForexCollector`, secid prefix from
  `ForexMarketMap` 119/120/133), integrated into the unified cache and batch pipeline
- `ExchangeRateProvider` has its own separate cache for successful converted rates. This is **not
  redundant** with the service-layer quoteCache (one caches "raw quotes", the other caches
  "triangulated conversion results") — they are stacked, do not merge. Failed or missing rates are
  never cached, so a later request can immediately retry upstream collection
- Funds use a standalone endpoint (`EastMoneyFundClient`, fundgz/fund.eastmoney.com), **no batch
  interface**, fetched one-by-one with rate limiting

## Batch fetching (rate-reduction core) — Quote only

- REST exposes batch reads as instrument sub-resource collection queries:
  `GET /instruments/quotes?instrumentIds=...` and
  `GET /instruments/candles?instrumentIds=...&limit=30`. They are collection reads, not RPC-style
  batch actions.
- Batch endpoint: `push2/api/qt/ulist.np/get?secids=1.600519,0.000001,...&fields=f43,f57,f58,f170,f12,f13`,
  returns `data.diff[]`, multiple instruments in one call (mixed markets OK). `f12`=code `f13`=market,
  used to back-map to secid.
- `PriceDataCollector.fetchQuotes(ids): Map<canonical, Quote>` is a **default method**: by default
  calls `fetchQuote` individually, skipping failures (Tencent/Sina/Fund unchanged);
  `EastMoneyPriceCollector`/`EastMoneyForexCollector` override with true batch.
- **Candle has no batch interface** (push2his `secids=` returns rc:102 in testing; AkShare is single
  only). Candle rate reduction relies on L2-first + cache + once-daily scheduling.
- Scheduler (`MarketCollectScheduler`): quotes are grouped by the collectors returned from
  `PriceDataCollectorRegistry.quoteCollectors(id)`, one batch per source; candles are fetched individually with
  client-level rate limiting. Method-level
  `@Transactional` removed (network calls moved out of transactions, each save self-committing).

## Global constraints: rate limiting + concurrency

- **Rate limiting**: `network/throttle/SourceRateLimiter` (Guava token bucket, `throttled()` holds no external
  lock + optional jitter). One instance per upstream host: `EastMoneyClient` (push2, 200ms + 150ms
  jitter), `EastMoneyFundClient` (standalone). Fixed rhythm with jitter avoids crawler detection
  (push2 blocks by frequency). **Collection layer handles the rate limit; scheduler does NOT sleep.**
- **Concurrency**: virtual threads globally enabled (`spring.threads.virtual.enabled=true` +
  `AsyncConfiguration` changes `mainScheduledExecutorService` to `VirtualThreadTaskExecutor`,
  covering Tomcat/@Scheduled/@Async). Java 25 + Spring Boot 4. Synchronous blocking HTTP stack
  (RestClient/Apache HttpClient5) is nearly zero-cost under virtual threads.
  **Principle: minimize blocking/resource waste** — blocking rate limits are acceptable as a result.
- Failures are recorded in `MarketSourceHealth` through the shared typed source-health layer (3 consecutive
  failures → unhealthy for 5 min). `PriceDataCollectorRegistry` filters by instrument capability and health,
  then routes to the next source by @Order (Tencent → Sina → EastMoney for exchange-traded daily data).
- Block/unblock see [[eastmoney-captcha]]: per-IP, slider Validate → `/api/valid`, independent of
  cookies/fingerprints.

**How to apply:** New query methods must go through `MarketQueryImpl` three-tier orchestration with
caching (canonical key); all queries use the service layer, do not bypass (scheduler is the sole
exception that connects directly to collectors, because it is the write-side cron task). Cache only
successful results, never cache failures.
