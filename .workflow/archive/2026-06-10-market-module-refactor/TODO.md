# Market Module Refactor - TODO

## Goal

Restructure market module for clearer layering, consistent patterns across subdomains (quote/candle, news, macro), and elimination of duplication.

## Entity Dual-Key Pattern (align with Lampray)

All external-facing entities use:
- `id: Long?` — auto-increment, `@Generated(event = [EventType.INSERT])`, `insertable = false, updatable = false`
- `resourceId: String` — ULID, `@Id`, used for external exposure and relations

Reference: `/tmp/lampray/lampray-content/article-service/.../ArticleEntity.kt`

## Tasks

### 1. Entity Dual-Key Migration

Apply to all market entities:

| Entity | File | Notes |
|--------|------|-------|
| QuoteEntity | `market-service/.../persistence/QuoteEntity.kt` | Add `id: Long?`, rename `id` → `resourceId` |
| CandleEntity | `market-service/.../persistence/CandleEntity.kt` | Same |
| InstrumentEntity | `market-service/.../persistence/InstrumentEntity.kt` | Same, also add `market`, `currency`, `meta` columns |
| FundNetValueEntity | `market-service/.../persistence/FundNetValueEntity.kt` | Same (or delete if unused) |
| MarketNewsEntity | `market-service/.../news/persistence/MarketNewsEntity.kt` | Same |
| MacroDataEntity | `market-service/.../macro/persistence/MacroDataEntity.kt` | Same |

For each entity also update:
- Repository: `findById` uses `resourceId`, add auto-increment `id` queries if needed
- Baseline YAML: add `id BIGINT AUTO_INCREMENT` column, `resource_id VARCHAR(64)` as PK
- View/DTO: expose `resourceId` (not `id`)

### 2. Entity Companion toEntity() Extension

Add `Domain.toEntity()` companion extension to each entity (Lampray pattern):
- `Quote.toEntity()` in `QuoteEntity.Companion`
- `Candle.toEntity()` in `CandleEntity.Companion`
- `Instrument.toEntity()` in `InstrumentEntity.Companion`
- `MarketNews.toEntity()` in `MarketNewsEntity.Companion`
- `MacroDataPoint.toEntity()` in `MacroDataEntity.Companion`

This eliminates duplicate persist logic in Query and Scheduler.

### 3. Unify Collection Interfaces by Provider

Current: 6 separate collectors per instrument type (Stock/Index/Bond/HK/US/Fund), all calling EastMoney with different secid prefixes.

Target: One `EastMoneyMarketCollector` that handles all types internally.

```
EastMoneyMarketCollector
  - fetchQuote(type, symbol)  → routes secid prefix by InstrumentType
  - fetchCandles(type, symbol, period, ...) → same routing
  - supports(type) → true for all EastMoney-backed types
```

Fallback: `TencentMarketCollector` for K-line only.

Delete: `EastMoneyStockCollector`, `EastMoneyIndexCollector`, `EastMoneyBondCollector`, `EastMoneyHkStockCollector`, `EastMoneyUsStockCollector`, `EastMoneyFundCollector`.

### 4. Extract EastMoney Constants

Move duplicated constants to `EastMoneyConstants`:
- `QUOTE_FIELDS`, `CANDLE_FIELDS1`, `CANDLE_FIELDS2`
- `FQT_FORWARD`, `END_LATEST`, `DATE_FMT`
- `SHANGHAI_PREFIX`, `SHENZHEN_PREFIX`

### 5. MacroCollector Interface

Add `MacroCollector` interface (align with quote/news pattern):
```kotlin
interface MacroCollector {
    fun supports(indicator: MacroIndicator): Boolean
    fun fetchLatest(indicator: MacroIndicator): MacroDataPoint?
    fun fetchHistory(indicator: MacroIndicator, limit: Int): List<MacroDataPoint>
}
```

Add `MacroCollectorRegistry`. Add `MockMacroCollector`.

Update `EastMoneyMacroCollector` to implement interface.
Update `MacroCollectScheduler` to use registry.

### 6. Simplify MarketQueryImpl Fallback

Delete `FALLBACK_ORDER`. Query methods should:
- `latestQuote(symbol)`: read from DB, if empty return null (controller decides type)
- `dailyCandles(symbol, limit, type)`: require `type` parameter, no blind fallback
- `fetchQuoteOnDemand(symbol, type)`: explicit type, no guessing

### 7. InstrumentEntity Add Columns

Add to entity and baseline:
- `market VARCHAR(32)` — exchange code (NASDAQ, SH, SZ, HK)
- `currency VARCHAR(8)` — currency code (USD, CNY)
- `meta TEXT` — JSON extended info

Update `toInstrument()` mapping.

### 8. Delete FundNetValue (or Wire Up)

FundNetValue has entity/repo/dao but no collector/query/scheduler. Options:
- A: Wire up (add FundNetValueQuery, collector returns FundNetValue)
- B: Delete (remove entity, repo, dao, domain model)

Recommend: B (delete). Can re-add when needed.

### 9. IdentifierGenerator → ResourceIdGenerator

Replace `IdentifierGenerator` with `ResourceIdGenerator` (already exists in common-data).
Update all market-service usages.

## Dependency Order

1. Entity dual-key migration (baseline + entities)
2. Entity toEntity() extensions
3. IdentifierGenerator → ResourceIdGenerator
4. Unify collection interfaces (EastMoneyMarketCollector)
5. Extract EastMoneyConstants
6. MacroCollector interface
7. Simplify MarketQueryImpl fallback
8. InstrumentEntity add columns
9. Delete FundNetValue

## Reference

- Lampray entity pattern: `/tmp/lampray/lampray-content/article-service/.../ArticleEntity.kt`
- Lampray ResourceIdGenerator: `/tmp/lampray/lampray-common-data/.../ResourceIdGenerator.java`
- Stoxio ResourceIdGenerator: `common-data/.../ResourceIdGenerator.java` (already exists)
- Existing DATA-MODEL-TODO: `.workflow/archive/2026-06-09-.../DATA-MODEL-TODO.md`
