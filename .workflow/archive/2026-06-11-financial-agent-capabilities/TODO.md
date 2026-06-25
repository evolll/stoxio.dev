# Financial Agent Capabilities - TODO

## Done

- [x] **统一交易表单** — 买入/卖出切换，POST /portfolio/{instrumentId}/trade，HoldingProvider 收拢为 trade()，内部 lot id 不暴露
- [x] **Portfolio 页面级今日/总体切换** — summary+positions 返回 today/total 嵌套结构，hero 区域联动
- [x] **涨跌日历** — 后端 portfolio_daily_pnl 表 + DailyPnlBackfiller 异步回填 + 前端月历组件（GainLossCalendar）+ market calendar period 聚合
- [x] **Preference 表改 KV** — user_preference 改为 (user_id, pref_key, pref_value)，只存 language/currency/risk_tolerance
- [x] **Directive 持久化** — ContentBlock 新增 directive 类型，AdvisoryService 完成时存入对话历史，前端回放正常渲染
- [x] **Prompt 安全围栏** — 防注入/泄露，意图扩展（问股价→分析+建议），人格一致性
- [x] **中断会话 + 编辑问句** — AbortController cancel 流式 + 用户消息编辑重发
- [x] **Ask bar 上下文** — ChatRequest.context 携带当前页面信息，前端渲染上下文标签，历史回显
- [x] **货币转换 bug** — 所有视图传 currency、Settings 同步 store、后端完整转换
- [x] **PriceChart 去重** — dedup 防 lightweight-charts assertion error
- [x] **trendClass 支持 Money** — hero 数字跟随涨跌变色
- [x] **DateTimePicker** — shadcn Calendar + Popover + 时分秒，替代原生 input
- [x] **搜索类型修复** — SGE/OTCFUND/ETF classify 识别，MktNum 113/114/118 映射
- [x] **SecidResolver fallback** — 期货/SGE 品种 FuturesExchangeResolver 找不到时 fallback 到 ExchangeResolver 动态查
- [x] **EastMoney HttpClient** — 从 JDK HttpClient 换为 Apache HttpClient 5，cookie interceptor，throttle 200ms
- [x] **Deprecated 警告修复** — Jackson 3 asText→asString、Spring 7 messageConverters→configureMessageConverters、Spring Security 7 SecurityExpressionRoot Supplier 构造器、Kotlin 2.5 expression body return
- [x] **Collector 解耦** — EastMoneyMarketCollector 移除 Tencent 引用，新建 TencentMarketCollector (@Order 30) 独立 collector
- [x] **查询策略梳理** — MarketQueryImpl 全链路多源遍历 fallback + DB 优先 K 线 + 报价 DB 兜底
- [x] **SinaSymbolFormat 返回 null** — 不支持的品种不发请求，避免无效 WARN 日志
- [x] **SecidResolver 去特例** — 删除 sgePrefix 硬编码，统一走 ExchangeResolver 动态解析

## Remaining

### 体验改进
- [x] 涨跌日历样式优化 — 内部圆角、period 切换内置、标题 drill-up 选月/年、周/月/年维度独立展示
- [x] 前端变量统一（symbol/id/code 混用清理）— 全栈 symbol→instrumentId 重命名（domain/View/agent tool/前端类型与用法）。规范 id 用 instrumentId/DTO 的 id，裸代码用 code，type 用枚举。新增 identifier-vocabulary.md 记忆。遗留例外：NewsAdvisorTool/MarketNewsQuery 的 symbol 实为裸 code（保留）；前端 watchlist add/remove 路径参数 symbol 暂留。
- [x] 搜索结果分页/滚动加载 — InstrumentDiscovery.search(offset,limit) 分页重载（EastMoney 按 count 取后本地切窗）；MarketController 端点加 offset；marketApi.search 传 offset；前端 lib/useInfiniteScroll.ts（IntersectionObserver）接入搜索浮层 + MarketView。Agent resolveInstrument 也加 offset 翻页。
- [x] 搜索结果落库 + watched 标志位 — instrument 表加 watched 列：调度器只采集 watched=true；WatchlistService.add 置 true；搜索命中 landDiscovered 落 watched=false 供 DB/离线检索；持仓买入时 HoldingProviderImpl 调 markWatched（market 不能依赖 portfolio，故由 portfolio 侧推）。见 instrument-table-watched.md。

### Agent 能力
- [x] Agent 新闻完整信息 Tool（获取新闻正文）— NewsDetailAdvisorTool.newsArticle(id) 返回完整 Markdown 正文；NewsBrief 加 id，列表工具描述提示用 id 取正文。
- [x] Directive 系统重做 — 删除 plot 工具 + DirectiveCollector/SSE directive 事件/directive ContentBlock 整套机制；改为 LLM 在正文写 ```directive {json}``` 围栏，前端 parseMessageSegments 切分正文 + DirectiveRenderer 内联渲染（真内联，零 LLM 工具位/token 成本）。类型：chart/instrument/portfolio/calendar/compare（calendar+compare 为新增，覆盖"Directive 扩展类型"）。字段统一用 instrumentId/instrumentIds（规范 id），新增 lib/instrument.ts splitInstrumentId 共享辅助。新增 identifier-vocabulary.md 记忆。

### 数据源
- [x] EastMoney 封禁检测 — SourceHealthMonitor 断路器，连续失败 3 次标记不可用，5 分钟冷却自动恢复
- [x] 备用数据源 — SinaMarketCollector（A股/港股/美股/ETF/指数/期货 quote + A股/ETF/指数 kline），@Order 自动 fallback
- [x] Mock 数据源移除 — MockMarketDataCollector + MockNewsCollector 删除

### 后续 Phases
- [ ] R3-4 技术指标（MA/EMA/MACD/RSI/KDJ/布林带）
- [ ] R3-5 基本面/财务数据
- [ ] R3-6 价格提醒
- [ ] R3-7 组合风险分析
- [ ] R3-8 每日简报
- [ ] R3-9 加密货币
- [ ] R3-10 资金流向/板块/龙虎榜
