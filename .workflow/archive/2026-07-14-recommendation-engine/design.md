# 推荐系统与专业绩效分析设计

> 状态: 代码完成, 待运行验收 (已归档)
> 创建日期: 2026-07-14
> 范围: 标的目录、荐股荐基、专业绩效指标、组合收益、前端展示和 Agent 联动

## 1. 目标

为个人独立部署的 Stoxio 增加可解释、可复现、可前向验证的标的推荐能力:

- 推荐股票、ETF 和场外基金, 并允许未来扩展其他 `InstrumentType`。
- 从可审计的结构化数据生成候选和排名, LLM 不参与数值排名。
- 基于用户显式风险偏好、持有周期和当前组合做即时个性化。
- 在风险约束内优先提高预期超额收益, 不按历史收益率简单追涨。
- 将 Sharpe、Sortino、最大回撤、Alpha、Beta 等指标作为全局分析能力展示在推荐页、标的页和组合页。
- 复用现有 candle、Job、Portfolio 和 Agent 基础设施, 不建立重复的数据与调度体系。
- 在小型服务器上保持有界存储和可控计算量。

首期定位为研究候选 Beta。结果不提供目标仓位、目标买入价、自动交易或直接买卖信号。

## 2. 已确认的产品决策

| 主题 | 决策 |
|---|---|
| 产品形态 | 个性化推荐页与 Agent 按需推荐共用同一套候选、指标和评分结果。 |
| 推荐承诺 | 输出值得进一步研究的候选标的及组合适配分析。 |
| 推荐池 | 宽基指数成分、ETF 目录和可申购基金为基础; 不要求首期覆盖全市场所有标的。 |
| 标的类型 | 股票、ETF 和场外基金分池评分、分别排行, 不做跨类型名次比较。 |
| 市场边界 | 首期只覆盖中国 A 股、境内交易所 ETF 和境内公募场外基金。 |
| 持有周期 | 短期 1 至 3 个月、中期 6 至 12 个月、长期 1 至 3 年。 |
| 个性化 | 使用显式结构化投资偏好; Agent 可建议修改, 但必须经用户确认。 |
| 更新频率 | 交易日收盘后更新基础指标与排名, 请求时按当前持仓和偏好即时重排。 |
| 定性数据 | 新闻、舆情和 LLM 只解释催化与风险, 不改变数值排名。 |
| 评分方式 | 透明、版本化的多因子模型首发; 数据成熟后再评估 Learning-to-Rank。 |
| 列表分散 | 默认限制可靠行业、基金类别和重复份额的入选数量; 概念分类延期。 |
| 效果目标 | 绝对风险门槛加相对基准排名, 在用户约束内提高预期超额收益。 |
| 验证 | 从上线日起做前向模拟; 数据不足前不宣称胜率或历史收益。 |
| 数据源 | 首期只实现免费源; AKShare 是上游接口与解析参考, 不是运行时依赖。 |
| 付费源 | 只保留 Provider 扩展点, Tushare Pro 与 JQData 首期不实现。 |
| 目录 | 取得完整股票、ETF 或基金目录时批量落入 `instrument`, 默认 `watched=false`。 |
| 板块 | 板块召回与分类质量后续单独设计, 不阻塞首期推荐。 |
| 个性化存储 | 个性化结果随用随丢; 只有既有对话记录自然保留 Agent 当时读取的事实。 |
| 行情存储 | 推荐与现有功能共用 `candle`; 为推荐新拉取且可标准化为行情/NAV 时序的数据必须落库, 不新增第二套收益时序。 |
| 清理 | 首期不删除历史数据; 先记录长期保留策略并实现容量保护。 |

## 3. 当前能力与必须修复的问题

### 3.1 已有能力

- `instrument` 已同时承担已知标的目录和 `watched` 采集集合。
- `MarketQuery` 已实现缓存、数据库和上游 Collector 的分层查询。
- `candle` 已区分 `RAW` 与 `FORWARD_ADJUSTED`, 并以规范 `InstrumentId` 存储。
- 基金完整目录文件 `fundcode_search.js` 已缓存到本地。
- 技术指标已包含 MA、EMA、MACD、RSI、KDJ 和 Bollinger Bands。
- 组合风险后端已计算波动率、最大回撤、Sharpe、集中度和相关性。
- Agent 已能读取组合风险, 但前端没有对应的通用绩效展示。
- 通用 Job 模块已经提供调度、执行记录、重试与管理能力。

### 3.2 正确性问题

1. `MarketQuery.candles()` 在请求窗口内只要存在任意已存数据就立即返回, 不检查头部、尾部或内部缺口。推荐任务不能在此行为上可靠地做每日增量。
2. `PortfolioRiskAnalyzerImpl` 使用固定 0% 无风险利率和固定 252 日年化, 且零波动率直接返回 Sharpe 0, 会掩盖未定义状态。
3. 当前组合日收益通过每日 P/L 和期末市值反推, 买卖资金流、交易时间和新增持仓可能扭曲收益率。
4. 当前回撤贡献按单标的区间收益寻找下跌项, 没有结合当时持仓权重, 不是实际组合风险贡献。
5. `EastMoneyFundParser` 使用单位净值生成 candle, 但结果被标记为 `FORWARD_ADJUSTED`; 分红发生时可能产生虚假负收益。
6. 前复权历史会在新的公司行为发生后改变, 但当前 candle 写入按唯一键跳过已存在行。长期 append-only 数据可能混入不同复权参考日, 不能直接作为稳定总收益序列。
7. 当前技术分析只支持股票, 指标预热、RSI 平滑和 MACD histogram 约定没有完整测试基线。
8. market 与 portfolio 的核心指标几乎没有专项单元测试。
9. `candle` 注释提到 retention cleanup, 实际没有清理实现, 表会持续增长。

这些问题必须先修复。推荐算法不能建立在不可靠的收益序列和风险指标上。

## 4. 设计原则

1. LLM 之外做确定性计算。Agent 读取证据并解释, 不计算或修改排名。
2. 一个事实一个所有者。market 拥有标的数据与标的绩效, portfolio 拥有用户组合绩效, recommendation 拥有推荐。
3. 只通过 API 角色跨模块调用。任何模块不得读取其他模块的 Entity、Dao 或 Repository。
4. 缺失、过期、冲突和不适用都是显式状态, 不能转换为零值。
5. 原始指标和标准化得分分开。前端必须能看到未加工指标、数据窗口和来源。
6. 评分规则不可原地修改。每次权重或公式变化产生新的模型版本。
7. 先保证点时正确性, 再优化性能。不得通过减少样本、降频或近似核心指标换取速度。
8. 批量、分页和增量优先。网络请求不得包在事务中。
9. 每日榜单只能原子发布, 不能暴露部分完成结果。
10. 数据库达到容量阈值时停止扩张, 不能让推荐任务影响持仓、交易、Agent 或用户写入。
11. 持久化遵循最小可用模型。只有独立生命周期、一致性边界、保留策略或查询/索引需求才能新增表; 除 owner 的聚合 JSON 外, 只有查询、筛选、排序、关联、约束或独立高频更新所需字段才能新增标量列。
12. 与所有者一起加载且不参与查询的可选明细, 使用尽可能少且带 schema version 的类型化 JSON 聚合保存。默认每个 owner 一个 payload; 只有独立更新、并发或保留边界才能拆分。JSON 不得退化为自由 `Map`、EAV 或逃避必要约束的容器。

## 5. 模块与依赖

新增模块:

- `:recommendation:recommendation-api`
- `:recommendation:recommendation-service`

依赖方向:

```text
common <- market-api <- portfolio-api
   ^           ^              ^
   |           |              |
   +---- recommendation-api   |
                ^             |
                |             |
recommendation-service -------+
       |        |       |
       |        |       +-> user-api
       |        +----------> job-api
       +-------------------> common-data

agent-service -> recommendation-api
server -> market-service + portfolio-service + recommendation-service + agent-service
```

Gradle 边界:

```kotlin
// recommendation-api
dependencies {
    api(project(":common"))
    api(project(":market:market-api"))
}

// recommendation-service
dependencies {
    api(project(":recommendation:recommendation-api"))
    implementation(project(":market:market-api"))
    implementation(project(":portfolio:portfolio-api"))
    implementation(project(":user:user-api"))
    implementation(project(":job:job-api"))
    implementation(project(":common-data"))
}
```

禁止以下依赖:

- market 或 portfolio 依赖 recommendation。
- recommendation 依赖 agent、LangChain4j 或 server。
- recommendation 注入 `CandleRepository`、portfolio Repository 或 user Repository。
- agent 读取推荐 Entity 或 Repository。
- server 实现评分、绩效公式或个性化规则。

## 6. 核心领域概念

| 概念 | 所有者 | 职责 |
|---|---|---|
| `InstrumentCatalogSource` | market | 分页枚举一个来源的股票、ETF 或基金目录。 |
| `InstrumentCatalogSynchronizer` | market | 批量落库目录并维护生命周期, 不触发全目录行情采集。 |
| `InstrumentCatalogStatus` | market | `ACTIVE`、`UNVERIFIED`、`INACTIVE`。 |
| `TotalReturnSeriesProvider` | market | 从稳定复权数据或 RAW candle 加公司行为构造总收益序列。 |
| `PerformanceAnalytics` | market | 从收益、基准和无风险利率序列计算通用绩效指标。 |
| `PerformanceSnapshot` | market API | 一个标的或组合在一个窗口内的完整指标与质量状态。 |
| `PortfolioPerformanceQuery` | portfolio API | 提供 TWR、XIRR、组合风险和候选边际影响。 |
| `InvestmentPreference` | user API | 风险等级、最大回撤、默认周期、允许类型/市场和排除项。 |
| `RecommendationCandidateSource` | recommendation | 从指数成分、ETF 目录或基金排行召回候选。 |
| `RecommendationPool` | recommendation | 一次刷新中按标的类型构造的有界工作池, 不独立持久化。 |
| `AnalysisHorizon` | recommendation API | `SHORT`、`MEDIUM`、`LONG`。 |
| `RecommendationState` | recommendation | 按标的类型原子覆盖的完整当前状态, 包含工作池、全部周期指标与最终排名。 |
| `RecommendationEdition` | recommendation | 某数据截止日成功发布的榜单版本, 内嵌 Top 候选、证据与后续评估。 |
| `RecommendationCandidate` | recommendation | State 或 Edition JSON 中的类型化值对象, 不建立独立 Entity。 |
| `RecommendationReference` | recommendation API | Agent 与前端引用候选的结构化坐标: Edition 或 State generation、标的和周期。 |
| `RecommendationQuery` | recommendation API | 面向前端与 Agent 的推荐读取边界。 |
| `RecommendationCapacityGuard` | recommendation | 统一计算容量状态并在工作池扩张、candle 回填和推荐发布前执行写入闸门。 |

`recommendation-api` 不定义或引用 portfolio/user 类型。`recommendation-service` 分别通过 `PortfolioPerformanceQuery` 与 user-api 的偏好 Provider 取得输入, 再映射为 recommendation 自己的组合适配结果。

## 7. 标的目录与候选池

### 7.1 免费目录源

| 范围 | 首选来源 | AKShare 参考能力 | 用途 |
|---|---|---|---|
| A 股目录 | 新浪全 A 股行情列表 | `stock_zh_a_spot` | 枚举代码、名称和当前交易状态。 |
| 宽基成分 | 中证指数官网 | `index_stock_cons_csindex`、`index_stock_cons_weight_csindex` | 股票基础候选及指数权重。 |
| ETF 目录 | 东方财富 `fundcode_search.js` 中的交易所 ETF | `fund_etf_spot_em` | 与场外基金共用一次完整目录下载, 按交易所代码和非联接 ETF 名称分类。 |
| 公募基金目录 | 东方财富 `fundcode_search.js` | 现有 `EastMoneyFundCatalog` | 完整基金元数据。 |
| 基金候选 | 东方财富基金排行 | `fund_open_fund_rank_em` | 按类别召回有历史表现的有限候选。 |
| 基金状态 | 东方财富开放式基金实时数据 | `fund_open_fund_daily_em` | 申购、赎回、最新净值和手续费初筛。 |

AKShare 只作为已验证上游、参数、字段和解析边界的参考。生产代码以真实来源命名 Kotlin Provider, 不记录虚假的 `source=akshare`, 也不引入 Python Sidecar。

参考:

- AKShare 中证指数接口: <https://akshare.akfamily.xyz/data/index/index.html>
- AKShare 公募基金排行与状态: <https://akshare.akfamily.xyz/data/fund/fund_public.html>

### 7.2 目录同步语义

- 完整目录通过独立 Job 分页同步到 `instrument`。
- 新目录行始终 `watched=false`。
- 目录同步不得改变已有 `watched=true`。
- 上游一次未返回不能硬删除已有标的。
- 正常返回更新为 `ACTIVE` 并刷新 `lastCatalogedAt`。
- 连续多次完整同步未出现时标记 `UNVERIFIED`。
- 只有可靠退市、终止或到期证据才标记 `INACTIVE`。
- `INACTIVE` 保留历史 candle、交易和持仓引用, 但不能进入新推荐池。
- 基金目录文件继续保留为上游失败时的恢复缓存, 同时完整内容落库。

目录扩展 `instrument` 时只增加确有访问需求的字段:

| 字段 | 必要性 |
|---|---|
| `catalog_status` | 推荐池按生命周期筛选, 同步器按状态迁移。 |
| `last_cataloged_at` | 判断连续缺失、陈旧和同步健康, 不能由会被其他业务更新的 `updated_at` 代替。 |
| `catalog_metadata` | 一个带版本的类型化 JSON, 保存来源观测、申赎说明等不独立查询的可选明细。 |

标的身份、类型、市场、名称、`watched` 和已有时间字段继续复用现有列。首期不得为每个来源字段继续平铺新列。

### 7.3 工作池

首期工作池由以下集合合并并去重:

- 宽基指数成分股。
- ETF 目录中满足上市时间、成交和数据覆盖要求的标的。
- 基金分类排行中满足申购、历史、费用和类别要求的标的。
- 用户持仓和自选标的, 用于组合适配和同类比较, 但不保证进入公开 Top。

工作池不是 `watched`。推荐数据刷新由 recommendation Job 分页驱动, 不能让现有 watched scheduler 为数千个目录标的采集全部 profile、新闻和实时报价。

板块排行、行业分类和概念成员暂不作为首期召回源。后续需要单独审查多源板块身份、成员覆盖、类型映射和历史时点语义。

## 8. 行情覆盖与存储

### 8.1 Candle 单一事实源

推荐继续使用现有 `candle` 表:

- `candle` 保存原始行情和来源能够可靠提供的复权行情, 不再建立 recommendation 专用价格表。
- 为推荐计算新拉取的 OHLCV、日线价格和基金净值, 只要能映射到现有 candle 语义, 都必须经过 market 的规范化、去重并成功写入 `candle` 后才能参与该代计算和发布。写入失败时该数据只能标记不可用, 不能只在内存中参与排名。
- 计算器消费与已写入 candle 完全相同的规范化序列, 允许复用本批次内存对象避免重复查询, 但不能存在仅供推荐使用的临时时序事实。
- 目录记录、实时快照、公司行为、基金分红/拆分和财务事实不符合 candle 语义, 继续写入各自既有事实模型; 不为共表而伪造成 candle。
- 长期绩效不得直接消费 append-only `FORWARD_ADJUSTED` candle。新的除权事件会改变过去的前复权价格, 当前跳过重复行的写法会产生混合参考日序列。
- `TotalReturnSeriesProvider` 优先从 `RAW` candle 加 `CorporateActionFeed` 的现金分红与拆分构造稳定总收益序列。
- 经样本验证的稳定后复权来源可以作为总收益输入优化, 但必须增加明确的 basis, 不能继续冒充 `FORWARD_ADJUSTED`。
- `FORWARD_ADJUSTED` 只用于适合该口径的技术分析和价格展示。公司行为发生后, 受影响的前复权窗口必须 revision-aware upsert 或整体替换, 不能保持 append-only。
- 场外基金使用复权净值, 或由单位净值加现金分红和份额拆分构造总收益净值。累计净值只有在验证其分红再投资语义后才能直接使用。
- `RAW` 继续用于交易、公司行为和原始价格展示。
- 相同标的、周期、时间和 adjustment basis 继续由唯一约束去重。

recommendation 和 portfolio 只依赖 `TotalReturnSeriesProvider`, 不自行选择 candle basis 或重复应用公司行为。

### 8.2 覆盖检测

在 market API 增加窄职责的 candle coverage/read contract。`MarketQuery` 必须区分:

- 完整覆盖。
- 缺失头部。
- 缺失尾部。
- 内部交易日缺口。
- 上游尚未发布当日数据。
- 本就不应存在观察值的 `NOT_EXPECTED`, 并给出 `NOT_LISTED_YET`、`SUSPENDED`、`AFTER_TERMINATION`、`NON_VALUATION_DAY` 等原因。

Coverage 使用标的预期观察日历, 结合上市/成立、终止、停牌和基金估值日判断, 不能只按市场交易日历推断。常规每日任务只补真实尾部缺口, 首次进入工作池才回填目标历史窗口。内部真实缺口按预期观察日历分段补齐, 不为 `NOT_EXPECTED` 日期重复请求上游或降低质量。

### 8.3 最小持久化模型

首期只新增两张推荐表, 不新增 Metric、Item、Pool Member、Run 或 Portfolio Daily Return 表:

| 表 | 关系列 | JSON 载荷 | 写入语义 |
|---|---|---|---|
| `recommendation_state` | 内部 `id`、唯一 `instrument_type`、`generation`、`data_date`、`model_version`、`created_at`、`updated_at` | 工作池、召回原因、全部周期指标、原始/标准化因子、质量和最终基础排名 | 每种类型每次成功刷新单行原子覆盖, 供即时个性化。 |
| `recommendation_edition` | 内部 `id`、外部 `resource_id`、`instrument_type`、`data_date`、`model_version`、`lock_version`、`created_at`、`updated_at` | 不可变 `snapshot_payload` 保存三个周期的 Top 候选、证据、模型定义与 content hash; `evaluation_payload` 独立保存前向评估 | 每种类型每个交易日一个成功发布版本; `created_at` 即发布时间。 |

选择两张表而非一张的原因是生命周期和保留策略不同: State 是可覆盖的全池当前投影, Edition 是可审计的历史发布事实。State 单行载荷必须先以 4,000 个标的的真实序列化体积和 PostgreSQL TOAST 行为做基准; 若超过内存或事务预算, 才能依据 profile 结果按稳定分片键拆分, 不能预先增加明细表。

此外只新增一个不存业务行的 `recommendation_generation_seq`, 用于多实例下的严格单调发布顺序; 不新增其他推荐表。

JSON 使用显式 Kotlin sealed/value model 和 `schemaVersion`, 数据库 Entity 不向 API 泄漏 JSON 结构。标的 ID、周期、指标和因子在载荷内仍是强类型字段, 不允许任意键值。Edition 拆成两个 JSON 的理由是更新与并发边界不同: `snapshot_payload` 发布后永不更新, `evaluation_payload` 会在六个成熟点增量合并。`lock_version` 使用 JPA `@Version`, Evaluation Job 在冲突时重新读取并按成熟点 key 合并重试, 不能覆盖已存在的其他成熟点评估。

以下数据不新增持久化结构:

- `RecommendationCandidate` 是 JSON 内值对象, 通过 `editionResourceId + instrumentId + horizon` 或 `stateGeneration + instrumentId + horizon` 唯一定位。
- 个性化结果随用随丢。Agent 工具结果随既有对话自然保存, 不建立个性化快照。
- `InvestmentPreference` 使用现有 `user_preference` 的一个版本化类型 JSON key。先验证当前 512 字符上限; 不足时只把既有 `pref_value` 改为 `TEXT`, 不新增表或列。
- 组合 TWR/XIRR 首期从已有交易、估值、candle 与公司行为构造, 按组合版本、窗口和截止日做有界内存缓存。只有 profile 证明重复构造成为瓶颈后, 才评估持久化投影。
- Job 状态、重试和执行日志继续使用 job 模块, 不新增 `recommendation_run`。

`RecommendationEdition` 通过 API 返回, 按项目约定使用自增 `Long id` 加带唯一约束的外部 `resourceId`; State 是内部 Entity, 使用自增 `Long id` 并对 `instrument_type` 加业务唯一约束。Edition 对 `(instrument_type, data_date, model_version)` 加业务唯一约束。两张表都依赖关系列完成常见谓词, 不对 JSON 做常规筛选或排序。

### 8.4 容量保护

部署可接受的数据库总量约为 10 至 20 GB。首期不执行历史删除, 但必须实现只读容量检查和保护状态:

- 正常: 目录、历史回填和每日增量均可运行。
- 预警: 停止扩大工作池和非必要深度数据补齐。
- 保护: 停止新标的大规模历史回填, 只维护已有标的增量。
- 临界: 停止所有推荐 State、Edition 和评估写入, 继续提供最后成功版本; 为核心业务保留硬性磁盘余量。
- 核心持仓、交易、用户、Agent 与已有标的查询不受推荐容量保护影响。

阈值同时参考数据库关系体积与文件系统可用空间, 使用进入/退出滞回避免任务在阈值附近反复启停。容量状态只由一个 owner 计算, 所有推荐任务在开始写入前检查同一快照。

未来清理策略先记录为: 60 分钟行情至少保留 2 年, 日线至少保留 10 年, 已发布推荐至少保留 10 年。真正启用前必须以生产 PostgreSQL 的 `pg_total_relation_size`、索引体积和增长速度重新确定, 不能直接按粗略行数估算。

### 8.5 首期容量预算

以下只用于确定量级, Phase 0 必须以实际表结构、索引和 TOAST 压缩重新测量:

| 数据 | 有界策略 | 规划量级 |
|---|---|---:|
| 完整 `instrument` 目录 | 只存目录与小型 metadata, 不为全目录补行情 | 数万行, 通常小于 100 MB。 |
| 推荐新增日线 candle | 约 4,000 个工作池标的乘最多 756 个观察日 | 约 300 万行; 含索引先按 1 至 2 GB 预留。 |
| 推荐触发的 60 分钟 candle | 首期不回填 | 0。 |
| `recommendation_state` | 每种类型一行覆盖写, 只保留当前 generation | 目标小于 100 MB, 实测决定是否需要同表稳定分片。 |
| `recommendation_edition` | 每类型每交易日一行, 每周期最多 Top 50 | 目标所有类型合计不超过 1 MB/交易日, 约 250 MB/年。 |
| 个性化结果 | 随用随丢 | 0。 |
| 组合日收益投影 | 首期不持久化 | 0。 |

因此首期新增静态与三年日线的目标预算约为 2 GB 级, Edition 以后按约 0.25 GB/年增长。该估算不含现有 candle、WAL、临时空间和数据库膨胀, 容量闸门必须按实际磁盘余量工作。若 300 万行 candle 实测明显超过预算, 优先缩小工作池, 不能缩短已入池标的所需精确窗口或牺牲核心数据余量。

## 9. 专业绩效分析

### 9.1 分层架构

```text
Candle + corporate actions + fund distributions
                    |
                    v
            TotalReturnSeries
                    |
BenchmarkSeries + RiskFreeRateSeries
                    |
                    v
           PerformanceAnalytics
                    |
                    v
            PerformanceSnapshot
              |             |
              v             v
     Recommendation     Frontend / Agent

Portfolio valuations + external cash flows
                    |
                    v
       PortfolioReturnSeries (TWR/XIRR)
                    |
                    v
           PerformanceAnalytics
```

`PerformanceAnalytics` 是无 Spring、无数据库、无网络的纯计算对象。market 和 portfolio 负责构造输入, 不能复制公式。

### 9.2 收益口径

- 相邻有效观察日简单收益: `r[t] = value[t] / value[t - 1] - 1`。
- 累计收益使用逐期几何链接, 不能累加每日百分比。
- 年化收益使用几何年化, 并显式返回年化因子与实际观察数。
- 波动率使用样本标准差年化。
- Sharpe 使用每日超额收益的均值除以样本标准差再年化。
- Sortino 使用相对最低可接受收益的下行偏差。
- 最大回撤从累计财富曲线计算, 返回正的损失幅度、峰值日、谷底日、持续期和恢复日。
- Calmar 使用年化收益除以最大回撤绝对值。
- Beta 使用与基准共同日期上的协方差除以基准方差。
- Alpha 使用同一无风险收益和 Beta 计算 Jensen Alpha。
- Information Ratio 使用主动收益均值除以 tracking error 后年化。
- 历史 VaR 与 CVaR 首版使用 95% 精确经验分位数, 不使用正态分布假设。

首期固定的主窗口:

| 周期 | 主窗口 | 最低有效样本 | 说明 |
|---|---:|---:|---|
| `SHORT` | 63 个有效观察日 | 60 | 约 3 个月, 可组合 21/63 日动量子因子。 |
| `MEDIUM` | 252 个有效观察日 | 180 | 约 1 年, 可组合 126/252 日子因子。 |
| `LONG` | 756 个有效观察日 | 504 | 约 3 年, 可组合 252/756 日子因子。 |

`AnnualizationConvention` 按资产交易日历版本化。首期 CN 股票、ETF 和每日开放式基金使用 252; 未来 365 日连续交易资产必须使用独立约定。年化无风险利率先通过 `(1 + annualRate)^(1 / annualizationFactor) - 1` 转换为每日收益, 不能简单除以 252。

零波动、零基准方差、非正财富、样本不足或无根的 XIRR 必须返回具名不可用状态, 不能返回 0、无穷或 NaN。

### 9.3 无风险利率与基准

新增 `RiskFreeRateProvider`:

- 按币种、日期和分析周期返回年化无风险利率、来源与截止时间。
- CN 首选公开的国债或银行间基准利率源。
- 来源不可用时允许显式回退到 0%, 但结果状态必须降级并标明 `ASSUMED_ZERO`。
- 评分不能把使用真实利率与假设 0% 的 Sharpe 当成完全等价的数据。

新增 `BenchmarkResolver`:

- 股票使用对应宽基或行业基准。
- ETF 优先使用跟踪指数。
- 基金使用同类别基准或业绩比较基准。
- 基准不可用时仍可计算绝对指标, 但 Alpha、Beta 和信息比率不可用。

### 9.4 技术指标改进

技术指标与绩效指标保持两个职责明确的计算器。首期修正并锁定:

- RSI 使用明确的 Wilder smoothing 和足够预热期。
- EMA/MACD 明确种子、预热和 histogram 是否乘 2 的版本约定。
- KDJ 明确 9,3,3 平滑与平价区间处理。
- Bollinger Bands 明确 20 日总体标准差与 2 倍标准差约定。
- 重复日期、乱序、币种不一致和未完成当日 candle 直接拒绝或降级。
- 股票、ETF 与基金只启用其数据语义支持的指标; 场外基金不伪造成交量指标。

### 9.5 组合 TWR 与 XIRR

组合同时提供:

- TWR: 专业绩效、Sharpe、波动率、Alpha、Beta 和基准比较的主口径。
- XIRR: 用户真实资金投入时间与金额的补充回报口径。
- 金额 P/L: 独立展示, 不与收益率合并。

当前组合没有独立现金账户, 首期按以下固定记账契约构造每日子区间:

- Modified Dietz 使用 `R = (V_end - V_start - F) / (V_start + sum(weight_i * F_i))`, 其中流入组合为正, 流出为负。
- 买入现金支出含费用并作为正流入; 卖出按扣费后实收作为负流出。这样交易费用会降低收益而不是消失。
- 组合外收到的现金分红作为负流出, 因而计入投资收益; 拆分只改变份额, 不产生现金流。
- 现金流权重由交易时间到日终的剩余比例确定; 只有日期时使用版本化的统一日内时点假设并降低质量状态。
- 多币种按现金流发生时点汇率转换到展示币种; 缺失汇率时该日不可用于精确绩效, 不能沿用未来汇率。
- 每个市场按自己的收盘时点估值, 跨市场组合使用明确的统一估值 cutoff, 不混用尚未收盘数据。

日收益按日几何链接得到 TWR。未来引入现金账户后, 买卖改为组合内部资产转换, 只有真实入金与出金是外部资金流, 并提升计算口径版本。

XIRR 使用投资者视角现金流: 买入和费用为负, 卖出与分红为正, 截止日剩余持仓按可变现价值加入正的终值; 日计数使用 ACT/365。求根使用有界 bracket 加 Brent 或等价的稳健混合算法, 不使用无保护 Newton 迭代。没有符号变化时返回 `NO_SOLUTION`; 扫描到多个有效 bracket 时返回 `AMBIGUOUS`, 不能任意选择一个结果。

GIPS 关于 TWR、外部资金流和 MWR 的说明: <https://www.gipsstandards.org/standards/gips-standards-for-firms/gips-standards-handbook-for-firms/>

## 10. 计算效率

高效不等于近似。首期采用以下精确策略:

1. 每个标的一次读取最长窗口, 在同一遍扫描中生成短、中、长期所需统计。
2. 均值、样本方差、下行平方和、协方差使用 Welford 或等价的数值稳定单遍算法。
3. 最大回撤使用精确 O(n) 扫描。单标的约 750 个日点, 没有必要引入难以验证的滑动回撤结构。
4. VaR/CVaR 在有限窗口内使用精确选择或排序; 不使用直方图近似。
5. market-service 使用窄字段 projection 分页批量读取 date、close、volume 和所需 OHLC, 不物化不需要的完整 Entity 图。
6. recommendation-service 不逐标的调用数据库。`InstrumentPerformanceQuery` 提供批量领域查询, 实现仍封装在 market-service。
7. CPU 计算在内存页内完成。小型服务器优先限制并发和内存, 不以无限并行压垮数据库。
8. 组合正常刷新只追加最新交易日。补录交易、公司行为、历史汇率修正时发布带 `fromDate` 的失效事件, 仅重建受影响后缀。
9. XIRR 只在组合页或 Agent 请求时计算, 按组合版本、窗口和截止日缓存成功结果。
10. 个性化查询一次读取对应类型的完整 `recommendation_state` 与当前组合/偏好, 不重新扫描 candle。

性能验收使用生产相近硬件与代表性数据集。至少覆盖 4,000 个标的、3 年日线、三个周期和多用户组合, 记录查询次数、读取行数、峰值内存、总耗时与数据库增长。优化必须以 profile 结果为依据。

## 11. 多因子推荐

### 11.1 两阶段评分

完整评分流水线严格分为以下顺序:

1. 使用召回源构造去重工作池并记录召回原因。
2. 全工作池只计算高覆盖、低成本因子, 应用绝对风险和数据质量门槛。
3. 在每种标的类型和周期内生成 preliminary rank, 只选择有界数量进入 enrichment。
4. 批量补齐精排事实, 重新做同池标准化并生成 final rank。
5. 应用分散约束, 原子写入 State 和 Edition。

全工作池初筛因子:

- 多周期收益与相对动量。
- Sharpe、Sortino、Calmar、波动率和最大回撤。
- 相对基准的超额收益、Alpha、Beta、Information Ratio。
- 成交额、有效成交日和数据完整性。

初筛后只为有限候选补充精排数据:

| 类型 | 精排数据 |
|---|---|
| 股票 | 估值、ROE、营收与利润增长、毛利率、财报新鲜度。 |
| ETF | 规模、费率、跟踪指数、tracking error、成交额和折溢价可用性。 |
| 基金 | 规模、费率、申购状态、成立时间、类别排名稳定性、持仓披露完整性。 |

新闻、舆情和 LLM 不进入数值评分。

### 11.2 横截面模型

- 股票、ETF 和基金分别建立模型。
- SHORT、MEDIUM 和 LONG 分别使用不同权重。
- 原始指标先做可审计的异常值边界处理, 再转换为同池、同日 percentile rank。
- 缺失核心因子直接使候选不可用, 不能用均值或 0 填充。
- 总分由具名因子分数组合, State 与 Edition 中的 `RecommendationCandidate` 保存每个因子贡献。
- 模型版本包含公式、权重、窗口、异常值策略、无风险利率约定和基准约定; Edition 同时保存完整 model manifest 与内容 hash。
- Edition 的 Top 候选保存原始值、标准化值、因子贡献和使用的数据截止日, 保证历史结果不依赖当前配置即可复现。
- 已发布 Edition 永远引用当时模型版本, 不能随配置变化而重写。

### 11.3 个性化与分散

即时重排读取结构化 `InvestmentPreference`:

- 风险等级和可接受最大回撤。
- 默认持有周期。
- 允许的标的类型和市场。
- 用户明确排除的标的、行业或类别。
- 当前持仓、行业暴露、相关性和集中度。

个性化得分由基础因子分和组合适配分组成。不能因为已有持仓近期上涨而无条件加分。默认结果应用以下约束:

- 只有行业覆盖率和一致性达到发布阈值时才限制同一行业数量; 概念分类首期不参与约束。
- 限制同一基金类别的数量。
- 同一基金不同份额只保留一个合适份额。
- 对用户已高度暴露的行业或高相关标的降权。
- 对超过用户最大回撤约束的候选直接排除。

前端可以查看纯基础排名, 但默认展示分散后的个性化结果。

## 12. 数据质量

每个 `PerformanceSnapshot` 和 `RecommendationCandidate` 按维度记录质量:

| 维度 | 核心字段 |
|---|---|
| `CATALOG` | 生命周期、上市/成立日期、类型、来源和最后同步时间。 |
| `PRICE_HISTORY` | 实际点数、要求点数、首末日期、缺口比例和 adjustment basis。 |
| `TRADEABILITY` | 停牌、退市、开放申购、赎回状态及截止时间。 |
| `LIQUIDITY` | 成交额、成交天数或 `NOT_APPLICABLE`。 |
| `FUNDAMENTALS` | 报告期、披露时间、来源和是否过期。 |
| `VALUATION` | PE、PB、市值、不可定义原因及行情时间。 |
| `FUND_PROFILE` | 规模、费率、类别、成立日期和渠道。 |
| `BENCHMARK` | 基准 ID、覆盖区间和共同交易日。 |
| `RISK_FREE_RATE` | 币种、利率、来源、截止日和回退状态。 |
| `SOURCE_CONSISTENCY` | 多源差异和未解决冲突。 |

维度状态:

- `AVAILABLE`
- `PARTIAL`
- `STALE`
- `UNAVAILABLE`
- `CONFLICTING`
- `NOT_APPLICABLE`

聚合状态:

- `COMPLETE`: 排名所需数据完整、新鲜且无冲突。
- `DEGRADED`: 核心排名数据完整, 只缺可选解释信息或使用显式回退。
- `INELIGIBLE`: 历史不足、数据过期、不可交易、核心字段缺失或来源冲突。

前端列表展示聚合 Badge, 详情展示每个维度的来源、截止时间、实际/要求样本和原因。质量不能只压缩成一个不透明百分比。

## 13. 调度与发布

首期使用现有 Job 基础设施定义三个任务:

1. `InstrumentCatalogSyncJob`: 低频同步目录和生命周期。
2. `RecommendationRefreshJob`: 使用 `DISALLOW_CONCURRENT` 策略, 一次执行内依次完成工作池召回、candle coverage、基础指标、preliminary rank、enrichment、final rank 和发布。
3. `RecommendationEvaluationJob`: 在成熟点只更新 Edition 的版本化 `evaluation_payload`。

Refresh 为每种标的类型在执行开始时从 PostgreSQL `recommendation_generation_seq` 取得严格递增的 `generation`, 所有中间对象只存在于本次执行内。Sequence 只提供多实例间的发布顺序, 不是表或 Entity ID。目录和 candle 是可复用的持久事实; 推荐中间态不跨 Job 保存。进程失败后从头重启 Refresh, 已完成的目录与 candle 写入保持幂等。每种类型只有全部阶段完成后, 才在一个事务中写入同一 generation 的 State 与 Edition, 因此一种类型失败不阻塞其他类型, 读取方也不会看到混合代际。

发布事务除 Job 的 `DISALLOW_CONCURRENT` 外, 还必须取得按 `instrumentType` 派生的 PostgreSQL transaction advisory lock, 作为多实例和手工触发的最终互斥。发布遵循以下单调与幂等规则:

1. 按固定 schema、字段顺序和数值格式序列化 canonical `snapshot_payload` 并计算 content hash, hash 自身不参与被哈希内容。
2. 若 Edition 业务键不存在且 incoming `generation` 大于当前 State, 插入 Edition 并更新 State。
3. 若同一业务键已存在且 content hash 相同, 视为提交后重试成功, 不改写 State 或快照。
4. 若同一业务键已存在但 content hash 不同, 返回 `CONFLICTING_PUBLICATION`, 保留既有版本; 修订必须使用新模型版本或下一数据日。
5. 若 incoming `generation` 不大于当前 State, 返回 `STALE_GENERATION`, 禁止旧执行回写当前状态。

`generation` 只作为刷新顺序与短期引用 token。`RecommendationReference` 必须从规范 `instrumentId` 推导并校验 `instrumentType`, 防止跨类型解析 State。

执行失败或部分来源失败时:

- 失败标的独立降级, 不能中止整个批次。
- 某类型关键覆盖率不达阈值时禁止发布该类型的新 State 和 Edition, 继续提供其上一个成功版本并显示截止时间。
- 网络采集在事务外运行。
- candle 与来源事实按页幂等写入, 不写推荐中间结果。
- State 与 Edition 在计算完成后以一个受控事务原子写入; State 载荷大小和事务耗时必须纳入性能基准。
- Job 状态、重试和执行日志完全复用 job 模块, 不新增 `recommendation_run`。

## 14. API、前端与 Agent

### 14.1 REST 资源

server 提供资源化接口:

- 当前用户推荐集合, 支持 `instrumentType`、`horizon` 和基础/个性化视图查询。
- 使用 `RecommendationReference` 查询单个候选的证据详情。
- 标的 performance 子资源。
- 当前用户 portfolio performance 子资源。
- 当前用户 investment preference 单例资源。

Controller 只完成认证、参数解析和 View 转换。所有规范标的引用使用完整 `instrumentId`。

### 14.2 前端

新增推荐视图:

- 股票、ETF、基金 Tabs。
- SHORT、MEDIUM、LONG 分段控制。
- 推荐分、超额收益、Sharpe、最大回撤和数据截止时间。
- 展开详情显示完整绩效、因子贡献、基准、风险、数据质量和组合边际影响。
- 每个候选提供“询问 Agent”命令。

现有页面同步改进:

- `InstrumentView`: 新增通用绩效与风险区块, 技术指标继续独立展示。
- `PortfolioView`: 新增 TWR、XIRR、Sharpe、Sortino、最大回撤、集中度、相关性和边际影响。
- 指标主内容使用 `text-base`, 数值使用 tabular nums, 状态与时间使用较小标签。
- 不在前端重新计算金融指标。

### 14.3 Agent

agent-service 增加只依赖 recommendation-api 的工具:

- `recommendation_list_candidates`
- `recommendation_get_candidate`

标的和组合绩效继续通过 market/portfolio 专用 Tool 暴露。点击“询问 Agent”传递结构化 `RecommendationReference`。已发布候选使用 `editionResourceId + instrumentId + horizon`, 当前个性化候选使用 `stateGeneration + instrumentId + horizon`; 后者过期时工具必须显式返回 `STALE_REFERENCE`, 不能静默映射到新一代。Agent 读取对应证据后再结合最新持仓解释, 不能生成隐藏排名或覆盖基础得分。

## 15. 前向评估

首期只做前向模拟, 避免使用当前指数成分回测造成幸存者偏差。

- 每个已发布候选在 Edition JSON 中保存数据截止日、模型版本、基础分、名次和基准。
- 在 1、3、6、12、24、36 个月成熟点计算绝对收益、超额收益、最大不利变动和风险调整结果。
- 评估结果写入对应 Edition 的独立 `evaluation_payload`, 包含 schema version、成熟点、收益口径和计算截止日; `snapshot_payload` 保持不可变。
- 同一标的连续多日入选不能被当成完全独立样本。
- 按标的类型、周期、风险档位和模型版本分别统计。
- 短期策略至少跟踪 6 个月, 中期至少 12 至 18 个月, 长期至少 3 年。
- 每个池与周期至少积累约 200 个尽量不重叠的成熟样本后, 才讨论胜率或模型优劣。
- 机器学习只能使用点时正确、无未来信息的训练集, 并采用 walk-forward 验证。

## 16. 实施阶段

### Phase 0: 边界、基准与容量闸门

- [ ] 测量生产相近 PostgreSQL 中 candle、索引和高增长表的实际体积。
- [ ] 建立代表性 4,000 标的、3 年日线性能基准。
- [x] 创建 recommendation-api/service 模块并锁定单向依赖。
- [ ] 基准测试 State JSON 的序列化体积、TOAST、原子更新耗时和 vacuum 后体积。
- [x] 实现数据库容量状态、滞回、批次扩张与推荐发布写入闸门。
- [x] 增加数据库宿主机可用磁盘保留余量探测。
- [x] 验证 CN 无风险利率免费源的可达性、历史语义与降级策略。
- [ ] 用分红和拆分样本验证基金复权净值源; 未通过不得进入收益评分。
- [ ] 为现有指标建立可复现的 golden test 数据。

### Phase 1: 分析基础修复

- [x] 修复 candle coverage 和分段增量补齐的基础路径。
- [x] 接入上市、停牌、终止等完整 `NOT_EXPECTED` 生命周期事实。
- [x] 建立股票、ETF、基金与指数基准的持久化总收益序列。
- [x] 修复基金分红、拆分与 adjustment basis 语义。
- [x] 引入 `PerformanceAnalytics` 与版本化计算策略。
- [x] 改进技术指标预热与公式实现。
- [x] 重建组合 TWR、XIRR 和真实风险贡献。
- [x] 提供通用标的 performance API。
- [x] 提供组合 performance API。

### Phase 2: 标的目录与免费源

- [x] 新增目录 Source、同步器和生命周期状态。
- [x] 将基金与 ETF 完整目录分类落入 `instrument`。
- [x] 实现宽基成分、ETF 排行、基金排行和可申购基金状态 Provider。
- [x] 实现有界 Recommendation Pool 值对象与召回原因, 不新增持久化表。

### Phase 3: 推荐刷新与发布

- [x] 建立 State 与 Edition 两表及版本化类型 JSON codec。
- [x] 实现分类型、分周期的版本化多因子评分。
- [x] 实现结构化偏好、组合适配与分散约束。
- [x] 实现召回、总收益供给、评分和原子发布的一体化 Refresh Job。
- [x] 实现前向评估任务。

### Phase 4: 前端与 Agent

- [x] 新增推荐 REST 资源、类型与前端服务。
- [x] 新增推荐页面和完整数据质量详情。
- [x] 在 InstrumentView 展示通用绩效。
- [x] 在 PortfolioView 展示 TWR、XIRR 与组合风险。
- [x] 增加 recommendation Agent Tool 和结构化 Reference 联动。
- [x] 补齐新增界面的中英文 i18n。
- [ ] 启动服务后完成桌面与移动端运行时布局验证。

### Phase 5: 评估与扩展

- [ ] 持续记录前向结果并比较模型版本。
- [ ] 根据真实数据库增长确定长期 retention 实现。
- [ ] 单独重审板块召回、多源分类和历史成员。
- [ ] 评估 Tushare Pro 或 JQData Provider。
- [ ] 数据成熟后评估 Learning-to-Rank。

## 17. 测试与验收

### 17.1 计算测试

- 固定收益、交替收益、零波动、全跌、V 型恢复和长期回撤序列。
- 缺失交易日、重复日期、乱序、非正价格和币种不一致。
- 股票分红、拆股、基金分红和基金份额拆分。
- 新公司行为发生后前复权历史重算, 不得混合不同 reference date。
- 真实与假设 0% 无风险利率。
- 基准日期不完全重合和基准零方差。
- 已知现金流的 TWR、Modified Dietz 和 XIRR 结果。
- XIRR 无根、多根候选、极端现金流和数值边界。
- 回撤起止、恢复日期和按权重风险贡献。
- RSI、MACD、KDJ 和 Bollinger 的已知样本。

### 17.2 集成测试

- 目录同步不得清除 watched 或硬删除缺失标的。
- Candle coverage 只请求真实缺口并保持幂等; `NOT_EXPECTED` 日期不请求上游也不降低覆盖率。
- Refresh Job 对单标的失败隔离, 关键覆盖不足时不发布。
- State 或 Edition 任一写入失败时整笔事务回滚, 继续提供上一代 State 和 Edition。
- 同一次读取只会得到一个 `generation`, 不存在混合代际。
- 提交成功但 Job 状态未落库时, 相同 hash 的重试不得生成重复 Edition。
- 同业务键不同 hash 必须拒绝, 旧 generation 晚完成不得覆盖当前 State。
- 容量预警/保护只限制扩张, 临界状态停止全部推荐写入且不影响核心业务。
- 个性化请求不写入个性化结果表。
- Agent 只能通过 recommendation-api 解析结构化 Reference, 过期 State 引用返回明确状态。
- 模型版本变化不能修改历史 Edition 的排名与证据子树。
- 前向评估只更新 Edition 的 `evaluation_payload`, 乐观锁冲突后合并重试且重复执行幂等。

### 17.3 性能与存储验收

- 不存在每标的一次数据库查询的 N+1 路径。
- 最长窗口只读取和扫描一次即可产生三个周期结果。
- 批次内峰值内存有界, 不一次加载全池 candle。
- 个性化查询只访问最新 State、偏好和组合快照。
- Job 的网络阶段不持有数据库事务。
- 记录 candle heap、唯一索引、State 更新膨胀和 Edition 的真实日增量。
- State JSON 在目标硬件上满足内存和事务预算; 不满足时以 profile 证据触发分片 ADR。
- 达到容量预警时稳定停止扩张, 达到临界状态时停止推荐写入并保留核心磁盘余量。

## 18. 延后项与风险

- 免费网页源会变化、限频或被阻断, 必须保留 SourceHealth 与显式降级。
- 严格历史回测需要历史指数成分、历史基金状态和点时财务数据, 首期不伪造。
- CN 无风险利率依赖中债收益率曲线网页结构, 需通过 SourceHealth 持续监测可达性和结构变化。
- 基金复权净值必须验证分红与拆分覆盖, 不能仅依赖单位净值。
- 当前无现金账户使组合 TWR 需要把买卖当成外部流; 引入现金账户后必须迁移口径并提升模型版本。
- 板块来源和 taxonomy 尚未达到推荐召回所需的点时一致性, 保持延期。
- 数据库首期不清理意味着容量保护是必需能力, 不是可选优化。

## 19. 完成定义

只有同时满足以下条件, 首期才算完成:

1. 推荐所依赖的总收益、TWR、XIRR 和风险指标通过 golden tests。
2. 股票、ETF 和基金目录可持久化并维护软生命周期。
3. 工作池到 State、Edition 的数据流可在单次 Refresh Job 中端到端运行并原子发布。
4. 推荐排名可按模型版本、因子贡献、基准和来源完整复现。
5. 个性化结果基于显式偏好和当前组合即时生成且不落库。
6. 推荐、标的和组合指标均在前端可见, 并能交给 Agent 继续分析。
7. 数据缺失、过期、冲突和降级状态在 API、前端与 Agent 中一致。
8. 容量保护与任务失败不能影响持仓、交易、用户和 Agent 核心功能。
9. 性能基准证明批量计算在目标小型服务器上可持续运行。
10. 前向评估已经开始记录, 且产品保持 Beta 状态。

## 20. 当前实现状态与后续待办

> 状态日期: 2026-07-16
> 当前里程碑: 生产代码已完成并归档, 真实数据、性能与运行态验收另行推进。

### 20.1 已实现

| 范围 | 实现状态 |
|---|---|
| 模块与依赖 | 已增加 `recommendation-api`、`recommendation-service`, 并接入 server 与 agent-service。 |
| 最小持久化 | 只增加 `recommendation_state`、`recommendation_edition` 两表和 generation sequence; 指标、候选、模型证据与评估使用版本化类型 JSON。 |
| JSON 兼容 | State、Edition、Evaluation 与目录 metadata 均带 `schemaVersion`, codec 读写时严格校验当前支持版本。 |
| 标的目录 | 东方财富组合基金目录已拆分场外基金与交易所 ETF 并落入 `instrument`; 同步保留 `watched` 并维护软生命周期。 |
| 股票发现 | 首期不实现完整 A 股目录; 股票工作池来自沪深 300、500、1000 成分, 符合已确认的有界推荐池决策。 |
| ETF 与基金发现 | ETF 使用分周期排行; 场外基金使用分周期排行并与 `onlySale=1` 当前可申购集合求交。 |
| 行情事实 | 新拉取的 RAW、UNIT_NAV 与派生 TOTAL_RETURN 均进入 `candle`; 历史基金错误的 `FORWARD_ADJUSTED` 口径在 `change.sql` 中迁移为 `UNIT_NAV`。 |
| 总收益 | 股票/ETF 使用 RAW 加公司行为, 基金使用 UNIT_NAV 加分红/拆分, 沪深 300 基准使用 RAW, 结果统一物化为 TOTAL_RETURN candle。 |
| 写入效率 | 历史 candle 使用 500 条一批的 PostgreSQL 幂等 upsert; RAW 冲突不改写, 派生序列仅在值变化时更新。 |
| 指标内核 | 已实现几何收益、样本波动率、Sharpe、Sortino、最大回撤、Calmar、Alpha、Beta、Information Ratio、VaR 与 CVaR 的显式可用状态。 |
| 推荐评分 | 已实现 SHORT、MEDIUM、LONG 三周期的版本化多因子评分, 使用横截面 winsorize、精确百分位、因子贡献和沪深 300 相对表现。 |
| 刷新与发布 | 已实现有界 Pool、分批行情供给、覆盖率门槛、分类型失败隔离、generation、advisory lock、hash 幂等与 State/Edition 原子发布。 |
| 容量保护 | 数据库体积与宿主机可用磁盘共同决定状态并带退出滞回; 阈值、探测路径全部注册到 `ConfigProvider` 并在每次快照动态读取。自动探测不可见时显式返回状态, 显式配置路径无效时进入临界保护。 |
| 查询与 Agent | 已实现推荐列表、结构化候选引用查询、`recommendation_list_candidates`、`recommendation_get_candidate` 及过期 State 引用拒绝。 |
| 组合绩效 | 已从交易、组合事件、历史估值和历史汇率即时构造日频 Modified Dietz TWR、XIRR 与完整风险指标; 风险贡献、回撤贡献和相关性统一使用同一现金流正确收益序列, 派生结果不落库。 |
| 个性化 | 已使用现有 `user_preference` 的单个版本化 JSON 保存结构化投资偏好; 查询时读取最新 State、偏好和当前持仓, 应用最大回撤硬约束、风险适配、持仓/类别暴露惩罚、类别数量限制和有界批量候选边际风险, 结果随用随丢。 |
| 无风险利率 | 已接入中债国债收益率曲线的 3 个月、1 年、3 年和 10 年期限, 持久化后按计算截止日点时对齐并转换为日收益率; 数据不可用时显式降级为 `ASSUMED_ZERO`。 |
| 观察日生命周期 | 成功上游响应会记录已验证观察区间; coverage 可区分未上市、停牌、终止、基金非估值日、上游待发布与真实缺口。 |
| 技术指标 | 已修正 RSI Wilder 平滑、MACD histogram 和 KDJ 平滑口径, 增加策略版本; 股票与 ETF 使用价格口径, 场外基金使用 `UNIT_NAV` 并省略无有效区间语义的 KDJ。 |
| 前向评估 | 已实现 1、3、6、12、24、36 个月成熟窗口扫描, 通过总收益序列计算绝对收益、相对沪深 300 超额收益和 MAE; 同一 Edition 批量乐观锁合并并幂等跳过已有成熟点。 |
| Agent | 推荐列表默认返回当前用户个性化结果和 State generation, 可只读查询结构化投资偏好; Agent 不具备直接写偏好的工具。 |
| 前端 | 已实现推荐页基础/个性化视图切换、透明适配分、完整指标与 Agent 联动; InstrumentView 与 PortfolioView 已展示通用绩效, 设置页可维护投资偏好。新增界面使用留白和弱背景组织层级, 不使用卡片外框与新增分割线。 |

### 20.2 已完成验证

- 通过 Windows `cmd` 执行 `gradlew.bat compileKotlin`, 全工程 Kotlin 编译成功。
- 执行 `pnpm exec vue-tsc -b`, Vue 与 TypeScript 类型检查成功。
- 新增组合绩效、个性化、Agent 与前向评估代码均已通过对应模块和 `server:compileKotlin`; 前端新增组合绩效、推荐个性化与偏好设置已通过 `vue-tsc -b`。
- 免费源实时结构检查通过: 基金组合目录约 27,272 条, 其中按当前规则识别 ETF 约 1,638 条; 可申购接口单页能返回完整集合。
- `git diff --check` 无空白错误。
- 在用户提出停止补充单测后未继续新增或执行测试; 最终整合状态仅完成编译与类型检查, 且未启动服务, 因此数据库 SQL、Job 端到端和前端布局仍属于未运行验收状态。

### 20.3 剩余运行态验证

- 前向评估 Job 尚未在真实 Edition、公司行为和跨节假日样本上运行核验; 45 天默认追赶窗口之外需要通过 Job 参数手工扩大回看。
- 中债收益率曲线、东方财富等免费网页源仍需真实运行观察限频、结构变化与失败恢复, 并持续完善 SourceHealth。
- 上市、停牌、终止和基金非估值日的推断已接入, 仍需用真实空响应与边界样本核验来源语义。
- 数据库与磁盘容量保护代码已完成; 数据库独立部署时若 `data_directory` 对应用不可见, 需配置 `recommendation.capacity.disk-probe-path` 指向可观测挂载路径。
- 尚未在真实 PostgreSQL 上测量 candle、索引、State TOAST、Edition 日增量、vacuum 后体积和完整 Refresh Job 耗时。
- 未实现历史清理, 保持已确认的“先不清理, 通过容量闸门限制扩张”策略。

### 20.4 后续待办与依赖顺序

1. **P0: 真实数据库联调。** 全新测试库使用当前 baseline, 既有数据库副本单独执行 `change.sql`; 分别验证目录同步、批量 candle upsert、TOTAL_RETURN 物化、State/Edition 原子发布和重复执行幂等。后续所有验收依赖此项。
2. **P0: 关键金融样本核验。** 选择含现金分红、送转、基金分红和份额拆分的真实样本, 对照来源页面验证公司行为日期、每单位金额、总收益序列和 adjustment basis。推荐结果质量依赖此项。
3. **P0: 首次 Refresh 性能与容量基准。** 分别记录股票、ETF、基金池的来源耗时、数据库读写、峰值内存、candle 增量、State JSON 体积和发布事务耗时; 据此调整池大小与容量阈值, 不以减少样本近似指标。
4. **P0: 前端运行验收。** 在不改变低卡片感方向的前提下验证推荐页和标的绩效面板的桌面、移动端、加载、空状态、错误状态和 Agent 跳转。
5. **P1: 免费源运行观察。** 持续记录中债收益率曲线、东方财富等来源的限频、结构变化、失败恢复和 SourceHealth, 以运行证据校准追赶窗口与降级策略。
6. **P1: 容量阈值校准。** 根据真实数据库增长与部署拓扑调整 `ConfigProvider` 中的数据库体积、磁盘余量和探测路径配置。
7. **P2: 长期改进。** 根据真实增长决定 retention, 按用户反馈另行重审板块数据源与分类, 评估付费 Provider; 数据与前向样本成熟后再评估 Learning-to-Rank。
