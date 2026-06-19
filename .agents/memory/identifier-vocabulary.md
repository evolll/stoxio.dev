---
name: identifier-vocabulary
description: Authoritative glossary of instrument identifier field names (instrumentId vs code vs type vs symbol) across backend, API, agent, and frontend
metadata:
  type: project
---

# Instrument Identifier Vocabulary (authoritative)

The single source of confusion in this codebase is "what does this id-ish field hold". This is the
canonical answer. Extends [instrument-id-design.md](instrument-id-design.md). When introducing a new
field, pick the name from this table; do not invent a synonym.

## The real concepts

| Concept | Canonical name | Example | What it is |
|---------|---------------|---------|------------|
| Canonical id | `instrumentId` (params/type) / `id` (DTO field) | `STOCK.CN.600519` | `TYPE.REGION.code`, parseable without a DB lookup. The ONLY thing passed to tools, API paths, and navigation. |
| Bare market code | `code` | `600519`, `AAPL`, `00700` | Market-local ticker, ambiguous on its own. Display + upstream collector calls only. |
| Instrument type | `type` | `STOCK` | `InstrumentType` enum. Never call this `market`. |
| Region | `region` | `CN`, `US`, `HK`, `GLOBAL` | `Region` enum. The market dimension, separate from type. |

## Rules

- Backend (Kotlin/Java): canonical id is `InstrumentId` as a type in service/repository/domain
  layers, and `String` only at the web (Controller) boundary where it is parsed immediately.
- `InstrumentView{ id, code, name, type, region, currency }` is the DTO exposed to the frontend;
  `id` is the canonical string, `region` and `currency` are always present.
- `Instrument` has NO `symbol` field and NO `market` field. The domain model uses `code` / `type` / `region`.
- Agent tools: every market/portfolio tool takes a single `instrumentId` param (canonical string from
  the agent; parsed to `InstrumentId` at the tool boundary). Resolve free text via
  `resolveInstrument(query)` -> `InstrumentMatch{ id, type, name }`, then pass `id`.
- Agent directives (the ```directive``` fences): use `instrumentId` (one) or `instrumentIds` (list),
  never `symbol`. Values are canonical ids.
- Portfolio entities store `instrument_id varchar` (the canonical string); domain models and service
  interfaces use `InstrumentId` typed parameters. The Controller layer parses `String` to
  `InstrumentId` before calling service methods.

## Remaining legitimate uses of `symbol`

- News module: `MarketNews.symbol`, `NewsController /news/symbol/{symbol}`, `NewsCollector.fetchStockNews(symbol)` all use `symbol` to mean **bare code** (not canonical id). This is intentional.
- Upstream collector APIs: `ExchangeResolver.resolveSecid(symbol)`, `FinnHubClient.getQuote(symbol)` use `symbol` for the upstream ticker.
- Frontend `marketApi.quote/candles/calendar` params are named `idOrSymbol` and the backend path accepts both a canonical id and a bare code. Tolerated for on-demand lookups; prefer passing the canonical id.
---
name: identifier-vocabulary
description: Authoritative glossary of instrument identifier field names (instrumentId vs code vs type vs symbol) across backend, API, agent, and frontend
metadata:
  type: project
---

# Instrument Identifier Vocabulary (authoritative)

The single source of confusion in this codebase is "what does this id-ish field hold". This is the
canonical answer. Extends [instrument-id-design.md](instrument-id-design.md). When introducing a new
field, pick the name from this table; do not invent a synonym.

## The three real concepts

| Concept | Canonical name | Example | What it is |
|---------|---------------|---------|------------|
| Canonical id | `instrumentId` (params) / `id` (DTO field) | `STOCK_CN.600519` | `TYPE.code`, parseable without a DB lookup. The ONLY thing passed to tools, API paths, and navigation. |
| Bare market code | `code` | `600519`, `AAPL`, `00700` | Market-local ticker, ambiguous on its own. Display + upstream collector calls only. |
| Instrument type | `type` | `STOCK_CN` | `InstrumentType` enum. Never call this `market`. |

## Rules

- Backend (Kotlin/Java): canonical id is `instrumentId` as a method/tool parameter and `id` as a DTO
  field (e.g. `InstrumentView{ id, code, name, type, currency }`, `Instrument.id` computed property).
- `Instrument` has NO `symbol` field and NO `market` field. Renamed long ago to `code` / `type`.
- Agent tools: every market/portfolio tool takes a single `instrumentId` param (canonical). Resolve
  free text via `resolveInstrument(query)` -> `InstrumentMatch{ id, type, name }`, then pass `id`.
- Agent directives (the ```directive``` fences): use `instrumentId` (one) or `instrumentIds` (list),
  never `symbol`. Values are canonical ids.

## Known deviations (do not copy; clean up on contact)

- Frontend uses `symbol` everywhere (`Quote.symbol`, `Position.symbol`, `Holding.symbol`,
  `WatchlistItem.symbol`, component props, `:symbol` route param) and it ALWAYS holds the canonical
  id, not a bare code. This is the mismatch the "frontend variable unification" task targets:
  backend says `instrumentId`/`id`, frontend says `symbol` for the same value. Frontend `code` is the
  bare code (display only).
- `marketApi.quote/candles/calendar` params are named `idOrSymbol` and the backend path accepts both
  a canonical id and a bare code. Tolerated for on-demand lookups; prefer passing the canonical id.
- `NewsAdvisorTool.stockNews(symbol)` and `MarketNewsQuery.recentForSymbol(symbol)` take a BARE code
  (`600519`), not a canonical id. The one place `symbol` legitimately means `code` on the backend.

## Direction of travel

Frontend should migrate `symbol` -> the canonical-id meaning under a clearer name over time, but until
then: treat frontend `symbol` == backend `instrumentId` == canonical `TYPE.code`.
