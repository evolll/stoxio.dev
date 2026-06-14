---
name: instrument-table-watched
description: The instrument table doubles as the scheduler's collection set; the watched flag separates collected instruments from search-landed catalog rows
metadata:
  type: project
---

# instrument table: watched flag (finalized 2026-06-14)

The `instrument` table serves two roles at once:
1. The catalog of known instruments (for DB-backed search and id resolution).
2. The set the `MarketCollectScheduler` polls upstream for quotes/candles each cron tick.

These two were conflated, which made "store every searched instrument" dangerous: the scheduler
would poll hundreds of searched-but-unwanted instruments and blow the EastMoney rate limit.

## The fix: `watched` boolean column

- `instrument.watched` (NOT NULL, default false).
- `MarketCollectScheduler.collect()` reads `InstrumentRepository.findWatched()`, NOT
  `findAllInstruments()`. Only watched rows are collected.
- `WatchlistService.add()` sets `watched = true` (and upgrades an existing unwatched row).
- `WatchlistService.landDiscovered(list)` inserts search results with `watched = false`, never
  downgrading an existing row. Called from `MarketController.searchInstruments` so every search
  populates the catalog for offline/DB-served lookups without scheduling collection.

## watched MUST include holdings

A held instrument must be collected even if never explicitly watchlisted, or its valuation/PnL has
no data. Because the market module CANNOT depend on portfolio (dependency runs portfolio -> market),
the portfolio side pushes this: `HoldingProviderImpl.executeBuy` calls
`WatchlistService.markWatched(instrumentId, type, name)` (best-effort, won't roll back the trade).
`markWatched` creates the row if missing and flips watched=true. See [identifier-vocabulary]].

## Search paging

`InstrumentDiscovery.search(keyword, type, offset, limit)` is the paged overload (the 3-arg one
defaults offset 0). EastMoney's suggest API only takes a total `count`, so the impl fetches
offset+limit (x3 margin when a type filter is set) and slices locally. `MarketQuery.searchInstruments`
has a matching paged overload; `MarketAdvisorTool.resolveInstrument` takes an `offset` param so the
agent can page candidates. Frontend pages via `lib/useInfiniteScroll.ts` (IntersectionObserver).
