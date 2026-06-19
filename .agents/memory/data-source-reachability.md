---
name: data-source-reachability
description: Upstream market-data sources status and collector architecture
metadata:
  type: project
---

## Active data sources (as of 2026-06-14)

**Market data:**
- EastMoney (`push2.eastmoney.com`): primary source (@Order 10) for CN/US/HK/INDEX/BOND/ETF/FUTURES quotes and candles.
  `SourceHealthMonitor` tracks consecutive failures; after 3 failures marks unavailable for 5 min cooldown.
  Internal Tencent fallback for quotes and daily candles of CN/US/HK/INDEX types.
- Tencent (`qt.gtimg.cn` / `proxy.finance.qq.com`): quote + kline fallback embedded in EastMoneyMarketCollector.
  `TencentSymbolFormat` maps international indices (NDX→usNDX, SPX→usINX, DJIA→usDJI, HSI→hkHSI).
- Sina (`hq.sinajs.cn`): standalone fallback collector (@Order 50) `SinaMarketCollector`.
  Quotes: STOCK_CN, STOCK_US, STOCK_HK, INDEX, ETF, FUTURES.
  Candles: STOCK_CN, INDEX, ETF (via `quotes.sina.cn` CN_MarketDataService JSON API).
  When EastMoney health check fails, CollectorRegistry naturally routes to Sina.
- EastMoney Fund (`fund.eastmoney.com`): fund NAV quotes and candle history (@Order 10).
  Note: the estimate host (`fundgz.1234567.com.cn`) sometimes sends a malformed `Content-Type`; this is
  neutralized centrally — see [[market-http-client]].
- EastMoney Forex (`push2.eastmoney.com`): CURRENCY quotes and candles (@Order 10), with SourceHealthMonitor.

**Fund extras (added 2026-06-14):**
- Fund full list (`fund.eastmoney.com/js/fundcode_search.js`, ~3MB `var r=[[code,pinyin,name,category,...]]`):
  `EastMoneyFundCatalog` (Caffeine 12h, failed load not cached). Authoritative "is a fund" source that
  fixes search misclassification, + offline fund search. Reachable.
- Fund type misclassification ROOT CAUSE + FIX: `EastMoneyInstrumentDiscovery.resolveType` only trusted the
  suggest API `Classify`; OTC funds with blank Classify fell to `else -> STOCK_CN`. Fix: (1) `FundCatalog.isFund(code)`
  checked first, (2) added `MktNum=="150" -> FUND` (150 = OTC open-end funds). Probe showed OTC funds are
  `MktNum=150 Classify=OTCFUND`, on-exchange LOF/ETF `MktNum=0/1 Classify=Fund`.
- Fund constituents (`fundf10.eastmoney.com/FundArchivesDatas.aspx?type=jjcc&code=&topline=&year=&month=`):
  `var apidata={content:"<html quarter tables>"}`, AKShare `fund_portfolio_hold_em` same source.
  `EastMoneyFundHoldingClient`+`EastMoneyFundHoldingParser` (jsoup, first boxitem = latest quarter). Reachable.
- Self NAV estimate: `FundQueryImpl` = official gsz/dwjz (`EastMoneyFundParser.parseNav`) + constituent-weighted
  estimate (sum weight*changePercent of disclosed holdings applied to dwjz). Both surfaced in `FundValuation`.
  REST `GET /market/fund/{code}/holdings` + `/valuation`. Holdings cached 12h.

**Board classification (added 2026-06-14):**
- Per-stock board membership (`emweb.securities.eastmoney.com/PC_HSF10/CoreConception/PageAjax?code=SH600519`):
  `ssbk[]` array of BOARD_NAME + numeric BOARD_CODE. `EastMoneyBoardMembershipClient`+Parser. Reachable.
  CAVEAT: this source does NOT classify industry vs concept (BOARD_TYPE null), and the typed board-list
  endpoints (`push2 clist fs=m:90+t:2|t:3`) and board quote (`push2 stock/get secid=90.BKxxxx`) are BLOCKED
  in headless (same push2 limit). So boards stored as `BoardType.GENERAL` until a deployed env reclassifies.
- Board daily close (`push2 stock/get?secid=90.BKxxxx&fltt=2&fields=f43,f57,f58,f170`): `EastMoneyBoardQuoteClient`,
  `BoardDailyScheduler` (cron `market.board.collect.cron` default 15:30). Blocked headless; runs in deployed env.

**Overseas market data (added 2026-06-14, direct-connect, free tier only):**
- FinnHub (`finnhub.io/api/v1`): `FinnHubMarketCollector` (@Order 5), **STOCK_US quote only**.
  Key-gated via config `market.source.finnhub.api-key`; blank → `supportsQuote` false → registry skips, no error.
  `/quote` is free (fields `c/d/dp/h/l/o/pc/t`, USD). **CAVEAT: `/stock/candle` and `/crypto/candle`
  became premium (403 on free key) — do NOT build candles on FinnHub free.** Free rate limit 60/min.
- Yahoo (`query1.finance.yahoo.com/v8/finance/chart`): `YahooMarketCollector` (@Order 7), keyless.
  **STOCK_US + CRYPTO quote+candle** (one chart request returns meta snapshot + timestamp[]/indicators arrays).
  `YahooSymbolFormat`: CRYPTO `BTC`→`BTC-USD`, INDEX aliases (`SPX`→`^GSPC` etc., but INDEX type NOT claimed
  to keep the hot A-share index path on EastMoney). This is the first real CRYPTO collector (enum existed, no source).
- Stooq (`stooq.com/q/d/l/`): `StooqMarketCollector` (@Order 60), keyless, **STOCK_US daily candles only** (CSV
  `Date,Open,High,Low,Close,Volume`). Last-resort historical fallback; no realtime feed (`supportsQuote` false).
  `StooqSymbolFormat`: US ticker → `aapl.us`. Unknown symbol/quota → 1-line body without `Date,` header → null.
- All overseas market collectors gated by master switch `market.source.overseas.enabled` (default true) and
  integrate `SourceHealthMonitor`. `MarketSourceConfigKeys` holds the config specs.

**Fallback architecture:**
- `SourceHealthMonitor`: tracks per-source consecutive failures. Threshold=3, cooldown=5min.
- EastMoney collectors integrate health monitor in `supportsQuote()`/`supportsCandles()`.
- `CollectorRegistry` picks the first collector (by @Order) whose `supports*()` returns true.
- No hardcoded fallback logic: health state flows through the standard interface.

**News sources:**
- EastMoney news (search API + article page scrape, `#ContentBody` selector)
- Sina finance roll feed (`feed.mix.sina.com.cn`) + article body scrape (`#artibody`)
- People's Daily (`finance/politics/world.people.com.cn`) — GENERAL/POLICY/INTERNATIONAL/DOMESTIC
- Xinhua (`www.news.cn/fortune`, `www.xinhuanet.com/politicspro`) — GENERAL/POLICY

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
  (per-ticker feed). `<description>` carries usable body, no follow-up fetch.
- All overseas news collectors gated by `market.source.overseas.enabled`. `NewsAggregator` auto-merges them
  by URL with the domestic sources; agent's stockNews/categoryNews/searchNews get overseas coverage for free.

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
- `SecidResolver.chineseStockPrefix`: handles SH bond ranges (01x/02x/10x-14x/20x).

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
