# Trading Calendar, Sessions, and Pricing Date Notes

> Updated: 2026-06-27
>
> This note records the date-resolution boundary after the trade/portfolio redesign implementation.

## Final Boundary

`tradedAt` is the time when the user made or recorded an investment action.

It must not be overloaded with:

- fund NAV attribution date,
- market session date persisted on trade,
- T+N behavior,
- real brokerage settlement behavior.

The portfolio trade table stores only `traded_at` for the user investment record time. Any market-local
date needed for pricing, P/L rebuild, or fund NAV attribution is derived from `tradedAt` and the
instrument market rules at the point of use.

## Current Implemented Behavior

- `TradeDateResolver` converts `tradedAt` to an instrument market-local date when trade processing or
  P/L rebuild needs a market date.
- `TradePriceResolverImpl` uses that derived market date for market quote lookup.
- `DailyPnlRefresherImpl` derives market-local dates from `trade.tradedAt` instead of reading a persisted
  trade date from `trade`.
- `holding` is a current snapshot and does not store any purchase date.
- Real settlement is not modeled in this product.

## Trading Session Rules

Session metadata can remain static code unless a product requirement needs admin-editable sessions.

Current useful defaults:

- CN stock: `Asia/Shanghai`, regular sessions `09:30-11:30` and `13:00-15:00`, cutoff `15:00`.
- US stock: `America/New_York`, regular session `09:30-16:00`, extended sessions may be recorded but
  should not imply regular-session close pricing.
- HK stock: `Asia/Hong_Kong`, regular sessions `09:30-12:00` and `13:00-16:00`, closing auction until
  `16:10`.
- CN OTC fund: `Asia/Shanghai`, NAV attribution cutoff `15:00`.

## Fund NAV Attribution

Fund NAV attribution is not represented by `tradedAt`.

If the product needs to show or persist which NAV day priced a fund trade, introduce a separate concept,
for example `navDate` or `priceDate`. Recommended default CN fund rules:

- Trading day before `15:00`: same trading day NAV date.
- Trading day at or after `15:00`: next trading day NAV date.
- Non-trading day: next trading day NAV date.

This future resolver should be independent from the user record time. A likely role name is
`NavDateResolver` because it describes the fund pricing attribution responsibility directly.

## Calendar Source Direction

- CN calendar: packaged trading-day list is preferred.
- US/HK calendar: generated yearly holiday lists plus explicit fallback are acceptable.
- Overseas fallback must be logged and must not silently infer holidays from unavailable candle data.
- Continuous markets can use a continuous calendar implementation.

## Boundary Audit Rules

- REST and Agent boundaries receive offset-aware times such as `OffsetDateTime`.
- Frontend time inputs should include an offset. The shared `DateTimePicker` emits offset-aware strings.
- Business code should not use server-local `LocalDate.now()` for market decisions.
- Business code should not derive a market date by directly calling `toLocalDate()` on user input time.
- Entity default dates should use defensive sentinels such as `LocalDate.EPOCH` where date fields still
  exist for market data entities.
- Market quote and candle `tradeDate` fields remain valid because they describe market session dates, not
  portfolio trade records.

## Naming Rules

Preferred names:

| Responsibility | Name |
|----------------|------|
| Static session metadata | `TradingSessionRegistry` |
| Trading-day lookup | `TradingCalendar` |
| Region/type routing | `TradingCalendarRouter` |
| Resolve trade processing market date from `tradedAt` | `TradeDateResolver` |
| Resolve fund NAV attribution date | `NavDateResolver` |
| Resolve trade price | `TradePriceResolver` |

Avoid vague or over-coined names such as `TradeDateService`, `CalendarManager`, `DateHelper`,
`TradeUtils`, `TradePricer`, or `HoldingProjector`.

## Required Future Tests

When calendar/NAV attribution is implemented or changed, cover at least these cases:

| Case | Expected result |
|------|-----------------|
| Tokyo user records a US stock trade | Market date is derived in New York timezone when needed |
| CN fund record at Monday `14:59+08:00` | NAV attribution date is the same trading day |
| CN fund record at Monday `15:00+08:00` | NAV attribution date is the next trading day |
| CN fund record on Saturday | NAV attribution date is the next trading day |
| Missing US/HK holiday file | Fallback is explicit and logged |
| Market entity default date not set | Sentinel date exposes the mapping bug in tests |
