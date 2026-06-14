# Market Module Refactor - HANDOFF

## Current State

Market module has two Gradle modules:
- `market-api` — interfaces, domain models, enums, error codes (clean, no changes needed)
- `market-service` — all implementations (needs refactoring)

## Pain Points Identified

1. **Duplicated persist logic** — `MarketQueryImpl` and `MarketCollectScheduler` both convert domain→entity and save independently. Same for news.
2. **Inconsistent collector pattern** — Quote has `MarketDataCollector` + `CollectorRegistry`, News has `NewsCollector` + `NewsCollectorRegistry`, Macro has no interface.
3. **Duplicated constants** — `QUOTE_FIELDS`, `CANDLE_FIELDS1` etc. copy-pasted across 4 collectors.
4. **Hardcoded FALLBACK_ORDER** — `MarketQueryImpl` tries all instrument types sequentially, wasteful.
5. **InstrumentEntity drops fields** — `market`, `currency`, `meta` from `Instrument` not persisted.
6. **FundNetValue orphaned** — entity/repo/dao exist but nothing uses them.
7. **Entity uses String ULID as PK** — should be Long auto-increment + String resourceId (Lampray pattern).

## Target Architecture

```
market-api (no changes)
  ├── MarketDataCollector (interface)
  ├── MarketQuery (interface)
  ├── InstrumentDiscovery (interface)
  ├── NewsCollector (interface)
  ├── MarketNewsQuery (interface)
  ├── MacroCollector (interface) ← NEW
  └── domain models

market-service
  ├── collector/
  │   ├── eastmoney/
  │   │   ├── EastMoneyClient (HTTP)
  │   │   ├── EastMoneyDiscoveryClient (HTTP)
  │   │   ├── EastMoneyInstrumentDiscovery
  │   │   ├── EastMoneyMarketCollector (NEW, replaces 6 collectors)
  │   │   ├── EastMoneyConstants (NEW, shared constants)
  │   │   └── ExchangeResolver
  │   ├── tencent/
  │   │   ├── TencentMarketCollector (NEW, K-line fallback)
  │   │   ├── TencentKlineClient
  │   │   └── TencentResponseParser
  │   ├── CollectorRegistry
  │   └── MockMarketDataCollector
  ├── news/
  │   ├── collector/
  │   │   ├── EastMoneyNewsCollector
  │   │   ├── NewsCollectorRegistry
  │   │   └── MockNewsCollector
  │   ├── persistence/
  │   └── query/
  ├── macro/
  │   ├── collector/
  │   │   ├── EastMoneyMacroCollector (implements MacroCollector)
  │   │   ├── MacroCollectorRegistry (NEW)
  │   │   └── MockMacroCollector (NEW)
  │   ├── persistence/
  │   └── query/
  ├── persistence/ (entities with dual-key pattern)
  ├── query/ (simplified, no duplicate persist)
  ├── service/ (WatchlistServiceImpl)
  ├── schedule/
  └── config/
```

## Key Design Decisions

### Entity Pattern (from Lampray)
```kotlin
@Entity
@Table(name = "quote")
class QuoteEntity(
    @Column(name = "id", insertable = false, updatable = false)
    @Generated(event = [EventType.INSERT])
    var id: Long? = null,

    @Id
    @Column(name = "resource_id", length = 64, unique = true)
    var resourceId: String = "",
    // ...
) : DataEntity<String> {
    override fun getEntityId(): String = resourceId
    
    companion object {
        @JvmStatic
        fun Quote.toEntity(): QuoteEntity { ... }
    }
}
```

### Persist Pattern (no intermediate class)
```kotlin
// In Query or Scheduler:
val entity = domain.toEntity()
repository.save(entity)
```

### Collection Pattern (provider-based)
```kotlin
// One collector per data provider, not per instrument type
class EastMoneyMarketCollector : MarketDataCollector {
    override fun fetchQuote(symbol: String): Quote {
        val secid = resolveSecid(symbol)  // routes by InstrumentType
        return client.getQuote(secid, QUOTE_FIELDS)
    }
}
```

## Files to Create/Modify

### New Files
- `collector/eastmoney/EastMoneyMarketCollector.kt`
- `collector/eastmoney/EastMoneyConstants.kt`
- `collector/tencent/TencentMarketCollector.kt`
- `macro/collector/MacroCollector.kt` (interface, in market-api)
- `macro/collector/MacroCollectorRegistry.kt`
- `macro/collector/MockMacroCollector.kt`

### Files to Delete
- `collector/EastMoneyStockCollector.kt`
- `collector/EastMoneyIndexCollector.kt`
- `collector/EastMoneyBondCollector.kt`
- `collector/EastMoneyHkStockCollector.kt`
- `collector/EastMoneyUsStockCollector.kt`
- `collector/EastMoneyFundCollector.kt`
- `collector/EastMoneyResponseParser.kt` (merge into EastMoneyMarketCollector)
- `persistence/FundNetValueEntity.kt` (+ dao, repo, resource kind)
- `FundNetValue.kt` (from market-api)

### Files to Modify
- All entities: add `id: Long?`, rename `id` → `resourceId`, add `toEntity()` companion
- All repositories: update ID types
- `MarketQueryImpl.kt`: remove duplicate persist, remove FALLBACK_ORDER
- `MarketCollectScheduler.kt`: use `toEntity()`, remove duplicate persist
- `MarketNewsQueryImpl.kt`: use `toEntity()`
- `NewsCollectScheduler.kt`: use `toEntity()`
- `InstrumentEntity.kt`: add market/currency/meta columns
- `baseline-2.0.0.yaml`: add `id BIGINT AUTO_INCREMENT` to all tables

## Build Status

Current: BUILD SUCCESSFUL (with some pre-existing TS warnings in frontend)

## Reference Files

| Topic | Path |
|-------|------|
| Lampray entity pattern | `/tmp/lampray/lampray-content/article-service/.../ArticleEntity.kt` |
| Lampray ResourceIdGenerator | `/tmp/lampray/lampray-common-data/.../ResourceIdGenerator.java` |
| Stoxio ResourceIdGenerator | `common-data/.../ResourceIdGenerator.java` |
| Existing data model TODO | `.workflow/archive/2026-06-09-.../DATA-MODEL-TODO.md` |
| Code conventions | `.agents/memory/code-style-conventions.md` |
| Lampray patterns | `.agents/memory/lampray-patterns.md` |
