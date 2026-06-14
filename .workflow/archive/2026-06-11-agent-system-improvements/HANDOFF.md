# Agent System + Market/News/Portfolio Improvement Batch - HANDOFF

> 2026-06-11. A 19-item improvement batch over the agent, market, news, portfolio, frontend and
> user modules (see the original request list). Backend compiles green (`:server:compileKotlin`).
> This handoff records what landed, what the live-endpoint investigation found, and what is left.
> DB compatibility is NOT a concern this batch: the baseline changelog is edited directly, no
> incremental migrations.

## Done this session (compiles green: `./gradlew :server:compileKotlin`)

- **F #1 @Temporal**: removed deprecated `@Temporal` from `UserEntity` (kills HHH90000033 WARN). No
  column rename.
- **C1 #7 news category 404**: added `GENERAL` to `NewsCategory`; `NewsAdvisorTool.categoryNews`
  rejects unknown categories instead of coercing.
- **#3 market.ts**: removed duplicate `currency?` field in the `Quote` TS interface.
- **B1/B2/B3 #18/#19/#11**: AAPL sparse-candle bug fixed (`MarketQueryImpl.hasUsableSeries` -
  cache-hit now requires contiguous-recent coverage, not mere non-emptiness, so a single-date
  backfill from `closePriceOnDate` no longer short-circuits the full series); auto-ingest of the
  `Instrument` row on first quote/candle (`ensureInstrument`); type-aware freshness
  (`isQuoteFresh`); Caffeine read caches (quote 45s, candle series 10m).
- **B4/B5 #8/#10/#15**: `EastMoneyClient.withRetry` (2 attempts, 250ms backoff, on
  `ResourceAccessException`); Tencent quote fallback extended to US (`TencentQuoteParser` timestamp
  pattern + `EastMoneyMarketCollector.hasTencentQuoteFallback`); daily-candle calendar window
  widened (`MarketDataCollector.fetchDailyCandles` = `limit*7/5+14` days, trimmed to `limit`); fund
  NAV collector (`collector/fund/EastMoneyFund{Client,Parser,Collector}`, NAV quote + NAV-as-candles
  history); futures candle failures log one concise WARN, no stack trace.
- **B6/D4 #5/#14**: `MarketController.quote` skips FX conversion for INDEX (`isIndex`);
  `HoldablePolicy` (INDEX, CURRENCY not holdable); `HoldingProviderImpl.add` rejects non-holdable
  with `ERROR_INSTRUMENT_NOT_HOLDABLE`.
- **D1/D2/D3 #13/#14**: buy by **amount + time**, not shares. `AddHoldingRequest(amount, buyTime,
  currency?, manualPrice?)`; `HoldingProvider.add(userId, symbol, amount, buyTime, inputCurrency?,
  manualPrice?)` computes `quantity = nativeAmount / resolvedPrice`. `BuyPriceResolver`: day close,
  else nearest-minute (when a time-of-day is given and intraday reachable), else manual; native
  currency stored, converted on read (unchanged analyzer).
- **C2/C3/C4/C5 #6/#9**: Sina/Tencent/CLS collectors + `NewsAggregator` fan-out + dedupe;
  `market_news` got `dedup_key` (UNIQUE) and dropped `symbol`; new `market_news_symbol` join;
  `NewsSearchProvider` interface + `JpaNewsSearchProvider` (portable LIKE + in-Kotlin
  relevance/recency rank). **See "Open issues" - the news sources need correction.**
- **A3 #2 storage merge**: `agent_chat_memory` table + entity/dao/repo deleted; `chat_message`
  extended (`message_type`, `tool_name/args/result`, `token_count`, `included_in_window`);
  `DatabaseChatMemoryStore` now reads the window from `chat_message`
  (`included_in_window=true`); `ConversationHistory` gained `appendThinking/ToolCall/ToolResult`
  and `isOwner`. `included_in_window` is the seam for future context compression.
- **A1/A4/A5 #2/#4/#12**: SSE now emits distinct `event: thinking` and `event: tool`
  (`{phase,name,args|resultPreview}`) beside the answer text and `event: directive`; thinking/tool
  rows persisted. `ToolArguments` strict validation (unknown market/indicator/category rejected, no
  silent CN/GDP/MARKET default). `AdvisorSystemPrompt` carries the shared instrument/tool-use
  contract once; per-tool `@Tool` descriptions trimmed (token saving). `resolveInstrument` tool for
  progressive disclosure.
- **SEC #13 IDOR**: `PortfolioController.removeHolding` + `HoldingProvider.remove(userId, id)` scope
  delete to the owner; `AdvisorController.messages` checks `conversationHistory.isOwner`.
- **ToolCallResult<T>** (user request): every agent tool now returns `ToolCallResult(data, error)`,
  so a rejected/failed call is separated from real data instead of an `error` field smuggled into
  each DTO. The per-DTO `error` fields were removed.

## Live-endpoint investigation (2026-06-11, the user's WARN logs)

Ran curl against the real upstreams. Findings the next session must act on:

1. **US/HK index quotes fail** (`INDEX.NDX/DJIA/SPX/HSI` -> `ERROR_SOURCE_UNAVAILABLE M2002`).
   TWO independent root causes, both confirmed by live curl + reading the resolver:

   **Cause A - wrong secid for tickers shared with a stock/ETF.** `ExchangeResolver.fetchSecid`
   (`collector/eastmoney/ExchangeResolver.kt`) does `data.firstOrNull { Code == symbol }` and takes
   the FIRST exact code match regardless of classification. Live `searchapi.eastmoney.com/api/suggest`
   ordering:
   - `DJIA` -> first row is `107.DJIA` (a "Global X Dow 30" ETF, Classify `UsStock`), index
     `100.DJIA` (Classify `UniversalIndex`) is second -> resolver picks the ETF. WRONG.
   - `SPX` -> first row is `155.SPX` (a UK LSE stock), index `100.SPX` is second -> picks the UK
     stock. WRONG.
   - `NDX` / `HSI` -> the index row (`100.NDX` / `100.HSI`) happens to be first -> secid correct.
   Fix: when resolving for an INDEX, prefer the row whose `Classify == "UniversalIndex"` (or
   `SecurityType == "11"` / market-num `100`), not merely the first code match. The resolver needs to
   know the requested type, or `SecidResolver.indexSecid` should pass an index-preferring selector.

   **Cause B - garbage Tencent fallback symbol for international indices.** When EastMoney is briefly
   unreachable, `EastMoneyMarketCollector` falls back to Tencent for INDEX (it is in
   `hasTencentQuoteFallback`). But `TencentSymbolFormat.format(code, INDEX)` only handles A-share
   indices: `isShanghai("NDX")` is false so it yields `"szNDX"`. Live `qt.gtimg.cn/q=szNDX` returns
   `v_pv_none_match` (nothing), so the fallback also fails -> M2002. This is why NDX/HSI fail even
   though their EastMoney secid is correct (push2 was momentarily unreachable and the fallback was
   broken). Verified working Tencent index symbols:
   - `usINX` = S&P 500 (NOT `usSPX`), `usDJI` = Dow (NOT `usDJIA`, which is an ETF),
     `usNDX` = Nasdaq-100, `usIXIC` = Nasdaq Composite, `hkHSI` = Hang Seng.
   Fix: give `TencentSymbolFormat` an international-index code map (NDX->usNDX, SPX->usINX,
   DJIA->usDJI, IXIC->usIXIC, HSI->hkHSI, ...) instead of the sz/sh prefix for non-numeric INDEX
   codes; A-share numeric indices keep sh/sz.

   **Reference (authoritative):** AKShare `index/index_global_em.py` requests these very indices from
   EastMoney as `100.DJIA, 100.SPX, 100.NDX, 100.HSI, ...` - so EastMoney push2 DOES serve them; the
   sandbox here just cannot reach `push2.eastmoney.com` (the `searchapi` host worked, so it is
   host-specific egress, not a real outage). Verify the push2 quote from the running app.

2. **Tencent news is dead**: `https://pacaio.match.qq.com/irs/rcd?cid=news_news_finance&token=...`
   returns `{"data":[],"datanum":0}` - empty, the token/endpoint no longer serves finance items.
   `TencentNewsCollector` currently contributes nothing. Either find a working Tencent finance feed
   or drop the collector.

3. **CLS telegraph is WAF-blocked**: `https://www.cls.cn/nodeapi/updateTelegraphList` returns a
   CloudWAF "访问被拦截" HTML interstitial, not JSON. `ClsNewsCollector` gets nothing without signed
   params / headers. Either implement the CLS signature (params `sign`, `app`, `os`, time) or drop.

4. **Sina news has NO full body**: `https://feed.mix.sina.com.cn/api/roll/get` works and returns
   `result.data[]` with real `title` + `intro` (~50 chars) + `url` + `ctime` (epoch seconds). But
   `SinaNewsParser` sets `content = intro`, so only the summary is stored, never the article body.
   To get the body it must fetch the item `url` page (like EastMoney does). User explicitly asked to
   confirm Sina/Tencent bodies: **Sina = intro only (no body fetch), Tencent = empty.**

5. **EastMoney article body unreadable for hk.eastmoney.com**: `EastMoneyNewsClient` already tries
   11 container selectors (`#ContentBody`, `.txtinfos`, ... `article`, `main`); the `hk.eastmoney.com`
   article DOM matches none of them, so it falls back to the snippet. The sandbox here cannot fetch
   `hk.eastmoney.com` (same egress block as push2), so the actual container class could not be
   inspected. Next step: from a reachable environment, open one failing URL
   (e.g. `https://hk.eastmoney.com/a/202606093764266118.html`), find the article container class, and
   add it to `CONTENT_SELECTORS`. Do NOT guess a selector blind.

6. **`STOCK_CN.019547` quote failed (original log #8)**: code `019547` starts with `0`, so
   `SecidResolver.chineseStockPrefix` routes it to Shenzhen (`0.019547`). But the `01xxxx` range is
   Shanghai-listed bonds/repos, which should be `1.019547`. So some SH bond/repo codes are
   misrouted. This is a niche bond edge case and the `M2002` is also consistent with the transient
   push2 resets the new retry now absorbs, so it is low priority; if pursued, refine
   `chineseStockPrefix` for the `01xxxx`/`02xxxx` SH bond ranges (or rely on the search-suggest
   QuoteID for bonds instead of prefix heuristics).

## User corrections to apply (NOT yet done - this was a "fix the plan" step, no code yet)

- **News dedup should be URL-only.** Current `dedup_key` = SHA-256 of normalized URL ELSE
  normalized(title+source). Simplify to URL only (decide the policy for items with no URL: skip, or
  keep title-hash only as a documented fallback). Source: `news/persistence/NewsDedupKey.kt`,
  `MarketNewsEntity`, `NewsPersistenceService`.
- **`market_news_symbol` is internal**, not external data: it should use a single auto-increment
  primary key, NOT the dual-key (Long id + ULID `resource_id`) pattern the other entities use. The
  current `MarketNewsSymbolEntity` has a ULID `resource_id` PK - drop it for a plain
  `@GeneratedValue` Long id. Adjust the entity, dao, repo, baseline (`market_news_symbol` columns +
  rollback), and `MarketNewsResourceKind`/resource-kind wiring if the join had one.

## Remaining work (not started)

- **#11 E1/E2 Frontend** (the big remaining item):
  - E1: show bare `symbol` + `type` badge separately instead of the combined `STOCK_CN.600519`
    across `InstrumentView.vue`, `chat/InstrumentCard.vue`, `chat/ChartCard.vue`, watchlist /
    portfolio / news lists. Backend already returns `id` + `symbol` + `type` in `InstrumentView`;
    add `symbol`/`type` to quote/holding/position views where missing.
  - E2: chart drag/brush range-select (lightweight-charts time-scale API) beyond the preset
    buttons; `dateFormat` preference in `stores/prefs.ts` + `formatDate`/`formatDateTime` in
    `lib/format.ts`; feed `tickMarkFormatter`/`localization.timeFormatter` to the chart and apply to
    `NewsList.vue` raw ISO timestamps.
  - Render the new `event: thinking` / `event: tool` SSE events: extend `StreamCallbacks` +
    `dispatchEvent` in `lib/services/advisor.service.ts`, add `thinking`/`tool` message variants in
    `views/AgentChatView.vue`, new `chat/ThinkingBlock.vue` + `chat/ToolCallChip.vue`. The
    `ToolCallResult` shape now wraps tool returns - the chat does not consume tool returns directly
    (they go to the model), but the `event: tool` payload is `{phase,name,args|resultPreview}`.
  - Inline chart: demote the navigate-to-page action so the inline interactive chart is the primary
    surface (`chat/ChartCard.vue` / `InstrumentCard.vue`).
- **#12 G money precision** (cross-cutting, do as ONE atomic pass): replace `Double` with
  `BigDecimal` for MONEY/PRICE fields only - `changePercent` stays Double, `volume` stays Long.
  Touch points: market-api `Quote(last/open/high/low)`, `Candle(open/high/low/close)`,
  `DailyChange(close)`; persistence `QuoteEntity.last` + `CandleEntity` OHLC (numeric columns in
  baseline); `EastMoneyResponseParser` + `TencentResponseParser` construction; agent tool DTOs
  `QuoteBrief/DailyClose/CalendarDay/HoldingBrief/PortfolioSummary`; server `QuoteView/CandleView/
  DailyChangeView/PortfolioPositionView/PortfolioSummaryView`; `PortfolioAnalyzerImpl` money math
  (currently `.toDouble()`). Must compile in one pass since the types ripple through.

## Verification still owed

- The rewritten baseline has NOT been run against a real DB yet (dropped `agent_chat_memory`,
  reworked `chat_message`, new `market_news_symbol`, dropped `market_news.symbol`). Next session:
  drop+recreate local Postgres, `./gradlew :server:bootRun --args="start"`, confirm Liquibase
  applies and no `relation does not exist`.
- Then exercise: `/api/v1/news/category/general?limit=6` (200), `STOCK_US.AAPL` candles (~30
  contiguous), index quote shows native currency + index buy rejected, buy-by-amount, agent chat
  emits thinking/tool/answer/directive separately.

## Conventions (`.agents/memory/`)
- Reply to user in Chinese. Code: English, ASCII, one class per file, braces always, KDoc
  multi-line, no FQN in bodies. JPA entity owns its own id + create/update + @PrePersist/@PreUpdate,
  field names `createTimeColumn`/`updateTimeColumn`. Repository = `@Dao` Java iface + Kotlin
  `CommonRepository`, Specification + `Entity_` metamodel, no JPQL. Instrument id canonical
  `TYPE.code` end to end. Frontend shadcn-vue + lightweight-charts + markdown-it.

## Build
`./gradlew :server:compileKotlin` green. Frontend not re-checked this batch (no frontend code
changed yet; #11 will).

## Original user inputs (verbatim, for unfiltered reference)

### Initial request (the 19-item batch)
> 整理下目前系统的Agent系统，改进下。：
> 1. 2026-06-11T14:21:01.296+08:00  WARN 55830 [           main] org.hibernate.orm.deprecation : HHH90000033: Encountered use of deprecated annotation [interface jakarta.persistence.Temporal] at com.lamprism.stoxio.user.repository.UserEntity.registerTime.
>    2026-06-11T14:21:01.296+08:00  WARN 55830 [           main] org.hibernate.orm.deprecation : HHH90000033: Encountered use of deprecated annotation [interface jakarta.persistence.Temporal] at com.lamprism.stoxio.user.repository.UserEntity.updateTime.
> 2. 目前的Agent需要向用户展示工具调用和思考过程，和输出区分开。以及需要处理好图表输出，应该inline到对话，现在会直接跳转页面逻辑不太对。agent_chat_memory是否可以和chat_message合并？
> 3. 目前的Agent是否需要 https://docs.langchain4j.dev/tutorials/agents 按这个文档的构建？
> 4. 工具需要整理好参数和返回值，我们内部使用的标的格式Agent可能不知道导致调用错误。
> 5. 货币换算需要做好。指数可以优先显示本市场的货币，同时指数不应该可以增减仓。
> 6. 新闻来源需要新增更多的来源（只有eastmoney的不够）和聚合。以及看下目前的新闻是否还需要symbol列，或者是否要改进下，因为不同标的会有重复的新闻，导致重复存。以及新闻展示应该按照时间顺序。
> 7. 修复http://localhost:6800/api/v1/news/category/general?limit=6 ：{"code":"B1008","data":null,"message":"Unknown news category: general"}
> 8. 2026-06-11T14:47:26.006+08:00  WARN 62161 [nio-6900-exec-9] com.lamprism.stoxio.market.query.MarketQueryImpl : Quote fetch failed for STOCK_CN.019547: MarketError: ERROR_SOURCE_UNAVAILABLE, code: M2002 有时候去不到数据
> 9. 2026-06-11T14:40:33.307+08:00  WARN 62161 [onPool-worker-1] c.l.s.m.news.collector.EastMoneyNewsCollector : EastMoney article body empty for https://stock.eastmoney.com/a/202606113768153554.html, content falls back to 87-char snippet
>    2026-06-11T14:40:33.593+08:00  WARN 62161 [onPool-worker-1] c.l.s.m.news.collector.EastMoneyNewsCollector : EastMoney article body empty for https://stock.eastmoney.com/a/202606113767129584.html, content falls back to 25-char snippet 新闻经常无法解析
> 10. 2026-06-11T14:40:28.651+08:00  WARN 62161 [onPool-worker-1] com.lamprism.stoxio.market.query.MarketQueryImpl : No candles found for STOCK_CN.au2606
>     2026-06-11T14:40:33.000+08:00  WARN 62161 [onPool-worker-1] com.lamprism.stoxio.market.query.MarketQueryImpl : Candles fetch failed for FUTURES.au2612: org.springframework.web.client.ResourceAccessException: I/O error on GET request for "https://push2his.eastmoney.com/api/qt/stock/kline/get": HTTP/1.1 header parser received no bytes 数据经常查不到
> 11. 优化存储。添加本地缓存。
> 12. 工具和接口逻辑统一下，调工具的时候防止AI传错参数，需要进行比较严格的校验。
> 13. （工具/接口）添加持仓、买入等，只需要用户填时间和金额，其他的换算、算份数等都在后端我们算。部分情况下时间需要精确到分/秒
> 14. 存持仓只存该市场的货币类型，取出来的时候再进行换算。避免麻烦
> 15. 基金目前好像查不到数据。
> 16. 前端展示改进下。目前都是直接展示到STOCK_CN.600519，其实应该改为代码 + 类型分开展示， 这个后端返回给前端
> 17. 图表改进下，互动图表可以鼠标框选范围。然后时间应该按照用户偏好格式化（直接的JSAPI）
> 18. AAPL现在的数据查询出来显然不对：{ "code":"00000","data":[{"date":"2011-06-02","open":346.22,"high":347.84,"low":344.53,"close":346.22,"volume":16780815},{"date":"2026-06-10","open":290.74,"high":294.75,"low":287.38,"close":291.58,"volume":52793266}],"message":"Success"}
> 19. 标的现在好像都没正确入库，改为查询之后就自动入库。其他类型的数据也类似，避免大量调API，同时根据数据更新的频率自行决定入库了是否还需要更新数据（例如标的不需要经常更新，但是报价需要）。
>
> 注意好memory中的编码规范，先完成这一批改进项目。

### Follow-up corrections / additions (verbatim, in order)
> 补充下：不用考虑数据库兼容性，可以直接改changelog

> 我们有没有必要上个RAG？不加中间件的情况下，方便新闻资讯的查询
> (decision: no RAG; portable `NewsSearchProvider` + JPA impl; pgvector left as a future impl)

> 考虑和其他的数据库兼容呢？
> (decision: keep search in the application layer / JPA-portable; DB-native search would lock to Postgres)

> NewsSearch 这个命名需要改下，可以说NewsSearchProvider等
> (applied: `NewsSearchProvider` + `JpaNewsSearchProvider`)

> 写文件时如果过长分开写。然后继续

> 补充一项：目前所有涉及到金额的都禁用float数值。需要使用合适的精确计算和展示的类（BigDecimal或者其他专有实现），有的需要改掉，避免数据问题
> (registered as #12 money-precision sweep; NOT yet done - changePercent stays Double, volume stays Long)

> 可以把任务拆下，简单的可以并行起来做。注意让所有的Agent都注意编码规范
> (parallelized via subagents, each given the coding conventions explicitly)

> 需要避免越权问题， Holding不要直接传入ID，需要传标的ID，增减的参数和用户信息，其他类似的情况需要一起改下。可以开始并行处理
> (applied: HoldingProvider.remove(userId,id) ownership scope; add takes symbol+amount+time+user;
>  AdvisorController.messages ownership check. NOTE: market WatchlistService is a global catalog,
>  not per-user data - flagged, left as-is.)

> ToolCallResult统一下，把error和正确数据区分开
> (applied: generic `ToolCallResult<T>(data, error)` wraps every tool return; per-DTO error fields removed)

> 当前任务完成后先暂停下来

> 新闻去重是不是用url就行了。然后news和标的的关联，不属于对外数据，只要一个自增主键就行。
> [+ WARN logs: INDEX.NDX/DJIA/HSI/SPX quote fetch failed; hk.eastmoney.com article body unreadable]
> 新闻和数据抓取还是经常失败。以及需要确认新浪新闻和腾讯新闻的正文是否能抓到，目前看起来没有。先不用继续写代码，这个只是修正步骤
> (captured in "User corrections to apply" + "Live-endpoint investigation"; NOT yet coded)

> 参考 .workflow 下的内容写一份TODO和HANDOFF， 把我的原始输入也放进HANDOFF里
> (this document)
