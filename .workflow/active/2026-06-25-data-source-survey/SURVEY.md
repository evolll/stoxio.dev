# Data Source Comprehensive Survey

> 2026-06-25. Expand Sina data source coverage and establish at least one alternative source for every data query type beyond EastMoney. Benchmark against AkShare data coverage, identify coverage gaps.

## Core Findings

**1. EastMoney has no 100% replacement — three features must keep EastMoney:**
- FUND full holdings (only `fundf10.eastmoney.com` has complete position details)
- FUND full catalog (only `fundcode_search.js` has full code/name/category mapping)
- CURRENCY real-time kline (other sources have only snapshots or daily frequency)

**2. Minimum coverage combination for remaining types:** `Sina + Tencent + Tonghuashun + Xueqiu Danjuan + CoinGecko + open.er-api.com + Frankfurter + Yahoo + Stooq`

**3. High-priority gaps vs AkShare:** Adjusted kline / minute kline, fundamentals (financial reports), futures details, convertible bonds, bonds, options, dragon-tiger board / money flow / Shanghai-Shenzhen-Hong Kong connect, macro

---

## Verified Available Data Sources

### Domestic Sources (Direct Connection OK)

| Source | Feature | API | Status |
|--------|---------|-----|--------|
| Sina Finance | A-share/HK/US quotes | `hq.sinajs.cn/list=` JSONP | OK |
| Sina Finance | Futures kline (daily + minute) | `stock2.finance.sina.com.cn/futures/api/jsonp.php` | OK |
| Sina Finance | Sector classification + constituents | `Market_Center.getHQNodes` / `getHQNodeData` | OK |
| Sina Finance | Index constituents | `getHQNodeData?node=hs300` / `vII_NewestComponent/indexid/` | OK |
| Sina Finance | A-share history kline (with adjustment factors) | `quotes.sina.cn/CN_MarketDataService` | OK (JS encrypted, existing `SinaKlineClient` already solves it) |
| Sina Finance | Fund NAV | `NetValueReturn_Service` | DEAD (all variants return empty) |
| Tencent Finance | A-share/HK/US quotes | `qt.gtimg.cn/q=` GBK text | OK |
| Tencent Finance | A-share kline (daily/weekly/monthly) | `web.sqt.gtimg.cn/q=` | OK |
| Tencent Finance | A-share minute kline | `web.ifzq.gtimg.cn/appock/ifzqgtimg/appstock/app/minute/query` | OK (no index minute) |
| Tencent Finance | Fund NAV | `web.sqt.gtimg.cn/q=ff_` | OK |
| Tonghuashun (EM) | Index constituents | `push2.eastmoney.com/api/qt/clist/get` | OK |
| Xueqiu | Stock quotes/kline | `stock.xueqiu.com/v5/stock/batch/quote.json` | OK (cookie needed) |
| Xueqiu | Danjuan Fund NAV + catalog | `danjuanfunds.com/djapi/` | OK |
| CoinGecko | Cryptocurrency quotes + kline | `api.coingecko.com/api/v3/` | OK |

### International Sources (Direct Connection OK)

| Source | Feature | API | Status |
|--------|---------|-----|--------|
| Yahoo Finance | US stock/crypto/forex kline (daily/weekly/monthly) | `query1.finance.yahoo.com/v8/finance/chart/` | OK (keyless) |
| open.er-api.com | Currency exchange rates (161 currencies) | `api.exchangerate-api.com/v4/latest/` | OK (free, ~1500 req/mo) |
| Frankfurter | Currency historical rates (1999-) | `api.frankfurter.dev/latest?base=&symbols=` | OK (free, no key) |
| Stooq | US ETF/historical data | `stooq.com/q/d/l/?s=` | OK (csv download) |

### Dead / Premium Sources

| Source | Feature | Status | Alternative |
|--------|---------|--------|-------------|
| Sina Fund NAV | Fund net value | DEAD (all return null) | Tencent Fund / Danjuan |
| FinnHub candle | Stock/crypto kline | PREMIUM (since ~Feb 2025) | Yahoo / EastMoney |
| NetEase Finance | A-share history kline | DEAD (redirects to 163.com) | Sina / Tencent / EastMoney |

---

## Coverage Analysis by Instrument Type

| Type | Quote | Daily K | Minute K | Fundamentals | Notes |
|------|-------|---------|----------|-------------|-------|
| STOCK_CN | 3 sources (Sina/Tencent/EM) | 3 sources (Sina/Tencent/EM) | Sina/Tencent | ❌ Missing | Sina minute = last 5d |
| STOCK_US | 3 sources (Sina/Tencent/Yahoo) | Yahoo only | ❌ Missing | ❌ Missing | |
| STOCK_HK | 2 sources (Sina/Tencent) | Sina only | ❌ Missing | ❌ Missing | |
| INDEX_CN | 3 sources (Sina/Tencent/EM) | 2 sources (Sina/EM) | ❌ Missing | — | |
| INDEX_US | Yahoo only | ❌ Missing | ❌ Missing | — | |
| FUND | 1 source (EM) | — | — | ❌ Missing | Fund catalog uses EM too |
| ETF | 3 sources (Sina/Tencent/EM) | 2 sources (Sina/EM) | ❌ Missing | — | |
| BOND | 1 source (EM) | EM only | ❌ Missing | ❌ Missing | |
| FUTURES_CN | 1 source (Sina) | Sina only | Sina only | ❌ Missing | |
| FUTURES_GLOBAL | ❌ Missing | ❌ Missing | ❌ Missing | ❌ Missing | |
| CURRENCY | 1 source (EM real-time) | 1 source (EM) | ❌ Missing | — | Open.er-api.com / Frankfurter for spot |
| CRYPTO | 1 source (CoinGecko) | CoinGecko | ❌ Missing | — | Yahoo available |

---

## Key Technical Details

### Sina Quote API
```
GET /hq.sinajs.cn/list=sh600519,sz300750,gb_aapl,i_ndx,hk00700,ef_F,f_GC0,CIF_GBPUSD
```
Returns JS variable assignments, one per symbol, decoded via Charset.forName("GBK"). Key formats:
- A-share: `sh600519, sz300750` — stock prefix + code
- Hong Kong: `hk00700` — `hk` prefix
- US stocks: `gb_aapl` | `gb_tsla` | `gb_%5Edji` — `gb_` prefix, special chars need URL encoding
- Indices: `i_ndx` | `i_hsi` | `i_sh000001` — `i_` + EM code
- Futures: `GC0` (main) | `GC00` (continuous) | `GC2406` (specific contract)
- CNY index: `sz399995` (CNY index encoded as an a-share index)
- Forex: `CI_GBPUSD` — `CI_` + pair name
- Funds: `ef_F` — `ef_` + fund code
- Treasury: `f_019743` — `f_` prefix

### Sina Kline API
```
GET /quotes.sina.cn/CN_MarketDataService/market_data_service_kline.php?symbol=sh600519&scale=30&datalen=100
```
Parameters: `symbol` = market prefix + code; `scale` = minute unit (5/15/30/60); `datalen` = data points (macological 800). Iframe embedded JS, `SinaKlineClient` parses it. For adjusted kline, Sina uses `JS` encrypted data — existing client handles decryption.

### Sina Sector API
```
GET /money.finance.sina.com.cn/Market_Center/getHQNodes?node=hs300_1
```
`hs300_1` = sector 1 of index hs300. `getHQNodeData` returns paginated constituents. Used for: index constituents, sector classification, board membership.

### Yahoo Chart API (keyless)
```
GET /query1.finance.yahoo.com/v8/finance/chart/AAPL?range=1mo&interval=1d
```
No API key required for basic chart data (daily/weekly/monthly). Rate limit unknown but generous. Fields: timestamp, open/high/low/close/volume, dividents/splits. Range: `1d/5d/1mo/3mo/6mo/1y/2y/5y/max`. For crypto: `BTC-USD`.

### Stooq CSV API
```
GET /stooq.com/q/d/l/?s=aapl&d1=20240101&d2=20240625&i=d
```
CSV format: Date,Open,High,Low,Close,Volume. `i=d` = daily, `i=w` = weekly, `i=m` = monthly. No API key. Good for US ETF historical data fallback.

---

## EastMoney Retention Areas (No Replacement)

| Area | Reason | Fallback Attempts |
|------|--------|-------------------|
| FUND holdings | `fundf10.eastmoney.com` unique | Sina/Tencent/Danjuan don't provide full holdings |
| FUND catalog | `fundcode_search.js` full mapping | Danjuan has partial (~40%) |
| CURRENCY real-time kline | Other sources only have snapshots | Sina/CoinGecko/Yahoo only daily |
| Intra-day A-share quote (5s refresh) | Tencent/Sina 3s delay acceptable | — |
| Board ranking (push2) | No domestic alternative has ranking aggregation | — |

---

## Coverage Gaps vs AkShare (Priority)

### Must-fill (User-requested features blocked)

| Gap | Impact | Potential Source |
|-----|--------|-----------------|
| Minute kline (STOCK_CN) | PriceChart intraday chart missing | Sina (last 5d only) / Tencent (can test longer range) |
| Adjusted kline | P&L accuracy for long-term holdings | Sina (existing JS-encrypted adjust factor) |
| Futures details (margin, contract size) | Agent cannot answer futures questions | EM push2 / Sina |
| Convertible bonds | No data at all | EM push2 |

### Nice-to-have (Agent enrichment)

| Gap | Impact | Potential Source |
|-----|--------|-----------------|
| Fundamentals (PE/PB/ROE) | Agent cannot answer valuation questions | EM push2 / Sina F10 |
| Financial reports | Agent cannot analyze quarterly results | EM push2 / CNInfo |
| Bond details (coupon, maturity) | Bond investment missing | EM push2 |
| Dragon-tiger board | No A-share sentiment data | EM push2 |
| Capital flow / north-south bound | No A-share fund flow data | EM push2 / AkShare's stock individual |

---

## Supplementary Documents

- [fund-gz-realtime-estimate-coverage.md](./fund-gz-realtime-estimate-coverage.md) — `fundgz.1234567.com.cn` real-time NAV estimate coverage by fund type, handling of non-estimable funds (commodity futures, money market, etc.)

## Action Items

- [ ] Implement Sina adjusted kline (already have JS decryption client)
- [ ] Extend Sina minute kline (currently last 5d only, check if range can be expanded)
- [ ] Add Danjuan fund NAV as FUND fallback
- [ ] Add open.er-api.com / Frankfurter as CURRENCY exchange rate source
- [ ] Cover minute kline gap for A-share stocks
- [ ] Survey EM push2 for fundamentals / financials
