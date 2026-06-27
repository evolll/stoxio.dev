# Cross-Currency P&L Design & transaction_record Columns

> 2026-06-25. Discussion on daily P&L calculation semantics under multi-currency,
> an existing bug in `calendar()`, and whether `transaction_record.currency` / `fx_rate`
> should be kept.
>
> Participants: RollW, user

## Background

Stoxio supports cross-market trading: CN/RMB, US/USD, HK/HKD. Holdings (`holding`) and daily
P&L (`daily_pnl`) are **always stored in the instrument's native currency**:
- AAPL → USD
- 00700 → HKD
- 600519 → CNY

At display time, `ExchangeRateProvider` converts amounts to the user's target currency.

## Two Display Semantics

### 1. Single position / current holdings — correct

```kotlin
// PortfolioAnalyzerImpl.kt:67-71
val changePercent = quote.changePercent   // dimensionless, native return
val nativeTodayPl = nativeMarketValue.multiply(todayFactor)
val convertedTodayPl = convert(nativeTodayPl, nativeCurrency, target)
```

The percentage is the stock's own native-currency return (no FX mixed in). The amount is
converted at the **current** exchange rate — the semantics is "what is this position worth
right now in my display currency."

### 2. Historical calendar — bug in calendar()

```kotlin
// PortfolioAnalyzerImpl.kt:159-160
agg.pl = agg.pl.add(convert(e.profitLoss, e.currency, target))
agg.value = agg.value.add(convert(e.closeValue, e.currency, target))
```

`convert` calls `exchangeRateProvider.convert()` with **no date** → uses **latest rate**.

**Problem**: Historical native-currency P&L is being converted at today's rate, producing
numbers that never really happened:

| Day | Native P&L | Day's rate | Real CNY that day | Displayed (latest rate 7.2) |
|-----|------------|------------|-------------------|------------------------------|
| D1 | +10 USD | 7.0 | +70 CNY | +72 CNY ❌ |
| D2 | +10 USD | 7.2 | +72 CNY | +72 CNY |

D1's number is not what actually happened. Users will notice the mismatch.

### Fix: calendar() must use historical rate

`ExchangeRateProvider` already has `rateOnDate()` (see `instrument-id-design.md`).
`PortfolioAnalyzerImpl.calendar()` just isn't using it. Should be:

```kotlin
val rate = exchangeRateProvider.rateOnDate(e.currency, target, e.date) ?: BigDecimal.ONE
agg.pl = agg.pl.add(Money.of(e.profitLoss, e.currency).multiply(rate).amount)
```

**Positions/summary pages (current market value, total P&L) should keep using the latest
rate** — they answer "what is it worth right now," not "what happened that day."

### Industry convention

All mainstream apps (Futubull, Interactive Brokers, Xueqiu, Tonghuashun) show historical
calendar/statements using the **actual exchange rate of that day**.

## transaction_record.currency / fx_rate — Keep or Drop

### Current state

- `currency`: the user's input currency (defaults to `"CNY"`)
- `fx_rate`: the rate used to convert input currency → instrument native currency (defaults to `BigDecimal.ONE`)
- **Only displayed in admin `TransactionView`; no business logic ever reads them back**

### The only scenario where they matter

When the user trades an instrument with a different currency than their input:

```
trade(amount=18000, inputCurrency="CNY", instrumentId=STOCK.US.AAPL)
  → nativeCurrency = "USD"
  → fxRate = resolveFxRate("CNY", "USD", date)  // 0.14
  → nativeAmount = 18000 * 0.14 = 2520 USD
  → holding stored in USD, costPrice = 2520 / quantity
  → tx_record: { currency="CNY", fx_rate=0.14 }
```

Without these columns, you only see "2520 USD bought AAPL" — you lose the fact that the
user originally said "18000 CNY."

### Decision: Keep

| Reason | Explanation |
|--------|-------------|
| Audit trail | The transaction record is the user's original instruction; it should capture actual input currency |
| Reconciliation | You can verify "18000 CNY @ 0.14 = 2520 USD" was computed correctly |
| Future multi-currency deposits | If the platform ever supports deposits in multiple currencies (or USDT), these columns are foundational |
| No read-side cost today | Nothing reads them back, but the cost of removal (migration + data loss) far exceeds the cost of keeping them |

### Current business logic completely bypasses these columns

`DailyPnlRefresher` and `PortfolioAnalyzerImpl` derive native daily P&L currencies from candle data
(`todayCandle.close.currency`). They **never** read `transaction_record.fx_rate`. This means:

- If you drop these two columns, **current functionality is unaffected**
- But if you ever need to compute total cost back in the original input currency (see the
  `totalCost` / `totalPl` bias discussed below), you'll need to read historical `fx_rate`

### Known issue: total cost bias in positions()

Current `PortfolioAnalyzerImpl.positions()`:

```kotlin
val nativeTotalPl = lastPrice.subtract(cost).multiply(quantity)
val convertedTotalPl = convert(nativeTotalPl, nativeCurrency, target)
```

`totalCost = totalValue - totalPl` implicitly revalues the original cost at the **current**
exchange rate. This means only the stock price return is reflected in total P&L — the FX
component (e.g., USD depreciating vs CNY since purchase) is invisible.

**Fix** (if needed): Read back `transaction_record.fx_rate` to reconstruct the original
input-currency cost. Not implemented yet — known gap.

## Complete inventory of all exchangeRateProvider usage

### convert() without date (uses latest rate)

| Location | What it does | Correct? |
|----------|-------------|----------|
| `PortfolioAnalyzerImpl.positions()` L83-85 | Convert current market value & P&L to display currency | ✅ "what is it worth right now" |
| `PortfolioAnalyzerImpl.calendar()` L159-160 | Convert historical daily P&L to display currency | ❌ **BUG** — should use rateOnDate |
| `MarketController.kt` L69-72 | Convert current quote to requested currency | ✅ real-time quote display |

### rateOnDate() with explicit date (correct)

| Location | What it does | Correct? |
|----------|-------------|----------|
| `HoldingProviderImpl.resolveFxRate()` L226 | Convert trade input amount to native currency at trade-date rate | ✅ cost basis must lock at trade time |

### Summary of similar issues

**There is only one bug**: `calendar()` using latest rate for historical data. All other
usages are semantically correct because they deal with current/"right now" values.

The agent layer (`PortfolioAdvisorTool`) and REST controllers (`PortfolioController`) just
call through to `PortfolioAnalyzerImpl`, so they inherit the same bug for calendar and the
same correctness for positions/summary.

## Recommended Long-Term Architecture

The best long-term fix is not a one-line `calendar()` patch. Portfolio values need explicit
semantic layers so native market facts, display-currency valuation, historical reporting, and
trade audit data do not overwrite each other.

### Semantic Layers

| Layer | Meaning | FX policy |
|-------|---------|-----------|
| Native instrument performance | The instrument's own price move in its native currency | No FX mixed in |
| Current display valuation | What the position is worth now in the user's display currency | Latest FX |
| Historical as-of-day P&L | What happened on a historical date in display currency | FX on that date |
| Original input audit | What the user entered and the rate locked at trade time | Trade-date locked FX |
| FX attribution | How much total P&L came from currency movement | Compare trade-date FX vs valuation-date FX |

### Storage Policy

`portfolio_daily_pnl` should remain a native-currency fact table. Its `currency` column is kept as
the currency snapshot of the price series used to compute that row, not merely as a denormalized
copy of the instrument's default currency. A future instrument-currency resolver may validate or
default this value, but it should not reinterpret old rows implicitly. It should not store user display
currency snapshots as the primary model because display currency is a preference and historical FX
data can be corrected. If immutable reporting is required later, add a separate
`portfolio_report_snapshot` table keyed by `reporting_currency`, `rate_date`, `rate_source`, and
`generated_at`.

Future `daily_pnl` evolution should prefer explicit native fields:

- `quantity`
- `native_currency`
- `day_pnl_native`
- `close_value_native`
- `cost_basis_native`
- `realized_pnl_native`
- `fee_native`

### FX Projection Layer

Portfolio aggregation must not call `ExchangeRateProvider.convert(...).amount` directly. That API is
best-effort and returns the original `Money` when no rate is available; dropping the currency and
wrapping the amount as the target currency can mislabel USD as CNY.

Introduce a dedicated `PortfolioFxValuator` projection layer. It should return both the converted
value and conversion status:

- `CONVERTED`
- `SAME_CURRENCY`
- `MISSING_RATE`
- `ESTIMATED` (only for an explicitly configured estimation policy)

Current valuation uses latest FX. Historical calendar uses `rateOnDate()`. Trade audit uses the
locked trade-date FX from the trade record.

### Historical Calendar Policy

`PortfolioAnalyzerImpl.calendar()` must use each `daily_pnl.date` when converting native P&L and
close value. Missing historical FX must not silently fall back to `BigDecimal.ONE` because that
converts cross-currency values 1:1. Until the API exposes partial conversion status, missing FX rows
should be excluded from display-currency aggregation instead of being mislabeled.

Later API evolution should return native breakdown and conversion status so the frontend can show a
partial-data warning instead of hiding missing FX implicitly.

### Current Positions and Total P&L

`positions()` and `summary()` should continue using latest FX for current valuation. However, total
cost and total P&L should eventually be rebuilt from trade cash flows rather than inferred as
`totalValue - convertedNativePnl`; otherwise original cost is implicitly revalued at current FX and
the FX component is hidden.

Long-term position output should include:

- current display value
- original display cost
- native price component
- FX component
- fee component
- total P&L

### Trade Audit and Future Trade Model

Keep `transaction_record.currency` and `transaction_record.fx_rate`. They are audit fields: the
original input currency and the trade-date conversion rate into the instrument's native/price
currency. They are not currently read by `PortfolioAnalyzerImpl` or `DailyPnlRefresher`, but they
are needed for reconciliation and future FX attribution.

Future `Trade` should model these explicitly:

- `inputAmount`
- `inputCurrency`
- `quantity`
- `price`
- `priceCurrency`
- `inputToPriceFxRate`
- `fxRateDate`
- `fxRateSource`
- `fxRateStatus`
- `feeDetail`
- `settlementDate`

Legacy `transaction_record` rows migrate as settled trades. Sell records that currently store native
currency and `fx_rate = 1` should be marked as legacy partial audit because the original user input
currency cannot always be reconstructed.

## Action Items

- [x] Add `PortfolioFxValuator` with explicit conversion status
- [x] Fix `PortfolioAnalyzerImpl.calendar()` to use historical FX projection per `daily_pnl.date`
- [x] Preserve native multi-currency facts internally and project to display currency at the output boundary
- [x] Integrate `MultiCurrencyMoney` with `Money` via `Money.toMultiCurrencyMoney()`
- [x] Keep `daily_pnl.currency` as the price-series currency snapshot
- [x] Change `HoldingProvider.trade()` to accept `Money` for the signed trade amount
- [x] Normalize and validate `Money.currency` in the `Money` factory
- [x] Resolve omitted Agent trade currency with `InstrumentCurrency.of(id.type, id.region)` before constructing `Money`
- [x] Use `InstrumentCurrency.of(id.type, id.region)` for instrument native currency instead of deriving it from quotes
- [x] Repackage portfolio API/service by feature and isolate persistence behind feature roles
- [x] Rename service roles to interface + `*Impl` Spring beans and use `@Service` / `@Repository` stereotypes
- [x] Move trade transaction recording behind `TransactionRecorder`
- [x] Move admin holding count behind `HoldingStatistics`
- [x] Trigger daily P/L refresh inside portfolio-service after trade commit instead of from the REST controller
- [ ] Expose partial conversion status in calendar API instead of only skipping/zeroing unavailable pieces
- [ ] Extend calendar API with native breakdown and conversion status
- [ ] Rework `positions()` total cost / total P&L from trade cash flows
- [ ] Add price-vs-FX attribution for positions and summary
- [ ] Migrate `transaction_record` into the future `Trade` model

## Implementation Summary

Completed implementation chose the larger semantic cleanup path rather than a local one-line FX fix:

- `Money` now acts as the single-currency value object boundary. It validates that currency is not blank and normalizes it with `trim().uppercase()` through `Money.of(...)` / `Money.zero(...)`.
- `MultiCurrencyMoney` was added for internal aggregation of native facts such as `10 HKD + 10 CNY`; conversion to a single display currency happens only through `PortfolioFxValuator`.
- `PortfolioFxValuator` / `FxProjection` / `FxConversionStatus` centralize current and historical FX projection and expose conversion status.
- `PortfolioAnalyzerImpl.calendar()` now aggregates `daily_pnl` rows as native `MultiCurrencyMoney`, then uses historical FX for the requested display currency per calendar date.
- `HoldingProvider.trade()` accepts a signed `Money` instead of `BigDecimal + inputCurrency`, so the amount and currency cannot drift apart.
- Agent trade currency may be omitted; the Agent tool resolves that case with `InstrumentCurrency.of(id.type, id.region)` before constructing `Money`. REST trade requests require an explicit `currency`.
- Portfolio modules were split by feature (`holding`, `transaction`, `watchlist`, `analysis`, `analysis.pnl`, `analysis.fx`), with each feature owning its own `persistence` package.
- Cross-feature persistence access was replaced with role interfaces such as `HoldingBook`, `DailyPnlTimeline`, `TransactionLedger`, `TransactionRecorder`, `DailyPnlSeriesStore`, and `HoldingStatistics`.
- `DailyPnlBackfiller`, `DailyPnlSeriesWriter`, and `BuyPriceResolver` were replaced by better-scoped role names: `DailyPnlRefresher`, `DailyPnlSeriesStore`, and `TradePriceResolver`.

## Verification

Completed checks:

- `./gradlew :portfolio:portfolio-service:compileKotlin` ✅
- `./gradlew :portfolio:portfolio-service:test` ✅ (`NO-SOURCE`, but task successful)
- `./gradlew :server:compileKotlin` ✅
- `./gradlew :agent:agent-service:compileKotlin` ✅
- Stale import/name search found no `portfolio.service`, root `portfolio.persistence`, `DailyPnlBackfiller`, `DailyPnlSeriesWriter`, or `BuyPriceResolver` references ✅
- Portfolio module search found no `@Component` stereotypes after service/repository cleanup ✅
- LSP diagnostics could not run because `kotlin-lsp` is not installed in the environment.

Oracle reviews completed:

- FX architecture review: accepted phase approach, with future partial calendar status noted.
- Portfolio package/persistence boundary review: identified and then verified fixes for transaction recording, admin statistics, and controller-triggered P/L refresh.
- Money/trade API review: accepted final `Money`-based API, `InstrumentCurrency` native-currency resolution, and Agent optional-currency handling.

## Related Files

| File | Role |
|------|------|
| `common/.../Money.kt` | Single-currency value object with normalized nonblank currency |
| `common/.../MultiCurrencyMoney.kt` | Native multi-currency aggregation value object |
| `portfolio-api/.../transaction/TransactionRecord.kt` | Domain model with currency/fxRate |
| `portfolio-api/.../holding/HoldingProvider.kt` | Trade API now accepts signed `Money` |
| `portfolio-service/.../transaction/persistence/TransactionRecordEntity.kt` | JPA entity, defaults CNY/1.0 |
| `portfolio-service/.../analysis/PortfolioAnalyzerImpl.kt` | Analyzer; calendar uses historical FX projection |
| `portfolio-service/.../analysis/fx/PortfolioFxValuator.kt` | Portfolio FX projection role |
| `portfolio-service/.../analysis/pnl/DailyPnlRefresher.kt` | Refreshes native-currency P&L after trades |
| `portfolio-service/.../holding/HoldingProviderImpl.kt` | Trade execution; writes currency/fx_rate through `TransactionRecorder` |
| `portfolio-service/.../transaction/TransactionRecorder.kt` | Transaction write-side role isolating transaction persistence |
| `market-api/.../ExchangeRateProvider.kt` | Rate interface with rateOnDate |
| `market-api/.../InstrumentCurrency.kt` | Single source of truth for instrument native trading currency |
| `market-service/.../ExchangeRateProviderImpl.kt` | Implementation; convert() with optional time param |
| `instrument-id-design.md` | Money type and FX conversion design |
