# Data Source Comprehensive Survey

> Originally 2026-06-25. Updated 2026-07-20 with current collector routing and live source status. Expand Sina data source coverage and establish at least one alternative source for every data query type beyond EastMoney. Benchmark against AkShare data coverage, identify coverage gaps.

## Current Status Update (2026-07-20)

The survey was refreshed against the current implementation and a live direct probe.

| Source path | Current status | Routing impact |
|-------------|----------------|----------------|
| Tencent daily K-line | Connected. `qfqday` is selected for `FORWARD_ADJUSTED`; `day` is selected for `RAW`. | `TencentPriceCollector` at @Order 5 covers both daily bases. Non-fund total-return provisioning can use Tencent RAW before EastMoney. |
| EastMoney fund ranking | The current probe returned JavaScript `ErrCode=-999` (access denied). The parser classifies this as `ACCESS_DENIED`. | No independent ranked source is connected; `LocalFundCatalogRecallSource` keeps a degraded candidate universe and local scoring remains available when the catalog is cached. |
| AKShare fund NAV snapshots | AKShare documents Sina fund-scale snapshots, Sina ETF/LOF market OHLCV history, and Tonghuashun date-scoped bulk NAV snapshots. The Tonghuashun category endpoint returned valid data for `2026-07-17`; Sina's NAV snapshot returned `data=null`. | Sina ETF/LOF history is market price, not published unit NAV. The snapshot contracts are not independent full per-fund history; Stoxio's existing Tonghuashun per-fund quote endpoint is empty and the category snapshot path is not wired. |
| SWS industry composition | The current endpoint returned a valid `code=200` / `data.results` envelope. | The parser validates the envelope, retries one empty or invalid response, and rejects incomplete full snapshots. |
| ChinaBond treasury yields | The current endpoint returned the expected HTML table. | Direct-child `td` parsing is in place for 3M/1Y/3Y/10Y yield extraction. |
| Jin10 macro reports | The `reports/list_v2` feed and AKShare-compatible headers returned valid paged JSON. | `Jin10MacroCollector` supplies US PMI/retail sales/industrial production/trade balance and CN industrial production/trade balance/FX reserves; freshness remains source-dependent. |
| EastMoney realtime/minute market data | The cloned AKShare implementation confirms `ulist.np` for spot snapshots and `trends2` for one-minute stock/index/ETF/FX data. | Stoxio now parses OHLCV spot fields and routes `MIN_1` to `trends2`; the upstream window remains five trading days. |
| Market SourceHealth/channel binding | Market permits previously keyed only by source name while HTTP channels were selected independently. | `MarketSourceHealth` now acquires channel-specific permits and rebinds on proxy-to-direct fallback; the effective channel is recorded. |
| Expanded macro indicators | AKShare maps new loans, reserve requirement ratio, payroll employment, initial unemployment claims, and Michigan sentiment to stable source families. | Stoxio now exposes generic region-independent codes (`NEW_LOANS`, `RESERVE_REQUIREMENT_RATIO`, `PAYROLL_EMPLOYMENT`, `INITIAL_UNEMPLOYMENT_CLAIMS`, `CONSUMER_SENTIMENT`) in the CN/US macro API and region view through EastMoney/FRED/Jin10 mappings. |
| Sina futures contract detail | The current page returned `table-futures-basic-data` in GB2312 HTML. | `SinaFuturesContractSpecCollectorImpl` supplies CN futures `contractMultiplier` and `priceTick` through `CONTRACT_SPEC`. |

## Current Data-Source Gaps (2026-07-19)

This is the authoritative current gap list. The older probe logs and AkShare comparison below remain useful
history, but completed integrations must not be counted as missing sources.

| Priority | Domain | Current coverage | Remaining gap |
|----------|--------|------------------|---------------|
| P0 | FUND ranking | EastMoney rankhandler is the only ranked source and currently returns `ACCESS_DENIED`; cached catalog is a degraded fallback | No independent ranked source; catalog order is not a return ranking |
| P0 | FUND full holdings | EastMoney F10 provides structured full holdings; Danjuan contributes top holdings only | No independent structured full-holdings source; CNINFO PDF extraction is not production-ready |
| P0 | FUND NAV history | EastMoney full per-fund history is connected; Sina provides a current-NAV/scale snapshot plus separate ETF/LOF market OHLCV history, and Tonghuashun provides a reachable date-scoped bulk NAV snapshot | No independent full-history/backfill source; snapshot persistence would only build history prospectively |
| P1 | FUND catalog | EastMoney `fundcode_search.js` is the complete catalog and has a local cache | No independent complete code/name/category catalog source |
| P0 | BOARD daily levels | EastMoney official path exists but is blocked in the current headless egress; local fallback averages stored constituents | No independently verified official weighted board series |
| P1 | STOCK fundamentals | EastMoney+Baidu valuation for CN/HK/US; EastMoney financial reports for CN/US | HK reports and independent filing-grade report fallback are missing |
| P1 | Corporate actions | EastMoney for CN/HK stock/ETF and CN funds; key-gated Alpha Vantage for US/HK stock/ETF | No independent domestic fallback and no coverage for other asset types |
| Deferred | Contract specifications | Sina supplies CN futures multiplier and tick through `CONTRACT_SPEC` | Futures-related extension is outside the current scope; bond coupon/maturity and convertible-bond terms remain unavailable |
| Deferred | Global futures | CN futures are verified; the type-level EastMoney collector is not a verified GLOBAL route | Futures-related extension is outside the current scope |
| P1 | Currency history | Sina minute plus EastMoney/Frankfurter/ECB daily fallback | Intraday redundancy and broad non-EUR historical redundancy are incomplete |
| P1 | Minute candles | Stock/index/ETF/FX `MIN_1` now routes to EastMoney `trends2` or Sina minute paths; charts, recommendation provisioning, and daily PnL use `DAILY`; only `MIN_60`/`DAILY` persist | Long historical minute coverage and independent intraday redundancy remain incomplete |
| P2 | US macro | FRED covers core plus payrolls, jobless claims, and sentiment; Jin10 supplies the same gaps when FRED is unavailable | Jin10 freshness and source redundancy remain weaker than FRED; other AKShare regions are not modeled |
| P1 | Macro breadth | CN/US indicators are connected through EastMoney/ChinaBond/FRED/Jin10, including new loans, RRR, payrolls, claims, and sentiment | AKShare also exposes Hong Kong, Eurozone, Germany, Switzerland, Japan, UK, Australia, and Canada macro families plus many sub-indicators |
| P1 | FUND metadata | NAV, holdings, profiles, rules, catalog, and local degraded recall are connected | Fund manager, rating, scale change, holder structure, new-fund, and sector-allocation data are not modeled or collected |
| P2 | Bond issuance and terms | CN bond quotes/daily candles and treasury yields are available | Government/corporate/convertible issuance, coupon, maturity, conversion, and transaction-detail sources remain incomplete |
| P2 | Social sentiment | No production source is enabled | Policy-compatible social/sentiment coverage remains absent |

Options are currently a domain/model gap rather than a missing upstream source because `InstrumentType` does
not include options. Convertible bonds are modeled as CN bonds for quotes, but their terms still lack a profile
source.

## AkShare Comparison (2026-07-19)

Reference: [AKShare interface catalog](https://github.com/akfamily/akshare/blob/main/docs/tutorial.md),
[macro documentation](https://akshare.akfamily.xyz/data/macro/macro.html),
[fund documentation](https://github.com/akfamily/akshare/blob/main/docs/data/fund/fund_public.md), and
[futures documentation](https://github.com/akfamily/akshare/blob/main/docs/data/futures/futures.md).

AKShare is a function-level adapter library rather than one unified backend. The comparison therefore separates
concept coverage from endpoint identity. Stoxio deliberately exposes a smaller typed product surface with source
health, fallback routing, and persistence semantics.

| Domain | AKShare reference coverage | Current Stoxio coverage | Assessment |
|--------|----------------------------|-------------------------|------------|
| Quotes and candles | CN/HK/US stocks, B-shares, indices, ETFs, funds, FX, crypto, and many minute periods | CN/HK/US stocks, indices, ETFs, funds, bonds, FX, crypto, and CN futures with multi-source daily/minute fallbacks | Core overlap; symbol and minute-period breadth remains narrower |
| Macro | China plus HK, Eurozone, Germany, Switzerland, Japan, UK, Australia, Canada, and many economic/event series | CN/US core indicators; Jin10 added for the identified PMI/retail/industrial/trade/FX-reserve gaps | CN/US core is mostly covered; regional and indicator breadth is missing |
| Funds | NAV, history, rankings, holdings, fees, managers, ratings, scale, holder structure, new funds, and distributions | NAV/history, holdings, valuation, subscription rules, catalog, distributions, and degraded local recall | Ranking and fund metadata remain incomplete; ranking still shares the EastMoney dependency |
| Stock fundamentals | Financial statements, forecasts, dividends, IPO, repurchase, governance, pledge, and announcements | Valuation and CN/US report snapshots, selected corporate actions, and announcements | Major breadth gap, especially HK reports and filing-grade redundancy |
| Boards and indices | Constituent lists, industry/concept history, minute history, and index-related datasets | Board membership, SWS composition, constituent fallback, and partial daily levels | Membership is covered; official weighted historical levels are missing |
| FX and bonds | FX spot/swap/pair quotes; government, corporate, local, and convertible-bond datasets | FX quote/minute/daily fallbacks; basic CN bond quote/daily and treasury yields | Partial overlap; broad bond issuance and terms are missing |
| Futures and options | Domestic/global futures, positions, inventory, basis, delivery, and options | CN futures quote/daily/specification support; options are not modeled | Futures are explicitly deferred; options are a model gap |
| News and alternative data | News feeds, margin, capital flow, dragon-tiger, sentiment, and other specialized datasets | Multi-source news and announcements; social, capital-flow, and dragon-tiger data are deferred | News overlap is adequate; alternative datasets are intentionally out of scope |

### Source Consistency

- CN macro and fund holdings mostly use the same EastMoney family as AKShare.
- Jin10-backed macro integrations use the same underlying source family as AKShare, although Stoxio uses the
  paged `reports/list_v2` endpoint and normalizes only the current value.
- US core macro is intentionally different: Stoxio prefers FRED, while AKShare uses a mixture of EastMoney and
  Jin10 interfaces. The concepts overlap, but revisions, frequency, and series semantics can differ.
- Quote and fallback chains are not one-to-one. Stoxio combines Tencent, Sina, EastMoney, Yahoo, Stooq, and
  other sources behind typed collectors, while AKShare chooses a source per function.

## Next Additions from the Comparison

| Priority | Candidate | Recommended treatment |
|----------|-----------|------------------------|
| P0 | Fund ranking and fund metadata | Add a `FundRankingSource`/metadata boundary first; keep catalog order separate from ranking and require source labeling for local scores |
| P1 | Macro indicator and region breadth | Probe source freshness and units, then add only stable CN/US indicators before introducing new regions and migrations |
| P1 | HK and independent stock fundamentals | Normalize SEC XBRL for US and HKEX disclosures for HK behind the existing snapshot interface |
| P1 | Board weighted historical levels | Verify an official weighted source before replacing the current equal-weight fallback |
| P2 | Bond issuance and convertible-bond terms | Add typed profile fields and exchange/CNINFO sources; keep quote support independent from terms |
| Deferred | Futures breadth, options, social sentiment, capital flow | Do not include in the current delivery scope |

## Core Findings

**1. EastMoney has no 100% replacement — remaining features must keep EastMoney in the chain:**
- FUND full holdings (only `fundf10.eastmoney.com` has production-ready complete stock position details; Danjuan `fund/detail` is top holdings only, merged as supplementation)
- FUND full catalog (only `fundcode_search.js` has full code/name/category mapping)
- Board ranking official close (Sina can supply memberships/constituents, but not EastMoney BK ranking aggregation)

**2. Minimum coverage combination for remaining types:** `Sina + Tencent + Danjuan + Tonghuashun + CoinGecko + open.er-api.com + Frankfurter + ECB + Yahoo + Stooq + World Bank + FRED + Jin10 + ChinaBond + CNINFO`

**3. Current high-priority gaps:** independent fund data sources, official board daily levels, HK/independent
financial reports, bond and convertible-bond specifications, and complete minute/currency history coverage.
Global futures and social sentiment remain explicitly deferred, as does dragon-tiger board and capital-flow data.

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
| Sina Finance | Fund snapshot and ETF/LOF history | `NetValueReturn_Service` / `fund_scale_*_sina` / `fund_etf_hist_sina` | Current NAV snapshot probe: HTTP 200 with `data=null`; `fund_etf_hist_sina` returns ETF/LOF market OHLCV, not published unit NAV history |
| Tencent Finance | A-share/HK/US quotes | `qt.gtimg.cn/q=` GBK text | OK |
| Tencent Finance | Daily kline (forward-adjusted/raw) | `proxy.finance.qq.com/ifzqgtimg/appstock/app/newfqkline/get` | OK |
| Tencent Finance | A-share minute kline | `web.ifzq.gtimg.cn/appock/ifzqgtimg/appstock/app/minute/query` | OK (no index minute) |
| Tencent Finance | Fund NAV | `web.sqt.gtimg.cn/q=ff_` | Unavailable in 2026-06-28 probe (`v_pv_none_match`) |
| Tonghuashun (EM) | Index constituents | `push2.eastmoney.com/api/qt/clist/get` | OK |
| Tonghuashun | Fund daily NAV snapshot | `fund.10jqka.com.cn/data/Net/info/{category}_rate_desc_{date}_...` | OK for date-scoped bulk snapshots; not a full per-fund history endpoint |
| Xueqiu | Stock quotes/kline | `stock.xueqiu.com/v5/stock/batch/quote.json` | OK (cookie needed) |
| Xueqiu | Danjuan fund detail top holdings | `danjuanfunds.com/djapi/fund/detail/{code}` | Integrated as ordered top-holding source; local 2026-06-28 DNS probes failed, user-provided detail payload verified |
| CoinGecko | Cryptocurrency quotes + kline | `api.coingecko.com/api/v3/` | OK |
| CNINFO | A-share issuer announcements | `www.cninfo.com.cn/new/hisAnnouncement/query` | OK for stock-scoped disclosure query; robots endpoint returns 404/no disallow |
| SWS Research | Shenwan 2021 industry composition | `www.swsresearch.com/institute-sw/api/index_publish/details/component_stocks/` | OK, connected and envelope-validated |
| ChinaBond | CN treasury yield history | `yield.chinabond.com.cn/cbweb-pbc-web/pbc/historyQuery` | OK, connected for 3M/1Y/3Y/10Y |
| EastMoney | Valuation, CN/US financial reports, fund rules/profiles, corporate actions | `push2.eastmoney.com`, F10/data-center/fund pages | Connected, but still a single-source dependency for several domains |

### International Sources (Direct Connection OK)

| Source | Feature | API | Status |
|--------|---------|-----|--------|
| Yahoo Finance | US stock/crypto/forex kline (daily/weekly/monthly) | `query1.finance.yahoo.com/v8/finance/chart/` | OK (keyless) |
| open.er-api.com | Currency exchange rates (161 currencies) | `api.exchangerate-api.com/v4/latest/` | OK (free, ~1500 req/mo) |
| Frankfurter | Currency historical rates (1999-) | `api.frankfurter.dev/latest?base=&symbols=` | OK (free, no key) |
| Stooq | US ETF/historical data | `stooq.com/q/d/l/?s=` | OK (csv download) |
| World Bank | CN/US GDP/CPI/unemployment annual macro fallback | `api.worldbank.org/v2/country/{country}/indicator/{series}` | OK (keyless) |
| ECB Data Portal | EUR FX reference rates | `data-api.ecb.europa.eu/service/data/EXR/...` | OK, connected for EUR currency pairs; not mapped to CN/US macro |
| FRED | US macro series | `api.stlouisfed.org/fred/series/observations` | Key-gated, connected for mapped indicators |
| Jin10 Data | CN/US macro reports | `datacenter-api.jin10.com/reports/list_v2` | Keyless, connected for the mapped indicators; source freshness is monitored rather than assumed |
| Baidu | CN/HK/US valuation fallback | Project valuation chart client | Connected, lower-priority valuation fallback |
| Alpha Vantage | US/HK stock/ETF dividends and splits | Alpha Vantage corporate-action client | Key-gated corporate-action fallback |

### Dead / Premium Sources

| Source | Feature | Status | Alternative |
|--------|---------|--------|-------------|
| Sina Fund NAV snapshot | Current fund NAV and scale | Current endpoint returns `data=null`; not a full-history source | EastMoney history / prospective snapshot storage |
| FinnHub candle | Stock/crypto kline | PREMIUM (since ~Feb 2025) | Yahoo / EastMoney |
| NetEase Finance | A-share history kline | DEAD (redirects to 163.com) | Sina / Tencent / EastMoney |

---

## Coverage Analysis by Instrument Type

| Type | Quote | Daily K | Minute K | Fundamentals | Notes |
|------|-------|---------|----------|-------------|-------|
| STOCK_CN | 3 sources (Sina/Tencent/EM) | 3 sources (Sina/Tencent/EM) | Sina 5/15/30/60 + EM period-dependent | EM financial reports; EM+Baidu valuation | Reports remain single-source; MIN_1 and persistence are incomplete |
| STOCK_US | 3 sources (Tencent/Sina/Yahoo) | Tencent/Yahoo/Stooq | Yahoo period-dependent | EM financial reports; EM+Baidu valuation | Reports remain single-source and overseas-gated paths vary |
| STOCK_HK | 2 sources (Tencent/Sina) | Tencent/Sina/Yahoo fallback | Yahoo fallback period-dependent | EM+Baidu valuation | Structured financial reports missing |
| INDEX_CN | 3 sources (Sina/Tencent/EM) | 3 sources (Sina/Tencent/EM) | Sina/EM period-dependent | — | Verify international and minute-symbol coverage per source |
| INDEX_US | Tencent/Sina/EM mappings | Tencent/Sina/EM mappings | Source-specific; not fully verified | — | International index symbols need per-source fixture coverage |
| FUND | EM fundgz + exchange quote/daily NAV fallback + THS per-fund quote fallback | EM full published NAV history | Sina ETF/LOF history is market price; AKShare THS bulk daily snapshots are not wired | EM subscription rules and fund profiles | Ranking, independent full-history/backfill, and independent full holdings remain missing |
| ETF | Tencent + Sina + EM + Yahoo/Stooq for US | Tencent + Sina + EM + Yahoo/Stooq for US | Sina/EM/Yahoo period-dependent | — | CN/HK/US daily paths connected; minute verification incomplete |
| BOND | Tencent + Sina + EM | Tencent + Sina + EM | Sina/EM period-dependent | ❌ Missing | CN exchange bonds only; coupon/maturity/terms source missing |
| FUTURES_CN | Sina + EM fallback | Sina + EM fallback | Sina 5/15/30/60 + EM period-dependent | ❌ Missing | Contract specification remains missing |
| FUTURES_GLOBAL | No verified source path | No verified source path | No verified source path | ❌ Missing | EastMoney type-level acceptance is not a verified global route |
| CURRENCY | Sina + EM + open.er-api + Frankfurter + ECB | Sina minute + EM daily/history + Frankfurter/ECB daily | Sina 1/5/15/30/60 | — | Sina is realtime/minute; daily history still uses later sources |
| CRYPTO | Yahoo + CoinGecko | Yahoo + CoinGecko | Yahoo period-dependent | — | CoinGecko is daily-only fallback; minute reliability needs verification |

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

### Must-fill (Current source gaps)

| Gap | Impact | Potential Source |
|-----|--------|-----------------|
| Fund ranking/recall | ETF/FUND recommendation recall can be empty | Add a secondary ranking source or explicit degraded recall |
| Fund independent history/holdings | EastMoney outage removes the only complete structured path | Add independent NAV history and full-holdings sources |
| Official board daily levels | Local fallback is equal-weight approximation | Add an official weighted board series |
| Contract specifications (bonds/convertible bonds) | Bond and convertible-bond terms are unavailable; futures extension is deferred | Relevant exchange contract-specification feeds |
| Deferred: global futures | Out of the current scope | Revisit source, symbol mapping, and calendar later |
| Cross-instrument minute kline | Source and persistence coverage is uneven | Verify each source/period and finish production storage/query support |

### Nice-to-have (Agent enrichment)

| Gap | Impact | Potential Source |
|-----|--------|-----------------|
| Independent fundamentals | Reduce EastMoney dependency for US reports | SEC EDGAR XBRL Company Facts (candidate, not connected) |
| Financial reports for HK stocks | Agent cannot analyze HK quarterly results | HKEXnews issuer disclosures (candidate, document parsing required) |
| Bond/futures contract details | Position sizing and maturity analysis remain incomplete | Exchange contract-specification feeds |
| Dragon-tiger board | Out of current scope | Do not wire now |
| Capital flow / north-south bound | Out of current scope | Do not wire now |

---

## Supplementary Documents

- [fund-gz-realtime-estimate-coverage.md](./fund-gz-realtime-estimate-coverage.md) — `fundgz.1234567.com.cn` real-time NAV estimate coverage by fund type, handling of non-estimable funds (commodity futures, money market, etc.)

## Action Items

- [x] Verify and connect Sina adjusted kline; `SinaKlineClient` handles the JS-encrypted path and the collector advertises `FORWARD_ADJUSTED`
- [ ] Extend Sina minute kline (currently last 5d only, check if range can be expanded)
- [x] Add Tonghuashun per-fund NAV quote as low-priority FUND fallback; the current per-fund endpoint is empty, so it remains strict failover only
- [ ] Add AKShare-compatible Tonghuashun date-scoped bulk NAV snapshots with prospective daily persistence
- [ ] Add/verify Sina fund-scale NAV snapshots as a current-value source; do not classify them as full history
- [x] Add EastMoney F10 daily NAV and exchange quote fallback for funds where `fundgz` is empty
- [x] Add Danjuan `fund/detail/{code}` as ordered top-holding fallback; `fund/hold/{code}` requires login and is not used
- [x] Add open.er-api.com / Frankfurter as CURRENCY exchange rate sources
- [x] Add Sina Forex quote and 1/5/15/30/60 minute kline before EastMoney
- [x] Add CoinGecko as CRYPTO fallback
- [x] Add Yahoo A/HK stock fallback
- [x] Add World Bank as recent-window macro fallback for CN/US GDP/CPI/unemployment
- [x] Add Jin10 paged macro reports for the unmapped CN/US indicators identified from AKShare
- [x] Add EastMoney `trends2` one-minute routing and OHLCV quote fields for stock/index/ETF/FX
- [x] Bind market `SourceHealth` permits to the selected HTTP channel and direct fallback channel
- [x] Add CN new yuan loans/required reserve ratio and US payrolls/jobless claims/consumer sentiment
- [ ] Add fund manager/rating/scale/holder-structure metadata after source and field verification
- [ ] Add remaining stable CN/US macro series and then introduce additional regions (Japan, Eurozone, HK, UK, etc.)
- [ ] Add typed bond issuance and convertible-bond terms after exchange/CNINFO source verification
- [x] Add CNINFO as A-share stock-scoped announcement source
- [x] Connect Tencent/Sina ahead of EastMoney for exchange-traded quote/daily-candle paths
- [x] Add BOND quote/daily fallback through Tencent/Sina with shared CN bond prefix rules
- [x] Add ETF CN/HK/US quote/daily fallback through Tencent/Sina; add Yahoo/Stooq US ETF fallback
- [x] Add Sina board membership fallback and conservative cross-source board aliasing
- [x] Add `CandleStoragePolicy`: only `MIN_60` and `DAILY` bars persist; shorter minute periods remain query/cache only
- [ ] Add explicit board taxonomy alias table/workflow for verified EastMoney/Sina equivalence
- [x] Keep fetched non-persisted minute bars available through `MarketQueryImpl`; use `MIN_1` only for timestamped trade-price resolution
- [ ] Cover minute kline gap for A-share stocks source-by-source; each collector still needs verified period support
- [x] Add valuation and financial-report snapshot collectors for the currently supported CN/US stock paths
- [x] Add explicit degraded fund/ETF recall from the cached catalog; do not treat catalog order as a return ranking
- [ ] Add independent fund NAV-history and full-holdings sources
- [ ] Add official board daily-level source with verified weighted semantics
- [x] Add Sina CN futures contract-specification collection for multiplier and tick
- [ ] Deferred: add contract-specification collectors for futures margin/fees; bond and convertible-bond terms remain a separate gap
- [ ] Add HK financial-report coverage and an independent report source
