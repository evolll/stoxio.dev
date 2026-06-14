# Agent System + Market/News/Portfolio Improvement Batch - TODO

## 0. User corrections ✅
- [x] **News dedup = URL only.** 删除 `NewsDedupKey.kt`、`dedup_key` 列、`NewsPersistenceService`。
      `url` 列加 UNIQUE 约束，无 URL 的文章不入库。
- [x] **`market_news_symbol` 改为自增主键.** 去掉 dual-key（ULID resource_id），改为 Long id PK。

## 1. Upstream data-source fixes ✅
- [x] **Index quotes for alphabetic codes.** `ExchangeResolver.resolveSecid` 加 `preferIndex` 参数，
      INDEX 请求优先匹配 UniversalIndex/SecurityType 11/QuoteID 100.*。
- [x] **Tencent INDEX fallback.** `TencentSymbolFormat` 新增国际指数映射
      (NDX→usNDX, SPX→usINX, DJIA→usDJI, IXIC→usIXIC, HSI→hkHSI 等)。
- [x] **Sina news body.** `SinaNewsCollector` fetch 文章页面 `#artibody` 提取正文。
- [x] **Tencent news — removed.** API 已死，删除 TencentNewsCollector/Client/Parser。
- [x] **CLS telegraph — removed.** WAF 拦截，删除 ClsNewsCollector/Client/Parser。
- [x] **EastMoney hk.eastmoney.com.** `HttpClient.Redirect.ALWAYS` 自动跟随重定向解决。
- [x] **SH bond/repo misrouting.** `SecidResolver.chineseStockPrefix` 加 01x/02x/10x-14x/20x 上海范围。
- [x] **RestClient 全局配置.** 完整浏览器指纹 (Chrome 137 UA + sec-ch-ua + Sec-Fetch + redirect)，
      `StringHttpMessageConverter` 默认 UTF-8（修复新浪乱码）。
- [x] **新增人民网/新华网 collector.** 人民网 GENERAL/POLICY/INTERNATIONAL/DOMESTIC，
      新华网 GENERAL/POLICY。各 collector `supports()` 按实际能力声明。

## 2. #11 Frontend + Agent 系统改进（部分完成）
- [x] **Thinking/tool SSE rendering.** `ChatStreamEvent` sealed interface（JSON 格式 SSE），
      `ThinkingBlock.vue` + `ToolCallChip.vue` 组件，`AgentChatView` 流式渲染。
- [x] **助理回复样式.** 去掉气泡，全宽展示，markdown 样式对齐 shadcn 主题变量。
- [x] **历史对话渲染.** `mapHistoryMessage` 遍历 content blocks 渲染。
- [x] **工具参数 @P 注解.** 所有 Agent 工具参数加 name + description。
- [x] **resolveInstrument 返回 canonical id.** `TYPE.code` 格式。
- [x] **E1 symbol split.** code + type badge 分开展示（7 个组件/页面）。
- [x] **E2 chart brush.** 非 compact 模式已原生支持 zoom/pan/drag。
- [x] **Inline chart.** chat 内图表为主，"查看详情"降为小文字链接。

## 2b. Agent 系统修复 ✅
- [x] **reasoning_content 报错.** `returnThinking(true)` + `sendThinking(true)` 配置；
      `DatabaseChatMemoryStore` 从 no-op 改为 Caffeine 缓存。
- [x] **tool_call 孤立行.** 所有 DB 写入延迟到 `onCompleteResponse`，`onError` 只 evict 缓存。
- [x] **tool_call/tool_result id 配对.** `buildLangchainMessages` 中配对并跳过孤立行。
- [x] **ChatTurn 存储模式.** 改为 content blocks（Anthropic 风格），一轮对话存两行
      (user + assistant)，assistant content = 有序 block 数组。
- [x] **content 返回 `{}`.** 加 `jackson-module-kotlin` 依赖 + `findAndAddModules()` +
      Converter 注入 Spring 全局 ObjectMapper。
- [x] **Token 统计.** `ChatMessageMetadata` 列存 inputTokens/outputTokens/totalTokens/model，
      SSE done 事件携带 usage。

## 2c. 前端体验改进
- [x] **配置管理页面.** 表格改为列表卡片，不撑开页面，每项可展开编辑。
- [x] **资讯页面.** 新建 NewsView.vue，分类标签（综合/市场/政策/国际/国内），路由 /news。
- [x] **右侧栏.** Portfolio 加"查看详情"按钮，底部加资讯入口。
- [x] **Navbar 一致性.** 去掉 title prop，所有页面 navbar 完全一致。
- [x] **设置页面.** 去掉卡片包裹，紧凑列表布局，标题在页面内。
- [x] **系统提示词.** 新增 `<analysis>` 段落指导结构化分析。
- [x] **自动滚动.** 用户手动上滚时不强制拉到底，发送新消息重置。
- [x] **历史工具调用.** tool_call + tool_result 配对渲染，ToolCallChip 可展开查看结果。
- [x] **字体大小.** html 基础字体调整为 15px。
- [x] **i18n.** 新增 nav.news, news.subtitle/empty/category.*, common.viewDetails 中英文。
- [x] **后台管理.** Overview/Collection 去卡片改列表，AdminLayout 动态标题，UsersView 修复 enabled/locked/canceled 状态。

## 3. #12 Money type + BigDecimal precision + Instrument ID 统一 ✅

### Instrument ID 命名统一 ✅
- [x] `Instrument.symbol` → `Instrument.code`，新增 `Instrument.id` 计算属性
- [x] `Instrument.market` 字段删除，`InstrumentEntity.market` 列删除
- [x] `InstrumentView` 改为 `id` + `code`
- [x] `resolveInstrument` 返回 canonical id（`TYPE.code` 格式）
- [x] Agent 工具参数统一为单个 `instrumentId`，去掉 `symbol` + `market` 双参数
- [x] `ToolArguments.requireInstrument(instrumentId)` 直接解析 canonical id

### Money type + BigDecimal ✅
- [x] `Money(amount: BigDecimal, currency: String)` + 运算方法（+/-/×/÷/negate/sum）
- [x] `Quote.last/open/high/low` → `Money`，去掉 `Quote.currency`
- [x] `Candle.open/high/low/close` → `Money`
- [x] `DailyChange.close` → `Money`
- [x] persistence: QuoteEntity/CandleEntity → BigDecimal + currency 列
- [x] parsers: 全部构造 `Money.of(value, currency)`
- [x] `ExchangeRateProvider.convert(from: Money, toCurrency, time?)` → 返回 Money（失败返回原值）
- [x] `ExchangeRateProvider.sum(values, toCurrency)` — 多币种求和
- [x] `PortfolioPosition/Summary` → Money 字段
- [x] `PortfolioAnalyzerImpl` 全 BigDecimal 运算
- [x] agent DTOs: String 格式 "CNY1800.00"（`Money.toCompactString()`）
- [x] server views: QuoteView/CandleView/DailyChangeView/PortfolioPositionView/SummaryView/HoldingView
- [x] frontend: Money type + formatMoney 支持 Money|number
- [x] baseline: numeric(20,6) + currency 列

## 4. DB + end-to-end verification ✅
- [x] Drop + recreate local Postgres, Liquibase baseline applies cleanly
- [x] User verified end-to-end functionality

## Notes
- Keep `./gradlew :server:compileKotlin` green per step; `pnpm vue-tsc --noEmit` for frontend steps.
- Follow `.agents/memory/` conventions. Reply to the user in Chinese.
- Agent 工具参数按 provider 动态配置（accumulateToolCallId 等）— 待后续实现。
