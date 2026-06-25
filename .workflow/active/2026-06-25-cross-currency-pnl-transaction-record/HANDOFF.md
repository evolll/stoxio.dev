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

`DailyPnlBackfiller` and `PortfolioAnalyzerImpl` derive all currencies from candle data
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

## Action Items

- [ ] Fix `PortfolioAnalyzerImpl.calendar()` to use `rateOnDate()` per-day historical rate
- [ ] Decide fallback behavior for `rateOnDate()` when no historical rate exists (use latest rate? skip the row?)
- [ ] totalCost / totalPl deviation: evaluate whether to fix (requires reading back `transaction_record.fx_rate`)

## Related Files

| File | Role |
|------|------|
| `portfolio-api/.../TransactionRecord.kt` | Domain model with currency/fxRate |
| `portfolio-service/.../TransactionRecordEntity.kt` | JPA entity, defaults CNY/1.0 |
| `portfolio-service/.../PortfolioAnalyzerImpl.kt` | Analyzer; calendar() uses wrong rate |
| `portfolio-service/.../DailyPnlBackfiller.kt` | Backfills native-currency P&L |
| `portfolio-service/.../HoldingProviderImpl.kt` | Trade execution; writes currency/fx_rate (exemplar for rateOnDate) |
| `market-api/.../ExchangeRateProvider.kt` | Rate interface with rateOnDate |
| `market-service/.../ExchangeRateProviderImpl.kt` | Implementation; convert() with optional time param |
| `instrument-id-design.md` | Money type and FX conversion design |
