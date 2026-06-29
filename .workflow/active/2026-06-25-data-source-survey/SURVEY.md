# Data Source Comprehensive Survey

> 2026-06-25. Expand Sina data source coverage and establish at least one alternative source for every data query type beyond EastMoney. Benchmark against AkShare data coverage, identify coverage gaps.

## Core Findings

**1. EastMoney has no 100% replacement — remaining features must keep EastMoney in the chain:**
- FUND full holdings (only `fundf10.eastmoney.com` has production-ready complete stock position details; Danjuan `fund/detail` is top holdings only, merged as supplementation)
- FUND full catalog (only `fundcode_search.js` has full code/name/category mapping)
- Board ranking official close (Sina can supply memberships/constituents, but not EastMoney BK ranking aggregation)

**2. Minimum coverage combination for remaining types:** `Sina + Tencent + Danjuan + Tonghuashun + CoinGecko + open.er-api.com + Frankfurter + ECB + Yahoo + Stooq + World Bank + CNINFO`

**3. High-priority gaps vs AkShare:** Adjusted kline / minute kline, fundamentals (financial reports), futures details, convertible bonds, bonds, options, macro. Dragon-tiger board and capital-flow data are explicitly out of current scope.

---

## Verified Available Data Sources

### Domestic Sources (Direct Connection OK)

| Source | Feature | API | Status |
|--------|---------|-----|--------|
| Sina Finance | A-share/HK/US quotes | `hq.sinajs.cn/list=` JSONP | OK |
| Sina Finance | Futures kline (daily + minute) | `stock2.finance.sina.com.cn/futures/api/jsonp.php` | OK |
| Sina Finance | Sector classification + constituents | `Market_Center.getHQNodes` / `getHQNodeData` | OK |
| Sina Finance | Forex quotes + minute kline | `hq.sinajs.cn/?list=fx_s...` / `NewForexService.getMinKline` | OK, connected |
| Sina Finance | Index constituents | `getHQNodeData?node=hs300` / `vII_NewestComponent/indexid/` | OK |
| Sina Finance | A-share history kline (with adjustment factors) | `quotes.sina.cn/CN_MarketDataService` | OK (JS encrypted, existing `SinaKlineClient` already solves it) |
| Sina Finance | Fund NAV | `NetValueReturn_Service` | DEAD (all variants return empty) |
| Tencent Finance | A-share/HK/US quotes | `qt.gtimg.cn/q=` GBK text | OK |
| Tencent Finance | A-share kline (daily/weekly/monthly) | `web.sqt.gtimg.cn/q=` | OK |
| Tencent Finance | A-share minute kline | `web.ifzq.gtimg.cn/appock/ifzqgtimg/appstock/app/minute/query` | OK (no index minute) |
| Tencent Finance | Fund NAV | `web.sqt.gtimg.cn/q=ff_` | Unavailable in 2026-06-28 probe (`v_pv_none_match`) |
| Tonghuashun (EM) | Index constituents | `push2.eastmoney.com/api/qt/clist/get` | OK |
| Xueqiu | Stock quotes/kline | `stock.xueqiu.com/v5/stock/batch/quote.json` | OK (cookie needed) |
| Xueqiu | Danjuan fund detail top holdings | `danjuanfunds.com/djapi/fund/detail/{code}` | Integrated as ordered top-holding source; local 2026-06-28 DNS probes failed, user-provided detail payload verified |
| CoinGecko | Cryptocurrency quotes + kline | `api.coingecko.com/api/v3/` | OK |
| CNINFO | A-share issuer announcements | `www.cninfo.com.cn/new/hisAnnouncement/query` | OK for stock-scoped disclosure query; robots endpoint returns 404/no disallow |

### International Sources (Direct Connection OK)

| Source | Feature | API | Status |
|--------|---------|-----|--------|
| Yahoo Finance | US stock/crypto/forex kline (daily/weekly/monthly) | `query1.finance.yahoo.com/v8/finance/chart/` | OK (keyless) |
| open.er-api.com | Currency exchange rates (161 currencies) | `api.exchangerate-api.com/v4/latest/` | OK (free, ~1500 req/mo) |
| Frankfurter | Currency historical rates (1999-) | `api.frankfurter.dev/latest?base=&symbols=` | OK (free, no key) |
| Stooq | US ETF/historical data | `stooq.com/q/d/l/?s=` | OK (csv download) |
| World Bank | CN/US GDP/CPI/unemployment annual macro fallback | `api.worldbank.org/v2/country/{country}/indicator/{series}` | OK (keyless) |
| ECB Data Portal | EUR FX reference rates | `data-api.ecb.europa.eu/service/data/EXR/...` | OK, connected for EUR currency pairs; not mapped to CN/US macro |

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
| STOCK_US | 3 sources (Tencent/Sina/Yahoo) | Tencent/Yahoo/Stooq | ❌ Missing | ❌ Missing | |
| STOCK_HK | 2 sources (Tencent/Sina) | Tencent/Sina/Yahoo fallback | ❌ Missing | ❌ Missing | |
| INDEX_CN | 3 sources (Sina/Tencent/EM) | 2 sources (Sina/EM) | ❌ Missing | — | |
| INDEX_US | Yahoo only | ❌ Missing | ❌ Missing | — | |
| FUND | EM fundgz + exchange quote/daily NAV fallback + THS strict fallback | EM NAV history | — | ❌ Missing | Fund catalog uses EM; non-fundgz types fall back to exchange quote or F10 daily NAV |
| ETF | Tencent + Sina + EM + Yahoo/Stooq for US | Tencent + Sina + EM + Yahoo/Stooq for US | ❌ Missing | — | CN/HK/US ETF quote and daily paths are connected |
| BOND | Tencent + Sina + EM | Tencent + Sina + EM | ❌ Missing | ❌ Missing | CN exchange bonds only |
| FUTURES_CN | Sina + EM fallback | Sina + EM fallback | Sina minute + EM fallback | ❌ Missing | Minute bars are source-limited, not model-blocked |
| FUTURES_GLOBAL | ❌ Missing | ❌ Missing | ❌ Missing | ❌ Missing | |
| CURRENCY | Sina + EM + open.er-api + Frankfurter + ECB | Sina minute + EM daily/history + Frankfurter/ECB daily | Sina 1/5/15/30/60 | — | Sina is realtime/minute; daily history still uses later sources |
| CRYPTO | Yahoo + CoinGecko | Yahoo + CoinGecko | ❌ Missing | — | CoinGecko is low-priority fallback |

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
`getHQNodes` returns a nested array tree; board leaves have `[displayName, "", nodeCode]`.
`getHQNodeData?page=1&num=5000&node={nodeCode}` returns paginated constituents. The `symbol` query parameter
is ignored by the endpoint, so production code builds a 12h inverted index from board node to stock memberships
instead of issuing one query per stock. Used for: index constituents, sector classification, board membership.

Board taxonomy caveat: EastMoney BK boards and Sina nodes are not the same taxonomy. Production currently uses
conservative aliasing only: same source-code mapping, exact canonical id, exact-name compatible match, or exact
same-language suffix-normalized match for generic Chinese suffixes such as `板块`/`概念`/`行业`. There is no fuzzy
merge and no translation-based merge. Board i18n should be a local display-label dictionary with source-native
Chinese fallback, because Sina/EastMoney do not provide reliable English board names. True normalization needs an
explicit alias/mapping table and review workflow so Sina concepts, Sina/申万 industries, regions, and EastMoney BK
concepts do not collapse incorrectly.

### Sina Forex API
```
GET /hq.sinajs.cn/?list=fx_susdcnh
GET /forex/api/jsonp.php/SINAFINANCE=/NewForexService.getMinKline?symbol=fx_susdcnh&scale=5&datalen=300
```
Quote payload is a GBK JavaScript assignment. Important quote fields: index 3 = last, 5 = previous close,
6/7 = high/low, 8 = open, 9 = name, 10 = change percent. Minute kline is JSONP with objects
`{"d":"yyyy-MM-dd HH:mm:ss","o":"...","l":"...","h":"...","c":"..."}`.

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
| FUND holdings | `fundf10.eastmoney.com` unique for full holdings | Danjuan `fund/detail` provides top stock holdings only and is merged by `(reportDate, instrumentId)`; CNINFO PDFs are not structured |
| FUND catalog | `fundcode_search.js` full mapping | Danjuan has partial (~40%) |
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
| Dragon-tiger board | Out of current scope | Do not wire now |
| Capital flow / north-south bound | Out of current scope | Do not wire now |

---

## Supplementary Documents

- [fund-gz-realtime-estimate-coverage.md](./fund-gz-realtime-estimate-coverage.md) — `fundgz.1234567.com.cn` real-time NAV estimate coverage by fund type, handling of non-estimable funds (commodity futures, money market, etc.)

## Action Items

- [ ] Implement Sina adjusted kline (already have JS decryption client)
- [ ] Extend Sina minute kline (currently last 5d only, check if range can be expanded)
- [x] Add Tonghuashun fund NAV as low-priority FUND fallback; current 2026-06-28 probe returned HTTP 200 with empty body, so it remains strict failover only
- [x] Add EastMoney F10 daily NAV and exchange quote fallback for funds where `fundgz` is empty
- [x] Add Danjuan `fund/detail/{code}` as ordered top-holding fallback; `fund/hold/{code}` requires login and is not used
- [x] Add open.er-api.com / Frankfurter as CURRENCY exchange rate sources
- [x] Add Sina Forex quote and 1/5/15/30/60 minute kline before EastMoney
- [x] Add CoinGecko as CRYPTO fallback
- [x] Add Yahoo A/HK stock fallback
- [x] Add World Bank as recent-window macro fallback for CN/US GDP/CPI/unemployment
- [x] Add CNINFO as A-share stock-scoped announcement source
- [x] Connect Tencent/Sina ahead of EastMoney for exchange-traded quote/daily-candle paths
- [x] Add BOND quote/daily fallback through Tencent/Sina with shared CN bond prefix rules
- [x] Add ETF CN/HK/US quote/daily fallback through Tencent/Sina; add Yahoo/Stooq US ETF fallback
- [x] Add Sina board membership fallback and conservative cross-source board aliasing
- [x] Add `CandleStoragePolicy`: only `MIN_60` and `DAILY` bars persist; shorter minute periods remain query/cache only
- [ ] Add explicit board taxonomy alias table/workflow for verified EastMoney/Sina equivalence
- [ ] Cover minute kline gap for A-share stocks source-by-source; model now has `barAt`, but each collector still needs verified period support
- [ ] Survey EM push2 for fundamentals / financials
