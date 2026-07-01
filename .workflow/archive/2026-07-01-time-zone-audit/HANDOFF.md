# Time Zone & Timestamp Audit

> Created: 2026-07-01
>
> Scope: comprehensive scan of all time-related patterns (~350 matches across ~160 files), covering news collectors, candle parsers, scheduled tasks, entity auditing, agent scheduling, token expiry, health monitoring, and frontend.
>
> Participants: RollW, user

## Executive Summary

The codebase has **three high-risk timezone bugs** that cause data corruption and behavioral inconsistency across deployments, plus a recurring pattern of `systemDefault()` leakage (~12 sites) that makes behavior depend on JVM timezone configuration.

Most modules rely on the JVM default timezone being `Asia/Shanghai` (or the deployment server's local time), but `server/` configures `Clock.systemUTC()` as the canonical bean. This tension means the same code behaves differently in tests vs production, and across different deployment environments.

---

## High Risk — Data Corruption

### H1. EastMoney K-line: `systemDefault()` for minute candles

**File:** `market/market-service/src/main/java/com/lamprism/stoxio/market/collector/eastmoney/EastMoneyResponseParser.kt:111`

```kotlin
fun parseCandles(
    ...,
    zoneId: ZoneId = ZoneId.systemDefault(),  // <-- BUG
): List<Candle> {
```

The `zoneId` parameter defaults to `ZoneId.systemDefault()`, **not** `Asia/Shanghai`. This is used at line 124 to convert epoch milliseconds to `OffsetDateTime`:

```kotlin
.ofEpochSecond(epochSeconds).atZone(zoneId).toOffsetDateTime()
```

**Impact:** Minute-level candle `barAt` timestamps shift by the server's timezone offset from Asia/Shanghai. If the server runs on UTC, all Chinese market minute candles are offset by -8 hours and can spill into the wrong calendar date.

**Contrast:** Daily candle parsing (line 148) correctly uses `ZoneOffset.UTC`:
```kotlin
.atStartOfDay().atOffset(ZoneOffset.UTC)
```

This inconsistency means the same parser produces correct daily candles but wrong minute candles.

**Fix:** Change default to `ZoneId.of("Asia/Shanghai")` or make it a required parameter.

---

### H2. EastMoney news: CST timestamp parsed as UTC (8h shift)

**File:** `market/market-service/src/main/java/com/lamprism/stoxio/market/news/collector/EastMoneyNewsCollector.kt:131`

```kotlin
LocalDateTime.parse(raw, TIMESTAMP_FORMAT).atOffset(ZoneOffset.UTC).toInstant()
```

EastMoney (东方财富) is a Chinese source. Its `date` field is `yyyy-MM-dd HH:mm:ss` in **CST (UTC+8)** with no timezone indicator. The code assumes UTC, creating an 8-hour forward shift.

**Example:**
- EastMoney returns `2026-07-01 13:48:27` (CST = 05:48 UTC)
- Code stores `2026-07-01T13:48:27Z` (8 hours ahead of real UTC time)
- Stored `publishedAt` appears to be from the future

**Secondary effect in dedup logic** (`NewsIngestionImpl.kt:52-55`):
```kotlin
if (news.publishedAt.isBefore(existing.publishedAt)) {
    existing.publishedAt = news.publishedAt
```
The shifted timestamp is used as the reference for dedup. Correct timestamps from later collections will always appear "earlier," triggering unnecessary updates on every ingestion run.

**Fix:** Use `LocalDateTime.parse(raw, TIMESTAMP_FORMAT).atOffset(ZoneOffset.ofHours(8)).toInstant()`.

---

### H3. `@Scheduled` cron expressions lack `zone` attribute

All scheduled collection tasks hardcode Beijing-time HH:mm but rely on the server's default timezone:

| File | Cron | Intended Time (CST) |
|------|------|---------------------|
| `MarketCollectScheduler.kt:56` | `0 0 9 * * ?` | 09:00 |
| `BoardDailyScheduler.kt:35` | `0 30 15 * * ?` | 15:30 |
| `MacroCollectScheduler.kt:33` | `0 0 6 * * ?` | 06:00 |
| `FundHoldingCollectScheduler.kt:32` | `0 0 7 * * ?` | 07:00 |
| `InstrumentProfileCollectSchedulerImpl.kt:30` | `0 30 9 * * ?` | 09:30 |

Spring's `@Scheduled` evaluates cron against `ZoneId.systemDefault()`. If the server runs on UTC, these tasks fire 8 hours later than intended.

**Fix:** Add `zone = "Asia/Shanghai"` to each annotation, e.g.:
```kotlin
@Scheduled(cron = "0 0 9 * * ?", zone = "Asia/Shanghai")
```

---

### H4. Agent `TaskScheduleCalculator` uses `systemDefault()` for cron evaluation

**File:** `agent/agent-service/src/main/java/com/lamprism/stoxio/agent/schedule/TaskScheduleCalculator.kt:53`

```kotlin
trigger.zone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
```

When a task trigger does not specify a timezone, the agent scheduler falls back to `systemDefault()`. This means the same agent task (e.g., "run every day at 09:00") fires at different times on servers with different timezone configurations.

---

## Medium Risk — Behavioral Inconsistency

### M1. `LocalDate.now()` / `OffsetDateTime.now()` / `new Date()` without explicit zone (~15 sites)

#### M1a. `LocalDate.now()` without injected `Clock`

The project has a `Clock` bean configured to UTC (`ClockConfiguration.kt:15`), but most business code bypasses it:

| File | Line | Code | Concern |
|------|------|------|---------|
| `MarketController.kt` | 186 | `LocalDate.now()` | Already has `clock` injected but unused |
| `PortfolioController.kt` | 271 | `LocalDate.now()` | Same — has `clock` available |
| `MarketQueryImpl.kt` | 260, 645 | `LocalDate.now()` | Candle query end date & staleness check drift |
| `TradingSessionSourceImpl.kt` | 55 | `LocalDate.now().minusDays(...)` | Session staleness depends on server timezone |
| `BoardDailyScheduler.kt` | 41 | `LocalDate.now()` | Today's board close date |
| `YahooMarketCollector.kt` | 133 | `ChronoUnit.DAYS.between(startDate, LocalDate.now())` | Yahoo API range parameter |
| `YahooFallbackMarketCollector.kt` | 103 | `ChronoUnit.DAYS.between(startDate, LocalDate.now())` | Same |
| `FinnHubNewsCollector.kt` | 50 | `LocalDate.now()` | News fetch range drifts |
| `MarketDataCollector.kt` | 139 | `val end = LocalDate.now()` | Public API convenience method |
| `CninfoAnnouncementCollector.kt` | 38 | `LocalDate.now()` + `CN_ZONE` mix | Mixed zones: `endDate` uses system, `epochMillis` fallback uses CN_ZONE |
| `MacroRecentWindow.kt` | 14 | `LocalDate.now()` as default param | Macro yearly granularity, low impact |
| `CashMarketCollector.kt` | 82 | `LocalDate.now()` | Cash 24/5 market, low impact |
| `CoinGeckoMarketCollector.kt` | 117 | `LocalDate.now()` | Crypto 24/7, low impact |
| `EcbForexCollector.kt` | 162 | `LocalDate.now()` | Forex daily granularity, low impact |
| `FrankfurterForexCollector.kt` | 62, 86 | `LocalDate.now()` | Forex, low impact |

#### M1b. `OffsetDateTime.now()` / `new Date()` without UTC (5 sites)

| File | Line | Code | Concern |
|------|------|------|---------|
| `AbstractJwtAuthorizationTokenProvider.java` | 118 | `OffsetDateTime.now().plus(duration)` | **JWT expiration claim** — consumed by external clients who expect UTC-based epoch. Should be `OffsetDateTime.now(ZoneOffset.UTC)`. |
| `AbstractJwtAuthorizationTokenProvider.java` | 167 | `new Date()` / `Date.from(...)` | Benign — `Date` internally stores epoch millis (UTC-agnostic). Only display is affected. |
| `ApiContextInitializeFilter.java` | 64 | `OffsetDateTime.now()` | Request context timestamp, stored per-request |
| `InMemoryRevokeTokenStorage.kt` | 38 | `OffsetDateTime.now()` | In-memory token tracking, JVM-local |
| `InMemoryFilterTable.kt` | 79,87,134,156,181 | `OffsetDateTime.now()` (5x) | Firewall expiry, JVM-local |

The correct pattern (from `portfolio/`):
```kotlin
val today = clock.instant().atZone(ZoneOffset.UTC).toLocalDate()
```
or for market-specific dates:
```kotlin
val today = MarketRegion.tradeDateOf(region, clock.instant())
```

---

### M2. `System.currentTimeMillis()` as monotonic time source (~6 sites)

Used for cooldowns, health checks, and token expiry. Vulnerable to NTP clock jumps:

| File | Line | Usage |
|------|------|-------|
| `SourceHealthMonitor.kt` | 70, 80 | Health check cooldown |
| `MarketHttpChannel.kt` | 46 | Circuit breaker cooldown |
| `MarketHttpChannelRegistry.kt` | 79 | Registry cooldown |
| `EastMoneyUnblocker.kt` | 48, 79, 96 | Captcha solver wait |
| `LoginConfirmToken.java` | 41 | Token validity check |
| `EmailTokenLoginStrategy.java` | 82 | Token expiry (5 min) |

Token expiry using `System.currentTimeMillis()` is the highest concern — a clock jump backward could extend a token's life beyond its intended window.

---

### M3. Log timestamps use `ZoneId.systemDefault()`

**Files:**
- `server/.../JsonStructuredLogFormatter.java:68-70`: `OffsetDateTime.ofInstant(instant, ZoneId.systemDefault())`
- `server/.../FileCommonStructuredLogFormatter.java:47`: same pattern

Log timestamp timezone varies by deployment environment, making cross-environment log correlation unreliable.

---

### M4. Agent runtime context reports `systemDefault()` timezone to model

**File:** `agent/agent-service/.../RuntimeModelContextRenderer.kt:39`

```kotlin
val RUNTIME_ZONE: ZoneId = ZoneId.systemDefault()
// ...
ZonedDateTime.now(RUNTIME_ZONE)
```

The AI model receives "current time" in the server's default timezone. This affects how the model interprets time-relative queries (e.g., "today's news", "this week's performance").

---

## Low Risk — Design Limitations

### L1. URL-extracted dates truncated to midnight

**Files:**
- `PeopleNewsCollector.kt:66`: `atStartOfDay().atOffset(ZoneOffset.ofHours(8))`
- `XinhuaNewsCollector.kt:63`: same pattern

Both only extract dates from URLs, so `publishedAt` is always 00:00 CST. Multiple articles from the same day cannot be ordered by time within that day.

---

### L2. All collectors silently fall back to `Instant.now()` on parse failure

Every news collector has this pattern:
```kotlin
return runCatching { parseDate(raw) }.getOrElse { Instant.now() }
```

None log a warning when the fallback fires. If an upstream API changes its date format, corrupted timestamps flow into the database silently.

Affected collectors: EastMoney, Sina, Yahoo, FinnHub, GoogleNews, RSS, GDELT, SEC, People, Xinhua, Cninfo.

---

### L3. `ActiveGenerationRegistry` uses separate `ScheduledExecutorService`

**File:** `server/.../ActiveGenerationRegistry.kt:31-41`

Uses its own `ScheduledExecutorService` + `scheduleAtFixedRate` instead of Spring's unified `TaskScheduler`. Minor consistency concern.

---

---

## Intentional Non-UTC (Correct by Design)

These sites deliberately use non-UTC zones because their data source is region-specific:

| File | Zone | Reason |
|------|------|--------|
| `MarketRegion.kt:24-27` | CN→Asia/Shanghai, US→America/New_York, HK→Asia/Hong_Kong, GLOBAL→UTC | Core region-to-zone mapping — correct |
| `EastMoneyFundParser.kt:193` | `Asia/Shanghai` | CN fund NAV data source |
| `DanjuanFundHoldingParser.kt:82` | `Asia/Shanghai` | CN fund data source |
| `CninfoAnnouncementCollector.kt:97` | `Asia/Shanghai` | CN disclosure source |
| `PeopleNewsCollector.kt:66` | `+08:00` | People.cn article date from URL |
| `XinhuaNewsCollector.kt:63` | `+08:00` | News.cn article date from URL |
| `EastMoneyResponseParser.kt` (when called from `EastMoneyMarketCollector:163`) | `MarketRegion.zoneId` | Passes correct region-specific zone per instrument |
| `ToolArguments.kt:102-105` | Per-region zone lookup | Agent tool argument date parsing |
| `PriceDateResolverImpl.kt:49-52` | Per-region zone lookup | Portfolio trade date resolution |
| `TradeDateResolverImpl.kt:23-26` | Per-region zone lookup | Portfolio trade date resolution |

---

## Debatable (Low Impact)

These sites use system default timezone but the impact is negligible or the trade-off is intentional:

### D1. Log formatters
- `FileCommonStructuredLogFormatter.java:47` — `OffsetDateTime.ofInstant(..., ZoneId.systemDefault())`
- `JsonStructuredLogFormatter.java:69` — same
Log timestamps in server local time are more readable for on-call ops. Consider making zone configurable rather than hardcoding UTC.

### D2. Macro/fx/crypto collectors (7 sites)
Yearly/quarterly macro data and 24h forex/crypto markets have no meaningful timezone boundary. A 1-day date boundary error at midnight is irrelevant.

### D3. In-memory security structures (4 sites)
- `InMemoryFilterTable.kt` — firewall expiry, JVM-local self-comparison
- `InMemoryRevokeTokenStorage.kt` — revoked token tracking
- `LoginConfirmToken.java` / `EmailTokenLoginStrategy.java` — token expiry
`OffsetDateTime.now()` and `System.currentTimeMillis()` are self-consistent within the same JVM. Zone is irrelevant.

### D4. Agent internals
- `TaskScheduleCalculator.kt:53` — `ZoneId.systemDefault()` as fallback when user doesn't specify trigger zone. Reasonable default.
- `RuntimeModelContextRenderer.kt:44` — Reports server time to AI model with explicit offset string. The model needs to know what time the server thinks it is.

---

## Patterns That Are Correct

### P1. Entity auditing (`@PrePersist`/`@PreUpdate`)

All entity classes consistently use `Instant.now()` in `@PrePersist` for `createdAt`/`updatedAt`. The `Instant.EPOCH` default value is a safe sentinel — it is always overwritten before persistence. No bug.

### P2. Portfolio module clock usage

Portfolio service correctly uses injected `Clock` bean:
- `PortfolioEventRecorderImpl.kt:215` — `clock.instant().atZone(ZoneOffset.UTC).toLocalDate()`
- `InstrumentEventProviderImpl.kt:105` — same
- `DailyPnlRefresherImpl.kt:63` — same

### P3. MarketRegion.tradeDateOf()

Correctly maps instrument regions to their respective timezones for trade date calculation.

### P4. Sec/GoogleNews/RSS/GDELT parsers

All use `OffsetDateTime.parse` with RFC 1123 or ISO offset formats that carry timezone information. No timezone assumption bugs.

---

## Recommended Actions

### Immediate (data correctness)

1. **`EastMoneyResponseParser.kt:111`** — Change default from `ZoneId.systemDefault()` to `ZoneId.of("Asia/Shanghai")` or make `zoneId` required.
2. **`EastMoneyNewsCollector.kt:131`** — Change `ZoneOffset.UTC` to `ZoneOffset.ofHours(8)`.
3. **All `@Scheduled` (5 sites)** — Add `zone = "Asia/Shanghai"`.

### Short-term (behavioral consistency)

4. **`AbstractJwtAuthorizationTokenProvider.java:118`** — Change `OffsetDateTime.now()` to `OffsetDateTime.now(ZoneOffset.UTC)` for JWT expiration.
5. **Refactor `LocalDate.now()` → `clock` or `MarketRegion.tradeDateOf()`** — Priority order:
   - `MarketController.kt:186` (already has `clock` injected)
   - `PortfolioController.kt:271` (already has `clock` available)
   - `MarketQueryImpl.kt:260,645` (candle query boundary)
   - `TradingSessionSourceImpl.kt:55` (session staleness)
   - `YahooMarketCollector.kt:133` + `YahooFallbackMarketCollector.kt:103` (API range)
   - `FinnHubNewsCollector.kt:50` (news range)
   - `MarketDataCollector.kt:139` (public API)
6. **`TaskScheduleCalculator.kt:53`** — Define an explicit default zone (e.g., `ZoneId.of("Asia/Shanghai")`) or make it configurable.
7. **`RuntimeModelContextRenderer.kt`** — Report timezone alongside timestamp to the model, or always use UTC.

### Medium-term (defensive hardening)

8. **Add `logger.warn` on all `Instant.now()` fallbacks** in news collector `parsePublishedAt` methods.
9. **`LoginConfirmToken.java`** — Consider `Instant.now()` instead of `System.currentTimeMillis()` for token expiry.
10. **Log formatters** — Switch to a fixed zone (UTC) or make zone configurable via property.

### Infrastructure

11. **Set JVM `-Duser.timezone=UTC`** across all deployment environments. This makes `systemDefault()` bugs immediately visible (they all break at UTC) rather than hiding behind a coincidentally correct Asia/Shanghai default.
