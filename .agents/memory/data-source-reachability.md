---
name: data-source-reachability
description: Upstream market-data sources status and collector architecture
metadata:
  type: project
---

## Active data sources (as of 2026-07-20)

**Market data:**
- Tencent (`qt.gtimg.cn` / `proxy.finance.qq.com`): first exchange-traded quote/daily-candle source
  (`TencentPriceCollector`, @Order 5). Covers STOCK CN/HK/US, INDEX, ETF CN/HK/US, and CN BOND.
  Daily candles support both `FORWARD_ADJUSTED` (`qfqday`) and `RAW` (`day`) series. This makes Tencent
  the first raw daily source used by non-fund total-return provisioning before the EastMoney fallback.
  `TencentSymbolFormat` maps international indices (NDX→usNDX, SPX→usINX, DJIA→usDJI, HSI→hkHSI)
  and routes CN bond prefixes with `CnExchangeSymbol` (`113/110/019` SH, `123/127/128` SZ).
- Sina (`hq.sinajs.cn` / `quotes.sina.cn`): second exchange-traded source (`SinaPriceCollector`, @Order 6).
  Quotes: STOCK CN/HK/US, INDEX, ETF CN/HK/US, CN BOND, CN FUTURES. Daily candles: stock/index/ETF/bond via
  `quotes.sina.cn` plus CN futures daily via `stock2.finance.sina.com.cn`.
- Yahoo (`query1.finance.yahoo.com`): keyless STOCK_US/ETF_US/CRYPTO quote+candle source (@Order 7).
- FinnHub (`finnhub.io/api/v1`): key-gated STOCK_US quote fallback (@Order 8).
- EastMoney (`push2.eastmoney.com`, `EastMoneyPriceCollector`): exchange-traded fallback (@Order 20) for CN/US/HK/INDEX/BOND/ETF/FUTURES
  quotes and candles. Realtime quote parsing includes OHLCV fields; daily/weekly/monthly history uses `kline/get`,
  while `MIN_1` uses `trends2/get` with the upstream five-trading-day window used by AKShare.
  Market `SourceHealth` is channel-bound: proxy/direct fallback updates the effective channel and closes the original
  probe state, so one blocked proxy cannot poison or strand the whole source.
- EastMoney Fund (`fund.eastmoney.com`): fund NAV quotes and candle history (@Order 10).
  Update 2026-08-15: the desktop fund page no longer requests the fundgz estimate endpoint and sources
  from `pingzhongdata/{code}.js` (`Data_netWorthTrend` latest point). Stoxio now uses pingzhongdata as
  the primary fund quote path; fundgz remains only as a fallback in `EastMoneyFundNavReader`.
  Note: the estimate host (`fundgz.1234567.com.cn`) sometimes sends a malformed `Content-Type`; this is
  neutralized centrally — see [[market-http-client]].
- Fund exchange quote (`collector/fund/FundExchangeQuoteCollector`, @Order 30): listed FUND/ETF market price
  through EastMoney push2 when SH/SZ secid resolves.
- EastMoney daily fund NAV (`collector/fund/EastMoneyFundDailyNavCollector`, @Order 40): latest published NAV from
  `fund.eastmoney.com/f10/F10DataApi.aspx?type=lsjz&code={code}&page=1&per=1`. This covers commodity
  futures LOF and money market ETF with at least the latest published NAV when `fundgz` is empty and no exchange
  quote is available.
- AKShare-aligned Sina fund snapshot (`fund_scale_open_sina`, `fund_scale_close_sina`, and
  `fund_scale_structured_sina`): current unit NAV plus fund-scale metadata, not a per-fund full history. The
  current probe returns HTTP 200 with `data=null`, so it is not currently a production fallback in Stoxio.
  AKShare's separate `fund_etf_hist_sina` path returns ETF/LOF market OHLCV history, not published unit NAV.
- AKShare-aligned Tonghuashun daily NAV snapshot (`fund_etf_category_ths`): date-scoped bulk NAV data for ETF,
  LOF, and other fund categories. The endpoint is reachable, but it is not a per-fund history endpoint and is
  not currently wired into Stoxio's candle chain.
- EastMoney/Tiantian fund corporate actions (`fundf10.eastmoney.com/fhsp_{code}.html` plus
  `fund.eastmoney.com/Data/funddataIndex_Interface.aspx?dt=8|9`): CN FUND cash distributions and split
  conversions are normalized into `CorporateAction` by `EastMoneyFundCorporateActionCollector`.
  The detail page is the primary per-fund source; index pages are used as recent-source supplementation.
- Sina Forex (`collector/forex/sina/`, @Order 9): CURRENCY quote and minute-candle fallback before
  EastMoney. Quote uses `hq.sinajs.cn/?list=fx_susdcnh`; minute candles use
  `NewForexService.getMinKline?symbol=fx_susdcnh&scale=1|5|15|30|60&datalen=300`.
  It returns empty for daily/weekly/monthly periods so the chain naturally falls through to EastMoney,
  Frankfurter, or ECB for daily history.
- EastMoney Forex (`push2.eastmoney.com`): CURRENCY quotes and candles (@Order 10), with OHLCV quote parsing and
  `trends2/get` support for recent `MIN_1` data.
- open.er-api.com (`collector/forex/erapi/`, @Order 35): CURRENCY quote snapshot fallback, keyless,
  overseas switch gated. Supports common 3+3 pair codes and normalizes `CNH`/`CNYC` to `CNY`.
- Frankfurter (`collector/forex/frankfurter/`, @Order 45): CURRENCY daily quote/history fallback,
  keyless, overseas switch gated. Daily only, no intraday candles.
- ECB Data Portal (`collector/forex/ecb/`, @Order 50): CURRENCY daily quote/history fallback for EUR pairs
  (`EUR/USD`, `USD/EUR`, etc.), keyless, overseas switch gated. It uses ECB EXR reference rates and does not
  claim non-EUR cross pairs.

**Current runtime verification (2026-07-19):**
- ChinaBond `yield.chinabond.com.cn/cbweb-pbc-web/pbc/historyQuery` returned the expected HTML yield table.
  `ChinaBondTreasuryYieldParser` reads direct child `td` cells to extract the 3M/1Y/3Y/10Y tenors.
- SWS `component_stocks` returned a valid `code=200` / `data.results` envelope. `SwsBoardParser` validates
  that envelope, and `SwsBoardCompositionSource` retries one empty or invalid response per industry before
  rejecting the full snapshot.
- EastMoney `fund.eastmoney.com/data/rankhandler.aspx` returned a JavaScript object with `ErrCode=-999`
  (access denied) from the current egress. `EastMoneyFundRankParser` classifies this as `ACCESS_DENIED`.
  No independent ranked source is connected. `LocalFundCatalogRecallSource` now provides a degraded candidate
  universe from the cached catalog, and the recommendation scorer still ranks candidates from local daily candles.
- The AKShare-compatible Tonghuashun category endpoint returned HTTP 200 and a valid response for
  `2026-07-17`; the existing per-fund `data/js/fund_{code}.js` endpoint returned HTTP 200 with an empty body.
- The AKShare-compatible Sina fund-scale endpoint returned HTTP 200 with `data=null` and `lastupdate=2026-07-17`.
- Sina futures contract pages returned the expected `table-futures-basic-data` HTML table. The connected
  `SinaFuturesContractSpecCollectorImpl` maps domestic futures trading units to `contractMultiplier` and minimum
  price movement to `priceTick` in the existing `CONTRACT_SPEC` profile.

**Facts, profiles, and corporate-action sources (as of 2026-07-19):**
- Instrument valuation facts use `EastMoneyValuationSnapshotCollector` first and
  `BaiduValuationSnapshotCollector` as a lower-priority fallback for STOCK CN/HK/US. These sources provide
  PE(TTM), PB, and market capitalization, but they are not independent filing-grade fundamentals.
- Structured financial-report facts use `EastMoneyFinancialReportSnapshotCollector` for STOCK CN and US.
  HK financial reports are currently unsupported. The source returns recent report snapshots, including
  revenue, net profit, ROE, growth, and gross margin.
- Fund subscription-rule facts use `EastMoneyFundSubscriptionRuleSnapshotCollector` for CN FUND. Fund profile
  collection currently has EastMoney for trade constraints and fee schedules, Howbuy/Sina for trade constraints,
  and CNINFO disclosure history for historical trade constraints. `SinaFuturesContractSpecCollectorImpl`
  supports `InstrumentProfileType.CONTRACT_SPEC` for CN FUTURES and currently supplies multiplier and tick facts.
- Corporate actions use EastMoney for CN/HK STOCK and ETF, Alpha Vantage for US/HK STOCK and ETF when the
  overseas switch and API key are configured, and EastMoney fund pages for CN FUND distributions and splits.
  Alpha Vantage is key-gated and there is no independent domestic stock/ETF corporate-action fallback.

**Macro sources (as of 2026-07-19):**
- CN GDP/CPI/PPI/PMI/retail sales/M2/LPR/new yuan loans/required reserve ratio use EastMoney;
  CN 3M/1Y/3Y/10Y treasury yields use ChinaBond.
- CN industrial production/trade balance/foreign-exchange reserves use the Jin10 `reports/list_v2` feed.
- US GDP/CPI/PPI/M2/Federal Funds/Unemployment/nonfarm payrolls/initial jobless claims/consumer sentiment/
  3M/1Y/3Y/10Y treasury yields use key-gated FRED, with World Bank as a lower-priority annual fallback for
  GDP/CPI/Unemployment.
- US PMI/retail sales/industrial production/trade balance/nonfarm payrolls/initial jobless claims/consumer sentiment
  use the Jin10 `reports/list_v2` feed when FRED is unavailable. The feed is keyless but its freshness remains
  source-dependent, so FRED remains preferred wherever it provides the same concept.
- Macro support is currently limited to `MacroRegion.CN` and `MacroRegion.US`.

**Current data-source gaps (2026-07-19):**

| Priority | Domain | Current source state | Gap |
|----------|--------|----------------------|-----|
| P0 | FUND ranking | EastMoney rankhandler is still the only ranked source and current probe is `ACCESS_DENIED`; cached catalog is a degraded fallback | No independent ranked source; catalog order is not a ranking and cannot replace upstream return rankings |
| P0 | FUND full holdings | EastMoney F10 is the only structured full-holdings source; Danjuan is top holdings only | No independent structured full-holdings source; CNINFO PDFs still need an auditable extraction pipeline |
| P0 | FUND NAV history | EastMoney provides the only connected full per-fund history; Sina exposes a current-NAV/scale snapshot plus separate ETF/LOF market OHLCV history, while Tonghuashun exposes a reachable date-scoped bulk snapshot | No independent full-history/backfill source; daily snapshot persistence could reduce future EastMoney dependence but cannot reconstruct old history by itself |
| P1 | FUND catalog | EastMoney `fundcode_search.js` is the only complete code/name/category catalog; local cache reduces outage impact | No independent complete catalog source |
| P0 | BOARD daily levels | EastMoney board snapshot/close is blocked in the current headless egress; constituent calculation is equal-weight approximation | No independently verified official weighted board series for ranking and historical performance |
| P1 | STOCK fundamentals | Valuation has EastMoney+Baidu; financial reports have EastMoney for CN/US only | HK reports are unsupported and report facts have no independent filing source |
| P1 | Corporate actions | EastMoney covers CN/HK stock/ETF and CN funds; Alpha Vantage covers US/HK stock/ETF only with a key | Domestic stock/ETF actions have no independent fallback; other instrument types have no action source |
| Deferred | Contract specifications | Sina supplies CN futures multiplier and tick through `CONTRACT_SPEC` | Futures-related extension is outside the current scope; bond coupon/maturity and convertible-bond terms remain unavailable |
| Deferred | Global futures | CN futures are verified; the type-level EastMoney collector is not a verified GLOBAL route | Futures-related extension is outside the current scope |
| P1 | Currency history | Sina provides minute bars; EastMoney/Frankfurter/ECB provide daily paths, with ECB limited to EUR pairs | No reliable independent intraday history source and limited non-EUR reference-rate redundancy |
| P1 | Minute candles | Stock/index/ETF/FX `MIN_1` now uses EastMoney `trends2` or Sina minute paths; charts, recommendation, and daily PnL use `DAILY`; persistence keeps only `MIN_60` and `DAILY` | EastMoney/Sina minute history is still short-window or source-specific, with no long historical minute fallback |
| P2 | US macro | FRED covers mapped series; Jin10 supplies PMI, retail sales, industrial production, and trade balance | Jin10 freshness and source redundancy remain weaker than FRED |
| P2 | Social sentiment | No production social collector is enabled; commercial sources remain paused | No durable, policy-compatible social/sentiment source |

The table distinguishes source gaps from modeling gaps: options are not an `InstrumentType` yet, while
convertible-bond terms are representable as profile data but currently have no collector.

**Candidate next sources, not connected (verified 2026-07-19):**
- SEC EDGAR APIs and the XBRL Company Facts feed are a viable official candidate for US financial-report
  facts and issuer actions. The existing SEC ticker/CIK infrastructure can be reused, but field normalization,
  filing-period selection, and rate-limit/user-agent handling are still required.
- HKEXnews official listed-company search exposes annual/interim results, announcements, and other issuer
  disclosures. It is a practical HK report/action discovery source, but documents are primarily HTML/PDF and
  need an auditable parser before they count as structured coverage.
- Contract specifications should prefer the relevant exchange's official contract-information feed. A single
  cross-market free source has not been verified.

**Fund extras (added 2026-06-14):**
- Fund full list (`fund.eastmoney.com/js/fundcode_search.js`, ~3MB `var r=[[code,pinyin,name,category,...]]`):
  `EastMoneyFundCatalog` (Caffeine 12h + local file cache at
  `market.source.fund.catalog-cache-file`, default `data/market/fund/fundcode_search.js`; failed load not cached).
  Authoritative "is a fund" source that fixes search misclassification, + offline fund search. Reachable.
  The catalog is discovery/cache data and should not be bulk-written into `instrument` as a first-fetch side
  effect; keep `instrument` for canonical instruments actually discovered, quoted, watched, or explicitly
  synced by a future catalog-sync job.
- Fund type misclassification ROOT CAUSE + FIX: `EastMoneyInstrumentDiscovery.resolveType` only trusted the
  suggest API `Classify`; OTC funds with blank Classify fell to `else -> STOCK_CN`. Fix: (1) `FundCatalog.isFund(code)`
  checked first, (2) added `MktNum=="150" -> FUND` (150 = OTC open-end funds). Probe showed OTC funds are
  `MktNum=150 Classify=OTCFUND`, on-exchange LOF/ETF `MktNum=0/1 Classify=Fund`.
- Fund constituents (`fundf10.eastmoney.com/FundArchivesDatas.aspx?type=jjcc&code=&topline=&year=&month=`):
  `var apidata={content:"<html quarter tables>"}`, AKShare `fund_portfolio_hold_em` same source.
  `EastMoneyFundHoldingClient`+`EastMoneyFundHoldingParser` (jsoup, first boxitem = latest quarter). Reachable.
  Wired through `FundHoldingSource` / `FundHoldingCollectorImpl`, not hardcoded in the read path.
- Danjuan fund detail (`collector/fund/danjuan/`, @Order 20 for holdings): `GET https://danjuanfunds.com/djapi/fund/detail/{code}`
  can provide `data.fund_position.stock_list` top stock holdings. User-provided 2026-06-28 payload verified;
  local sandbox and non-sandbox DNS failed for the host on the same date, so the source must fail quietly.
  Do NOT use `GET /djapi/fund/hold/{code}` because it returns `result_code=300001` and requires login.
- CNINFO fund report PDFs: query/discovery is possible, but holdings are not available from a reliable structured
  endpoint. PDF-to-position extraction must be a separate auditable offline pipeline before production use.
- Fund holding fallback status: production has ordered sources (`FundHoldingSource`) with EastMoney F10 first
  and Danjuan top holdings second. `FundHoldingCollectorImpl` merges all non-empty sources by
  `(reportDate, instrumentId)` and keeps the earlier source on conflicts, so Danjuan can supplement report
  dates/rows that EastMoney misses without replacing EastMoney's full-holding rows. EastMoney is still the
  only structured production source for full interim/annual holdings; Danjuan is top-holdings only, and
  CNINFO PDFs remain candidate/offline work.
- Self NAV estimate: `FundQueryImpl` = official gsz/dwjz (`EastMoneyFundParser.parseNav`) + constituent-weighted
  estimate (sum weight*changePercent of disclosed holdings applied to dwjz). If `fundgz` is empty, valuation falls
  back to F10 daily NAV before computing any self estimate. Both surfaced in `FundValuation`.
  REST `GET /instruments/{instrumentId}/holdings` + `/valuation`. Holdings cached 12h.
- EastMoney fund quote fallback behavior: an empty `fundgz` response no longer persists a zero quote;
  `EastMoneyFundCollector` throws `ERROR_SOURCE_UNAVAILABLE` on `last=0`, allowing later FUND collectors to try.
- Tonghuashun fund NAV (`collector/fund/ths/`, @Order 50): low-priority FUND quote fallback using the per-fund
  JavaScript endpoint. The current endpoint returns an empty body for the probed fund; the AKShare category
  endpoint is a separate bulk daily snapshot path and is not yet used by this collector.

**Board classification (added 2026-06-14):**
- Per-stock board membership (`emweb.securities.eastmoney.com/PC_HSF10/CoreConception/PageAjax?code=SH600519`):
  `ssbk[]` array of BOARD_NAME + numeric BOARD_CODE. `EastMoneyBoardMembershipClient`+Parser. Reachable.
  CAVEAT: this source does NOT classify industry vs concept (BOARD_TYPE null), and the typed board-list
  endpoints (`push2 clist fs=m:90+t:2|t:3`) and board quote (`push2 stock/get secid=90.BKxxxx`) are BLOCKED
  in headless (same push2 limit). EastMoney-created boards therefore remain `BoardType.GENERAL` unless a
  compatible typed source aliases onto the same board.
- Sina board membership fallback (`SinaBoardMembershipCollector`, @Order 30):
  `Market_Center.getHQNodes` returns a nested node tree where board leaves look like
  `[displayName, "", nodeCode]`; `Market_Center.getHQNodeData?page=1&num=5000&node={nodeCode}` returns
  member rows with `code`/`symbol`. The source builds a 12h in-memory inverted index
  `stockCode -> RawBoardMembership` on first fallback use. It covers Sina concepts (`chgn_`, `gn_`),
  Sina/申万 industry nodes (`new_`, `hangye_`, `sw*`) and regional nodes (`diyu_`).
- SWS official industry classification (`SwsGlobalSectorBoardMembershipCollector`, @Order 15):
  official SWS Research component endpoint
  `https://www.swsresearch.com/institute-sw/api/index_publish/details/component_stocks/`
  with `swindexcode`, `page`, and `page_size`. It queries reviewed Shenwan 2021 first-level
  industry index codes, builds a 24h in-memory inverted index (`stockCode -> industry`), then maps
  only reviewed `sws-2021-level1` aliases into the local hierarchical taxonomy. Internal unified-board
  provider is `stoxio-sector-sws`; source aliases remain `sws-2021-level1`. No fuzzy name matching.
  The official static spreadsheet
  `https://www.swsresearch.com/swindex/pdf/SwClass2021/StockClassifyUse_stock.xls` was confirmed as
  another SWS 2021 source but is not used because the JSON endpoint avoids an Excel parser dependency.
  Unclear one-to-one SWS first-level industries such as light manufacturing and general conglomerates
  are intentionally not mapped until reviewed.
- TDX/通达信 probe result (2026-07-05): no stable official or clearly licensed machine-readable HTTP
  source was confirmed that works without desktop client data files. No collector is connected. If a
  future probe passes, use separate supplemental provider names such as `tdx-industry` and
  `tdx-concept`; TDX must not override SWS classifications silently.
- Board refresh/backfill path (2026-07-05): `PUT /api/v1/admin/collection/instruments/{instrumentId}/boards`
  explicitly refreshes one instrument's board memberships from all configured board sources. This is
  needed because ordinary read-time lazy refresh only fires on a storage miss, so existing EastMoney/Sina
  rows can otherwise prevent newly added sources from being picked up.
- Board taxonomy unification is conservative by design. EastMoney BK boards and Sina nodes are not assumed
  to be the same taxonomy. `BoardIdentityResolverImpl` resolves a board through `board_mapping.provider`
  plus provider-native code first, then conservative exact/normalized display-name matching. A typed source
  is never collapsed into an existing `GENERAL` board; an unknown/GENERAL source can alias to one typed board
  only when that typed candidate is unique. No fuzzy name matching or translation matching is performed.
  Cross-source aliases are recorded in `board_mapping`, not on `board`.
- Board i18n must be a display-label layer, not a collector/identity concern. Sina/EastMoney do not provide
  reliable English board names. Persist source-native display names for ingestion, and add a local reviewed
  label dictionary later if UI/API needs English labels. Missing localized labels should fall back to the
  source-native Chinese name; generated or translated names must not be used for board identity matching.
- Needed next step for true board normalization: add an explicit board-alias/board-taxonomy mapping workflow
  rather than automatic fuzzy matching. Recommended shape: keep source boards immutable, map verified equivalent
  upstream codes/names into one canonical board id, and mark ambiguous pairs for manual review. EastMoney BK,
  Sina concept nodes, Sina/申万 industry levels, and regional nodes should remain separate until an explicit
  alias proves equivalence.
- Board daily close source chain (`BoardDailyCloseSource`):
  1. `EastMoneyBoardDailyCloseSource` (`push2 stock/get?secid=90.BKxxxx&fltt=2&fields=f43,f57,f58,f170`),
     official board quote when reachable. Blocked headless; expected to run in deployed env.
  2. `ConstituentBoardDailyCloseSource`, local fallback that estimates the board close from stored board
     memberships plus stored constituent daily candles. It averages available constituent daily percent moves,
     applies that move to the previous stored board close, and uses 1000 as a base when no prior board close
     exists. This is an equal-weight approximation from the platform's stored constituents, not an official
     index divisor calculation.
  `BoardDailyScheduler` tries sources in Spring `@Order` and runs on a fixed 15:30 cron in code.
- Board holdings/distribution fallback status: production now has EastMoney per-stock F10 plus Sina board-node
  membership fallback. Fund/ETF board distribution is still inferred from disclosed fund holdings and those
  stocks' stored board memberships, so its backup quality follows the fund-holding source chain plus stored
  board memberships. Board constituent weights remain approximate because neither source exposes a shared,
  normalized board-weight model.

**Overseas market data (added 2026-06-14, direct-connect, free tier only):**
- FinnHub (`finnhub.io/api/v1`): `FinnHubPriceCollector` (@Order 8), **STOCK_US quote only**.
  Key-gated via config `market.source.finnhub.api-key`; blank → `supportsQuote` false → registry skips, no error.
  `/quote` is free (fields `c/d/dp/h/l/o/pc/t`, USD). **CAVEAT: `/stock/candle` and `/crypto/candle`
  became premium (403 on free key) — do NOT build candles on FinnHub free.** Free rate limit 60/min.
- Yahoo (`query1.finance.yahoo.com/v8/finance/chart`): `YahooPriceCollector` (@Order 7), keyless.
  **STOCK_US + ETF_US + CRYPTO quote+candle** (one chart request returns meta snapshot + timestamp[]/indicators arrays).
  `YahooSymbolFormat`: CRYPTO `BTC`→`BTC-USD`, INDEX aliases (`SPX`→`^GSPC` etc., but INDEX type NOT claimed
  to keep the hot A-share index path on EastMoney). This is the first real CRYPTO collector (enum existed, no source).
- Stooq (`stooq.com/q/d/l/`): `StooqPriceCollector` (@Order 60), keyless, **STOCK_US + ETF_US daily candles only** (CSV
  `Date,Open,High,Low,Close,Volume`). Last-resort historical fallback; no realtime feed (`supportsQuote` false).
  `StooqSymbolFormat`: US ticker → `aapl.us`. Unknown symbol/quota → 1-line body without `Date,` header → null.
- Yahoo A/HK fallback (`collector/yahoo/YahooFallbackPriceCollector`, @Order 70): keyless Yahoo chart fallback for
  `STOCK_CN`, `STOCK_HK`, `ETF_CN` and `ETF_HK`, overseas switch gated. A-share suffixes:
  `6/9/5 -> .SS`, `0/1/2/3 -> .SZ`, `4/8 -> .BJ`;
  HK pads to four digits and uses `.HK`. Lower priority than domestic sources because Yahoo is unofficial.
- CoinGecko (`CoinGeckoPriceCollector`, @Order 55): keyless CRYPTO quote + daily OHLC fallback, overseas switch gated.
  Use caching/rate limits because unauthenticated quota is low.
- All overseas market collectors gated by master switch `market.source.overseas.enabled` (default true) and
  integrate `SourceHealthMonitor`. `MarketSourceConfigKeys` holds the config specs.

**Fallback architecture:**
- `SourceHealthMonitor`: tracks per-source consecutive failures. Threshold=3, cooldown=5min.
- EastMoney collectors integrate health monitor in `supportsQuote()`/`supportsCandles()`.
- `PriceDataCollectorRegistry` picks the first collector (by @Order) whose `supports*()` returns true.
- No hardcoded fallback logic: health state flows through the standard interface.
- Scheduled quote collection and scheduled daily-candle collection both walk the ordered fallback chain; a missing
  quote/candle from Tencent or Sina no longer blocks later sources.
- Non-fund total-return provisioning requests `RAW` candles. Tencent is the first eligible daily source and uses
  the unadjusted `day` series; the chain continues to EastMoney when Tencent is unavailable.
- Intraday/minute upstreams exist for Tencent/Sina. `TradePriceResolverImpl` uses `MIN_1` only when a trade
  timestamp has a time of day; the frontend chart, recommendation provisioning, and daily PnL paths use
  `DAILY`. `MarketQueryImpl` returns fetched non-persisted bars and keeps them in the short-lived range cache.
  `CandleStoragePolicy` persists only `MIN_60` and `DAILY`, so shorter periods remain query/cache data. Connected
  examples include Sina Forex 1/5/15/30/60 minute bars and Sina Futures 5/15/30/60 minute bars.

**News sources:**
- EastMoney news (search API candidates; final body extraction is handled by the shared news pipeline)
- Sina finance roll feed (`feed.mix.sina.com.cn`) candidates; final body extraction is handled by the shared news pipeline
- People's Daily (`finance/politics/world.people.com.cn`) — GENERAL/POLICY/INTERNATIONAL/DOMESTIC
- Xinhua (`www.news.cn/fortune`, `www.xinhuanet.com/politicspro`) — GENERAL/POLICY
- CNINFO (`news/collector/cninfo/`): A-share stock-scoped issuer announcements, STOCK + ANNOUNCEMENT support.
  Exact query requires `stock={code},{orgId}`; current formatter covers common SZSE/SSE A-share orgId patterns.
  Broad unscoped announcement query returned `系统异常`, so category-wide fetch returns empty. PDF URL is preserved
  via `https://static.cninfo.com.cn/{adjunctUrl}`, but body extraction is not attempted by this collector.

**Overseas news sources (added 2026-06-14, direct-connect, free tier only):**
- FinnHub news: `FinnHubNewsCollector`, key-gated. `/company-news?symbol=&from=&to=` → STOCK (NA companies,
  ≤1yr back; window currently 30d), `/news?category=general` → GENERAL/MARKET/INTERNATIONAL. Returns real
  headline+summary+url, no body scrape needed. Source tagged `finnhub/<publisher>`.
- Google News RSS (`news.google.com/rss/search?q=`): `GoogleNewsCollector` + `GoogleNewsParser`, keyless.
  GENERAL/MARKET/STOCK/INTERNATIONAL/POLICY. **Bloomberg/Reuters reached indirectly here** (Google indexes
  their public reporting) — deliberately NOT integrated directly to avoid their WAFs. RSS gives headline+link
  only; full body fetched from linked page (generic jsoup selectors), snippet kept on fetch failure.
  Title "Headline - Publisher" split via `<source>` element. jsoup XML parser (`Parser.xmlParser()`).
- Yahoo news RSS (`feeds.finance.yahoo.com/rss/2.0/headline?s=`): `YahooNewsCollector`, keyless, STOCK only
  (per-ticker feed). `<description>` is kept as a candidate snippet; final body extraction is handled by the shared news pipeline.
- All overseas news collectors gated by `market.source.overseas.enabled`. `NewsAggregator` auto-merges them
  by URL with the domestic sources; agent news tools `news_list_by_instrument`,
  `news_list_by_category`, and `news_search` get overseas coverage for free.

**Deliberately skipped (paid / not worth it):**
- Bloomberg Terminal/API, Twitter-X API: paid. Bloomberg/Reuters public reporting covered via Google News RSS.
- FinnHub candle endpoints: premium since 2025 (403 on free key).

## Verified free-news-source candidates (curl-probed 2026-06-14)

Platform is COMMERCIAL (has/will have paid tier) → non-commercial-only keys are disqualified.

**INTEGRATED 2026-06-14** (the three below are now live collectors):
- **SEC EDGAR** — `news/collector/sec/` (`SecEdgarClient` + `SecTickerCikResolver` Caffeine-24h + `SecEdgarNewsCollector`).
  8-K filings Atom per ticker→CIK; STOCK + ANNOUNCEMENT. Requires `market.source.sec.user-agent` set (else stands down).
  RateLimiter ~8/s. `company_tickers.json` for ticker→CIK.
- **GDELT** — `news/collector/gdelt/` (`GdeltClient` RateLimiter 1/5s + `GdeltNewsCollector`). GENERAL/INTERNATIONAL/STOCK.
  Keyless. seendate `yyyyMMdd'T'HHmmssZ`. No body (headline = content).
- **RSS** — `news/collector/rss/` (`RssNewsClient` + `RssFeedRegistry` + `RssNewsCollector`). CNBC(top/earnings/economy)
  + MarketWatch(dowjones.io host) + Nasdaq. GENERAL/MARKET. Keyless. jsoup XML parser.
- All gated by `market.source.overseas.enabled`. **News persist path unified**: `NewsCollection` interface
  (market-api) impl by `NewsAggregator` (fetch+store in one call) + `NewsIngestion`/`NewsIngestionImpl`.
  Scheduler AND agent on-demand both go through it → fetched bodies stored once, never re-fetched.

**Reference (verification notes, integrate later if needed):**
- **SEC EDGAR** — authoritative US filings (8-K/10-K/Form4). No key but MUST send descriptive `User-Agent`
  (e.g. `Stoxio contact@x.com`) or blocked; limit 10 req/s. FTS JSON: `https://efts.sec.gov/LATEST/search-index?q=&forms=8-K`.
  Per-CIK Atom: `https://www.sec.gov/cgi-bin/browse-edgar?action=getcompany&CIK=0000320193&type=8-K&output=atom`.
  NOT `sec-api.io` (paid 3rd party). → maps to ANNOUNCEMENT/STOCK.
- **GDELT DOC 2.0** — global news firehose + tone, no key. `https://api.gdeltproject.org/api/v2/doc/doc?query=&mode=ArtList&format=json&timespan=1d`.
  **Throttle ≤1 req / 5s** (429 otherwise). Keyword-query (not ticker-aware). → GENERAL/INTERNATIONAL.
- **FRED** (St. Louis Fed) — macro gold standard (GDP/CPI/FEDFUNDS/DGS10/UNRATE/VIXCLS), free key, ~120 req/min.
  `https://api.stlouisfed.org/fred/series/observations?series_id=DGS10&api_key=KEY&file_type=json`. → macro, not news (complements EastMoneyMacroCollector).
- **World Bank** — integrated as `macro/collector/worldbank/WorldBankMacroCollector` (@Order 90), keyless, overseas
  switch gated. Provides CN/US GDP, CPI, unemployment fallback. Annual data only and filtered through
  `macro/policy/MacroRecentWindow`.
- **ECB Data Portal** — integrated for EUR reference-rate FX fallback under `collector/forex/ecb/`. Not mapped to
  CN/US macro because ECB series are euro-area/ECB semantics.
- **CNBC RSS** — keyless, id-based feeds work (`https://www.cnbc.com/id/100003114/device/rss/rss.html` top;
  `15839135` earnings; `20910258` economy). The `/rss-feeds/` index page is Akamai-blocked but the id feeds serve. Browser UA. → GENERAL/MARKET.
- **MarketWatch RSS** — keyless, new host `https://feeds.content.dowjones.io/public/rss/mw_topstories` (old feeds.marketwatch.com 301s here). → GENERAL/MARKET.
- **Nasdaq RSS** — keyless, `https://www.nasdaq.com/feed/rssoutbound?category=Markets` (also Stocks/Investing/Technology). Browser UA. → GENERAL/MARKET. (NYSE has no free feed.)

**Conditional (free key, tight caps — use only for small watchlist w/ aggressive caching):**
- **Alpha Vantage NEWS_SENTIMENT** — ONLY candidate with ticker-tagged news + quantified sentiment on free tier.
  `https://www.alphavantage.co/query?function=NEWS_SENTIMENT&tickers=AAPL&apikey=KEY` (`demo` key returns 50 live items).
  **Hard cap 25 req/DAY total across ALL AV func** (5/min). NASDAQ-licensed. Good for Phase 3 sentiment seed.
- **Marketaux** — `https://api.marketaux.com/v1/news/all?symbols=AAPL&api_token=KEY`, per-entity sentiment (-1..1),
  ~100 req/day BUT only **3 articles/request** on free. Fine for tiny watchlist.
- **FMP** — 250 req/day free key; news endpoints (`/stable/news/stock-latest?symbols=`) MAY be premium-gated per account — verify with own key.

**Rejected (paid / dead / non-commercial / WAF):**
- Reuters RSS (discontinued 2020-06), AP (WAF 401, paid only), NewsAPI.org (free=localhost-dev-only, prod banned, paid jumps $449/mo),
  NYTimes API (non-commercial only), Polygon news (free=non-pro only), Tiingo news (paid feature), Guardian (free key non-commercial only),
  Seeking Alpha / Investing.com (unofficial RSS, Cloudflare/WAF, ToS-restricted, fragile).

**Removed (2026-06-12):**
- Tencent news (`pacaio.match.qq.com`): API returns empty data
- CLS telegraph (`cls.cn`): WAF-blocked, no working bypass

## RestClient configuration

Global `MarketHttpConfiguration` (Apache HttpClient 5):
- Connection pooling: 10 per route, 50 total
- Connect timeout 10s, response timeout 30s
- Full Chrome 148 browser fingerprint (UA + sec-ch-ua + Sec-Fetch headers + DNT)
- `StringHttpMessageConverter` force UTF-8
- Redirects enabled

## Index resolution

- `ExchangeResolver.resolveSecid(symbol, preferIndex=true)`: for INDEX type, prefers
  UniversalIndex/SecurityType 11/QuoteID 100.* matches over ETF/stock matches.
- `CnExchangeSymbol`: shared CN prefix rules for Tencent/Sina/EastMoney. Stocks, funds/ETF, indices, and bonds
  intentionally use separate methods because `000001` is SZ for stocks but SH for indices.
- `SecidResolver`: ETF routes by region (CN fund prefix, HK prefix, US discovery), BOND routes by
  `CnExchangeSymbol.isShanghaiBond`.

## Collector `supports()` by category

| Category | EastMoney | Sina | People | Xinhua | FinnHub | GoogleNews | Yahoo |
|----------|-----------|------|--------|--------|---------|------------|-------|
| GENERAL | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | - |
| STOCK | ✅ | ✅ | - | - | ✅ | ✅ | ✅ |
| MARKET | ✅ | ✅ | - | - | ✅ | ✅ | - |
| ANNOUNCEMENT | ✅ | - | - | - | - | - | - |
| RESEARCH | ✅ | - | - | - | - | - | - |
| POLICY | - | - | ✅ | ✅ | - | ✅ | - |
| INTERNATIONAL | - | - | ✅ | - | ✅ | ✅ | - |
| DOMESTIC | - | - | ✅ | - | - | - | - |

FinnHub/GoogleNews/Yahoo news rows assume the overseas switch on (FinnHub also needs a key).

CNINFO adds stock-scoped `ANNOUNCEMENT` coverage for A-shares. It supports `STOCK` only for per-symbol
collection; broad category collection intentionally returns empty to avoid unscoped disclosure scraping.

## Macro recency policy

Macro collectors and reads use `MacroRecentWindow` to prevent stale decades-old data from dominating
responses: most indicators keep 5 years, high-frequency series keep 4 years, and query limits are capped
by indicator cadence (GDP 20, monthly 60, high-frequency 1,100). `MacroIndicator` is an open code value
object; current product concepts are listed in `MacroIndicatorCatalog`, while localized labels stay in the
frontend i18n files.
