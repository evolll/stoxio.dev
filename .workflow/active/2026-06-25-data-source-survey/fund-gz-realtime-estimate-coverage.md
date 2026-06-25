# EastMoney Fund Real-Time NAV Estimate (fundgz) Coverage

> 2026-06-25. Supplement to data-source-survey. Documents which fund types the `fundgz.1234567.com.cn` API supports and how to handle types that lack real-time estimation.

## Endpoint

```
GET https://fundgz.1234567.com.cn/js/{fundCode}.js
```

Returns `jsonpgz({...});` on success, bare `jsonpgz();` on empty (no estimate available).

## Coverage by Fund Category

Verified against 2026-06-25 production data (trading hours 15:00):

| Fund Type | Example | Has Estimate? | Notes |
|-----------|---------|---------------|-------|
| 股票型 (Stock) | `110011` 易方达优质精选混合 | ✅ Yes | Standard stock holdings → can estimate |
| 混合型 (Hybrid) | `005827` 易方达蓝筹精选混合 | ✅ Yes | Standard stock holdings → can estimate |
| 指数型 (Index) | `012414` 招商中证白酒指数(LOF)C | ✅ Yes | Tracks index with stock holdings |
| ETF (股票型) | `159915` 创业板ETF | ✅ Yes | Holds stocks → can estimate |
| **期货型LOF** (Commodity Futures) | `019005` 国投瑞银白银期货(LOF)C | ❌ No | No stock holdings, invests in futures |
| **货币ETF** (Money Market) | `511880` 银华日利 | ❌ No | No stock holdings |
| 债券型 (Bond) | TBD | ❓ Likely No | If pure bond holdings, no estimate |
| QDII (海外) | `110011` is QDII but has estimate | ✅ Yes (if stocks) | QDII that holds stocks still has estimate |
| REITs | TBD | ❓ Unknown | Not tested |

## Why Some Funds Return Empty

`fundgz` estimates NAV by tracking real-time price changes of the fund's underlying stock holdings. For funds that **do not hold stocks** (commodity futures, money market, pure bonds, etc.), there are no tracked constituents to compute an estimate from, so the server returns bare `jsonpgz();`.

## Current Code Behavior

**EastMoneyFundParser.parseQuote()** (`EastMoneyFundParser.kt:45-59`):
- When `readJsonpObject()` returns `null` (empty body), returns `zeroQuote()` — a `CollectedQuote` with `last=0.0` and `changePercent=0.0`.
- This is **ambiguous**: a zero quote could mean "fund type has no real-time estimation" vs "fund has zero NAV".

**EastMoneyFundParser.parseNav()** (`EastMoneyFundParser.kt:66-80`):
- Returns `null` on empty body → caller `FundQueryImpl.valuation()` returns `null`.

## Recommended Handling Approach

### 1. Category-Aware Early Detection

Use the `FundCatalogEntry.category` field (already available from `EastMoneyFundCatalog`) to detect non-estimable fund types upfront:

```kotlin
// Categories that DO have real-time estimation:
// - 股票型, 混合型, 指数型, ETF联接
// Categories that DO NOT have real-time estimation:
// - 商品型 (commodity), 货币型 (money market), 债券型 (bond),
//   REITs, FOF, 养老目标
```

This avoids unnecessary HTTP calls and gives clear error messaging.

### 2. Fund Category → Estimability Mapping

| Fund Category Pattern | Has Estimate | Notes |
|----------------------|-------------|-------|
| `股票型*` | ✅ | Stock funds |
| `混合型*` | ✅ | Hybrid funds |
| `指数型*` | ✅ | Index funds (if holds stocks) |
| `ETF联接*` | ✅ | ETF feeder funds |
| `*LOF*` + `商品型` | ❌ | Commodity LOF (like 019005) |
| `商品型` | ❌ | Commodity funds |
| `货币型` | ❌ | Money market funds |
| `债券型` | ❌ | Pure bond funds (verify) |
| `FOF` | ❌ | Fund of funds |
| `养老目标*` | ❌ | Target date funds |
| `REITs` | ❌ | Real estate |
| `QDII` + 非股票 | ❌ | Non-stock QDII |

### 3. Alternative Data for Non-Estimable Funds

For funds without `fundgz` real-time estimate, fallback options:

| Fund Subtype | Available Data | Source |
|-------------|---------------|--------|
| 商品期货LOF | Daily NAV + LOF market price | `api.fund.eastmoney.com/f10/lsjz` + exchange quote API |
| 货币ETF | Daily NAV (7-day yield) | `api.fund.eastmoney.com/f10/lsjz` |
| 债券型 | Daily NAV | `api.fund.eastmoney.com/f10/lsjz` |

The daily NAV API (`/f10/lsjz`) works for ALL fund types:
```
https://api.fund.eastmoney.com/f10/lsjz?callback=jQuery&fundCode={code}&pageIndex=1&pageSize=1
```

### 4. Exchange Market Price for LOF

For LOF funds (both stock and commodity), the real-time exchange trading price is available via EastMoney push2:

```kotlin
// Shenzhen LOF (all LOF funds trade on SZSE)
secid = 0.{fundCode}  // e.g. 0.019005
// Fields: f43=price, f44=high, f45=low, f46=open, f47=volume, f48=amount,
//         f50=changePercent, f57=code, f58=name, f170=change, f171=amplitude
```

This gives the **market price** (which may differ from NAV), suitable for real-time portfolio valuation but NOT for calculating actual NAV return.

## API Latency

`fundgz.1234567.com.cn` has known `Content-Type` header malformation issue (documented in `market-http-client.md`). The `MarketHttpConfiguration` interceptor handles this by rewriting the malformed header.

## Summary

- `fundgz` only covers **stock-holding funds** (股票型/混合型/指数型/ETF)
- For **commodity/futures/money market/bond** funds, `fundgz` returns empty — this is expected, not an error
- The current code silently returns zero quote, which is misleading
- Fallback to daily NAV API for non-estimable funds, or LOF market price for exchange-traded funds
