# Handoff Document

## Project Overview

**Stoxio** — Personal investment portfolio + AI advisor. Kotlin, Spring Boot 4.0.6, PostgreSQL, LangChain4j.

Data source: EastMoney (push2 for quotes/candles, clist for discovery, datacenter for macro).

---

## Architecture

```
market-api    interfaces + domain models (zero framework deps)
market-service  collectors, persistence, schedulers (Spring beans)
server        REST controllers, Liquibase migrations
agent         LangChain4j AI tools
```

### Conventions (MUST follow)
- English only in code, ASCII only, no emoji
- Comments: body comments explain WHY only. KDoc describes WHAT and documents params
- Java-style Kotlin: one class per file, no top-level functions, companion objects for factories
- Kotlin sources under `src/main/java` (not `src/main/kotlin`)
- No BaseEntity superclass, each entity owns its @Id and audit fields
- JPQL prohibited, use JPA Criteria + Specification + Entity_ metamodel
- No fully-qualified type references in code bodies (always import)
- API base path: `/api/v1` via `@Api` annotation (`@RestController` + `@RequestMapping("/api/v1")`)
- Admin base path: `/api/v1/admin` via `@AdminApi` annotation
- Web layer: `*Controller` (not `*Resource`), `*Request`/`*View` in `model/` subpackage
- ErrorCode: Java enum implementing `ErrorCode` + `ErrorCodeFinder` + `ErrorCodeMessageProvider`, naming `ERROR_MODULE_DETAIL`, code is module letter + sequential number (M2001, P5001, N6001, etc.)

---

## Unified Data Model

### InstrumentType (10 types)
```
STOCK_CN, STOCK_US, STOCK_HK, FUND, ETF, INDEX, BOND, FUTURES, CURRENCY, CRYPTO
```

### Instrument
```kotlin
data class Instrument(
    val symbol: String,      // e.g. "600519", "AAPL"
    val name: String,        // e.g. "贵州茅台"
    val type: InstrumentType,
    val market: String?,     // e.g. "SSE", "NASDAQ"
    val currency: String?,   // e.g. "CNY", "USD"
    val meta: Map<String, String> = emptyMap(),  // type-specific metadata
)
```

### Quote (unified snapshot)
```kotlin
data class Quote(
    val symbol: String,
    val name: String,
    val last: Double,           // price, or NAV for funds
    val changePercent: Double,
    val timestamp: OffsetDateTime,
    val open: Double? = null,   // null for types without intraday
    val high: Double? = null,
    val low: Double? = null,
    val volume: Long? = null,
)
```

### Candle + CandlePeriod
```kotlin
data class Candle(date, open, high, low, close, volume)

enum class CandlePeriod(val klt: String) {
    MIN_1("1"), MIN_5("5"), MIN_15("15"), MIN_30("30"), MIN_60("60"),
    DAILY("101"), WEEKLY("102"), MONTHLY("103")
}
```

### MarketDataCollector (unified interface)
```kotlin
interface MarketDataCollector {
    fun supports(type: InstrumentType): Boolean
    fun fetchQuote(symbol: String): Quote
    fun fetchCandles(symbol: String, period: CandlePeriod, startDate: LocalDate?, endDate: LocalDate?): List<Candle>
    val sourceName: String
}
```
No type-specific methods. Fund NAV exposed through `Quote.last`.

### InstrumentDiscovery
```kotlin
interface InstrumentDiscovery {
    fun search(keyword: String, type: InstrumentType?, limit: Int): List<Instrument>
}
```

---

## Implemented Collectors

| Collector | Type | Upstream | Notes |
|-----------|------|----------|-------|
| `EastMoneyStockCollector` | STOCK_CN | push2 | Shanghai/Shenzhen prefix routing |
| `EastMoneyUsStockCollector` | STOCK_US | push2 | NASDAQ 105 / NYSE 106 / AMEX 107 |
| `EastMoneyIndexCollector` | INDEX | push2 | 000xxx->Shanghai, 399xxx->Shenzhen |
| `EastMoneyBondCollector` | BOND | push2 | 1/0 prefix routing |
| `EastMoneyFundCollector` | FUND | fundgz JSONP | NAV as Quote.last |
| `EastMoneyInstrumentDiscovery` | all | clist/get | 1-hour cache per type |
| `EastMoneyMacroCollector` | macro | datacenter | GDP/CPI/PPI/PMI/M2/LPR |
| `MockMarketDataCollector` | all | — | For testing (`stoxio.market.mock=true`) |

---

## Persistence

### Tables
| Table | Purpose | Growth |
|-------|---------|--------|
| `instrument` | User watchlist (symbol, name, type) | Bounded |
| `quote` | Latest snapshot per symbol (upsert per day) | ~53 rows/day |
| `candle` | Daily OHLCV (idempotent on symbol+date) | ~53 rows/day |
| `fund_net_value` | Fund NAV history | User-driven |
| `market_news` | News items (indexed on symbol+published_at) | Moderate |
| `macro_data` | Macro indicators (idempotent on indicator+date) | Bounded |

### Key patterns
- Idempotent writes: `saveCandle()` checks (symbol, date), `saveQuote()` checks (symbol, day)
- Quote unique constraint: `uq_quote_symbol`
- All entities extend `DataEntity<String>`
- **Repository pattern (lampray-aligned):**
  - Java DAO: `@Dao` interface extending `CommonDao<Entity, ID>` (empty, Java file)
  - Kotlin Repository: `@Component` class extending `CommonRepository<Entity, ID>`, takes DAO as constructor param
  - `CommonDao<T, ID>` extends `JpaRepository` + `JpaSpecificationExecutor`
  - `CommonRepository<T, ID>` wraps `CommonDao` via Kotlin delegation
  - Queries use Specification + `Entity_` metamodel, JPQL prohibited

---

## REST Endpoints

| Endpoint | Description |
|----------|-------------|
| `GET /market/quote/{symbol}` | Latest quote |
| `GET /market/candles/{symbol}?limit=30` | Daily candles |
| `GET /market/instruments/search?keyword=&type=&limit=` | Browse upstream |
| `GET /market/instruments` | List watched instruments |
| `POST /market/instruments` | Add to watchlist |
| `DELETE /market/instruments/{symbol}` | Remove from watchlist |
| `GET /macro/indicator/{indicator}` | Latest macro value |
| `GET /macro/indicator/{indicator}/history` | Macro history |
| `GET /macro/latest` | All latest macro values |

---

## Agent Tools

| Tool | Description |
|------|-------------|
| `MarketTools.getQuote(symbol)` | Latest price snapshot |
| `MarketTools.recentDailyCloses(symbol, n)` | Recent closing prices |
| `NewsTools.stockNews(symbol, n)` | Per-stock news |
| `NewsTools.categoryNews(category, n)` | Category news |
| `MacroTools.latestMacro(indicator)` | Latest macro value |
| `MacroTools.macroHistory(indicator, n)` | Macro history |

---

## Config (conf/stoxio.toml)

| Key | Default | Description |
|-----|---------|-------------|
| `market.collect.cron` | `0 0 9 * * ?` | Market data collection schedule |
| `market.macro.collect.cron` | `0 0 6 * * ?` | Macro data collection schedule |
| `market.macro.enabled-indicators` | all 6 | Which macro indicators to collect |
| `market.news.collect.cron` | `0 */30 * * * ?` | News collection schedule |
| `market.news.categories` | all 7 | Which news categories to collect |
| `security.jwt.*` | — | JWT config |
| `agent.*` | — | LLM provider config |

Config layering: TOML file + env vars + database (DATABASE wins).

---

## DB Migrations

`server/src/main/resources/db/changelog/db.changelog-master.yaml` includes:
0001-user-security, 0002-config, 0003-market, 0004-portfolio, 0005-agent, 0006-candle, 0007-macro, 0008-storage-optimization

---

## TODO (Next Agent work items)

See `TODO.md` for full details. Priority order:

### P0 — Portfolio & Holdings
1. `addHolding(symbol, buyDate, quantity)` tool — user provides 3 fields, system does the rest
2. `getPriceOnDate(symbol, date)` — lookup buy price from cache or upstream
3. Transaction + Lot data model (Moving Weighted Average display + FIFO internal tracking)
4. Holdings list & P&L display

### P1 — Cleanup
5. Verify no hardcoded symbols remain in collectors

### P2 — Market Info
6. News real-time upstream search fallback (DB-first, API fallback)

### P3 — Performance
7. Replace ConcurrentHashMap cache with Caffeine

### P4 — Global Markets
8. HK + global market Agent tools (on-demand, no storage)

---

## Build

```bash
./gradlew compileKotlin    # compile
./gradlew test             # test
```

Note: `common` module has pre-existing compilation errors (`ErrorCodeFinder` missing), unrelated to market module.

---

## File Map (key paths)

### market-api (interfaces)
- `market/market-api/src/main/java/com/lamprism/stoxio/market/`
  - `InstrumentType.kt`, `Instrument.kt`, `Quote.kt`, `Candle.kt`, `CandlePeriod.kt`
  - `MarketDataCollector.kt`, `MarketQuery.kt`, `InstrumentDiscovery.kt`
  - `macro/MacroIndicator.kt`, `macro/MacroDataPoint.kt`, `macro/MacroQuery.kt`

### market-service (implementations)
- `collector/` — EastMoneyStockCollector, UsStock, Index, Bond, Fund, Mock
- `collector/eastmoney/` — EastMoneyClient, EastMoneyFundClient, EastMoneyDiscoveryClient
- `collector/macro/` — EastMoneyMacroClient, EastMoneyMacroParser
- `persistence/` — InstrumentEntity, QuoteEntity, CandleEntity, FundNetValueEntity
- `macro/` — MacroDataEntity, MacroDataRepository, MacroQueryImpl, MacroCollectScheduler
- `schedule/` — MarketCollectScheduler, MarketConfigKeys
- `query/` — MarketQueryImpl

### server
- `controller/market/MarketController.kt`
- `controller/macro/MacroController.kt`
- `controller/admin/AdminCollectionController.kt`
- `db/changelog/` — all migration files

### agent
- `tools/MarketTools.kt`, `tools/NewsTools.kt`, `tools/MacroTools.kt`
