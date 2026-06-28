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

**EastMoneyFundCollector.fetchQuote()**:
- `EastMoneyFundParser.parseQuote()` can still shape malformed/empty JSONP as a zero quote.
- The collector now treats `last=0` as `ERROR_SOURCE_UNAVAILABLE` so the registry can try later FUND quote collectors instead of persisting/displaying a fake zero NAV.

**EastMoneyFundParser.parseNav()** (`EastMoneyFundParser.kt:66-80`):
- Returns `null` on empty body. `FundQueryImpl.valuation()` now falls back to F10 daily NAV, so categories without
  `fundgz` still have an official published NAV.

**FundExchangeQuoteCollector / EastMoneyFundDailyNavCollector**:
- `FundExchangeQuoteCollector` tries listed-fund exchange quote through EastMoney push2 for ETF/LOF style codes.
- `EastMoneyFundDailyNavCollector` falls back to EastMoney F10 daily NAV (`fund.eastmoney.com/f10/F10DataApi.aspx`)
  for all fund categories.
- This covers commodity futures LOF and money market ETF with at least a latest published NAV. Real-time exchange
  price is available only for listed funds that resolve on SH/SZ push2.

**Tencent/Sina fund NAV probes**:
- Tencent `ff_` fund NAV probes (`web.sqt.gtimg.cn/q=ff_005827`, `ff_511880`) returned `v_pv_none_match` on
  2026-06-28, so they are not connected as FUND NAV sources.
- Tencent/Sina exchange-traded ETF quotes are connected through the general ETF path, not the open-ended FUND NAV path.

**Tonghuashun fallback**:
- `collector/fund/ths/ThsFundCollector` is connected as a low-priority quote fallback.
- 2026-06-28 probe of `https://fund.10jqka.com.cn/data/js/fund_005827.js` returned HTTP 200 with `Content-Length: 0`, so this source is strict: it only returns a quote when a parseable NAV field is present.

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
| 商品期货LOF | Daily NAV + listed market price when exchange-traded | `fund.eastmoney.com/f10/F10DataApi.aspx` + push2 exchange quote |
| 货币ETF | Listed market price + daily NAV | push2 exchange quote + `fund.eastmoney.com/f10/F10DataApi.aspx` |
| 债券型 | Daily NAV | `fund.eastmoney.com/f10/F10DataApi.aspx` |

The daily NAV API (`/f10/lsjz`) works for ALL fund types:
```
https://fund.eastmoney.com/f10/F10DataApi.aspx?type=lsjz&code={code}&page=1&per=1
```

### 4. Exchange Market Price for LOF

For LOF funds (both stock and commodity), the real-time exchange trading price is available via EastMoney push2:

```kotlin
// Shanghai listed funds usually start with 5, Shenzhen listed funds usually start with 1 or 0.
secid = 1.{fundCode}  // SH example: 1.511880
secid = 0.{fundCode}  // SZ example: 0.159915
// Fields: f43=price, f44=high, f45=low, f46=open, f47=volume, f48=amount,
//         f50=changePercent, f57=code, f58=name, f170=change, f171=amplitude
```

This gives the **market price** (which may differ from NAV), suitable for real-time portfolio valuation but NOT for calculating actual NAV return.

### 5. Self-Estimated Real-Time NAV

When no upstream real-time NAV estimate exists, Stoxio can compute a self estimate only when disclosed holdings
are available and the constituents have live quotes. This works best for stock-heavy funds. For money market,
bond, commodity futures, cash, and derivatives-heavy funds, current `FundHolding` rows are stock-oriented and do
not capture futures contracts, bond positions, repo/cash yield, or derivative exposures. Those categories should
use exchange trading price or latest published NAV until a separate asset-allocation/derivative-position model is
implemented.

## API Latency

`fundgz.1234567.com.cn` has known `Content-Type` header malformation issue (documented in `market-http-client.md`). The `MarketHttpConfiguration` interceptor handles this by rewriting the malformed header.

## Summary

- `fundgz` only covers **stock-holding funds** (股票型/混合型/指数型/ETF)
- For **commodity/futures/money market/bond** funds, `fundgz` returns empty — this is expected, not an error
- The quote path no longer silently returns a zero quote; empty `fundgz` data triggers source fallback
- Non-estimable funds now fall back to listed exchange price when available, then latest F10 daily NAV, so every
  category with a valid EastMoney F10 NAV row can return at least published NAV data
- Self-estimated real-time NAV is available only when structured, live-quotable holdings are present
