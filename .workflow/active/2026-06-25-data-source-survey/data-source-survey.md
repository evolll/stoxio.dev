# Data Source Survey (2026-06-25; updated 2026-07-19)

## Objective
Expand Sina data source coverage and establish at least one alternative source for all data query types beyond EastMoney, avoiding single-source blocking.

## Constraints
- Domestic sources: prefer anti-crawler-friendly, free options (Sina, Tencent, Danjuan, Tonghuashun, CNINFO)
- International sources: fallback via SOCKS5 proxy (`localhost:13659`), prefer free keyless options
- All sources must pass robots.txt and anti-crawling policy compliance check before use
- Do not modify existing EastMoney sources, only add fallback layers

## Current Status Update (2026-07-19)

The implementation and source probes were refreshed after the latest collector reliability fixes.

| Source path | Current status | Routing impact |
|-------------|----------------|----------------|
| Tencent daily K-line | Connected. `qfqday` is selected for `FORWARD_ADJUSTED`; `day` is selected for `RAW`. | `TencentPriceCollector` at @Order 5 covers both daily bases. Non-fund total-return provisioning can use Tencent RAW before EastMoney. |
| EastMoney fund ranking | The current probe returned JavaScript `ErrCode=-999` (access denied). The parser classifies this as `ACCESS_DENIED`. | No independent ranked source is connected; `LocalFundCatalogRecallSource` keeps a degraded candidate universe when the catalog is cached. |
| SWS industry composition | The current endpoint returned a valid `code=200` / `data.results` envelope. | The parser validates the envelope, retries one empty or invalid response, and rejects incomplete full snapshots. |
| ChinaBond treasury yields | The current endpoint returned the expected HTML table. | Direct-child `td` parsing is in place for 3M/1Y/3Y/10Y yield extraction. |
| Jin10 macro reports | The `reports/list_v2` feed and AKShare-compatible headers returned valid paged JSON. | `Jin10MacroCollector` supplies the mapped CN/US macro gaps; freshness remains source-dependent. |
| EastMoney realtime/minute market data | AKShare uses `ulist.np` for spot snapshots and `trends2` for one-minute stock/index/ETF/FX data. | Stoxio now parses OHLCV spot fields and routes EastMoney `MIN_1` through `trends2` with the same five-trading-day limitation. |
| Market SourceHealth/channel binding | Source health previously used source names while HTTP selected channels independently. | Market permits now carry channel context and record the effective proxy/direct channel after fallback. |
| Sina futures contract detail | The current page returned `table-futures-basic-data` in GB2312 HTML. | `SinaFuturesContractSpecCollectorImpl` supplies CN futures `contractMultiplier` and `priceTick` through `CONTRACT_SPEC`. |

## Current Data-Source Gaps (2026-07-20)

This section supersedes the original broad gap list for planning the next work. It is based on the current
collector registry, `supports()` coverage, and the 2026-07-19 live probes.

| Priority | Domain | Current state | Gap to fill |
|----------|--------|---------------|------------|
| P0 | FUND ranking | EastMoney rankhandler only; live response is `ErrCode=-999` / access denied; cached catalog is a degraded fallback | No independent ranked source; catalog order is not a return ranking |
| P0 | FUND full holdings | EastMoney F10 is the only structured complete source; Danjuan is top holdings only | Add an independent structured source; CNINFO PDF extraction needs a separate audited pipeline |
| P0 | FUND NAV history | EastMoney is connected for complete per-fund history; Sina exposes separate ETF/LOF market history and a snapshot contract; Tonghuashun exposes reachable date-scoped bulk NAV snapshots | No independent complete per-fund NAV history/backfill; persist THS snapshots to build prospective history |
| P1 | FUND catalog | EastMoney `fundcode_search.js` is complete and locally cached | Add an independent complete code/name/category catalog source |
| P0 | BOARD daily levels | EastMoney official snapshot/close is environment-dependent; constituent fallback is equal-weight approximation | Add and verify an official weighted historical board series |
| P1 | STOCK fundamentals | Valuation: EastMoney+Baidu for CN/HK/US. Reports: EastMoney for CN/US | HK reports and an independent filing-grade report source are missing |
| P1 | Corporate actions | EastMoney: CN/HK stock/ETF and CN funds. Alpha Vantage: key-gated US/HK stock/ETF | Add domestic redundancy and define coverage for non-stock assets |
| Deferred | Contract specifications | Sina supplies CN futures multiplier and tick through `CONTRACT_SPEC` | Futures-related extension is outside the current scope; bond coupon/maturity and convertible-bond terms remain unavailable |
| Deferred | Global futures | CN futures are verified; the type-level EastMoney collector is not a verified GLOBAL route | Futures-related extension is outside the current scope |
| P1 | Currency history | Minute data is Sina-first; daily fallback is EastMoney/Frankfurter/ECB | Add reliable intraday redundancy and broader non-EUR history |
| P1 | Minute candles | Stock/index/ETF/FX `MIN_1` uses EastMoney `trends2` or Sina minute paths; charts, recommendation provisioning, and daily PnL use `DAILY`; persistence only keeps `MIN_60` and `DAILY` | Complete long-history and independent intraday redundancy; short periods remain transient query/cache data |
| P2 | US macro | FRED covers core plus payrolls, jobless claims, and sentiment; Jin10 supplies the same concepts as fallback | Jin10 freshness and source redundancy remain weaker than FRED |
| P1 | Macro breadth | CN/US indicators now include generic region-independent codes for new loans, reserve requirement ratio, payroll employment, unemployment claims, and sentiment | Japan, Eurozone, HK, UK, Australia, Canada, and many AKShare sub-indicators remain outside the model |
| P2 | Social sentiment | No production source is enabled | Find a durable policy-compatible source or keep the feature explicitly deferred |

Options are not listed as a source gap because the current `InstrumentType` does not model options. Convertible
bonds have quote coverage through CN bond routing, but their terms still lack a profile source.

Candidate next sources are deliberately not counted as coverage: SEC EDGAR XBRL Company Facts for US reports,
and HKEXnews issuer disclosures for HK reports/actions. Both require symbol/issuer mapping and source-specific
normalization before production use.

## Work Log

### 1. Project Structure Scan
- Mapped all existing data source implementations: `EastMoneyPriceCollector`, `TencentPriceCollector`, `SinaPriceCollector`, `YahooPriceCollector`, `FinnHubPriceCollector`, `StooqPriceCollector`
- Mapped `PriceDataCollector` interface and all `InstrumentType` / `Region` coverage
- Identified gaps: Board (sector quotes/classification), FUND (NAV/holdings), FUTURES_KLINE, BOND (fallback), CURRENCY, CRYPTO

### 2. Robots.txt Compliance Check
| Source | robots.txt | Verdict |
|--------|-----------|---------|
| Tonghuashun `10jqka.com.cn` | `Allow: /` (only `Disallow: /admin/, /images/, /includes/, /themes/, /blocks/, /modules/, /language/`) | Allowed |
| Xueqiu Danjuan `danjuanfunds.com` | `fund/detail/{code}` user-provided payload verified; 2026-06-28 local DNS probe failed in sandbox and escalated network | Integrated as conservative top-holding source; `fund/hold/{code}` requires login and is not used |
| Sina `finance.sina.com.cn` | 403/404 — robots.txt unreadable | No explicit restriction, but may have anti-scraping |
| Tencent `qt.gtimg.cn` | No robots.txt | No restriction |
| Frankfurter `api.frankfurter.app` | No robots.txt | No restriction |
| ECB Data Portal `data-api.ecb.europa.eu` | Public SDMX API; no blocking robots rule observed | Allowed for conservative reference-rate use |
| CNINFO `www.cninfo.com.cn` / `static.cninfo.com.cn` | robots.txt returns 404/no Disallow; stock disclosure API anonymous with browser headers | Allowed with conservative stock-scoped query |
| Yahoo `query1.finance.yahoo.com` | 403 (robots.txt blocked) | Official discourages scraping |
| CoinGecko `api.coingecko.com` | Timeout | Has free API |
| open.er-api.com | Transport error | Free, no key |
| EastMoney `push2.eastmoney.com` | Not checked (existing implementation) | -- |
| Finnhub `finnhub.io` | Not checked (key-gated) | -- |

### 3. Direct curl Verification (no proxy)

| Target | Endpoint | Status | Notes |
|--------|----------|--------|-------|
| **Sina A-share quote** | `hq.sinajs.cn/list=sh600519` | OK | `var hq_str_sh600519="...";` |
| **Sina US stock quote** | `hq.sinajs.cn/list=gb_aapl` | OK | `var hq_str_gb_aapl="...";` |
| **Sina HK stock quote** | `hq.sinajs.cn/list=hk_00700` | OK | `var hq_str_hk_00700="...";` |
| **Sina fund data** | `NetValueReturn_Service` plus `fund_etf_hist_sina` | PARTIAL | The NAV snapshot probe returned no data; `fund_etf_hist_sina` is usable for ETF/LOF market OHLCV history, not published unit NAV |
| **Sina futures kline (daily)** | `stock2.finance.sina.com.cn/futures/api/jsonp.php/.../InnerFuturesNewService.getDailyKLine?symbol=RB2606` | OK | JSONP, watch for redirect script `<script>location.href` |
| **Sina futures kline (minute)** | `stock2.finance.sina.com.cn/futures/api/jsonp.php/.../InnerFuturesNewService.getMinKLine?symbol=RB2606&type=15` | OK | Same as above |
| **Sina sector classification** | `vip.stock.finance.sina.com.cn/.../Market_Center.getHQNodes` | OK | Returns JSON sector tree |
| **Sina sector constituents** | `vip.stock.finance.sina.com.cn/.../Market_Center.getHQNodeData?page=1&num=1000&sort=...&symbol=65` | OK | Returns real-time quotes of constituents |
| **Tencent A-share quote** | `qt.gtimg.cn/q=sh600519` | OK | Multi-field format |
| **Tencent index quote** | `qt.gtimg.cn/q=sz399001` | OK | Normal response |
| **Tencent ETF** | `qt.gtimg.cn/q=sh510050` | OK | Normal response |
| **Tencent convertible bond** | `qt.gtimg.cn/q=sz128045` | OK | Normal |
| **Tonghuashun fund NAV** | `fund.10jqka.com.cn/data/Net/info/ETF_rate_desc_{date}_0_1_9999_0_0_0_jsonp_g.html` | PARTIAL | 2026-07-20 date-scoped bulk snapshot returned HTTP 200 and data; the per-fund JS endpoint is still empty and this is not a complete history endpoint |
| **Xueqiu Danjuan fund detail** | `danjuanfunds.com/djapi/fund/detail/005827` | USER VERIFIED | Includes `data.fund_position.stock_list` top holdings; local 2026-06-28 DNS failed |
| **Xueqiu Danjuan fund hold** | `danjuanfunds.com/djapi/fund/hold/005827` | LOGIN REQUIRED | Returns `result_code=300001`; not used in production path |
| **Frankfurter exchange rate** | `api.frankfurter.app/latest?from=CNY&to=EUR` | OK | Daily frequency |
| **ECB reference FX** | `data-api.ecb.europa.eu/service/data/EXR/D.USD.EUR.SP00.A` | OK | Daily EUR reference rates; supports EUR pairs |
| **CNINFO stock announcements** | `www.cninfo.com.cn/new/hisAnnouncement/query` | OK | Requires `stock={code},{orgId}`; `stock=000001,gssz0000001` returns exact Ping An Bank announcements |

### 4. Proxy Verification (SOCKS5 `localhost:13659`)

| Target | Endpoint | Status | Notes |
|--------|----------|--------|-------|
| **Yahoo US stocks** | `query1.finance.yahoo.com/v8/finance/chart/AAPL` | OK | Via proxy |
| **Yahoo crypto** | `query1.finance.yahoo.com/v8/finance/chart/BTC-USD` | OK | Via proxy |
| **Yahoo forex** | `query1.finance.yahoo.com/v8/finance/chart/CNY=X` | EMPTY | Returns empty (may not support FX) |
| **CoinGecko BTC price** | `api.coingecko.com/api/v3/simple/price?ids=bitcoin&vs_currencies=usd` | OK | Via proxy, no key |
| **CoinGecko BTC kline** | `api.coingecko.com/api/v3/coins/bitcoin/ohlc?days=1&vs_currency=usd` | OK | Via proxy |
| **open.er-api.com rate** | `open.er-api.com/v6/latest/USD` | OK | 170+ currencies, `CNY=6.81767` |
| **Frankfurter rate (proxy)** | `api.frankfurter.app/latest?from=USD&to=CNY` | OK | Daily rate; 2026-06-28 returned USD/CNY direct |
| **Binance BTC price** | `api.binance.com/api/v3/ticker/price?symbol=BTCUSDT` | 451 | Geo-blocked |
| **Finnhub quote** | `finnhub.io/api/v1/quote?symbol=AAPL` | OK | Requires token |

### 5. AkShare Sina Analysis
From `/tmp/akshare_ref/` analyzing all Sina-related implementations in AkShare:
- **A-share real-time quotes**: `vip.stock.finance.sina.com.cn/mkt` — mass scraping will get IP banned
- **A-share history kline**: `quotes.sina.cn/.../CN_MarketDataService` — JS encrypted, `py_mini_racer` decryption
- **A-share adjustment factors**: `quotes.sina.cn/.../getFC3Tick` — JSONP
- **Sectors**: `vip.stock.finance.sina.com.cn/quotes_service/api/json_v2.php/Market_Center` — sector classification and constituents
- **Funds**: `quotes.sina.cn/.../NetValueReturn_Service` — DEAD (confirmed)
- **Weibo concepts**: `vip.stock.finance.sina.com.cn/quotes_service/api/json_v2.php/Market_Center` — concept sectors
- **Futures**: `stock2.finance.sina.com.cn/futures/api/jsonp.php/.../InnerFuturesNewService` — kline available
- **HK kline**: `quotes.money.xxx` — JS encrypted

### 6. Sina Anti-Crawling Rules (from AkShare docs + real-world experience)
- **Rate limit**: ~5 req/s/IP (A-share real-time quotes)
- **Blocking**: IP ban (temporary), JS rendering/encryption
- **History kline encryption**: A-share history kline uses JS obfuscation solvable by `py_mini_racer` (not hardcore), but sectors/futures kline/real-time quotes are unencrypted
- **`<script>location.href` redirect**: Some futures kline responses have a redirect script prefix (but `extractJson` extracting `[...]` is unaffected)
- **Recommendation**: 200ms+ interval for real-time quotes, 1s+ for historical data, avoid batch scraping that triggers blocks

### 7. Gap Analysis

| Data Type | EastMoney (primary) | Sina (existing) | Tencent (existing) | Fallback candidate | Status |
|-----------|-------------------|-----------------|-------------------|--------------------|--------|
| STOCK_CN quotes | [OK] | [OK] | [OK] | — | [OK] Covered |
| STOCK_HK quotes | [OK] | [OK] | [OK] | — | [OK] Covered |
| STOCK_US quotes | [OK] | [OK] | — | Yahoo/FinnHub | [OK] Covered |
| INDEX quotes | [OK] | [OK] | [OK] (needs config) | — | [OK] Covered |
| ETF quotes | [OK] | [OK] | [OK] | Yahoo/Stooq for US ETF | [OK] Tencent/Sina preferred; US ETF fallback connected |
| BOND quotes | [OK] | [OK] | [OK] | — | [OK] CN exchange bonds covered by Tencent/Sina/EM |
| FUND quotes | [OK] fundgz + exchange quote + F10 daily NAV | [NO] open-ended NAV snapshot data unavailable in the current probe | [NO] ff_ probe empty | Tonghuashun | [OK] fundgz empty now fails over to listed fund exchange quote, then F10 daily NAV; THS bulk snapshot is not wired |
| FUTURES quotes | [OK] | [OK] | [NO] | — | [OK] Covered |
| CRYPTO quotes | [NO] | [NO] | [NO] | Yahoo/CoinGecko | [OK] Yahoo + CoinGecko connected |
| CURRENCY quotes | [OK] | [NO] | [NO] | open.er-api.com/Frankfurter/ECB | [OK] snapshot/daily fallback connected |
| FUTURES K-lines | [OK] | [NO] | [NO] | Sina futures Kline | [OK] Sina futures kline client/parser connected |
| FUND K-lines | [OK] published NAV history | [NO] full open-ended NAV history | [NO] | Tonghuashun date-scoped bulk NAV snapshot | [!] EastMoney is connected; THS can build prospective history after persistence; Sina ETF history is market price |
| FUND holdings | [OK] full stock holdings | [NO] | [NO] | Xueqiu Danjuan detail / CNINFO PDF | [OK] EastMoney full holdings primary; Danjuan detail top holdings fallback connected; CNINFO PDF parsing not implemented |
| BOARD daily close | [OK] (deploy only) | [NO] | [NO] | Self-calc from constituents | [!] Need self-calc approach |
| BOARD membership | [OK] | [OK] (board_id) | [NO] | — | [OK] New Sina client added |
| FUND catalog | [OK] | [NO] | [NO] | — | [OK] EastMoney catalog is complete and locally cached; no independent catalog |

### 8. Key Decisions

1. **FUND NAV → structured fallback chain**: `fundgz.1234567.com.cn` remains first for stock-holding funds. Empty `fundgz` now fails over to listed-fund exchange quote (`push2` with SH/SZ secid), then EastMoney F10 daily NAV (`fund.eastmoney.com/f10/F10DataApi.aspx?type=lsjz&code={code}&page=1&per=1`). Tonghuashun's per-fund JS remains a strict low-priority fallback because it is empty, while its date-scoped category endpoint is a separate bulk snapshot candidate.

2. **FUND holdings → ordered sources**: EastMoney full stock disclosure remains primary and stores latest quarterly top holdings plus latest interim/annual full holdings. Danjuan `fund/detail/{code}` is connected as an ordered top-holding source using `data.fund_position.stock_list`. Danjuan `fund/hold/{code}` requires login and is not used. CNINFO can provide official fund report PDFs, but full-position PDF parsing is a separate extraction task and should not be wired until verified.

3. **Sina fund endpoints must remain separated by semantics**: `NetValueReturn_Service` returned no snapshot rows in the current probe; `fund_etf_hist_sina` is a valid ETF/LOF market OHLCV history endpoint, not an open-ended fund unit-NAV history source.

4. **FUTURES K-line → New Sina FuturesKlineClient**: `stock2.finance.sina.com.cn` daily+minute klines both available, unencrypted JSONP. Symbol format differs from quotes (quotes use `nf_RB2606`, kline uses `RB2606`).

5. **BOND → Sina + Tencent dual coverage**: Implemented with shared `CnExchangeSymbol` prefix rules. Verified 2026-06-28: Tencent/Sina return `sh113678`, `sh110059`, `sh019547`; Tencent and EastMoney return `sz123124`; wrong-market probes return empty.

6. **CRYPTO → CoinGecko as international fallback**: Free, no key, price+kline both working. Note rate limit (10-30 calls/min unauthenticated), docs suggest caching.

7. **CURRENCY → Triple strategy**:
   - **open.er-api.com**: Free no key, verified `USD→CNY=6.81767`, supports 170+ currencies, real-time capability unverified
   - **Frankfurter**: Daily frequency (weekdays only), verified direct `USD→CNY` query works
   - **ECB Data Portal**: Daily EUR reference rates, connected for EUR pairs only
   - **Yahoo `CNY=X`**: Via proxy returns empty (suspected not supporting FX)

8. **Board membership → New Sina classification API**: `Market_Center.getHQNodes` (sector list) + `getHQNodeData` (constituent real-time quotes) verified working.

9. **No Sina open-ended fund NAV-history fallback**: the current `NetValueReturn_Service` probe returned no rows. Sina ETF/LOF market history remains available through a separate market-price path.

10. **Tencent/Sina preferred routing**: `TencentPriceCollector` is @Order 5, `SinaPriceCollector` @Order 6, Yahoo/FinnHub overseas fallbacks @Order 7/8, and `EastMoneyPriceCollector` @Order 20. ETF supports CN/HK/US in Tencent/Sina; BOND/FUTURES are CN-only. Tencent daily candles support both `FORWARD_ADJUSTED` and `RAW`; non-fund total-return provisioning requests RAW.

### 9. Blockers / Risks

- **FUND full holdings**: Only EastMoney (`fundf10.eastmoney.com`) has complete holdings. Xueqiu Danjuan only returns top 10, Tonghuashun has none. Cannot fully fallback.
- **CURRENCY real-time rate**: Yahoo FX API (`CNY=X`) returns empty via proxy (suspected not supporting), Binance geo-blocked (451), open.er-api.com free snapshot and Frankfurter daily are connected but are not intraday kline replacements.
- **Board daily close**: Sina sector classification has constituents + real-time prices, but standalone sector daily change API not found. Needs self-calculation (iterate through weighted constituents).
- **Minute candles**: `Candle` stores `barAt`, and `MIN_1` is currently used only by timestamped trade-price resolution. Chart, recommendation, and daily PnL flows use `DAILY`; short minute periods are returned from upstream and short-lived cache but are not persisted.
- **Sina futures contracts**: `nf_RB2606` currently valid, `nf_RB2510` expired. Futures quotes depend on contract activity cycle.
- **Futures kline symbol format**: Differs from quote — quotes use `nf_RB2606`, kline uses `RB2606` (numeric only) or `RB0` (continuous contract).
- **Tonghuashun fund NAV**: The per-fund JS interface remains empty; the date-scoped category bulk snapshot is reachable but is not yet persisted or wired into the collector chain.
- **Xueqiu Danjuan holdings**: `fund/detail/{code}` is connected for top stock holdings, but local DNS failed on 2026-06-28 and `fund/hold/{code}` requires login, so reliability depends on deployment DNS reachability.
- **CNINFO disclosures**: exact A-share query needs `stock={code},{orgId}`. Current formatter covers common SZSE/SSE A-share orgId patterns; broad all-market query without stock returns `系统异常`, so collector is intentionally stock-scoped.
- **CoinGecko rate limit**: Unauthenticated 10-30 calls/min, docs suggest caching, may return 429 if exceeded.
- **JS encryption in AkShare source**: A-share history kline requires decryption via `py_mini_racer`, involves obfuscated variable names like `._data_` — but our project already handles this via `SinaKlineClient` for `quotes.sina.cn/CN_MarketDataService...`, no extra work needed.
- **EastMoney fund ranking access**: the current direct probe returns `ErrCode=-999` (access denied). The parser reports `ACCESS_DENIED`; a cached catalog fallback now keeps a degraded ETF/FUND candidate universe, but it does not preserve return-ranking semantics.

### 10. Files to Modify/Create

| Action | File | Description |
|--------|------|-------------|
| Edit | `TencentPriceCollector.kt` | Prefer Tencent for STOCK/INDEX/ETF/BOND quote/daily paths and restrict unsupported regions |
| Edit | `SinaPriceCollector.kt` | Prefer Sina after Tencent for STOCK/INDEX/ETF/BOND/FUTURES quote/daily paths and restrict unsupported regions |
| Edit | `SinaSymbolFormat.kt` | New `formatForFuturesKline()` method |
| New | `SinaFuturesKlineClient.kt` | Interface with `stock2.finance.sina.com.cn/futures/api/jsonp.php/.../InnerFuturesNewService` |
| New | `SinaFuturesKlineParser.kt` | Parse futures kline JSONP (format differs from existing `SinaKlineParser`) |
| New | `collector/fund/ths/ThsFundCollector.kt` | Interface with `fund.10jqka.com.cn` fund NAV JSONP |
| New | `collector/fund/FundExchangeQuoteCollector.kt` | Listed fund exchange quote source |
| New | `collector/fund/EastMoneyFundDailyNavCollector.kt` | F10 latest daily NAV source |
| New | `collector/fund/danjuan/DanjuanFundHoldingSource.kt` | Danjuan `fund/detail` top stock holdings source |
| New | `fund/collect/FundHoldingSource.kt` | Ordered fund holding source abstraction |
| Edit | `fund/collect/FundHoldingCollector.kt` / `FundHoldingCollectorImpl.kt` | Interface + impl orchestration for ordered sources |
| New | `collector/forex/erapi/ErApiForexCollector.kt` | Interface with `open.er-api.com` exchange rate API |
| New | `collector/forex/frankfurter/FrankfurterForexCollector.kt` | Interface with Frankfurter daily exchange rates |
| New | `collector/coingecko/CoinGeckoPriceCollector.kt` | Interface with CoinGecko crypto price+kline |
| New | `news/collector/cninfo/CninfoAnnouncementCollector.kt` | CNINFO stock-scoped A-share announcements |
| New | `macro/collector/worldbank/WorldBankMacroCollector.kt` | World Bank recent-window macro fallback |
| New | `SinaBoardClient.kt` | Interface with Sina sector classification + constituents |
| Edit | `TencentSymbolFormat.kt` / `SinaSymbolFormat.kt` | Add ETF region routing and shared CN bond prefix rules |
| Verify | `Yahoo(CNY=X)` | Test FX feasibility via proxy (currently returns empty) |

## EastMoney Full Coverage Replacement Analysis

EastMoney is the most broadly covering data source in this project, but deployment environments may be restricted (push2 interface blocked in headless environments). The following analyzes whether EastMoney can be fully replaced by combining other sources.

### Replacement Combinations by Data Type

| Data Type | EastMoney Replacement Combination | Coverage |
|-----------|-----------------------------------|----------|
| STOCK_CN quotes | Sina + Tencent | 100% |
| STOCK_HK quotes | Sina + Tencent | 100% |
| STOCK_US quotes | Sina + Yahoo | 100% |
| INDEX quotes | Sina + Tencent | 100% |
| ETF quotes | Tencent + Sina + Yahoo/Stooq for US fallback | 100% |
| BOND quotes | Tencent + Sina + EastMoney | 100% for CN exchange bonds |
| FUTURES quotes | Sina | 100% |
| CRYPTO quotes | CoinGecko + Yahoo | 100% |
| CURRENCY quotes | open.er-api.com (snapshot) + Frankfurter/ECB (daily fix) | 80% (no real-time) |
| STOCK_CN candles | Sina (JS decryption) + Tencent (daily `FORWARD_ADJUSTED`/`RAW`) | 100% |
| STOCK_HK candles | Tencent (daily `FORWARD_ADJUSTED`/`RAW`) + Sina (verification needed) | 70% (minute kline may be missing) |
| STOCK_US candles | Yahoo + Stooq (daily only) | 100% |
| INDEX candles | Sina + Tencent (daily only) | 100% |
| ETF candles | Tencent + Sina + Yahoo/Stooq for US fallback (daily only) | 100% |
| BOND candles | Tencent + Sina + EastMoney (daily only) | 100% for CN exchange bonds |
| FUTURES candles | Sina futures daily connected; minute upstream is query-only and used by timestamped trade-price resolution | Daily 100%; minute coverage remains source-specific |
| CRYPTO candles | CoinGecko (OHLC) + Yahoo | 100% |
| CURRENCY candles | Frankfurter (daily only) | 30% |
| FUND NAV | EastMoney fundgz + exchange quote + EastMoney F10 daily NAV + Tonghuashun category snapshot candidate | 100% for published NAV; independent daily snapshot persistence is still missing |
| FUND net value K-lines | EastMoney NAV history | THS date-scoped snapshots can build prospective history; Sina ETF history is market price | Current path is connected, but independent full backfill is missing |
| FUND holdings (top 10) | Xueqiu Danjuan `fund/detail` | Integrated as ordered fallback; deployment DNS must resolve host |
| FUND holdings (full) | **No replacement** (only EastMoney `fundf10`) | 0% |
| FUND catalog | **No independent replacement** (EastMoney `fundcode_search.js` plus local file cache) | Catalog fallback exists, but it still depends on the same complete catalog source |
| INDEX constituents | CSI index (csindex XLS) + Sina (constituent JSON) | 100% (dual coverage) |
| BOARD daily close | Self-calculate from Sina sector constituents | 90% (precision depends on constituent coverage) |
| BOARD membership | Sina sector classification (getHQNodes + getHQNodeData) | 100% |

### Irreplaceable EastMoney Scenarios

1. **FUND full holdings** (`fundf10.eastmoney.com/FundArchivesDatas.aspx?type=jjcc`) -- Only EastMoney provides production-ready complete stock holdings HTML table. Danjuan `fund/detail` is top holdings only; Tonghuashun has none. This affects fund valuation calculation: if only top holdings are available, valuation accuracy decreases, but the system can still return published NAV and a lower-coverage self estimate.

2. **FUND full catalog** (`fund.eastmoney.com/js/fundcode_search.js`) -- 3MB JS file with complete fund code/name/category mapping. No other source has this complete data. If missing, fund codes cannot be identified as FUND type (falling back to STOCK_CN).

3. **CURRENCY real-time price and kline** -- EastMoney `push2.eastmoney.com` is the only source providing real-time FX quotes + intraday kline. open.er-api.com is snapshot with no history kline, Frankfurter daily only. For real-time FX, must keep EastMoney or use paid API.

### Minimum Replacement Combination (assuming EastMoney completely unavailable)

Sina + Tencent + Danjuan + Tonghuashun + CoinGecko + open.er-api.com + Frankfurter + ECB + Yahoo + Stooq + World Bank + CNINFO

```
Sina       -- Domestic stocks/futures/sector quotes+klines (primary)
Tencent    -- Domestic stocks/CB/ETF quotes+klines (Sina secondary)
Tonghuashun -- Date-scoped bulk NAV snapshots; prospective-history candidate
Danjuan    -- Fund detail top-holding fallback
CoinGecko  -- Crypto price+OHLC (via proxy)
Yahoo      -- US stocks/crypto quotes+klines (via proxy)
Stooq      -- US daily history kline (Yahoo secondary)
open.er-api -- FX snapshot
Frankfurter -- FX daily
ECB         -- EUR FX reference-rate fallback
World Bank -- CN/US annual macro fallback
CNINFO     -- A-share announcements/disclosures
```

This combination covers ~85% of EastMoney functionality. Gaps: FUND full holdings beyond EastMoney, FUND full catalog, CURRENCY real-time kline, and CNINFO PDF-to-structured fund holding extraction.

### Index Constituent Data Sources

| Source | Interface | Data Content | Verification |
|--------|----------|-------------|-------------|
| **CSI Index (csindex.com.cn)** | `oss-ch.csindex.com.cn/.../cons/{code}cons.xls` | Constituent list (XLS, code+name+exchange) | OK (CSI300 67KB, CSI500 108KB, SSE50 14KB, KCB50 14KB) |
| **CSI Index (csindex.com.cn)** | `oss-ch.csindex.com.cn/.../closeweight/{code}closeweight.xls` | Constituent weights (XLS, weight percentage) | OK (CSI300 72KB) |
| **CSI Index (csindex.com.cn)** | `csindex.com.cn/csindex-home/perf/index-perf` | Index history quotes (JSON) | OK (params: indexCode, startDate, endDate) |
| **CSI Index (csindex.com.cn)** | `oss-ch.csindex.com.cn/.../indicator/{code}indicator.xls` | Index valuation (PE/dividend yield, etc.) | OK |
| **Sina Market_Center** | `Market_Center.getHQNodeData?node=hs300` | CSI300 constituents + real-time quotes (JSON) | OK (returns full real-time quotes) |
| **Sina Market_Center** | `Market_Center.getHQNodeDataSimple?node=zhishu_{code}` | Other index constituents simple list (JSON) | OK (code mapping below) |
| **Sina legacy** | `corp/go.php/vII_NewestComponent/indexid/{code}.phtml` | Constituent HTML table | OK (gb2312 encoding) |
| **Guozheng Index (cnindex.com.cn)** | `cnindex.com.cn/api/index/constituents` | SZSE index constituents | TBD (curl returns empty) |

**CSI Index code mapping:**
- CSI 300 = `000300`
- CSI 500 = `000905`
- CSI 1000 = `000852`
- SSE 50 = `000016`
- SSE 180 = `000010`
- STAR 50 = `000688`
- STAR 100 = `000698`
- CSI Dividend = `000922`
- CSI Consumer = `000932`
- ChiNext = `399006` (may need Guozheng Index)
- STAR-ChiNext 50 = `931643` (H-prefixed code)

**Sina index code mapping (legacy):**
- Need to obtain index code ↔ Sina indexid mapping from Joinquant `joinquant.com/data/dict/indexData` or CSI official site

Note: CSI index XLS files are static files (daily update), not real-time. Sina Market_Center JSON interface includes real-time quotes, suitable for intraday queries.

### Fund Holdings Data Source Analysis

| Source | Coverage | Verification |
|--------|----------|-------------|
| **EastMoney (fundf10)** | Full holdings (all stocks, topline=10000) | Existing implementation |
| **EastMoney (TTFund)** | Bond holdings, sector allocation, major changes | Existing implementation |
| **Xueqiu Danjuan (danjuanfunds.com)** | Top stock holdings from `fund/detail` | User-provided payload verified; integrated as ordered fallback |
| **CNINFO (cninfo.com.cn)** | Fund annual/interim report PDFs | Query works for fund report lists, but structured holding extraction requires PDF parsing |
| **Howbuy (howbuy.com)** | 404 (`/fund/fundhold/005827.htm` doesn't exist) | DEAD |
| **Morningstar China / Jijin Anxin / Shumi Fund** | Not verified (likely EastMoney data too) | TBD |
| **Tonghuashun (10jqka)** | No fund holdings interface | Confirmed |

**Conclusion: Full fund holdings (all positions) are still only production-ready from EastMoney.** Reason:
- Chinese public fund holdings disclosure data ultimately comes from fund company quarterly/annual reports. EastMoney (TTFund) is currently the only domestic platform systematically scraping and publishing this data
- Xueqiu Danjuan only shows top holdings through `fund/detail`; `fund/hold` requires login
- CNINFO carries the official report PDFs, but there is no verified structured endpoint for all holdings; PDF extraction should be implemented separately before use

**Impact on fund valuation:**
- Self-estimate NAV (own valuation) depends on weighted full holdings
- If EastMoney unavailable and Danjuan is reachable, degrade to Danjuan top holdings (accuracy drops, typically covers 40-70% NAV for stock-heavy funds)
- Worst case: degrade to only returning official gsz/dwjz (no self-estimate)

## Data Source Scraping Strategies & Anti-Crawling Policies

### Domestic Data Sources

#### Sina Finance (Sina)

| Dimension | Details |
|-----------|---------|
| Hosts | `hq.sinajs.cn`, `quotes.sina.cn`, `vip.stock.finance.sina.com.cn`, `stock2.finance.sina.com.cn` |
| robots.txt | Unreadable (403/404), no explicit prohibition |
| Rate limit (real-time quotes) | ~5 req/s/IP; `hq.sinajs.cn/list=` supports batch query with comma-separated symbols, reducing request count |
| Rate limit (history kline) | Recommend 1 req/s/IP or more |
| Blocking methods | IP temporary ban (usually hours to 24h); no CAPTCHA |
| Encryption | Real-time quotes: none, plain JSONP; Futures kline: none; A-share history kline: JS obfuscation (solved by `py_mini_racer`); HK history kline: JS encryption |
| Special behavior | Kline data sometimes prefixed with `<script>location.href='//sina.com';</script>`, need to extract `[...]` |
| User-Agent | Checked, must simulate browser |
| Recommended strategy | 200ms+ interval; use batch query (comma-separated symbols) to reduce requests; cache real-time quotes (10-30s) |

#### Tencent Finance (Tencent)

| Dimension | Details |
|-----------|---------|
| Hosts | `qt.gtimg.cn`, `proxy.finance.qq.com` |
| robots.txt | None |
| Rate limit | No explicit limit found, but use reasonable frequency |
| Blocking | No IP blocking observed |
| Encryption | None, plain text/JSON |
| Feature | `qt.gtimg.cn/q=` supports batch query of hundreds of codes in one request (comma-separated), very efficient |
| Data format | Multi-field `~` separated text format |
| Recommended strategy | Use batch query capability; 100ms+ interval |

#### Tonghuashun (10jqka)

| Dimension | Details |
|-----------|---------|
| Hosts | `fund.10jqka.com.cn`, `www.10jqka.com.cn` |
| robots.txt | `Allow: /` (only blocks `/admin/`, `/images/`, `/includes/`, `/themes/`, `/blocks/`, `/modules/`, `/language/`) |
| Rate limit | No explicit limit found |
| Blocking | None observed |
| Encryption | Some interfaces use JSONP |
| Recommended strategy | Normal frequency, 500ms+ interval |

#### Xueqiu Danjuan (Danjuan Funds)

| Dimension | Details |
|-----------|---------|
| Hosts | `danjuanfunds.com` |
| robots.txt | `Allow: /` |
| Rate limit | No explicit limit found |
| Blocking | Local DNS failed in 2026-06-28 sandbox and escalated network probes; user-provided API result confirms endpoint shape |
| Encryption | Standard JSON API |
| Usable API | `GET /djapi/fund/detail/{code}`; use `data.fund_position.stock_list` |
| Login-gated API | `GET /djapi/fund/hold/{code}` returns `result_code=300001`; do not use |
| Recommended strategy | Conservative ordered source after EastMoney full holdings; skip silently if host is unreachable |

#### CNINFO (Cninfo)

| Dimension | Details |
|-----------|---------|
| Hosts | `www.cninfo.com.cn`, `static.cninfo.com.cn` |
| robots.txt | 404/no Disallow observed for both hosts |
| Query API | `POST /new/hisAnnouncement/query` with form-urlencoded body |
| Required headers | Browser User-Agent, `Referer`, `X-Requested-With: XMLHttpRequest` |
| Stock query | Exact A-share announcements require `stock={code},{orgId}`; `stock=000001,gssz0000001` verified |
| Broad query | Unscoped all-market query returned `系统异常`, so collector must stay stock-scoped |
| PDF URL | `adjunctUrl` maps to `https://static.cninfo.com.cn/{adjunctUrl}` |
| Recommended strategy | 1.5s+ interval, stock-scoped only, keep content as title unless a PDF extractor is explicitly added |

### International Data Sources

#### Yahoo Finance

| Dimension | Details |
|-----------|---------|
| Hosts | `query1.finance.yahoo.com`, `query2.finance.yahoo.com` |
| robots.txt | 403 (denied) |
| Official stance | Unofficial access discouraged; paid Yahoo Finance Premium API available |
| Unofficial rate limit | ~2,000 req/hour estimated, but changes frequently |
| Blocking methods | `429 Too Many Requests`, IP ban, CAPTCHA, Cookie/Crumb verification |
| Encryption | Crumb signing (must first request `/v1/test/getcrumb` to obtain) |
| History | May 2025 introduced `curl_cffi` + Chrome impersonate required to bypass (`yfinance` library updated accordingly) |
| Hong Kong IP direct | HK not restricted by GFW, can connect directly. Still subject to Yahoo's own rate limiting |
| Recommended strategy | China deployment must use SOCKS5 proxy; HK/overseas can direct connect. 500ms-1s interval; caching (5min+); use `curl_cffi` / browser fingerprint |
| Notes | Asia session may be blocked, API may break anytime, unofficial interface has no SLA |

#### CoinGecko

| Dimension | Details |
|-----------|---------|
| Host | `api.coingecko.com` |
| API Key | Free tier no key needed, but lower quota |
| Rate limit (no key) | 10-30 calls/min (IP-based) |
| Rate limit (free key) | 50 calls/min |
| Paid tier | 500+ calls/min (Pro) |
| Encryption | Standard REST JSON |
| Recommended strategy | Cache (prices 1min, OHLC 5min); 2s+ interval |

#### open.er-api.com

| Dimension | Details |
|-----------|---------|
| Host | `open.er-api.com` |
| API Key | Not required |
| Rate limit | No declared limit, but use reasonably |
| Coverage | 170+ currencies |
| Data characteristics | Snapshot real-time rate, no history kline |
| China direct connect | Verified 200 OK (direct connect works) |
| Recommended strategy | Cache 1-5min |

#### Frankfurter

| Dimension | Details |
|-----------|---------|
| Host | `api.frankfurter.app` |
| API Key | Not required |
| Rate limit | No declared limit |
| Data characteristics | Daily frequency (weekdays), history kline available; base currency is EUR |
| Limitation | Daily frequency; no intraday kline |
| China direct connect | Verified 200 OK (direct connect works) |
| Recommended strategy | Fetch once daily |

#### Finnhub (Free)

| Dimension | Details |
|-----------|---------|
| Host | `finnhub.io/api/v1` |
| API Key | Required (free registration) |
| Rate limit | 60 req/min |
| Available interfaces | `/quote` (free), `/company-news` (free), `/news` (free) |
| Unavailable | `/stock/candle`, `/crypto/candle` (free tier premium, 403) |
| Recommended strategy | Use 60/min quota, cache quote data |

#### Stooq

| Dimension | Details |
|-----------|---------|
| Host | `stooq.com/q/d/l/` |
| API Key | Not required |
| Rate limit | No declared limit |
| Data format | CSV (`Date,Open,High,Low,Close,Volume`) |
| Limitation | Daily kline only, no real-time; unknown symbol returns headerless CSV |
| Recommended strategy | Only as last-resort historical data source |

#### CSI Index (csindex.com.cn)

| Dimension | Details |
|-----------|---------|
| Hosts | `www.csindex.com.cn`, `oss-ch.csindex.com.cn` |
| robots.txt | 200 OK (empty content, no restrictions) |
| Data format | XLS (Excel) static files, daily update |
| Available data | Constituent list (cons), weights (closeweight), valuation (indicator), history quotes (perf JSON API) |
| Rate limit | No declared limit, XLS files directly downloadable |
| Recommended strategy | Fetch once daily (files update after market close); cache locally |
| Notes | Only covers CSI index series, not SZSE indices (399xxx); XLS files need Apache POI / similar library to parse |

#### Sina Index Constituents (Sina Index)

| Dimension | Details |
|-----------|---------|
| Host | `vip.stock.finance.sina.com.cn` |
| Interfaces | `Market_Center.getHQNodeData` (JSON, includes real-time quotes), `corp/go.php/vII_NewestComponent` (HTML table) |
| Rate limit | Same as Sina overall policy: 200ms+ interval |
| Encoding | HTML interface uses gb2312 |
| Feature | `getHQNodeData?node=hs300` returns full CSI300 constituents + real-time quotes (price/change/volume/market cap etc.) |
| Recommended strategy | Batch fetch constituent list after market close; use sparingly during trading hours (frequent requests trigger real-time quote rate limiting) |

## Existing Collector Coverage Details

### TencentPriceCollector

| Dimension | Details |
|-----------|---------|
| File | `TencentPriceCollector.kt` |
| @Order | 5 |
| Supported types | STOCK CN/HK/US, INDEX, ETF CN/HK/US, BOND CN |
| supportsQuote | Region-aware `supports(type, region)`; BOND is CN-only |
| supportsCandles | Same, but fetchCandles supports **DAILY** with `FORWARD_ADJUSTED` and `RAW`; other periods throw exception |
| Quote API | `qt.gtimg.cn/q=` (GBK encoding, `~` separated fields) |
| Kline API | `proxy.finance.qq.com/ifzqgtimg/appstock/app/newfqkline/get` (JSON); `qfqday` for forward-adjusted and `day` for raw |
| TencentSymbolFormat.format() | STOCK(CN/US/HK), ETF(CN/US/HK), INDEX(CN/international 10), BOND(CN). CN bond rules are shared through `CnExchangeSymbol`. |
| International indices | NDX->usNDX, SPX->usINX, DJIA->usDJI, IXIC->usIXIC, HSI->hkHSI, HSCEI->hkHSCEI, N225->jpN225, FTSE->ukFTSE, DAX->deDAX, CAC->frCAC |
| Coverage gaps | Open-ended FUND NAV is intentionally left to fund-specific collectors; Tencent `ff_` fund NAV probe returned `v_pv_none_match` on 2026-06-28. |

### YahooPriceCollector

| Dimension | Details |
|-----------|---------|
| File | `YahooPriceCollector.kt` |
| @Order | 7 |
| Available types | `CRYPTO` (all regions) + `STOCK_US` + `ETF_US` |
| supportsQuote | `type==CRYPTO || (type==STOCK && region==US) || (type==ETF && region==US)`, plus `isEnabled() && healthMonitor.isHealthy()` |
| supportsCandles | Same (same chart API returns quote+kline) |
| Quote+Kline API | `query1.finance.yahoo.com/v8/finance/chart/{symbol}?interval=&range=` |
| Supported kline periods | 1m/5m/15m/30m/60m/1d/1wk/1mo (all) |
| Symbol mapping | STOCK_US->uppercase code, CRYPTO->append `-USD` (e.g. BTC->BTC-USD), INDEX->prepend `^` (but INDEX type rejected by supports) |
| Not covered | STOCK_CN/HK in this collector (handled by lower-priority `YahooFallbackPriceCollector`), INDEX (has mapping but rejected), FUND, BOND, FUTURES, CURRENCY |
| Proxy behavior | No built-in proxy, uses shared `http.egress.proxies` config |
| HK IP direct | HK not blocked by GFW, Yahoo can connect directly in HK (no proxy needed). But Yahoo's unofficial interface is inherently unstable (429 rate limit, cookie/crumb mechanism changes), even direct connect offers no SLA. |
| **A/HK stock feasibility** | Yahoo actually covers A-share and HK stocks, but not enabled in current collector. Yahoo symbol format: Shanghai+`.SS`, Shenzhen+`.SZ`, HK+`.HK`. See mapping table below. |

#### Yahoo A/HK Stock Symbol Mapping (TBD)

To enable Yahoo A/HK support, `YahooSymbolFormat` needs the following mapping logic:

```kotlin
fun format(code: String, type: InstrumentType, region: Region): String? {
    return when (type) {
        InstrumentType.STOCK -> when (region) {
            Region.US -> code.uppercase()        // existing
            Region.CN -> formatCnYahoo(code)     // new
            Region.HK -> "${code}.HK"            // new
            else -> null
        }
        InstrumentType.CRYPTO -> formatCrypto(code)  // existing
        InstrumentType.INDEX -> formatIndex(code)    // existing (but supports rejects)
        else -> null
    }
}

private fun formatCnYahoo(code: String): String {
    val c = code.trim()
    return when {
        c.startsWith("6") || c.startsWith("9") || c.startsWith("5") -> "${c}.SS"  // SSE mainboard + STAR + funds
        c.startsWith("0") || c.startsWith("1") || c.startsWith("3") -> "${c}.SZ"   // SZSE mainboard + funds + ChiNext
        c.startsWith("4") -> "${c}.BJ"                                              // BSE
        else -> "${c}.SS"  // default Shanghai
    }
}
```

**Suffix rules (Yahoo long-term stable, consistent with Bloomberg/Google Finance):**

| A-share Exchange | Code prefix | Yahoo Suffix | Example |
|-----------------|-------------|--------------|---------|
| SSE Mainboard | 6xxxxx | `.SS` | `600519.SS` |
| SSE STAR | 688xxx, 689xxx | `.SS` | `688001.SS` |
| SSE B-share | 900xxx | `.SS` | `900948.SS` |
| SSE Funds/REITs | 5xxxxx | `.SS` | `510050.SS` |
| SZSE Mainboard / funds | 000xxx, 001xxx, 002xxx, 15xxxx/16xxxx/159xxx | `.SZ` | `000001.SZ`, `159915.SZ` |
| SZSE ChiNext | 300xxx, 301xxx | `.SZ` | `300750.SZ` |
| SZSE B-share | 200xxx | `.SZ` | `200625.SZ` |
| BSE | 4xxxxx, 8xxxxx | `.BJ` | `835185.BJ` |
| HK | No prefix limit | `.HK` | `00700.HK` |

**Notes:**
- Yahoo unofficial interface, not all A-share codes guaranteed to have data (some obscure stocks may be missing)
- Suffix rules consistent with Bloomberg/Google Finance, unchanged for 20+ years
- BSE `.BJ` suffix added by Yahoo after BSE launch in 2021, verified working

**Current implementation:** CN/HK fallback is implemented in `YahooFallbackPriceCollector` (@Order 70), not in
`YahooPriceCollector`, so Yahoo stays behind Tencent/Sina/EastMoney for domestic markets. US ETF support is in
`YahooPriceCollector` and `StooqPriceCollector`.

| Deployment | Yahoo Access Method | Risk |
|-----------|--------------------|------|
| China mainland | Must use SOCKS5 proxy | GFW + Yahoo dual rate limit |
| Hong Kong | Direct connect (disable proxy) | Yahoo only rate limit (~2k req/h estimated) |
| Overseas | Direct connect | Same as HK |

### Google Finance

**Conclusion: Usable but not necessary, not adopted.**

| Dimension | Details |
|-----------|---------|
| Public API | None (closed 2012, never restored) |
| Data source | Refinitiv + Morningstar, both paid data vendors |
| Path 1: Google Sheets | `=GOOGLEFINANCE("NASDAQ:AAPL","price")` function, compliant and stable. But requires maintaining Sheet + Google Sheets API middleware, high latency, limited variety (few A-shares, no futures/crypto) |
| Path 2: Scraping | HTML scraping, single IP ~15-20 req/h triggers CAPTCHA, needs paid proxy pool (Webshare etc.) + BSoup parsing, HTML structure changes frequently |
| Path 3: Third-party API | SerpAPI/Scrapingdog/Apify etc., $50+/month, essentially scraping Google then forwarding, middleman with no added value |
| Comparison to existing sources | A-shares inferior to Sina/Tencent in coverage and speed, US stocks/crypto inferior to Yahoo (Yahoo has JSON API), FX/futures not covered by Google |
| Non-adoption reason | Low ROI. With Yahoo+Sina+Tencent already deployed, Google adds no new data categories |

## HTTP 429 Too Many Requests

### What is 429

`429 Too Many Requests` is a standard HTTP status code (RFC 6585), indicating the client has sent too many requests in a given time window and the server refuses to process.

### Common Trigger Scenarios

| Data Source | 429 Trigger | Recovery |
|-------------|-------------|----------|
| Yahoo Finance | ~2k req/h exceeded / sudden high concurrency | Wait 1-60 minutes, auto-recovery, no manual intervention |
| CoinGecko | No key: >30/min, with key: >50/min | Wait 1 minute for window refresh |
| Sina | Non-standard 429, direct IP ban (403/503) | Hours to 24 hours unban |
| Binance | 451 (legal restriction, geo-blocked) | Cannot resolve, need different IP or proxy |

### Mitigation Methods

| Method | Description |
|--------|-------------|
| **Wait** | Most 429s are temporary rate limiting, recover in 1-5 minutes. Yahoo may take longer (tested: at least tens of minutes after being limited). |
| **Reduce frequency** | Increase request interval, implement `RateLimiter` (e.g. Guava's `RateLimiter.create(permitsPerSecond)`) |
| **Backoff** | Exponential Backoff: 1s on first failure, 2s on second, 4s on third... max 30-60s |
| **Rotate IP/proxy** | If multiple proxy egress endpoints available, auto-switch on failure |
| **Caching** | Reduce duplicate requests. Real-time quotes 10-30s, klines 1-5min, fund NAV 1h+ |
| **Batch requests** | Sina/Tencent both support batch query (comma-separated symbols), one request replaces many |
| **Header spoofing** | Rotate User-Agent, add Referer, simulate browser fingerprint (Apache HttpClient 5 already has built-in Chrome fingerprint) |

### Existing Defenses in This Project

- `SourceHealthMonitor`: 3 consecutive failures marks source unavailable, 5 min cool-down auto-recovery
- `PriceDataCollectorRegistry`: Selects collector by `@Order`, auto-fallback on failure
- `ExternalHttpRequestFactory`: Multi-channel scoring, EWMA latency + concurrency + circuit breaker
- `ExternalHttpChannelSpec` supports proxy fallback (degrades to direct connect on 407/IO exception)

## AkShare Data Source Benchmark Analysis

### Data Sources Used by AkShare

| Source family | Representative coverage in AKShare | Stoxio overlap |
|---------------|------------------------------------|-----------------|
| **EastMoney** | CN/HK/US market data, funds, macro, sectors, bonds, FX, rankings, fundamentals, and many specialized datasets | High overlap for CN market data, funds, macro, boards, facts, and corporate actions; still a dependency for several gaps |
| **Sina Finance** | A-share real-time/history/adjust factors, B-shares, HK, US, sectors, bonds, convertibles, futures, and options | High overlap for quotes, daily/minute candles, FX, boards, and CN futures; B-shares/options remain outside the model |
| **CNINFO** | IPO, dividends, governance, pledge, litigation, fund reports, and issuer disclosures | Announcement and fund-profile history overlap; structured financial facts and fund-report extraction remain partial |
| **Tencent Securities** | A/H quotes and historical candles | High overlap for exchange-traded quote/daily fallback |
| **Jin10 Data** | China/US/Eurozone and other macro/event series | Same source family for the connected Jin10 macro indicators; other regions and event families are missing |
| **Other domestic sources** | Tonghuashun, Xueqiu/Danjuan, Jisilu, Shenwan, SGE, China Money, CSI, and exchange sites | Partial overlap through Danjuan, SWS, ChinaBond, and exchange-specific collectors |
| **International sources** | Yahoo, FRED, World Bank, exchange-rate providers, Stooq, and news/search feeds | High overlap for US market data, FRED/World Bank macro, FX, crypto, and news; source ordering and semantics differ |

AKShare selects a source per function. Matching a source family does not guarantee identical fields, history length,
frequency, revisions, or access behavior.

### AkShare Data Categories & Our Coverage Gap

| Domain | AKShare reference coverage | Current Stoxio coverage | Gap level |
|--------|----------------------------|-------------------------|-----------|
| **A-share quotes, daily candles, adjustment** | Quotes, history, adjustment, and multiple periods | Tencent/Sina/EastMoney daily and adjusted paths are connected | Low; symbol/period verification remains |
| **A-share minute candles** | Several minute interfaces and adjusted variants | Stock/index/ETF/FX `MIN_1` now uses EastMoney `trends2` or Sina; persistence remains limited to `MIN_60`/`DAILY` | Medium: no long-history minute fallback |
| **Stock fundamentals** | Statements, forecasts, dividends, IPO, governance, pledge, and announcements | Valuation, CN/US report snapshots, corporate actions, and selected announcements | High |
| **Funds** | NAV/history, rankings, holdings, fees, managers, ratings, scale, holder structure, and distributions | NAV/history, holdings, rules, profiles, catalog, distributions, and degraded local recall | High: ranking and metadata remain |
| **Futures** | Quotes, positions, inventory, basis, delivery, global markets, and contract data | CN quote/daily/specification support | Deferred by scope |
| **Convertible bonds and bonds** | Quotes, issuance, terms, conversion, and bond reports | Basic CN bond quote/daily and treasury yields | Medium: terms and issuance remain |
| **Options** | Domestic financial and commodity options | No `InstrumentType` or source model | Deferred model gap |
| **Macro** | CN plus many other regions and many economic/event indicators | CN/US indicators with EastMoney, ChinaBond, FRED, World Bank, and Jin10, including loans/RRR/payrolls/claims/sentiment | High: regions and remaining indicator breadth |
| **HK stocks and ETFs** | Broader quote, history, and fundamental interfaces | Quote/daily fallback is connected; HK reports remain missing | Medium |
| **Industry, concept, and indices** | Constituents, names, daily history, and minute history | Membership, SWS composition, and partial board daily levels | Medium |
| **FX** | Spot, swap, pair quotes, and historical series | OHLCV spot plus Sina/EastMoney minute and Frankfurter/ECB daily fallback | Medium: intraday redundancy and non-EUR history |
| **REITs and specialized data** | REIT, margin, capital flow, sentiment, and other specialized interfaces | Not modeled or intentionally deferred | Medium to deferred |
| **Crypto and news** | Crypto and multiple news interfaces | Yahoo/CoinGecko plus multi-source news | Low |

### Coverage Summary

- **Covered and adequate**: core US stocks, daily quotes/candles, crypto, and multi-source news
- **Covered but needs strengthening**: A-share minute periods, HK fundamentals, fund NAV/holdings, FX redundancy,
  board levels, and bond terms
- **Active additions**: fund ranking/metadata, stock fundamentals, macro regions/indicators, official board levels,
  and bond issuance/terms
- **Deferred by scope**: futures breadth, options, social sentiment, capital flow, and dragon-tiger data

The source comparison is not an implementation-equivalence claim. Stoxio currently has a narrower catalog than
AKShare, but adds typed domain models, source health, fallback ordering, and persistence rules. EastMoney remains a
shared dependency for several high-value domains, while FRED and Jin10 give Stoxio different US macro semantics
from many AKShare functions.
