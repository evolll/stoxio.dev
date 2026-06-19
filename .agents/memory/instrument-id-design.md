---
name: instrument-id-design
description: Unified financial identifier design (TYPE.code) and Money type decisions
metadata:
  type: project
---

## Instrument ID Design (finalized 2026-06-12)

**Canonical identifier `InstrumentId`** (value object in market-api):
- External single core ID: `TYPE.REGION.code`, e.g. `STOCK.HK.00700`, `STOCK.CN.600519`, `STOCK.US.AAPL`.
- DETERMINISTIC and parseable WITHOUT a DB lookup. Instruments cannot all be pre-stored, so
  on-demand queries resolve type+region+code on the fly and route to a collector.

**Naming conventions (unified 2026-06-12, region added 2026-06-15):**
- `Instrument.id` — computed property returning canonical `TYPE.REGION.code` string
- `Instrument.code` — bare market code (e.g. `600519`, `AAPL`, `00700`)
- `Instrument.type` — `InstrumentType` enum (STOCK, INDEX, FUND, ETF, BOND, FUTURES, CURRENCY, CRYPTO)
- `Instrument.region` — `Region` enum (CN, US, HK, GLOBAL)
- `Instrument.currency` — computed property via `InstrumentCurrency.of(type, region)`, NOT stored as a DB column (2026-06-18)
- NO `symbol` field (renamed to `code`), NO `market` field (use `type` + `region` instead)
- `InstrumentView` returns `{ id, code, name, type, currency }` (currency is always non-null, derived)
- `InstrumentCurrency` lives in market-api (moved from market-service/collector on 2026-06-18) so the
  domain model can compute currency without a DB lookup

**Agent tool parameters:**
- Single `instrumentId` parameter (canonical id) for all market tools (quote, dailyCloses, etc.)
- `resolveInstrument(query)` returns `InstrumentMatch { id, type, name }` — `id` is the canonical string
- `ToolArguments.requireInstrument(instrumentId)` parses via `InstrumentId.parse()`
- NO separate `symbol` + `market` dual parameters

**Frontend display:**
- Show `code` + type `Badge` separately (split on first dot)
- Pass full canonical `id` to API calls and navigation

## Money Type Design (finalized 2026-06-12)

**`Money(amount: BigDecimal, currency: String)`** in `:common` module:
- All price/amount fields use Money. `changePercent` stays Double, `volume` stays Long.
- Operator overloads: `+`, `-`, `*`, `divide()`, `negate()`, `isZero()`, `setScale()`
- `toCompactString()` → "CNY1800.00" format for LLM consumption

**ExchangeRateProvider interface:**
- `convert(from: Money, toCurrency: String, time: OffsetDateTime? = null): Money`
  Returns converted Money; falls back to original on rate unavailable (never null).
- `sum(values: List<Money>, toCurrency: String): Money`
  Multi-currency aggregation — each value converted individually, best effort.
- `latestRate(from, to): BigDecimal?` / `rateOnDate(from, to, date): BigDecimal?`

**Storage:**
- Instrument: NO currency column (removed 2026-06-18). Currency is derived from type + region via `InstrumentCurrency.of()`.
- Quote: `last numeric(20,6)` + `currency varchar(8)`. Entity stores BigDecimal, constructs Money.
- Candle: `open/high/low/close numeric(20,6)` + `currency varchar(8)`.
- Holding: `costPrice BigDecimal` + `currency varchar(8)` (native currency).
- `InstrumentRepository.upsertName(id, name)` — no longer takes currency (removed 2026-06-18).
- Conversion happens at REST interface layer and Agent tool layer, NOT in service layer.

**Currency conversion flow:**
- Internal services return native-currency Money
- Controller/tool layer calls `exchangeRateProvider.convert()` before building views
- Portfolio uses `exchangeRateProvider.sum()` for multi-position aggregation
- A lot is stored in the instrument's native currency; input currency converted at buy-date rate
