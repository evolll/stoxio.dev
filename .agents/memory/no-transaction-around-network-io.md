---
name: no-transaction-around-network-io
description: Never wrap upstream HTTP/collector calls in @Transactional — it pins a JDBC connection and exhausts the pool
metadata:
  type: feedback
---

# Never wrap network I/O (fetch/read paths) with @Transactional

Any method that triggers upstream fetching (`collector.fetch*`, `*Client.get*`, captcha solving, etc.)
**must never be annotated with `@Transactional`**. This applies to both read paths and scheduled
collection.

**Why:** A transaction pins one JDBC connection until the method returns. Upstream HTTP calls are slow
(`MarketHttpConfiguration` response timeout 30s + `RateLimiter` sleep + `EastMoneyCaptchaSolver`
retry 20~40s when blocked). The connection is held hostage during network round-trips. Under
concurrency, the 20-connection pool (HikariCP `maximumPoolSize=20`) saturates instantly, and queued
requests time out after `connectionTimeout=30s` with `Connection is not available, request timed out`.
This is the real cause of "pool exhausted but scaling cannot fix it" — connections are kidnapped by
slow I/O, not pool size. This once caused a production avalanche on the `MarketController.candles`
→ `MarketQueryImpl.dailyCandles` path.

**Such transactions were never needed anyway:** write-side methods
`CandleRepository.saveCandle`/`QuoteRepository.saveQuote`/`updateExisting`,
`InstrumentRepository.upsertName` already commit independently via `@Transactional(REQUIRES_NEW)`;
reads are single queries with `open-in-view: false` and entities converted to DTOs immediately (no
lazy loading). Outer transactions contribute zero correctness value.

**How to apply:**
- Keep read + on-demand fetch methods non-transactional (canonical pattern in
  `MarketQueryImpl.candles()`, `MarketCollectScheduler.collect()` — both carry
  "Intentionally NOT @Transactional" comments). Persistence uses each repository's `REQUIRES_NEW`
  auto-commit.
- After fetching, re-read the DB via normal auto-commit queries (READ_COMMITTED sees just-committed
  rows). Do not wrap this in a transaction.
- `@Transactional` only for **pure multi-statement DB atomicity without network calls**:
  `NewsIngestionImpl.ingest`, `WatchlistServiceImpl.*`, `FundHoldingRepository.replaceReportDate`,
  and individual `REQUIRES_NEW` writes.
- 6 occurrences already cleaned: `MarketQueryImpl.dailyCandles/dailyChanges/dailyChangesInRange`,
  `BoardQueryImpl.refresh`, `MacroCollectScheduler.collect`, `NewsCollectScheduler.collect`.
- To detect regression: set `database.pool.leak-detection-threshold` to ~20000ms; Hikari prints the
  stack trace of timed-out connection holders.

See also: [[market-query-strategy]] (3-tier reads and scheduler de-transactionalization),
[[eastmoney-captcha]] (slow path source).
