# Trading Calendar & Hours — Design Proposal

> 2026-06-26. Interface + Impl pattern, hardcoded session data, and dynamic calendar strategies.
> Context: `trade-portfolio-redesign` SettlementRule, FundPriceResolver, Agent trade tool.

---

## 1. Design Principles

- **Write data that rarely changes** — trading hours, settlement days, cutoffs are de facto constants
- **Interface + Impl per market** — `TradingCalendar` stays abstract; `CnTradingCalendar`, `UsTradingCalendar`, `HkTradingCalendar` each own their strategy
- **No config files for sessions** — no YAML/TOML/properties for trading hours; they live in code, tested at compile time
- **Dynamic only where needed** — calendar data (holidays) changes yearly, so CN loads JSON, US/HK use a small holiday list + weekday rule

---

## 2. TradingSession — TimeRange List

### 2.1 Model

```kotlin
enum class SessionType { REGULAR, LUNCH, PRE_MARKET, AFTER_HOURS, CLOSING_AUCTION }

data class TimeRange(
    val start: LocalTime,
    val end: LocalTime,
    val type: SessionType,
) {
    fun contains(time: LocalTime): Boolean =
        !time.isBefore(start) && time.isBefore(end)
}

data class TradingSession(
    val region: Region,
    val type: InstrumentType,
    val timezone: ZoneId,
    val ranges: List<TimeRange>,
    val cutoffTime: LocalTime?,       // for order cutoff (fund 15:00, stock close)
)
```

`ranges` is the full ordered list of time ranges for the session day. No named fields for lunch/pre/after-hours — just a list.

### 2.2 Registry

```kotlin
object TradingSessions {
    private val sessions: Map<Pair<Region, InstrumentType>, TradingSession> = mapOf(
        (Region.CN to STOCK) to TradingSession(
            region = CN, type = STOCK,
            timezone = ZoneId.of("Asia/Shanghai"),
            cutoffTime = LocalTime.of(15, 0),
            ranges = listOf(
                TimeRange(LocalTime.of(9, 30), LocalTime.of(11, 30), REGULAR),
                TimeRange(LocalTime.of(11, 30), LocalTime.of(13, 0), LUNCH),
                TimeRange(LocalTime.of(13, 0), LocalTime.of(15, 0), REGULAR),
            ),
        ),
        (Region.US to STOCK) to TradingSession(
            region = US, type = STOCK,
            timezone = ZoneId.of("America/New_York"),
            cutoffTime = LocalTime.of(16, 0),
            ranges = listOf(
                TimeRange(LocalTime.of(4, 0), LocalTime.of(9, 30), PRE_MARKET),
                TimeRange(LocalTime.of(9, 30), LocalTime.of(16, 0), REGULAR),
                TimeRange(LocalTime.of(16, 0), LocalTime.of(20, 0), AFTER_HOURS),
            ),
        ),
        (Region.HK to STOCK) to TradingSession(
            region = HK, type = STOCK,
            timezone = ZoneId.of("Asia/Hong_Kong"),
            cutoffTime = LocalTime.of(16, 0),
            ranges = listOf(
                TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 30), PRE_MARKET),
                TimeRange(LocalTime.of(9, 30), LocalTime.of(12, 0), REGULAR),
                TimeRange(LocalTime.of(12, 0), LocalTime.of(13, 0), LUNCH),
                TimeRange(LocalTime.of(13, 0), LocalTime.of(16, 0), REGULAR),
                TimeRange(LocalTime.of(16, 0), LocalTime.of(16, 10), CLOSING_AUCTION),
            ),
        ),
        (Region.CN to FUND) to TradingSession(
            region = CN, type = FUND,
            timezone = ZoneId.of("Asia/Shanghai"),
            cutoffTime = LocalTime.of(15, 0),
            ranges = emptyList(),    // not exchange-traded
        ),
    )

    fun sessionFor(region: Region, type: InstrumentType): TradingSession? =
        sessions[region to type]
    
    fun isInSession(region: Region, type: InstrumentType, time: LocalTime): Boolean {
        val session = sessionFor(region, type) ?: return true
        return session.ranges.any { it.type == REGULAR && it.contains(time) }
    }
}
```

### 2.3 What Gets Replaced

**Current hardcoded values replaced by `TradingSessions`:**

| Current (HANDOFF.md line) | Replacement |
|---|---|
| `SettlementRule.cutoffTime()` Line 324 | `TradingSessions.sessionFor(region, type).cutoffTime` |
| `SettlementRule.settlementDays()` Line 311 | Still a simple `when` (region + type logic, not session data) |

---

## 3. TradingCalendar — Interface + Impl Per Region

### 3.1 Interface

```kotlin
interface TradingCalendar {
    fun isTradingDay(region: Region, date: LocalDate): Boolean
    fun lastTradingDay(region: Region, onOrBefore: LocalDate): LocalDate
    fun nextTradingDay(region: Region, onOrAfter: LocalDate): LocalDate
}
```

### 3.2 Implementations

```kotlin
@Component
class CnTradingCalendar : TradingCalendar {
    private val sessions: Set<LocalDate> by lazy { loadJson("market/cn-trading-calendar.json") }
    
    override fun isTradingDay(region: Region, date: LocalDate): Boolean =
        date in sessions
    
    override fun lastTradingDay(region: Region, onOrBefore: LocalDate): LocalDate =
        sessions.filter { !it.isAfter(onOrBefore) }.maxOrNull() ?: onOrBefore
    
    override fun nextTradingDay(region: Region, onOrAfter: LocalDate): LocalDate {
        var date = onOrAfter
        while (date !in sessions) date = date.plusDays(1)
        return date
    }
}

@Component
class UsTradingCalendar : TradingCalendar {
    // Holidays only — "trading day" = weekday minus holidays
    private val holidays: Set<LocalDate> by lazy { loadJson("market/us-holidays.json") }
    
    override fun isTradingDay(region: Region, date: LocalDate): Boolean {
        if (MarketRegion.of(region) != MarketRegion.US) return false
        if (date.dayOfWeek.value > 5) return false   // weekend
        return date !in holidays                      // not a known holiday
    }
    
    override fun lastTradingDay(region: Region, onOrBefore: LocalDate): LocalDate {
        var date = onOrBefore
        while (!isTradingDay(region, date)) date = date.minusDays(1)
        return date
    }
    
    override fun nextTradingDay(region: Region, onOrAfter: LocalDate): LocalDate {
        var date = onOrAfter
        while (!isTradingDay(region, date)) date = date.plusDays(1)
        return date
    }
}
// HkTradingCalendar — same pattern as US
```

### 3.3 Key Difference: Holiday List vs Full Day List

| Market | Data File | Size | Semantics |
|--------|-----------|------|-----------|
| CN | `cn-trading-calendar.json` | ~8800 entries (1990–present) | Every single trading day |
| US | `us-holidays.json` | ~10-15 entries/year | Just the exceptions |

For US/HK, listing only holidays is far more maintainable:
- `isTradingDay = weekday && !holiday` → automatically works for today
- Adding next year's holidays is a small update
- Early-close days can be tagged separately if needed

### 3.4 Registry (Wiring)

```kotlin
@Component
class TradingCalendarRouter(
    private val cnCalendar: CnTradingCalendar,
    private val usCalendar: UsTradingCalendar,
    private val hkCalendar: HkTradingCalendar,
) : TradingCalendar {
    private val impls: Map<MarketRegion, TradingCalendar> = mapOf(
        MarketRegion.CN to cnCalendar,
        MarketRegion.US to usCalendar,
        MarketRegion.HK to hkCalendar,
    )
    
    override fun isTradingDay(region: Region, date: LocalDate): Boolean {
        val market = MarketRegion.of(region)
        if (market == MarketRegion.CONTINUOUS) return true
        return impls[market]?.isTradingDay(region, date) ?: true
    }
    // ... delegate last/next trading day
}
```

This replaces the current `TradingCalendarImpl` which uses a single `when` block.

---

## 4. OffsetDateTime in TradingCalendar

### 4.1 The Current Bug

Current code in `HoldingProviderImpl`:
```kotlin
requireTradingDay(instrumentId, time.toLocalDate())  // strips offset
```

`OffsetDateTime.toLocalDate()` extracts the date without converting to the market's timezone. If a user in Tokyo submits a US stock trade at `2026-06-26T10:00+09:00`:
- `toLocalDate()` = `2026-06-26`
- But in `America/New_York` it's `2026-06-25T21:00` — still Thursday June 25
- The effective trading day is June 25, not June 26

So yes, the calendar interface should accept `OffsetDateTime` so each impl can convert correctly.

### 4.2 Design: Both `LocalDate` and `OffsetDateTime`

```kotlin
interface TradingCalendar {
    // Day-level — for batch operations, backfill, SettlementRule
    fun isTradingDay(region: Region, date: LocalDate): Boolean
    fun lastTradingDay(region: Region, onOrBefore: LocalDate): LocalDate
    fun nextTradingDay(region: Region, onOrAfter: LocalDate): LocalDate
    
    // Instant-level — for trade entry
    fun isTradingDay(region: Region, instant: OffsetDateTime): Boolean =
        isTradingDay(region, instant.atZoneSameInstant(MarketRegion.of(region).zoneId).toLocalDate())
    
    fun effectiveDate(region: Region, type: InstrumentType, instant: OffsetDateTime): LocalDate
}
```

The `OffsetDateTime` overload is the **safe default** — callers who pass an instant get automatic timezone conversion. The `LocalDate` overload exists for batch code that already has a date (migration scripts, daily PnL, etc.).

### 4.3 `effectiveDate()` — The Core Orchestration

```kotlin
interface TradingCalendar {
    // ... other methods
    
    fun effectiveDate(region: Region, type: InstrumentType, instant: OffsetDateTime): LocalDate {
        val session = TradingSessions.sessionFor(region, type) ?: return instant.toLocalDate()
        val localDate = instant.atZoneSameInstant(session.timezone).toLocalDate()
        val localTime = instant.atZoneSameInstant(session.timezone).toLocalTime()
        
        if (!isTradingDay(region, localDate)) {
            return nextTradingDay(region, localDate)
        }
        
        val cutoff = session.cutoffTime
        if (cutoff != null && localTime >= cutoff) {
            return nextTradingDay(region, localDate.plusDays(1))
        }
        
        return localDate
    }
}
```

This replaces both `TradeDateResolver` and `FundNavDateResolver` from the earlier draft — the calendar has enough context to handle both.

### 4.4 What Changes in HoldingProviderImpl

```kotlin
override fun trade(..., time: OffsetDateTime, ...) {
    if (amount.signum() == 0) return emptyList()
    requireHoldable(instrumentId)
    
    val tradeDate = tradingCalendar.effectiveDate(id.region, id.type, time)
    
    // Stocks: must be a trading day. Funds: always accepted (NAV resolves later)
    if (id.type != FUND && !tradingCalendar.isTradingDay(id.region, tradeDate)) {
        throw StoxioException(ERROR_NOT_TRADING_DAY)
    }
    
    return if (amount > 0) executeBuy(userId, id, amount, tradeDate, time, ...)
    else executeSell(...)
}
```

For US/HK impls, `isTradingDay` with the holiday-list approach correctly returns true for today's date (weekday and not a holiday). The Agent tool works without change.

---

## 5. Fund NAV Date = `effectiveDate()`

Fund NAV date resolution is the same as the general `effectiveDate()`:

```kotlin
// Fund order at Mon 15:30 CST
val navDate = tradingCalendar.effectiveDate(CN, FUND, OffsetDateTime.parse("2026-06-26T15:30:00+08:00"))
// → 2026-06-29 (next trading day, past 15:00 cutoff)
```

| Order Time | Calendar says | effectiveDate() result |
|------------|---------------|----------------------|
| Mon 10:00 CST | isTradingDay ✓, 10:00 < 15:00 | Mon (today) |
| Mon 15:30 CST | isTradingDay ✓, 15:30 ≥ 15:00 | Tue (next trading day) |
| Sat 14:00 CST | isTradingDay ✗ | Mon (next trading day) |
| Fri 20:00 CST | isTradingDay ✓, 20:00 ≥ 15:00 | Mon (next trading day) |

No separate resolver needed — `TradingCalendar.effectiveDate()` covers both stock and fund cases.

---

## 6. US/HK Holiday Data

### 6.1 Data Format

```json
[
  "2026-01-01",
  "2026-01-19",
  "2026-02-16",
  "2026-04-18",
  "2026-05-25",
  "2026-06-19",
  "2026-07-03",
  "2026-09-07",
  "2026-11-26",
  "2026-12-25"
]
```

ISO date format, just the closure dates. Early-close days can be in a separate list if needed.

### 6.2 Source

NYSE publishes the yearly calendar; one-time script to extract the dates. Updates once a year.

### 6.3 Fallback Strategy

If the holiday JSON is missing or fails to load, fall back to the current K-line inference approach (existing behavior, degraded but functional).

---

## 7. Summary of Changes to trade-portfolio-redesign

| Component | Change |
|-----------|--------|
| `TradingCalendar` interface | Add `nextTradingDay()` |
| `TradingCalendarImpl` | Split into `CnTradingCalendar` / `UsTradingCalendar` / `HkTradingCalendar` |
| `SettlementRule.cutoffTime()` | Replace hardcoded 15:00 with `TradingSessions.sessionFor(region, type).cutoffTime` |
| `SettlementRule.settlementDays()` | Unchanged (pure region+type logic) |
| `FundPriceResolver` | Use `FundNavDateResolver` for NAV date determination |
| `HoldingProviderImpl.trade()` | Use `TradeDateResolver.resolve()`; skip `requireTradingDay` for FUND |
| `PortfolioTradeAdvisorTool` | No code change needed — passes `OffsetDateTime`, downstream handles it |
| `MarketRegion` | Unchanged (already has zoneId mapping) |

---

## 8. Full Audit: Where LocalDate → OffsetDateTime

### 8.1 Keep LocalDate (rename parameter to `marketDate`)

These APIs represent a **resolved market-local date** — the caller has already converted to the correct timezone before calling.

| Interface / Model | Method / Field | Why |
|-------------------|----------------|-----|
| `TradingCalendar` | `isTradingDay(region, marketDate: LocalDate)` | "Is this calendar date a trading day?" — date-level query |
| `TradingCalendar` | `lastTradingDay(region, before: LocalDate)` | Same |
| `TradingCalendar` | `nextTradingDay(region, after: LocalDate)` | Same |
| `MarketQuery` | `closePriceOnDate(id, marketDate: LocalDate)` | "What was the close price on this date?" — historical query |
| `Candle.date` | domain field | Daily candle, no time component |
| `CandleEntity.tradeDate` | entity field | Stored as DATE in DB |
| `Holding.buyDate` | domain/entity field | Already-resolved market date |
| `Trade.tradeDate` | domain/entity field | Same |
| `SettlementRule.settleDate()` | param `tradeDate: LocalDate` | Input is already a resolved date |

All these are **consumers** of already-resolved dates, not producers. The producer side is where `OffsetDateTime` enters.

### 8.2 Change to OffsetDateTime (boundary entry points)

These receive date/time from **user, Agent, REST request, or scheduler clock** — without timezone context, the market date is ambiguous.

| # | File | Line | Current Code | Problem | Change To |
|---|------|------|-------------|---------|-----------|
| 1 | `HoldingProviderImpl.trade()` | 61 | `requireTradingDay(id, time.toLocalDate())` | Strips user offset | Use `effectiveDate()` result instead |
| 2 | `HoldingProviderImpl.executeBuy()` | 90 | `val buyDate = buyTime.toLocalDate()` | Same | `val buyDate = effectiveDate(...)` |
| 3 | `HoldingProviderImpl.executeSell()` | 195 | `txDate = sellTime.toLocalDate()` | Same | Same |
| 4 | `BuyPriceResolver.resolve()` | 40 | `val date = buyTime.toLocalDate()` | Same | `buyTime.atZoneSameInstant(zone).toLocalDate()` |
| 5 | `BuyPriceResolver.intradayPrice()` | 52 | `buyTime.toLocalDate()` | Same | Same |
| 6 | `HoldingProvider.trade()` | API | `time: OffsetDateTime = OffsetDateTime.now()` | Default uses system TZ | Remove default, make caller provide |
| 7 | `PortfolioController.trade()` | 113 | `request.buyTime ?: OffsetDateTime.now()` | Same | Require buyTime or use explicit zone |
| 8 | `MarketController.tradingDay()` | 137 | `val target = date ?: LocalDate.now()` | System TZ "today" | Change endpoint to use `OffsetDateTime`, default `Instant.now()` |
| 9 | `MarketQueryImpl.candles()` | 211 | `end ?: LocalDate.now()` | System TZ "today" | Accept `OffsetDateTime`, convert to market date |
| 10 | `MarketDataCollector.fetchDailyCandles()` | 80 | `val end = LocalDate.now()` | System TZ "today" | Accept `OffsetDateTime` or zone parameter |
| 11 | `DailyPnlBackfiller.backfillInstrument()` | 64 | `val today = LocalDate.now()` | System TZ loop | Use `OffsetDateTime` with market zone |
| 12 | `BoardDailyScheduler.collect()` | 41 | `val today = LocalDate.now()` | System TZ date | Use `OffsetDateTime.now(asia/shanghai)` |
| 13 | `PortfolioController.calendar()` | 167 | `end ?: LocalDate.now()` | System TZ | Accept `OffsetDateTime` |
| 14 | `ExchangeRateProviderImpl.convert()` | 85 | `rateOnDate(..., time.toLocalDate())` | Strips offset | `time.atZoneSameInstant(UTC).toLocalDate()` |

### 8.3 Entity Field Defaults (defensive)

| Entity | Field | Current | Change To |
|--------|-------|---------|-----------|
| `CandleEntity.tradeDate` | default | `LocalDate.now()` | `LocalDate.EPOCH` (make unset bugs obvious) |
| `HoldingEntity.buyDate` | default | `LocalDate.now()` | Same |
| `TransactionRecordEntity.txDate` | default | `LocalDate.now()` | Same |
| `MacroDataEntity.dataDate` | default | `LocalDate.now()` | Same |

### 8.4 Design Decisions (Final)

```
OffsetDateTime (边界) ──→ .toMarketLocalDate(region) ──→ MarketDate (接口/内部交换)
                                                                  │
                                                                  ↓
                                                            LocalDate (DB/实体/序列化)
```

Key decisions:
1. **Add `MarketDate` wrapper class** (plain class, not value class, for Java interop)
   - Wraps `LocalDate` internally
   - All `TradingCalendar` / `MarketQuery` / `SettlementRule` API surface changes from `LocalDate` to `MarketDate`
   - Java callers must explicitly construct `MarketDate.of(localDate)` — compiler-enforced
   - Kotlin callers get the same protection
   - Entity fields / DB columns / Jackson stay on `LocalDate` (thin `toMarketDate()` / `toLocalDate()` bridges)
2. **Add extension**: `OffsetDateTime.toMarketLocalDate(region: Region): MarketDate` on `MarketRegion.kt`
   - Replaces all `.toLocalDate()` in boundary code
3. **`TradingCalendar` unchanged** — just `LocalDate` → `MarketDate` in signatures, params named `marketDate`
4. **No `effectiveDate`/`dateOf`/`TradeDates`** — cutoff and non-trading-day handling are calling-site logic
5. **Entity defaults**: 4 `= LocalDate.now()` → `= LocalDate.EPOCH`

### 8.5 `MarketDate` Class Definition

```kotlin
package com.lamprism.stoxio.common.time

import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonValue
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * A market-calendar date — represents a calendar day in a specific market's timezone.
 *
 * Unlike raw [LocalDate], this type makes timezone provenance explicit. Java callers
 * must go through [of] or [now] to construct one; passing a bare [LocalDate] is a
 * compile error.
 *
 * Entity fields, DB columns, and JSON serialization use [LocalDate] underneath;
 * [MarketDate] is the exchange type at service/interface boundaries.
 */
class MarketDate private constructor(val value: LocalDate) {

    fun plusDays(days: Long): MarketDate = MarketDate(value.plusDays(days))
    fun minusDays(days: Long): MarketDate = MarketDate(value.minusDays(days))
    fun isBefore(other: MarketDate): Boolean = value.isBefore(other.value)
    fun isAfter(other: MarketDate): Boolean = value.isAfter(other.value)
    fun isBefore(other: LocalDate): Boolean = value.isBefore(other)
    fun isAfter(other: LocalDate): Boolean = value.isAfter(other)

    infix fun compareTo(other: MarketDate): Int = value.compareTo(other.value)

    override fun equals(other: Any?): Boolean =
        other is MarketDate && value == other.value
    override fun hashCode(): Int = value.hashCode()
    override fun toString(): String = value.toString()

    @JsonValue
    fun toJson(): String = value.format(DateTimeFormatter.ISO_LOCAL_DATE)

    companion object {
        @JvmStatic
        fun of(value: LocalDate): MarketDate = MarketDate(value)

        @JvmStatic
        fun now(zone: ZoneId): MarketDate = MarketDate(LocalDate.now(zone))

        @JvmStatic
        @JsonCreator
        fun parse(text: String): MarketDate = MarketDate(LocalDate.parse(text))
    }
}
```

### 8.6 Interface Changes

```kotlin
// TradingCalendar — Before
interface TradingCalendar {
    fun isTradingDay(region: Region, date: LocalDate): Boolean
    fun lastTradingDay(region: Region, onOrBefore: LocalDate): LocalDate
    fun nextTradingDay(region: Region, onOrAfter: LocalDate): LocalDate
}

// TradingCalendar — After
interface TradingCalendar {
    fun isTradingDay(region: Region, marketDate: MarketDate): Boolean
    fun lastTradingDay(region: Region, before: MarketDate): MarketDate
    fun nextTradingDay(region: Region, after: MarketDate): MarketDate
}
```

```kotlin
// HoldingProvider — Before
fun trade(
    userId: Long,
    instrumentId: InstrumentId,
    amount: BigDecimal,
    time: OffsetDateTime = OffsetDateTime.now(),  // BUG: system TZ
    ...
): List<Holding>

// HoldingProvider — After
fun trade(
    userId: Long,
    instrumentId: InstrumentId,
    amount: BigDecimal,
    time: OffsetDateTime,                         // no default — caller must provide
    ...
): Trade
```

### 8.7 Boundary Conversion (14 replacements)

All follow the same pattern; `MarketDate` makes the conversion explicit at compile time:

```kotlin
// Before (BUG — strips offset)
requireTradingDay(id, time.toLocalDate())
val buyDate = buyTime.toLocalDate()

// After (compiler-enforced — must go through toMarketLocalDate)
requireTradingDay(id, time.toMarketLocalDate(id.region))
val buyDate = buyTime.toMarketLocalDate(id.region)
```

| # | File | Line | Context | Replace with |
|---|------|------|---------|-------------|
| 1 | `HoldingProviderImpl.requireTradingDay()` | 61 | `time.toLocalDate()` | `time.toMarketLocalDate(id.region)` |
| 2 | `HoldingProviderImpl.executeBuy()` | 90 | `buyTime.toLocalDate()` | `buyTime.toMarketLocalDate(id.region)` |
| 3 | `HoldingProviderImpl.executeSell()` | 195 | `sellTime.toLocalDate()` | `sellTime.toMarketLocalDate(id.region)` |
| 4 | `BuyPriceResolver.resolve()` | 40 | `buyTime.toLocalDate()` | `buyTime.toMarketLocalDate(instrumentId.region)` |
| 5 | `BuyPriceResolver.intradayPrice()` | 52 | `buyTime.toLocalDate()` | `buyTime.toMarketLocalDate(instrumentId.region)` |
| 6 | `HoldingProvider.trade()` default | API | `OffsetDateTime.now()` | Remove default |
| 7 | `PortfolioController.trade()` default | 113 | `OffsetDateTime.now()` | Require buyTime |
| 8 | `MarketController.tradingDay()` | 137 | `LocalDate.now()` | `MarketDate.now(zone)` |
| 9 | `MarketQueryImpl.candles()` end default | 211 | `LocalDate.now()` | Require explicit param |
| 10 | `MarketDataCollector.fetchDailyCandles()` | 80 | `LocalDate.now()` | Accept zone param |
| 11 | `DailyPnlBackfiller.backfillInstrument()` | 64 | `LocalDate.now()` | Derive from portfolio region(s) |
| 12 | `BoardDailyScheduler.collect()` | 41 | `LocalDate.now()` | `MarketDate.now(ASIA_SHANGHAI)` |
| 13 | `PortfolioController.calendar()` | 167 | `LocalDate.now()` | Require explicit param |
| 14 | `ExchangeRateProviderImpl.convert()` | 85 | `time.toLocalDate()` | `time.toMarketLocalDate(UTC)` |

### 8.8 Implementation Steps (suggested order)

1. **Create `MarketDate`** class in `common/.../time/MarketDate.kt`
2. **Add extension** `OffsetDateTime.toMarketLocalDate()` on `MarketRegion.kt`
3. **Change `TradingCalendar` interface** — `LocalDate` → `MarketDate`
4. **Change all impls** — `CnTradingCalendar`, `UsTradingCalendar`, `HkTradingCalendar`, `TradingCalendarImpl`
5. **Fix boundary** — 14 replacements in audit table
6. **Clean up entity defaults** — 4 `= LocalDate.now()` → `= LocalDate.EPOCH`
