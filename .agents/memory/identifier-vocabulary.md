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
