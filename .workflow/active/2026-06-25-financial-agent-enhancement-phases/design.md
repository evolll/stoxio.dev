# Financial Agent 增强设计

> 状态: 核心 Phase A-D 已有实现，Phase E 每日简报延期；剩余生产资格验证
> 范围: `HANDOFF.md` 中的 R3-4 至 R3-8
> 更新日期: 2026-07-19

## 1. 目标

为投资顾问和定时任务提供可靠、结构化的金融分析能力:

- 技术指标: MA、EMA、MACD、RSI、KDJ、布林带。
- 标的事实数据: 估值、盈利能力、营收、利润和基金申购规则。
- 组合风险分析: 波动率、最大回撤、夏普比率、集中度和相关性。
- 更多确定性提醒事件: 价格、基金申购限制、波动率、技术信号和组合风险。
- 保持通用定时 Agent 任务，由 Agent 按用户指令创建；产品化每日简报延期。

Agent 负责解释结构化数据，不能成为市场计算、事件判断或财务数据语义的实现位置。

## 2. 现状

当前实现与剩余状态:

- `CRON + AGENT_RUN` 能运行无界面 Agent 并投递摘要，并保留通用任务运行记录，因此每日简报在技术上已可创建。
- `SYSTEM_MESSAGE` 是默认通道。`PushTaskNotifier` 已实现 `EMAIL`，且邮件失败不会影响站内通知。
- REST 任务请求已接受 `channels`，但任务创建表单与 Agent 的 `schedule_create_task` 入参尚未暴露通道选择，因此邮件尚不是用户可选能力。
- 当前已实现单标的价格阈值、技术指标、波动率、基金申购限制和组合风险相关的结构化查询/事件匹配能力，事件仍遵循一次性任务语义。
- `TechnicalAnalysisQuery`、`InstrumentPerformanceQuery` 和 `InstrumentFactsQuery` 已将技术分析、标的事实和性能结果留在 market 查询边界，缺失数据通过状态表达。
- `PortfolioPerformanceQuery` 统一现金流、历史估值和 FX 语义，组合风险适配该性能快照，避免独立重建第二套历史序列。
- Phase A-D 已有实现和前端/Agent 暴露，但完整生产资格验证仍受测试覆盖和当前工作区无 JDK 影响。
- Phase E 每日简报不做专用产品化，继续使用通用 Agent 定时任务。

剩余任务以 `HANDOFF.md` 为准；已有调度或通知基础设施本身不等同于对应业务项已完成。

## 3. 设计原则

1. 确定性计算置于 LLM 之外。顾问只接收紧凑、带类型的结果并解释投资含义。
2. 领域归属遵循模块边界: market 拥有标的、技术和标的事实数据；portfolio 拥有用户组合风险；agent 拥有任务编排和 Tool；server 拥有 REST 与推送边界。
3. 每个分析结果均携带 `asOf`、数据覆盖、来源或计算基准及告警。缺失数据是一种状态，不能伪造为零。
4. 全程使用规范 `InstrumentId`。API 和 Tool 只接受一个 `instrumentId`，不接受松散的代码加市场字段。
5. 价格和金额在领域边界使用 `Money` 或 `BigDecimal`。比率和百分比使用语义明确的十进制字段。不能把缺失汇率按一比一换算。
6. 所有持久化金额保留上游或交易的原始币种，不存储面向用户的换算金额。读取当前数据时才按用户展示币种换算；历史分析读取时按该历史估值日的汇率换算，换算结果同样不落库。
7. 上游采集不使用事务。抓取、标准化、持久化各自负责；只有纯数据库原子写入使用范围受控的事务。
8. 事件过滤必须廉价、可索引、幂等且独立于 LLM。LLM 可以是命中后的动作，不能充当事件谓词。
9. 通过内聚的查询、计算器、采集器和匹配器角色扩展行为。不得向 `MarketQuery`、`PortfolioAnalyzer` 或调度类塞入无关辅助方法。

## 4. 目标架构

```text
Market collectors -> normalized market data -> Market analysis queries -> Advisor tools
                                           |                         -> Event publishers
Portfolio history + market analysis ------> Portfolio risk query ----> Advisor tools
                                                                       -> Event publishers

Market/portfolio events -> JobEventMatcherRule -> Scheduled task action
                                                     |-> static notification
                                                     |-> headless advisor -> notification channels
```

通用 job 模块不感知 market 或 portfolio 语义。它只按事件类型和路由键定位任务，再将谓词判断委托给注册的 `JobEventMatcherRule`。

## 5. 技术指标

### 5.1 领域契约

在 market API 增加窄职责的 `TechnicalAnalysisQuery`，而不是继续扩张 `MarketQuery`。首版不引入没有独立领域含义的服务层参数集合对象，也不把指标参数开放为随意组合的调用参数。首版指标集和参数由 `TechnicalIndicatorPolicy` 固定，查询只表达业务意图:

- `latest(instrumentId)`: 返回截至最新可用日线的标准技术指标快照。
- `onDate(instrumentId, date)`: 返回指定交易日收盘后的同一标准快照，供事件回放和历史解释使用。

已确认: 首期指标集与参数固定，不从 Controller、前端或 Agent Tool 透传，也不提供用户自定义周期。日线回看窗口和复权基准是查询实现的固定策略。

输出为 `TechnicalAnalysisSnapshot`:

- `instrumentId`、`asOfDate`、`adjustmentBasis`
- 每一类标准指标对应的具名结果类型
- `availableBars`、`requiredBars` 和 `TechnicalAnalysisStatus`
- 历史不足、序列过期或资产类型不支持等告警

指标结果必须使用具体类型。通用字符串到数值的 Map 会削弱 API 演进、校验及 Agent 解读的可靠性。

### 5.2 计算策略

已确认: 技术指标、波动率和风险回放统一使用前复权日线。结果必须标明 `FORWARD_ADJUSTED` 复权基准，因为原始 K 线和复权 K 线不能混用；原始价仅用于展示或未来独立需求。

首版指标支持 `STOCK.CN`、`STOCK.HK` 和 `STOCK.US`。现有 `MarketQuery` 已通过来源注册表按健康状态取得并持久化 K 线，EastMoney 的 `SecidResolver` 覆盖这三个市场，新浪和腾讯为部分市场提供回退。每个指标查询仍以实际取得的前复权日线为准；某标的没有足够的前复权日线时返回 `UNAVAILABLE` 或 `INSUFFICIENT_HISTORY`，不能因某个 Collector 宣称支持而假定可计算。基金、ETF、指数和其他资产类型待其复权与公司行为语义分别验证后再启用。

| 指标 | 默认参数 | 最小可用 K 线数 |
|---|---|---:|
| MA | 5、10、20、60 | 最大周期 |
| EMA | 5、10、20、60 | 最大周期 |
| MACD | 12、26、9 | 26 加信号线预热期 |
| RSI | 6、14、24 | 最大周期加 1 |
| KDJ | 9、3、3 | 9 加平滑预热期 |
| 布林带 | 20、2 | 20 |

计算器只接受按日期升序排列的 K 线，未达到预热要求时不返回数值。必须定义并测试下列边界:

- 空数据、重复日期、非单调日期和币种不一致输入。
- 基于收益率的计算中，前收为零或缺失。
- RSI 无下跌或无上涨。
- 平价序列与布林带标准差为零。
- KDJ 的最高价等于最低价。
- 交易日内仍会变化的当日 K 线。

计算对象必须是纯计算，并以固定 K 线样本做单元测试。`TechnicalAnalysisQueryImpl` 只负责日期窗口和市场读取，不包含指标公式。

### 5.3 数据访问与 Agent 暴露

分析查询至少读取最大预热期加受限展示窗口。首版保留 260 个交易日，使 MA60、MACD、波动率和后续相关性具备共同的可用历史。

复用现有存储优先的 K 线路径。缓存只保存成功快照，键包含规范标的 ID、固定复权基准、`TechnicalIndicatorPolicy` 版本和最新 K 线日期。采集失败必须以不可用或过期状态呈现，不得缓存失败。

在 `MarketAdvisorTool` 增加 `market_get_technical_analysis`。Tool 返回紧凑快照，不能让 LLM 从收盘价自行重算公式。

### 5.4 标的详情页

技术指标不是仅供 Agent 调用的数据，应直接展示在 `InstrumentView`。新增 REST 子资源 `GET /api/v1/instruments/{instrumentId}/technical-indicators`，由 server 依赖 `TechnicalAnalysisQuery` 映射为 View；Controller 不读取 K 线 Repository，也不重复计算任何指标。

前端采用以下边界，保持路由页面为组合层:

| 单元 | 职责 | 数据契约 |
|---|---|---|
| `useInstrumentTechnicalAnalysis` | 根据 `instrumentId` 获取、刷新并暴露快照状态 | 返回只读 `snapshot`、`loading`、`error` 和 `reload`。 |
| `TechnicalIndicatorPanel` | 渲染指标值、状态和解释性标签 | 输入 `snapshot` 与 `loading`，不自行请求数据。 |
| `InstrumentView` | 组合行情图、指标面板、持仓和其他标的区块 | 将规范 `instrumentId` 传给 composable，不持有指标计算状态。 |

面板按趋势、动量和波动三个紧凑区块展示: MA/EMA 与现价关系，MACD/RSI/KDJ 的当前状态，以及布林上中下轨和价格位置。数据不足、序列过期或不支持时显示状态说明，不展示零值占位。K 线图继续负责历史可视化，指标面板不重复绘制第二张图。

## 6. Agent 查询 Tool 与 LLM 返回契约

### 6.1 设计准则

Tool 返回不是 REST DTO 的镜像，而是面向模型下一步决策的事实包。`ToolCallResult` 保持现有成功或错误二选一信封；成功 `data` 内的每个读模型应尽量回答五个问题:

1. 数据描述的对象和时间是什么。
2. 数值的单位、币种、复权或计算基准是什么。
3. 数据是否完整、实时或可用。
4. 模型应使用的结论性数值是什么。
5. 需要更多细节时，应调用哪个专用 Tool。

禁止以 `"N/A"`、空字符串或零值表示不可用。统一以具名 `status`、`asOf` 和可选 `warning` 表达可用性。价格和金额仍使用 `Money.toCompactString()`，使 LLM 看到如 `CNY1800.00` 的币种明确值；时间使用 ISO-8601 文本。

### 6.2 当前查询 Tool 梳理

| 领域 | 当前 Tool | 问题 | 设计动作 |
|---|---|---|---|
| 标的解析 | `market_resolve_instrument` | 返回规范 ID、类型、区域和名称，语义清楚。 | 保留。 |
| 最新行情 | `market_get_quote` | `QuoteBrief` 丢失行情时间；无数据时返回 `N/A` 加 `0.0`，模型可能将零涨跌当成事实。 | 保留名称，返回 `QuoteSnapshot`，包含 `instrumentId`、名称、原始币种价格、涨跌幅和 `observedAt`；不可用时返回 Tool 错误。 |
| 日收盘价 | `market_get_daily_closes` | 原始 30 个收盘价缺少窗口、复权基准和区间结论；与技术指标职责重叠。 | 由价格区间摘要替代。 |
| 涨跌日历 | `market_get_gain_loss_calendar` | 原始 120 个逐日涨跌是 UI 热力图数据，缺少区间起止、收盘价、极值和数据质量。 | 从 Agent Tool 移除，前端 REST 日历保留。 |
| 指定日收盘价 | `market_get_close_on_date` | 仅返回数字字符串，缺少标的、日期、币种和复权基准。 | 保留，返回 `HistoricalClose`。 |
| 标的 profile | `market_get_instrument_profile` | 有类型 payload、有效日期和标的 ID，方向正确。 | 保留；为缺失 profile 使用 Tool 错误，不用空 payload。 |
| 标的事实 | 无 | 顾问无法取得带来源、新鲜度和明确语义的估值、财务报告或基金申购规则。 | 新增统一的 `market_get_instrument_facts`。 |
| 宏观最新值 | `macro_get_latest` | 以成功结果中的 `N/A`、空周期、空单位表示缺失，且缺少区域。 | 返回带 `region`、`asOf`、`status` 的 `MacroSnapshot`。 |
| 宏观历史 | `macro_get_history` | 原始点序列合理，但缺少整体窗口与最新值。 | 返回 `MacroHistorySnapshot`，含 `from`、`to`、`count`、`unit` 和 `points`。 |
| 持仓与汇总 | `portfolio_list_holdings`、`portfolio_get_summary` | 持仓缺少市值和金额 P/L，汇总缺少百分比、估值状态和 `asOf`。 | 保留名称，分别返回 `PortfolioHoldingsSnapshot` 和 `PortfolioSummarySnapshot`。 |
| 新闻 | `news_list_*`、`news_get_article` | 目录和分段正文边界清楚；列表缺少类别或标的关联时不利于归因。 | 保留，列表补充 `category`、关联标的和摘要可用状态。 |
| 交易记录 | `portfolio_list_trades` | 金额、状态、成交来源和时间已较清楚。 | 保留，必要时增加标的名称，不改变过滤语义。 |

### 6.3 市场价格查询收敛

以以下三个价格查询 Tool 覆盖价格分析需要，避免把 JSON 数组直接交给模型做统计:

- `market_get_quote(instrumentId)`: 最新行情快照。
- `market_get_price_range(instrumentId, startDate, endDate)`: 返回 `PriceRange`，含实际起止交易日、交易日数量、首末收盘价、区间涨跌幅、最高/最低收盘价及日期和复权基准。日期为直接参数，不使用包装请求对象。
- `market_get_close_on_date(instrumentId, date)`: 返回 `HistoricalClose`，含标的、请求日期和原始币种收盘价。

`market_get_technical_analysis(instrumentId)` 返回标准 `TechnicalAnalysisSnapshot`。若用户需要指标公式或完整原始 K 线，顾问应说明数据范围，并通过专用市场能力取数，而不是复用日历 Tool。

### 6.4 LLM 可读结果示例

价格区间结果应接近下列形状，而不是一串裸收盘价:

```json
{
  "instrumentId": "STOCK.CN.600519",
  "fromDate": "2026-06-01",
  "toDate": "2026-06-30",
  "tradingDays": 21,
  "firstClose": "CNY1500.00",
  "lastClose": "CNY1560.00",
  "periodChangePercent": 4.0,
  "highestClose": "CNY1580.00",
  "lowestClose": "CNY1480.00",
  "adjustmentBasis": "FORWARD_ADJUSTED",
  "asOf": "2026-06-30",
  "status": "AVAILABLE"
}
```

字段名、单位与状态使模型无需猜测数组顺序、价格币种或空值含义。示例仅说明序列化形状，不是新的通用请求对象。

### 6.5 前端涨跌日历

`GET /api/v1/instruments/{instrumentId}/calendar` 是标的页热力图的数据接口，不应复用为 Agent 分析 Tool。保留该资源路径，但将当前以 `DailyChange` 表达所有粒度的返回替换为 `CalendarBucket`。每个 bucket 包含:

- `period`: `DAY`、`WEEK`、`MONTH` 或 `YEAR`
- `startDate` 和 `endDate`: 真实覆盖的交易日期，而不是仅以周一或月初代替整个区间
- `close`: 区间最后一个交易日收盘价
- `changePercent`: 区间复合涨跌幅
- `tradingDays`、`currency` 和 `status`

日维度的 `startDate` 与 `endDate` 相同。周、月、年聚合必须由 `CalendarAggregator` 用首个有效交易日和最后一个有效交易日计算复合收益，不能把每日百分比简单相加。此调整与前端在同一变更中完成，不保留语义不一致的兼容响应。

前端将日历数据装载从 `InstrumentView` 移至 `useInstrumentCalendar(instrumentId)`。该 composable 是 period、可见时间窗、bucket Map、加载状态和请求失效保护的唯一数据源；`GainLossCalendar` 仅接收 entries、currency 和 `v-model:period`，通过 `navigate` 事件上报所需日期窗。组件内部只使用 `computed` 派生日期格、周行、月格和年格，不在模板内排序或计算聚合值。

`DailyReturnSeries` 是 market API 的共享值对象，统一定义前复权收盘价、相邻有效交易日收益率和日期对齐规则。`CalendarAggregator`、已实现波动率事件和 `PortfolioRiskAnalyzer` 都消费该序列，不各自从 K 线重新计算收益率。年化仍由 portfolio 风险策略负责，因为它依赖用户组合中的市场日历。

## 7. 标的事实数据

### 7.1 概念划分

标的事实存在三种不同时间语义，不能存为一个无差别的 profile:

- `ValuationFact`: 时点 PE、PB、市值，以及生成快照时使用的行情时间。
- `FinancialReportFact`: 期间营收、净利润、ROE 和报告增长指标，携带 `reportPeriod`、`publishedAt` 和报表币种。
- `FundSubscriptionRuleFact`: 特定销售渠道的申购可用状态和日累计限额，携带规则变更时点和渠道标识。

负 PE/PB 或未定义估值以显式可用状态，或带原因的可空指标表示，绝不能转换为零。

### 7.2 采集与存储

在 market API 定义标准化标的数据采集角色，在 market service 以数据源命名实现适配器。源解析留在带源名称的 Collector 内，标准化对象不能泄漏上游字段名。网络采集在事务外进行；解析与校验成功后才写入标准化快照。已确认: 已验证来源可在生产中使用；部署持续监控可达性、稳定性和使用条款，且任一市场或来源故障只能独立降级。

当前仓库尚无标的事实采集器。AKShare 是端点、字段语义和覆盖范围的调研参考，不是生产依赖。生产服务直接实现 Java/Kotlin Collector，复用现有 `RestClient`、来源健康检查、限流和回退模式；不引入 Python 运行时，也不把 AKShare 的不稳定 HTML/JS 解析逻辑带入领域层。

### 7.3 已确认的数据源与覆盖

下表的“实测”仅表示 2026-07-11 在当前网络环境成功取得样本和关键字段，不代表长期 SLA、商业授权或全部证券均可用。首版以同一套类型化契约覆盖 A、港、美股票，按来源健康状态独立降级，而不因某一市场失败阻塞其他市场。

| 标的范围 | 数据 | 主源 | 备源或交叉核验 | 已确认的样本与字段 | 首版结论 |
|---|---|---|---|---|---|
| `STOCK.CN` | 报告期核心指标 | EastMoney `RPT_F10_FINANCE_MAINFINADATA` | EastMoney `RPT_DMSK_FN_INCOME`；Sina `CompanyFinanceService.getFinanceReport2022`；CNInfo 公告核验 | `600519.SH`、`000001.SZ`、`300750.SZ`、`688981.SH`、`920002.BJ` 均返回报告日、公告日、币种及核心指标；利润表返回营收、归母净利润 | 支持沪深主板、创业板、科创板、北交所。 |
| `STOCK.CN` | PE(TTM)、PB、市值 | EastMoney 行情详情 | 百度股市通 `gushitong.baidu.com/opendata`, `market=ab` | EastMoney 支持当前快照；百度端点返回时可提供带日期的回退快照 | 支持，按源返回的交易日建快照。 |
| `STOCK.HK` | 报告期核心指标 | EastMoney `RPT_HKF10_FN_MAININDICATOR` | 无 | `00700.HK` 返回营收、归母净利润、毛利率、ROE 和 `HKD`，但没有可信披露时间 | 不落库，不能将报告期或采集时间伪造为 `observed_at`；待取得带披露时间的来源后启用。 |
| `STOCK.HK` | PE(TTM)、PB、市值 | EastMoney 行情详情 | 百度股市通 `finance.baidu.com/opendata`, `market=hk` | EastMoney 支持当前快照；百度端点可能受限流或反自动化策略影响 | 支持，按源返回的交易日建快照。 |
| `STOCK.US` | 报告期核心指标 | EastMoney `RPT_USF10_FN_GMAININDICATOR`，先由 `RPT_USF10_INFO_ORGPROFILE` 映射 ticker 到 `SECUCODE` | SEC XBRL `companyfacts` 作为后续权威核验 | `AAPL -> AAPL.O` 映射及年报的营收、净利润、ROE、公告日和 `USD` 均实测返回 | 支持，但代码映射必须单独缓存和监控。 |
| `STOCK.US` | PE(TTM)、PB、市值 | EastMoney 行情详情 | 百度股市通 `gushitong.baidu.com/opendata`, `market=us` | EastMoney 支持当前快照；百度端点会受网络策略影响 | 支持，按源返回的交易日建快照。 |
| `FUND.CN` | 申购状态与日累计申购限额 | 天天基金 `fundf10.eastmoney.com/jjfl_{code}.html` | 无 | `015641` 页面实测有“申购状态”“赎回状态”“日累计申购限额” | 仅支持天天基金渠道的交易规则，不宣称全渠道或基金公司官方状态。 |

AKShare `1.18.64`（调研提交 `fcdbf25aa864a218c54864c3f6ab6a2ed19cce28`）确认的上游映射如下:

- A、港、美股的财务报告和核心指标分别来自 EastMoney 数据中心；A 股另有 Sina 财务摘要，A 股公告可查询 CNInfo。
- A、港、美股的 PE(TTM)、PB、市值优先使用 EastMoney 行情详情；百度股市通的 `opendata` 端点作为同范围回退，港股使用 `finance.baidu.com`，A/美股使用 `gushitong.baidu.com`。
- A 股的日、周、月 K 线来自 EastMoney `push2his`，支持不复权、前复权和后复权。技术指标应基于项目已标准化的 K 线自行计算；AKShare 的同花顺“技术选股”是筛选页数据，依赖 HTML/JS 令牌，既不提供稳定的单标的 MA/EMA/MACD/RSI/KDJ/布林带契约，也不应作为本项目指标源。
- 基金的交易规则来自天天基金 HTML 页面；AKShare 能解析申购状态和日累计申购限额。该页面代表天天基金销售渠道，不能替代基金合同、基金公司公告或其他代销渠道。

已确认: CNInfo 是 A 股财报披露与更正事件源，复用现有公告采集能力取得公告 ID、披露时间和附件链接，用于确定 `observed_at`、更正识别和公告提醒；不解析 PDF 为财务指标，也不作为数值主源。仓库已有 SEC CIK 解析和限流客户端可复用，但正式 `companyfacts` 调用必须配置真实可识别的 `User-Agent` 并在部署环境验证权限后才可作为美股核验源。来源不可达、字段不稳定、时间过期或许可不适用时，Collector 必须返回不可用状态，绝不能写入零值或伪造快照。

首版只新增一张内部表 `instrument_snapshot`，由 Liquibase 创建，不作为对外资源返回。相比 `instrument_fundamental_snapshot`，此名称能在不增表的前提下容纳基金申购规则，同时不会把交易限制错误地归类为基本面。表只保留查询、排序或去重所需字段:

- `id`: 内部 `Long` 主键。
- `instrument_id`: 规范标的 ID。
- `data_type`: `VALUATION`、`FINANCIAL_REPORT` 或 `FUND_SUBSCRIPTION_RULE`，用于查询和索引。
- `observed_at`: 上游数据事件时点。估值使用源行情时点；财报使用公告/披露时点；基金规则使用规则变化时点。
- `payload`: JSON 对象，包含来源、源版本、报告期、指标、金额币种、限额和其他不参与筛选的字段。
- 审计字段 `created_at`、`updated_at`: `created_at` 是该数据首次成功采集并落库的时点，不替代上游数据事件时间。

唯一约束为 `(instrument_id, data_type, observed_at)`，其索引同时支持按标的、类型和时间读取最新数据。每个语义观测时点仅保存优先级选择的一份数据，来源改用时只更新同一快照的 `payload`，不会产生主源与备源的平行重复行。最新估值、报告历史和当前基金规则都只依赖该索引查询；报告期、来源、PE/PB、营收、净利润、ROE 和限额从 `payload` 读取。新增指标、市场或来源时不增加新表或宽表字段，也不采用自由键值 EAV 结构。

`payload` 以 `data_type` 区分为三个有类型对象，而不是自由键值 Map。其落库 JSON 形状如下:

```json
{
  "source": "baidu",
  "metrics": {
    "peTtm": 18.42,
    "pb": 2.16,
    "marketCapitalization": {"amount": "123456789.00", "currency": "CNY"}
  },
  "sourceRevision": "..."
}
```

```json
{
  "source": "eastmoney",
  "reportPeriod": "2026-03-31",
  "metrics": {
    "revenue": {"amount": "123456789.00", "currency": "CNY"},
    "netProfit": {"amount": "12345678.00", "currency": "CNY"},
    "roePercent": 12.4,
    "revenueYearOverYearPercent": 8.1
  },
  "sourceRevision": "..."
}
```

```json
{
  "source": "eastmoney_fund",
  "channel": "EASTMONEY",
  "purchaseAvailability": "OPEN",
  "dailyPurchaseLimit": null,
  "dailyPurchaseLimitStatus": "UNLIMITED",
  "sourceRevision": "..."
}
```

`observed_at` 已保存估值行情事件、财报披露事件或基金规则变更事件，因此 payload 不重复保存披露时间。财报报告期、指标、金额币种、来源和源版本不参与索引，全部随类型化 payload 演进。`dailyPurchaseLimit` 为 `null` 时必须由 `dailyPurchaseLimitStatus` 区分“无限额”和“未知”，不能以零表示。

首版只标准化业务直接需要的字段: 估值的 `peTtm`、`pb`、`marketCapitalization`，以及财报的 `revenue`、`netProfit`、`roePercent`、`revenueYearOverYearPercent`、`netProfitYearOverYearPercent` 和可选 `grossMarginPercent`。三大报表的完整明细不写入首版 payload；当明确存在查询需求时，再通过新增类型化字段扩展，而不是先存储上游所有字段。

Collector 按标的范围和数据类型选择来源。主源返回后校验标的映射、报告期、公告日、币种、数值范围和核心指标；校验失败才尝试备源。备源不能覆盖已验证主源的有效数据，CNInfo 只校验披露时间差异。财报更正以新的披露事件时间写入新快照；读取最近报告时按 payload 的 `reportPeriod` 去重并选择 `observed_at` 最新的版本。基金规则先与最新 `FUND_SUBSCRIPTION_RULE` 的规范化内容比较，未变化时不写入也不发布变更事件；变化后才生成新快照并发布事件。同一 `(instrument_id, data_type, observed_at)` 的重采集仅在 `sourceRevision` 或 payload 变化时更新。

已确认: `reportCount > 1` 时，财报按披露事件时间倒序选择最近 N 个不同 `reportPeriod`；同一财年同时存在年报与 Q4/累计口径时只保留正式年报。每条事实返回 `reportPeriod`、`reportType` 和披露时点。

每个来源进入生产前都必须通过同一技术准入门槛: 覆盖表中至少一个真实样本，固定响应样本解析测试，目标部署环境的健康检查和限流测试，以及字段/日期/币种校验。使用条款持续由运营维护；没有通过技术门槛的来源只保留为禁用的候选实现，不能参加自动回退。

采集策略以数据语义而非固定高频轮询决定。估值在各市场收盘并经过缓冲期后采集一次，默认缓冲为 A/HK 市场 15 分钟、US 市场 30 分钟。财报由披露公告或来源报告期变更事件触发采集；为处理遗漏和来源延迟，仅在各市场工作日执行每日一次的兜底增量扫描，不按 6 小时轮询。基金申购规则在每个交易日开盘前采集一次。上述缓冲期和运行时刻属于部署配置，不新增数据库表。

保留策略只作用于 `instrument_snapshot`，不影响现有 K 线、交易或组合历史。`FINANCIAL_REPORT` 永久保留，以支持更正追溯和跨期比较；`VALUATION` 保留两年；`FUND_SUBSCRIPTION_RULE` 保留一年。清理任务按 `observed_at` 删除过期记录，不能删除当前每种数据类型的唯一最新记录；任何删除均不改变已生成的任务运行或用户通知。

### 7.4 查询与 Agent 暴露

在 market API 增加统一的 `InstrumentFactsQuery`，只提供 `facts(instrumentId, reportCount)`。它不按标的类型拒绝调用，也不为每个资产类别开独立查询；`reportCount` 是直接参数，默认 `1`、最大 `8`。返回 `InstrumentFactsSnapshot`:

- `instrumentId`、`generatedAt`、`status`、可选 `warning` 和 `facts`。
- `facts` 是有类型的事实条目列表：`ValuationFact`、`FinancialReportFact`、`FundSubscriptionRuleFact`。每个条目自行携带 `type`、`asOf`、`source`、`status`、可选 `warning` 与其类型化数据；默认只返回最新财报，趋势分析时可将 `reportCount` 提高至最多 8 期，不增加服务层请求对象或分页契约。
- 标的仅返回适用且可用的条目。股票可返回估值和报告；`FUND.CN` 可返回渠道标记的申购规则；不适用类型不返回空对象、`N/A` 或零值。
- 当所有事实都不适用、不可用或过期时，返回空 `facts` 和统一的 `UNAVAILABLE` 或 `STALE` 状态，使调用方区分“没有事实”与“请求成功但数值为零”。

Agent 只暴露 `market_get_instrument_facts(instrumentId, reportCount)`，直接返回同一快照。默认 `reportCount=1`，仅在趋势分析时提高；这样模型按条目 `type` 解释数据，不会把基金交易规则误称为股票基本面，也不会为了不同标的猜测应调用哪个专用 Tool。

`InstrumentFactsQuery` 只统一上游采集的标的事实，不吸收所有 market 能力。`TechnicalAnalysisQuery` 仍负责基于 K 线的确定性计算，`PortfolioRiskAnalyzer` 仍负责用户组合计算；二者具有不同的数据输入、时间语义和所有权，不是按标的类型拆分的重复入口。

## 8. 组合风险分析

### 8.1 归属与输出

在 portfolio API 增加 `PortfolioRiskAnalyzer`，并在 portfolio service 实现。它是用户特定能力，不能放在 market 或 agent 模块。

`PortfolioRiskSnapshot` 包含:

- 分析结束日期、固定 252 个有效交易日回看期和有效样本数
- 年化波动率、最大回撤和夏普比率
- 配置权重和集中度指标
- 成对相关性及共同样本数
- 每个指标的数据质量状态和告警

已确认: 首期“主要风险贡献者”只包括期末权重最大的前三个集中度贡献者，以及最大回撤区间累计损失最大的前三个回撤贡献者；不计算协方差边际风险归因，避免将简单权重误称为波动率贡献。

风险指标是读模型，任何风险计算都不能修改持仓、关注列表或采集标记。

已确认: 不新增技术指标快照表、组合风险快照表或换算金额表。技术指标和风险结果只在内存中按输入依赖做短期缓存；持久化边界仅包括既有的原始行情、`portfolio_daily_pnl` 原始币种日度事实、新增 `instrument_snapshot` 上游事实，以及既有任务运行与会话记录。

### 8.2 历史重建

风险计算从交易记录重建每日历史持仓数量，再用日线和历史汇率对每个日期估值，避免用今日权重套用过去收益。已确认: 持仓、交易、行情和财务金额始终以原始币种持久化；风险查询以用户的 `PreferenceKeys.CURRENCY` 为展示和计算币种，未设置时使用 `CNY`。当前结果读取时用最新汇率换算，历史风险路径读取时仅用相应估值日汇率换算，任何换算结果都不落库。

首版使用日频数据，固定回看最近 252 个有效交易日，且仅采用可完整估值的日期。已确认: 首期风险分析支持股票、ETF、基金和现金；现金以零收益计入组合价值，但不进入相关性矩阵。年化波动率、最大回撤、夏普和任意两标的相关性均至少需要 60 个有效日收益或共同样本；未达到时返回 `INSUFFICIENT_HISTORY`。当某持仓缺价、历史汇率不可用或共同日期不足时，返回部分数据状态。

年化必须是明确策略，并区分连续市场与股票交易日历。已确认: 首期夏普比率以 `0%` 无风险利率计算，并在结果元数据中写入 `riskFreeRate=0` 和 `riskFreeRateSource=ASSUMED_ZERO`；后续再引入可配置或外部 Provider。

### 8.3 Agent 暴露

增加 `portfolio_get_risk_analysis`。响应提供指标值、权重、主要风险贡献者和告警，使顾问无需从持仓列表临时重算集中度或回撤。

## 9. 事件触发模型

### 9.1 重构边界

当前扁平的 `TaskTrigger` 足以表达价格阈值，但不适合承载彼此独立的事件配置。新增事件种类前，应在定时任务 API 背后引入有类型的事件条件模型。已有持久化价格触发器通过兼容适配器读取或迁移。

每个条件提供:

- `eventType` 和可索引路由键
- 有类型的匹配器配置
- 校验规则和可读摘要

首版所有事件均使用既有的一次性语义: 命中后任务完成。`scheduled_agent_task` 不改表，事件配置继续存放在现有 `trigger` JSON，并由 `ScheduledAgentTaskJobScheduleFactory` 映射到通用 `JobEventMatcher` 与 `JobRuleConfig`。Matcher 保持无状态，并能承受并发事件投递。

事件任务从创建完成后开始监听。创建界面可展示当前条件预览，但不得因预览或创建时条件已满足而生成任务运行；只有任务创建后发布的领域事件才可命中 matcher。价格阈值继续遵循现有语义，即下一次行情更新满足条件时触发。

已确认: 首版所有事件只触发一次。`REARM_AFTER_RECOVERY`、恢复后再次提醒和冷却时间不是首版范围，作为后续产品待办记录；只有明确确认重复提醒行为，且无法由既有 `last_fired_at` 与一次性任务语义表达时，才设计最小持久化状态。在此之前不增加 `event_state` 列或状态表。

已确认: 一次性事件任务的动作失败后进入终态 `FAILED`，不自动重试，以避免重复 Agent 行动或通知；失败执行记录保留，用户可显式重新启用或新建任务。邮件单通道失败不构成任务动作失败，因为站内记录仍保留。

### 9.2 首批事件种类

| 事件种类 | 发布者 | 匹配器输入 | 说明 |
|---|---|---|---|
| 价格阈值 | 行情更新 | 标的原始币种的 `Money` 价格和阈值 | 首期只比较原始币种，不受实时汇率变化影响。 |
| 日涨跌幅 | 日线收盘 | 收盘到收盘的变动百分比 | 仅在完成日线后触发。 |
| 技术信号 | 日线收盘 | 有类型的技术指标快照 | 包含 MA/EMA 交叉、MACD 交叉、RSI 区间和布林突破。 |
| 已实现波动率 | 日线收盘 | 滚动收益率序列 | 与风险分析使用相同计算策略。 |
| 基金申购限制 | 交易限制刷新 | 新旧标准化限制 | 本设计中的“限购”指基金申购限制。 |
| 组合风险阈值 | 组合估值刷新 | 风险快照 | 例如集中度、回撤或波动率超过用户阈值。 |

已确认: 首期“限购”只指基金申购限制。股票涨跌停提醒延期；未来必须在设计市场特定涨跌停规则及前收基准后，作为独立的价格限制条件实现，不能与基金申购限制混为一谈。

已确认: 价格阈值以标的原始币种 `Money` 保存和比较。汇率敏感的换算价值提醒需要同时响应标的报价与汇率变化，作为后续独立事件设计；不得在创建任务时冻结汇率并声称会考虑汇率影响。

已确认: 价格阈值采用无状态 `GTE/LTE` 条件。任务创建后的第一条满足条件的行情更新即可触发，不要求上一条价格位于阈值另一侧；对外名称使用“价格阈值”，不称为“价格穿越”。

已确认: 组合风险提醒没有自动生效的全局阈值。创建集中度、回撤或波动率提醒时，用户或 Agent 必须在明确用户风险偏好后指定阈值；系统只可提供预设建议，不能自动创建任务。

### 9.3 投递语义

仅在源数据已持久化，或完整内存快照已形成后发布领域事件。标的事件使用规范标的 ID 作为事件键，组合事件使用用户 ID。这保持 job 调度器的索引查询能力。

已确认: 日线驱动事件按标的市场独立处理。仅在该市场收盘后的缓冲期取得最终日线并成功持久化后，才发布带 `marketRegion` 和 `asOfDate` 的事件；休市日和盘中数据不参与日线指标、波动或风险阈值判断。

事件 matcher 只决定任务是否触发。任务动作仍是 `STATIC_NOTIFY` 或 `AGENT_RUN`，因此同一个确定性条件既可发送简单提醒，也可触发进一步分析。所有任务运行都保留通道投递结果用于审计。

## 10. 每日简报延期与邮件投递

### 10.1 每日简报

产品化每日简报延期，不在当前阶段新增 `DailyBriefDefinition`、创建表单、上下文组合器、专用结果页、表或邮件模板。现有 `CRON + AGENT_RUN`、任务运行记录和会话记录保持不变；用户需要周期性分析时，由 Agent 使用现有定时任务能力按请求创建。已确认: 用户明确表达周期性意图并给出或接受调度、内容和投递方式后，Agent 可直接创建任务并在聊天中回显任务摘要；一般投资讨论不得静默创建后台任务。

### 10.2 可选邮件

`EMAIL` 已在 server 推送边界可用。完善用户路径的工作为:

1. 在任务表单增加投递通道选择器，默认 `SYSTEM_MESSAGE`。
2. 在 Agent Tool 任务请求加入 `DeliverySpec`，使聊天创建的提醒和周期性任务也能选择邮件。
3. 在 API 边界校验允许的通道名称；邮件配置禁用时明确反馈，不能让用户误以为会投递。
4. 即使选择邮件，站内通知仍是持久记录。
5. 在 server/push 边界渲染专用任务邮件正文。首版包含标题、简短摘要、时间、告警和会话链接，不能泄露完整内部 Tool 轨迹。

已确认: `EMAIL` 是额外投递通道，站内通知始终作为任务结果和审计记录保留。邮件失败按通道记录，不得使任务运行失败，也不得抑制站内通知。

## 11. 实施阶段

### Phase A: 契约与投递缺口

- 增加有类型的分析和事件条件 API 契约，不改变已有任务行为。
- 统一 Agent Tool 的可用性、时间、单位和告警字段，移除以 `N/A`、空字符串或零值表示缺失的成功返回。
- 将标的日历改为 `CalendarBucket`，并以 `useInstrumentCalendar` 和受控 `GainLossCalendar` 完成前端契约迁移。
- 复用通用 Job 的事件路由和 matcher，为新增一次性事件提供有类型条件配置，并保留既有价格提醒兼容行为。
- 增加投递通道校验和用户可见的通道选择。
- 扩展聊天任务创建以传递 `DeliverySpec`。
- 覆盖默认站内投递、可选邮件、邮件禁用和单通道失败隔离测试。

### Phase B: 技术分析与市场提醒

- 实现纯指标计算器和 `TechnicalAnalysisQuery`。
- 增加 `market_get_technical_analysis`、`market_get_price_range` 和结构化 Agent 返回，移除原始日收盘价与涨跌日历 Tool。
- 在标的详情页增加 `TechnicalIndicatorPanel` 与 `useInstrumentTechnicalAnalysis`，并完成数值样本测试。
- 增加完成日线后的技术信号和已实现波动率事件。
- 保持已有价格阈值提醒兼容。

### Phase C: 标的事实数据与申购限制事件

- 为 A、港、美股票实现 EastMoney 估值与百度估值回退；为 A、美股票实现带披露时间的 EastMoney 核心指标。CNInfo 保持 A 股披露与更正核验来源，不作为财务数值回退源。按市场、数据类型和来源独立健康降级，任一市场异常不阻塞其他市场。
- 创建唯一的 `instrument_snapshot`，实现类型化 payload、标准化存储、新鲜度状态、统一的 `InstrumentFactsQuery` 与 `market_get_instrument_facts`。
- 从天天基金刷新 `FUND.CN` 的标准化交易规则，明确标记渠道范围；仅在规则变化后写入快照并发布申购限制变更事件。

### Phase D: 组合风险与风险提醒

- 实现历史持仓重建、估值时间线和风险计算。
- 增加风险 Tool 及明确的数据质量状态。
- 发布组合风险事件，并支持静态或无界面分析动作。

### Phase E: 延期的每日简报

- 不在当前实施。继续使用 Agent 创建的通用定时任务满足周期性分析需求。
- 当出现固定模板、多区块预览、编辑版本或专用投递体验的明确需求时，再单独立项设计。

## 12. 兼容性与迁移

- 既有定时任务保留原触发器、动作、投递、状态、运行历史和外部资源 ID。
- 已有价格提醒继续有效，并继续按规范标的 ID 路由。
- 任何任务触发器模式变更使用带版本的 JSON Converter 或显式迁移，不能静默重释旧阈值。
- 新增对外实体遵循双标识规则。跨实体引用使用 `resourceId`，不使用内部数字 ID。
- REST 保持在 `/api/v1` 下并使用资源导向路径。Agent Tool 名称保持显式 snake_case 能力名称。

## 13. 验证矩阵

| 领域 | 必需验证 |
|---|---|
| 指标 | 固定样本计算、预热边界、K 线缺失或过期状态、复权基准覆盖。 |
| 标的事实 | A、港、美的代码映射和固定解析样本、估值日期与行情日期差异、幂等存储、报告期与披露时间语义、财报更正版本选择、估值不可用状态、来源健康/限流/许可开关。 |
| 基金申购限制 | 天天基金渠道语义、开放/暂停/未知、有限额/无限额/未知、规则未变不写入不发事件、规则变化的事件内容。 |
| 风险 | 历史数量重建、汇率缺失行为、日期对齐、相关性最小样本、年化策略。 |
| 事件 | 路由键查询、创建时仅预览不触发、创建后事件才可命中、匹配器正确性、一次性成功/失败终态、并发重复投递防护。 |
| Tool 与日历 | 无可用性伪值、金额和时间语义、价格区间计算、日历 bucket 起止日期、组件加载失效保护。 |
| 投递 | 站内默认、邮件选择、邮件禁用结果、独立通道失败、运行结果持久化。 |
| 定时任务 | Agent 创建的 `CRON + AGENT_RUN`、时区调度、会话链接和通道投递。 |

每阶段运行聚焦模块测试，再执行 `./gradlew compileKotlin` 和受影响测试集。前端改动必须完成类型检查和任务创建流程验证。上游 HTTP 调用不得被 `@Transactional` 包裹。

## 14. 后续扩展

以下事项不阻塞当前范围，出现明确产品需求后再单独设计:

1. 重复提醒的复位与冷却策略。
2. 同时响应标的报价和汇率变化的换算价值提醒。
3. 可配置技术指标参数与自定义窗口。
4. 可配置或外部无风险利率 Provider。
5. 产品化每日简报。
6. CNInfo 附件的结构化财务数据解析或经授权数据服务接入。
