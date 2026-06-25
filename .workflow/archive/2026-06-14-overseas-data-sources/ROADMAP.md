# 海外数据源 / 新闻源 / 社交媒体 扩展路线图

> 2026-06-14。目标：把数据/新闻面从国内源扩展到海外行情、海外财经新闻、社交媒体情绪，
> 对标 TauricResearch/TradingAgents 的多源 + sentiment analyst 能力。

## 决策基线（已与用户对齐）

| 维度 | 决定 | 影响 |
|------|------|------|
| 出网 | **可直连海外**，无需代理 | collector 直接访问，不引入 OutboundProxy 配置层 |
| 成本 | **仅免费/免费档** | 接 FinnHub 免费档、Yahoo 非官方、Stooq、Google News RSS、Reddit、StockTwits；**跳过** Bloomberg 终端 / Twitter-X 付费 / 彭博付费 |
| 社交建模 | **新建独立抽象** | 新增 `SocialPost` 模型 + `SocialMediaCollector` 接口 + 情绪打分，与 `NewsCollector` 平行，不污染 `MarketNews` |
| 优先级 | **按阶段全做** | 数据 → 新闻 → 社交 → agent 集成，分 4 阶段 |

## 实施进度

- ✅ **阶段一（行情）已完成**（2026-06-14）：`MarketSourceConfigKeys` + FinnHub/Yahoo/Stooq 三 collector，全模块编译通过。
- ✅ **阶段二（新闻）已完成**（2026-06-14）：FinnHub/Google News/Yahoo 三 news collector，自动并入 `NewsAggregator`。
- ✅ **追加新闻源已完成**（2026-06-14）：SEC EDGAR + GDELT + RSS(CNBC/MarketWatch/Nasdaq)；统一 `NewsCollection` 抓取即落库路径。
- ✅ **宏观区域化已完成**（2026-06-14）：`MacroRegion(CN/US)` + `MacroCollector` 注册表 + FRED；region 强制显式。见 [macro-region-design.md](../../../.agents/memory/macro-region-design.md)。
- ⏸️ **阶段三（社交）暂缓**（2026-06-14 决定，本阶段做到此为止）：无「免费+商用安全+有量」的社交源——Twitter/X 付费墙、Reddit 免费档非商用、StockTwits 商用准入待实测、Bluesky 量太小。成本结论见 [social-sentiment-sources.md](../../../.agents/memory/social-sentiment-sources.md)。抽象方案（下方阶段三）保留，恢复时先实测 StockTwits 商用可得性。
- ⏳ 阶段四（agent 社交工具）随阶段三一并暂缓。

> **实施中关键修正**：FinnHub 免费档 `/stock/candle` `/crypto/candle` 已变 premium（403）。因此 FinnHub **只做 STOCK_US quote**，
> 所有 candle 与 CRYPTO 行情交给 Yahoo（keyless chart API），Stooq 做 US 日K 兜底。Yahoo 不认领 INDEX（避免拖慢 A 股指数热路径）。
> 详见 [data-source-reachability.md](../../../.agents/memory/data-source-reachability.md)。

## 现有架构（复用，不重写）

扩展严格沿用既有 seam，新增源 = 新增 bean，不动 caller：

- **行情**：`MarketDataCollector` 接口 + `CollectorRegistry`（按 `@Order` 选第一个 `supportsQuote/supportsCandles` 为 true 的源）+ `SourceHealthMonitor`（连续失败 3 次熔断 5min）。
- **新闻**：`NewsCollector` 接口 + `NewsCollectorRegistry`（按 category 扇出全部支持源）+ `NewsAggregator`（按 URL 去重、按时间排序）+ `NewsCollectScheduler`（cron 落库）+ `NewsSearchProvider`（可换语义检索）。
- **配置**：`ConfigSpecificationSupplier`（TOML + DB + env 分层，admin 可改无需重启）。
- **agent 工具**：`AdvisorTool` 接口，`List<AdvisorTool>` 注入，`@Tool`/`@P` 注解，`ToolCallResult<T>` 包装。
- **instrument**：canonical id `TYPE.code`（如 `STOCK_US.AAPL`），`InstrumentType` 已含 `STOCK_US/CRYPTO`。

> 关键洞察：**只有 `STOCK_US` 行情现走 EastMoney/Tencent/Sina 的中文转译路径，质量与时效偏弱；`CRYPTO` 枚举存在但无 collector**。海外源正好补这两块的原生数据。

---

## 阶段一：海外行情数据（MarketDataCollector 扩展）

补 `STOCK_US` 原生行情 + 落地 `CRYPTO`，给后续分析打数据底座。

### 1.1 FinnHub 行情 collector（首选，免费档够用）
- 新增 `collector/finnhub/FinnHubMarketCollector`（`@Order 20`，排在 EastMoney 10 之后、Tencent 30 之前作为 US 优选）。
  - `supportsQuote(STOCK_US)` / `supportsCandles(STOCK_US)` = true。
  - 免费档：`/quote`（实时报价）、`/stock/candle`（日/分钟 K，注意免费档 candle 有调用配额，需配合 `SourceHealthMonitor` + throttle）。
  - API key 走 config：`market.source.finnhub.api-key`（admin 配，空则 bean 自动 `supports*` 返回 false，优雅降级）。
- 新增 `FinnHubClient`（RestClient）+ `FinnHubResponseParser`（映射到统一 `Quote`/`Candle`）。

### 1.2 Yahoo Finance collector（非官方 query API，无 key，作 US/CRYPTO/INDEX 备份）
- `collector/yahoo/YahooMarketCollector`（`@Order 25`）。
  - endpoint：`query1.finance.yahoo.com/v8/finance/chart/{symbol}`（含 quote + candle，单请求拿全）。
  - 覆盖 `STOCK_US`、`CRYPTO`（如 `BTC-USD`）、海外 `INDEX`（`^GSPC/^IXIC/^DJI`）。
  - symbol 映射：新增 `YahooSymbolFormat`（CRYPTO `BTC` → `BTC-USD`，INDEX 标准化）。

### 1.3 Stooq collector（CSV 历史 K，零 key，纯兜底）
- `collector/stooq/StooqMarketCollector`（`@Order 60`，仅 candles）。
  - endpoint：`stooq.com/q/d/l/?s={symbol}&i=d` 返回 CSV，适合补历史日 K。

### 1.4 CRYPTO 落地
- 上述 Yahoo/FinnHub 已覆盖 CRYPTO quote/candle，至此 `InstrumentType.CRYPTO` 从「枚举存在无 collector」变为可用（清掉 TODO R3-9 的歧义）。
- `InstrumentDiscovery`：FinnHub `/crypto/symbol` 或硬编码主流币种，支撑搜索。

### 1.5 健康/限流
- 每个海外 collector 接 `SourceHealthMonitor`（同 EastMoney 模式）。
- `MarketHttpConfiguration` 已有 Chrome 指纹 + 连接池，海外源复用；FinnHub/Yahoo 按需加各自 throttle 常量。

**产出**：`STOCK_US`/`CRYPTO`/海外 `INDEX` 有原生高质量行情，registry 自动 fallback。

---

## 阶段二：海外财经新闻（NewsCollector 扩展）

扩展 `NewsCollector`，海外源即插即用，`NewsAggregator` 自动并入去重。

### 2.1 NewsCategory 国际化
- 现有 `INTERNATIONAL`/`DOMESTIC` 仅人民网用。海外新闻直接复用 `GENERAL/STOCK/MARKET/INTERNATIONAL`，**无需改枚举**。

### 2.2 FinnHub 新闻 collector（免费档含公司新闻 + 市场新闻）
- `news/collector/finnhub/FinnHubNewsCollector`。
  - `supports(GENERAL/MARKET/STOCK/INTERNATIONAL)`。
  - `/company-news?symbol=&from=&to=` → STOCK；`/news?category=general` → GENERAL/MARKET。
  - 复用阶段一的 `FinnHubClient`，新增 `FinnHubNewsParser` 映射 `MarketNews`。

### 2.3 Google News RSS collector（零 key，关键词/公司全覆盖）
- `news/collector/googlenews/GoogleNewsCollector`。
  - endpoint：`news.google.com/rss/search?q={query}&hl=en-US&gl=US&ceid=US:en`，纯 RSS，jsoup/XML 解析。
  - 支撑 `searchNews` 的海外关键词检索 + STOCK（按公司名查）。
  - 正文：RSS 仅给标题 + 链接，正文抓取沿用 `enrichContent` 模式（jsoup 选择器多级 fallback），失败则只存标题/摘要。

### 2.4 Yahoo Finance 新闻（非官方 RSS，公司维度）
- `news/collector/yahoo/YahooNewsCollector`：`feeds.finance.yahoo.com/rss/2.0/headline?s={symbol}` → STOCK。
- 与阶段一 Yahoo client 共享 HTTP 层。

### 2.5 Bloomberg / Reuters 处理
- Bloomberg 终端/API 付费 → **跳过**。
- Bloomberg/Reuters 公开报道**经 Google News RSS 间接覆盖**（`q=site:bloomberg.com OR site:reuters.com`），无需单独 WAF 对抗。
- 文档明确记录此取舍（避免后人重复尝试直连 Bloomberg）。

**产出**：agent 的 `stockNews/categoryNews/searchNews` 自动获得海外覆盖，无需改 agent 工具。

---

## 阶段三：社交媒体情绪（新增独立抽象）

对标 TradingAgents 的 social/sentiment analyst，**新建平行抽象**，不复用 MarketNews。

### 3.1 market-api 新增模型与接口
- `social/SocialPost`：`id, platform, symbol?, author?, text, url?, score?(情绪 -1..1), engagement?(赞/评/转), postedAt`。
- `social/SocialMediaCollector` 接口：`supports(platform)`、`fetchForSymbol(symbol, limit)`、`fetchTrending(limit)`、`sourceName`。
- `social/SentimentScore`：聚合视图（symbol、bullish/bearish/neutral 计数、均值、样本数、时间窗）。
- `social/SocialSentimentQuery`：读侧接口（读落库数据，对标 `MarketNewsQuery`）。

### 3.2 collector 实现
- `social/collector/stocktwits/StockTwitsCollector`：`api.stocktwits.com/api/2/streams/symbol/{symbol}.json`，自带 bullish/bearish 标签，**情绪现成**，免费档。
- `social/collector/reddit/RedditCollector`：Reddit 免费 OAuth（script app），抓 `r/wallstreetbets`、`r/stocks` 提及 + 讨论热度。key 走 config，空则 `supports` false。
- Twitter-X **跳过**（付费），文档记录。

### 3.3 情绪打分
- `social/sentiment/SentimentAnalyzer` 接口（seam，对标 `NewsSearchProvider`）。
  - 默认实现 `LexiconSentimentAnalyzer`：词典法（bullish/bearish 关键词），零依赖、零成本。
  - StockTwits 直接用平台自带标签，跳过本地打分。
  - 预留 LLM/embedding 实现位（未来用现有 `DynamicStreamingChatModel`）。

### 3.4 存储与调度
- `social_post` 表（`SocialPostEntity` + `Repository` + `ResourceKind`，沿用 `DataEntity<String>` 双键模式）。
- `SocialCollectScheduler`（`@Scheduled`，对标 `NewsCollectScheduler`，按 watchlist symbol 抓取落库）。
- config：`market.social.collect.cron`、`market.social.platforms`、各平台 key。

**产出**：每个标的有情绪时间序列 + 讨论热度，独立于新闻。

---

## 阶段四：Agent 集成（让 LLM 用上新数据）

数据落地后，把能力暴露给 advisor。

### 4.1 新增 SocialAdvisorTool
- `agent/tools/SocialAdvisorTool : AdvisorTool`：
  - `@Tool socialSentiment(symbol, n)` → 返回 `SentimentScore`（bullish%/bearish%/样本数/as-of）。
  - `@Tool trendingTickers(n)` → 社交热议榜。
- 新增 `SocialBrief`（对标 `NewsBrief`），`ToolCallResult` 包装。

### 4.2 系统提示词
- `AdvisorSystemPrompt`：在 `<analysis>` 加入「可参考海外行情、海外新闻、社交情绪」，强调**情绪是辅助信号需注明来源与样本数 + as-of**（沿用现有「每个数字标注时间」围栏）。

### 4.3 现有工具自动受益
- `MarketAdvisorTool`（quote/candles）、`NewsAdvisorTool`（news）走 registry，海外源落地后**零改动**自动可用。

---

## 跨阶段：配置与可达性

### 统一 config（`MarketSourceConfigKeys` 新增项）
```
market.source.finnhub.api-key       (默认空 → 自动禁用)
market.source.reddit.client-id/secret
market.social.collect.cron          (默认 0 */60 * * * ?)
market.social.platforms             (默认 stocktwits)
market.news.overseas-enabled        (总开关)
```
> key 为空时 collector `supports*` 返回 false → registry 自然跳过，**优雅降级，不报错**。

### 可达性记录
- 沿用 `.agents/memory/data-source-reachability.md` 习惯，新增源逐一记录可达性、限流、免费档配额、踩坑（如 Bloomberg 跳过原因）。

### 不做（明确取舍）
- ❌ Bloomberg 终端/API、Twitter-X API（付费）。
- ❌ OutboundProxy 配置层（已确认可直连）。
- ❌ 改写现有国内源。

---

## 落地顺序与里程碑

| 里程碑 | 内容 | 验收 |
|--------|------|------|
| M1 | 阶段一 FinnHub + Yahoo 行情 + CRYPTO | `STOCK_US.AAPL`、`CRYPTO.BTC` quote/candle 走原生源；compileKotlin green |
| M2 | 阶段二 FinnHub + Google News + Yahoo 新闻 | `searchNews("Nvidia")` 返回海外新闻；落库去重正常 |
| M3 | 阶段三 SocialPost 抽象 + StockTwits + 情绪打分 + 落库调度 | `social_post` 表有数据，`SocialSentimentQuery` 可读 |
| M4 | 阶段四 SocialAdvisorTool + 提示词 | agent 能回答「AAPL 社交情绪如何」并注明样本数/as-of |

每个里程碑独立编译通过、可单独验证，互不阻塞 caller。
