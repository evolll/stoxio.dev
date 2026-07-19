---
name: portfolio-board-trading-calendar
description: Portfolio aggregation + daily-PnL rebuild, watchlist/holding decoupling, multi-market trading calendar, and self-owned board classification design
metadata:
  type: project
---

# Portfolio fixes + trading calendar + boards (updated 2026-07-19)

## Current portfolio capabilities

- Portfolio performance uses a shared cash-flow-correct return series. The service reports Modified Dietz daily
  returns, XIRR money-weighted return, volatility, drawdown, Sharpe, Sortino, Calmar, CVaR, risk contributors,
  correlations, valuation points, and explicit history/FX/risk-free-rate statuses.
- Portfolio risk is an adapter over the performance snapshot rather than a second independent historical rebuild.
  This keeps valuation dates, cash flows, FX conversion, and missing-data semantics aligned.
- `DailyPnlBootstrapJob` runs once through the generic Job framework for portfolios that predate daily P/L projection;
  recurring projection refreshes continue through the portfolio P/L refresher.
- Investment-plan domain, persistence, scheduling, execution, REST, read-only Agent tools, and the `/portfolio/plans`
  frontend page currently exist in the dirty workspace. Backend and frontend compilation pass; focused tests were
  intentionally not added for v1.

## Holding aggregation (read-side only)
- Storage is still lot-per-buy (`HoldingEntity`, FIFO sell). `PortfolioAnalyzerImpl.positions()` now
  `groupBy { symbol }` and emits ONE `PortfolioPosition` per instrument: quantity = sum lots,
  cost = weighted-avg `sum(qty*cost)/sum(qty)` (CALC_SCALE=10 HALF_UP). `summary()` unchanged (derives from positions).
- `/portfolio/holdings` (lot-level `HoldingView`) is NOT used by the frontend; duplicate-rows bug was only the
  positions path. Do NOT add an aggregated `Holding`; aggregation lives in `PortfolioPosition`.

## Daily P/L driven by transaction_record (not lots)
- `DailyPnlRefresher` rebuild: `rebuild(userId)` -> `transactionRepository.findByUser` grouped by symbol ->
  `backfillInstrument`. Per instrument: full-series rebuild from first tx date (delete-from + recompute),
  quantity-held-on-date from signed cumulative tx deltas, `prevClose` = nearest prior trading day in candleMap
  (not `date.minusDays(1)`, which was 0 every Monday). Fully-sold instrument keeps held-period history.
- `DailyPnlRepository` and `BoardDailyRepository` are composite-PK plain `JpaRepository` + `JpaSpecificationExecutor`,
  queries via Specification + metamodel (NO JPQL anywhere now; the old JPQL in DailyPnlRepository was removed).
  Bulk delete via `JpaSpecificationExecutor.delete(spec)` inside the `@Transactional` backfill.

## Watchlist vs holding decoupled
- Removed `PortfolioAdvisorTool.ensureWatched` (it wrote the user watchlist on every agent trade). User watchlist
  (`watchlist_item`) and the market collection set (`instrument.watched` via `markWatched`/`ensureCollected`) are
  separate; only the latter is auto-set on a trade. See [[instrument-table-watched]].

## Trading calendar (multi-market)
- `TradingCalendar` (market-api): `isTradingDay(type,date)`, `lastTradingDay(type,onOrBefore)`.
  `TradingCalendarImpl` + `MarketRegion.of(type)` (CN/US/HK/CONTINUOUS). CN = packaged
  `resources/market/cn-trading-calendar.json` (AKShare calendar.json, 1990-2026). US/HK inferred from a
  representative index's daily bars (`INDEX.NDX`/`INDEX.HSI`) via MarketQuery (`@Lazy` to avoid wiring cycle),
  Caffeine 6h. CONTINUOUS (currency/crypto/global futures) always trading.
- `HoldingProviderImpl.trade` rejects non-trading-day trades (`ERROR_NOT_TRADING_DAY` P5006).
- REST `GET /trading-day?region=&date=` -> `{date,isTradingDay,lastTradingDay}`. Frontend PortfolioView
  shows a non-trading-day banner (checks STOCK_CN).

## Boards: self-owned ids, not coupled to EastMoney BK codes
- `BoardId` = `BOARD_<TYPE>.<slug>`, slug = 12-hex SHA-256 of the board name (no pinyin lib in project, so
  name-hash gives a stable id without transliteration). `BoardType` = GENERAL|INDUSTRY|CONCEPT (GENERAL = not yet
  classified; the reachable per-stock source has no type, classify later from a deployed env).
- Tables (Liquibase incremental `db/changelog/2.1.0/2.1.0-01-board.yaml`, wired into changelog.yaml): `board`
  (id, type, name, source_codes JSON text), `board_membership` (uk board_id+instrument_id), `board_daily`
  (composite PK board_id+date, one row/day). Upstream BK code lives ONLY in `board.source_codes` as
  `{"eastmoney":"BK0438"}` (per-source map; new source = new key, no schema change). External API/agent/frontend
  see only the self-owned id.
- `BoardQueryImpl.boardsOf(instrumentId)` (STOCK_CN only) DB-first, lazy `refresh` from F10 on miss.
  `BoardDailyScheduler` (fixed 15:30 cron in code) stores one close/board/day, reusing
  `EastMoneyResponseParser.parseQuote` (board quote uses `fltt=2`). REST `GET /instruments/{instrumentId}/boards`,
  `GET /boards/{boardId}/daily`. Frontend InstrumentView shows board chips.

**How to apply:** new market reads go through `MarketQuery`/`FundQuery`/`BoardQuery` (service layer + canonical-key
caching). Vendor-specific clients/parsers keep an `EastMoney` prefix; generic roles are the interfaces. No JPQL.
Board/board-list/board-quote on push2 are headless-blocked; verify those in a deployed env.
