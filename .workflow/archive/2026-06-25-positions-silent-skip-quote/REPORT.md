# positions() Silently Skips Holdings Without Quote Data

> 2026-06-25. User report: after adding a holding, the fund is invisible in both the instrument detail page and the positions list, but the DB `holding` table has the record (`user_id=1`, `quantity=261.6157>0`).

---

## Root Cause Analysis

### Reproduction Conditions

- Any `InstrumentType.FUND` holding
- When EastMoney's fund NAV estimate API returns `dwjz` (net value) as 0 or unavailable
- `GET /api/v1/portfolio/positions` silently skips this holding
- All frontend portfolio pages call `positions`, so the user sees nothing

### 根因代码

```kotlin
// PortfolioAnalyzerImpl.kt:43-47
return holdingRepository.findByUser(userId)
    .groupBy { it.instrumentId }
    .mapNotNull { (canonical, lots) ->
        val id = runCatching { InstrumentId.parse(canonical) }.getOrNull() ?: return@mapNotNull null
        val quote = marketQuery.latestQuote(id) ?: return@mapNotNull null  // ← 问题行
```

三处 `return@mapNotNull null` 中：

| 行号 | 条件 | 性质 |
|------|------|------|
| L46 | `InstrumentId.parse()` 失败 | ✅ 数据异常保护，不应展示 |
| **L47** | **`marketQuery.latestQuote(id)` 返回 null** | **❌ 刚买的持仓因为没有行情就被静默丢弃** |
| L50-52 | `quantity.signum() == 0` | ✅ 重复保护（findByUser 已过滤 qty>0） |

### latestQuote 的完整执行链路

```kotlin
// MarketQueryImpl.kt:95-109
override fun latestQuote(id: InstrumentId): Quote? {
    // 1. 查内存缓存（Caffeine, TTL 45s）
    quoteCache.getIfPresent(id.canonical)?.let { return it }
    // 2. 查 DB quote 表
    val stored = quoteRepository.latestByCode(id)
    if (stored != null && stored.last.signum() != 0 && isQuoteFresh(stored.ts)) {
        return stored.toQuote().also { quoteCache.put(id.canonical, it) }
    }
    // 3. 实时抓取（调用 collector）
    val live = fetchAndStoreQuote(id)
    if (live != null) return live
    // 4. 兜底：用 stale 的 DB 数据（只要 last != 0）
    if (stored != null && stored.last.signum() != 0) {
        return stored.toQuote().also { quoteCache.put(id.canonical, it) }
    }
    // 5. 全失败 → null
    return null
}
```

`fetchAndStoreQuote` 遍历 `CollectorRegistry.quoteCollectors(type, region)`，找到匹配的 collector 后调用 `fetchQuote()`。

---

## Why FUND Triggers This More Often

### Single Data Source: EastMoneyFundCollector

```kotlin
// EastMoneyFundCollector.kt:40-42
override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
    return type == InstrumentType.FUND  // FUND's only collector
}

override fun fetchQuote(id: InstrumentId): CollectedQuote {
    val body = runCatching { client.getEstimate(id.code) }
        .getOrElse { throw StoxioException(ERROR_SOURCE_UNAVAILABLE, it) }
    return parser.parseQuote(id.code, body)
}
```

FUND has only this one collector. STOCK/ETF have multiple (EastMoneyMarketCollector, TencentMarketCollector, SinaMarketCollector, etc.), so they are more resilient.

### NAV Estimate JSONP API Uncertainty

```kotlin
// EastMoneyFundParser.kt:45-58
fun parseQuote(code: String, body: String): CollectedQuote {
    val node = readJsonpObject(body) ?: return zeroQuote(code)     // last=0
    val last = node.path("dwjz").asString("").toDoubleOrNull() ?: 0.0  // when dwjz=0, last=0
    val changePercent = node.path("gszzl").asString("").toDoubleOrNull() ?: 0.0
    ...
}
```

Three scenarios causing last=0:
1. JSONP returns empty or malformed → `readJsonpObject` returns null → `zeroQuote` (last=0)
2. `dwjz` field missing or empty → `toDoubleOrNull()` returns null → last=0
3. `dwjz` is actually 0 (new fund without published NAV)

```kotlin
// MarketQueryImpl.kt:302-303（inside fetchAndStoreQuote）
if (quote != null && quote.last.amount.signum() != 0) {
    // Only accept last != 0
```

last=0 quotes are discarded, `fetchAndStoreQuote` returns null.

### Complete Failure Chain

```
positions() → latestQuote(id=019005) → DB has no cached data
  → fetchAndStoreQuote(id)
    → EastMoneyFundCollector.fetchQuote()
      → EastMoneyFundClient.getEstimate("019005")
      → EastMoneyFundParser.parseQuote()
        → dwjz=0 or body error → zeroQuote (last=0)
    → quote.last.signum() == 0 → discarded
  → returns null
→ return@mapNotNull null → holding disappears
```

---

## holdings vs positions Comparison

### Backend Endpoints

| | `GET /portfolio/holdings` | `GET /portfolio/positions` |
|------|---------------------------|----------------------------|
| Route | `PortfolioController.kt:93-97` | `PortfolioController.kt:137-144` |
| Data source | `HoldingProviderImpl.listHoldings()` | `PortfolioAnalyzerImpl.positions()` |
| Underlying query | `HoldingRepository.findByUser()` → `userId=? AND qty>0` | Same + post-processing |
| Aggregation | None, one record per buy | Aggregated by `instrumentId` |
| Quote data | None | Requires `latestQuote()`, skips if unavailable |
| P&L calculation | None | Yes (today/total P&L) |
| Return model | `HoldingView` (id, qty, costPrice) | `PortfolioPositionView` (name, lastPrice, marketValue, P&L) |
| Quote dependency | ❌ None | ✅ Strong |

`holdings` reads directly from DB without any external data source, so it **always returns results**. `positions` requires real-time quote data and skips entries without it.

### Frontend Usage

Full scan of `.ts` and `.vue` files under `frontend/src/`:

| File | Calls `positions()` | Calls `holdings()` |
|------|:------------------:|:-----------------:|
| `views/InstrumentView.vue` | ✅ L89 — detail page gets holdings | ❌ |
| `components/chat/PortfolioSidebar.vue` | ✅ L26 — sidebar list | ❌ |
| `components/chat/PortfolioCard.vue` | ✅ L20 — chat card | ❌ |
| `lib/services/admin.service.ts` | ❌ | Defines `userHoldings()` (admin) |
| `lib/services/portfolio.service.ts` | ✅ Defined | ✅ Defined but **no caller** |

**Conclusion: `holdings()` is defined in the API service but no frontend component calls it.** All user-visible holding displays go through `positions()`, so any holding without quote data is invisible on the frontend.

### Admin Side

```kotlin
// AdminUserDataController.kt
@GetMapping("/users/{id}/holdings")
fun holdings(@PathVariable id: Long): HttpResponse<List<HoldingView>> {
    return HttpResponse.success(
        holdingProvider.listHoldings(id).map { HoldingView.from(it) }
    )
}
```

Admin directly calls `listHoldings()` without quote dependency, paired with the admin frontend `UserHoldingsView.vue`.

---

## Similar Patterns Scan

Full codebase search for `?: return@mapNotNull null` pattern (typical Kotlin silent-skip pattern), evaluated case by case:

| File | Line | Skip Condition | Reasonable? |
|------|------|---------------|-------------|
| `PortfolioAnalyzerImpl.kt` | 46 | `InstrumentId.parse(canonical)` fails | ✅ Data anomaly protection |
| **`PortfolioAnalyzerImpl.kt`** | **47** | **`marketQuery.latestQuote(id)` returns null** | **❌ Problem line** |
| `PortfolioAnalyzerImpl.kt` | 50-52 | `quantity.signum() == 0` | ✅ Dedup protection |
| `BoardQueryImpl.kt` | 155 | `boards[row.boardId]` missing | ✅ Data inconsistency |
| `SinaKlineParser.kt` | 36 | `LocalDate.parse(dateStr)` fails | ✅ Parse error protection |
| `TencentResponseParser.kt` | 37 | `LocalDate.parse(dateStr)` fails | ✅ Parse error protection |

**Only `PortfolioAnalyzerImpl.kt:47` is problematic.** The rest are legitimate data anomaly protections.

Also checked all other callers of `marketQuery.latestQuote` — all have reasonable fallbacks:

| File | Line | Usage Pattern | Fallback |
|------|------|---------------|----------|
| `ExchangeRateProviderImpl.kt` | 134-143 | `latestQuote` → `dailyCandles` fallback | ✅ Secondary fallback |
| `HoldingProviderImpl.kt` | 219 | `latestQuote?.currency ?: DEFAULT_CURRENCY` | ✅ Default value |
| `MarketController.kt` | 63 | Directly returned to frontend | ✅ Frontend handles null |
| `MarketController.kt` | 202 | `runCatching{}.getOrNull()` | ✅ Silent handling (non-critical path) |
| `FundQueryImpl.kt` | 184 | `runCatching{}.getOrNull()` | ✅ Constituent valuation tolerance |
| `MarketAdvisorTool.kt` | 55 | Uses directly | ✅ Agent handles null itself |

---

## Decision

> **The `holdings` endpoint will be removed and not relied upon.** All holding displays go through `positions()` uniformly.

## Fix Directions

### A) Add Fallback in positions() (Recommended)

Remove the `?: return@mapNotNull null` at L47. When no quote is available, still show the holding with null quote-related fields:

```kotlin
.mapNotNull { (canonical, lots) ->
    val id = runCatching { InstrumentId.parse(canonical) }.getOrNull() ?: return@mapNotNull null
    val quote = marketQuery.latestQuote(id)  // no longer return@mapNotNull null
    ...
}
```

Data type chain to modify:

```mermaid
flowchart LR
    A[PortfolioPosition] --> B[PortfolioPositionView]
    B --> C[Frontend Position]
    C --> D[Display Components]
```

| Layer | File | Fields to Change |
|-------|------|-----------------|
| Domain | `PortfolioPosition.kt` | `lastPrice`, `marketValue`, `today`, `total` become nullable |
| View | `PortfolioPositionView.kt` | Same as above |
| Frontend type | `types/portfolio.ts` `Position` | `lastPrice`, `marketValue`, `today`, `total` become optional |
| Frontend display | `InstrumentView.vue` | Null-safe rendering, show "quote data temporarily unavailable" when null |
| Frontend display | `PortfolioSidebar.vue` | Same |
| Frontend display | `PortfolioCard.vue` | Same |

### B) Fix Fund Quote Data

Verify the real EastMoney fund code for `FUND.CN.019005`, ensure `EastMoneyFundClient.getEstimate(code)` can fetch valid NAV data. If the code format is wrong (e.g., missing prefix `0`), correct the InstrumentId code.

---

## Related Files

### Backend

| File | Description |
|------|-------------|
| `portfolio-service/.../PortfolioAnalyzerImpl.kt` | `positions()` silently skips on `latestQuote` null |
| `portfolio-api/.../PortfolioPosition.kt` | PortfolioPosition definition |
| `server/.../controller/portfolio/model/PortfolioPositionView.kt` | View returned to frontend |
| `server/.../controller/portfolio/PortfolioController.kt` | holdings / positions endpoints |
| `portfolio-service/.../HoldingProviderImpl.kt` | listHoldings() implementation |
| `portfolio-service/.../persistence/HoldingRepository.kt` | findByUser() query |
| `market-service/.../query/MarketQueryImpl.kt` | latestQuote implementation |
| `market-service/.../collector/fund/EastMoneyFundCollector.kt` | FUND's only quote collector |
| `market-service/.../collector/fund/EastMoneyFundParser.kt` | NAV estimate JSONP parser |
| `server/.../controller/admin/AdminUserDataController.kt` | Admin holdings endpoint |

### Frontend

| File | Description |
|------|-------------|
| `frontend/src/lib/services/portfolio.service.ts` | positions() / holdings() API definition |
| `frontend/src/lib/types/portfolio.ts` | Position / Holding types |
| `frontend/src/views/InstrumentView.vue` | Instrument detail page (calls positions) |
| `frontend/src/components/chat/PortfolioSidebar.vue` | Sidebar holding list |
| `frontend/src/components/chat/PortfolioCard.vue` | Chat card holding display |
