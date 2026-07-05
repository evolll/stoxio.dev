# Architecture Review — 2026-07-01

**本轮聚焦：agent / market / portfolio**（三方协议）
其余模块（user / security / config / server / push / common）的违规标记为 `[Scheduling]`，承认其为排期问题，不阻碍本轮推进。

---

## 0. 用户反馈落实

### 命名称号表（10 项决策）

| 原提案 | 用户裁决 | 最终方案 |
|--------|---------|---------|
| `LoginRegisterService` → 拆 3 个 | ✅ 推进 | `AuthenticationHandler` + `RegistrationHandler` + `VerificationTokenStore` |
| `TokenSubjectScopeProviderService` → `DelegatingTokenScopeProvider` | ❌ **撤回** | 不重命名 |
| `UserServiceImpl` → 拆 4 个 | ✅ 推进 | `UserCreator` + `UserSearcher` + `UserStatusKeeper` + `UserSigner` |
| `UserProfileService` → `SelfProfileOperator` | ❌ **撤回** | 不重命名 |
| `UserProviderService` → `UserResourceFactory` | ❌ **撤回** | 不重命名 |
| `WatchlistServiceImpl` → `WatchedInstrumentRegistry` | ❌ **看不懂，换名** | `InstrumentWatchlist` |
| `AdvisoryService` → `ConversationTurnDriver` | ❌ Processor 需链式，这不合 | `AdvisoryService` (暂保留) |
| `TaskSchedulerService` → `TaskScheduler` | ✅ 推进 | `TaskScheduler` |
| `ConversationContextUsageProvider` → `ContextUsageEstimator` | ✅ 推进 | `ContextUsageEstimator` |
| `UserServiceImpl`/`UserProviderService` 拆不拆？ | ✅ 拆 | 见上 |

### Processor 命名约束 (强制)
- 如果用 "Processor" 必须是 **链式**（如 `NewsPipeline` 中的 `NewsCollectorStage`, `NewsDeduplicationStage` 等）
- `AdvisoryService` 不满足链式条件，不用 Processor

### LoggerExt.kt 例外
- 12 个顶级扩展函数为 **已接受的例外**（Rule 5 违反豁免）

### 参数对象规则（强制）
- ❌ **禁止**：纯参数组合的 `XxxRequest`/`XxxCommand`/`XxxResponse` 对象（无行为的参数包）
- ✅ **允许**：若参数本身已经是某个有意义的领域对象（如 `Money`、`InstrumentId`、`FeeDetail`），用它替换多个参数是好的
- 即：传对象必须因为**该对象本身有意义**，不是因为"想减少参数数量"

### 参数对象规则 — 实际检查结果

对两个高参数方法逐一排查后，**无可行的缩小方案**（没有现成的有意义领域对象能自然替代多参数）：

| 方法 | 参数量 | 最接近的已有对象 | 阻塞原因 |
|------|--------|-----------------|---------|
| `TradeProviderImpl.settleTrade()` | 11 | `Trade` 覆盖 8/11 | 3 个缺失（feeView/priceResolution/nativeCurrency）是计算中间值，非 `Trade` 字段；且正构建 Trade 不能以它做输入 |
| `AdvisoryService.adviseStreaming()` | 15 | `ChatRequest`(5/6 数据) + `AdvisorRunCallbacks`(7/9 回调) | `ChatRequest` 是 server 层 view model 不可引入；`AdvisorRunCallbacks` 签名不精确匹配；两个对象拼凑不是"有意义的领域对象" |

**结论**：两个方法均保持平铺参数。

### Market 模块大重构
- Parser 不应是 Spring bean → 改手动构造（ObjectMapper 等通过构造函数传入）
- `*Source` / `*Collector` 命名必须统一
- 分包必须清理（见第 七 节）

### ConversationHistory 拆分
- ✅ 已完成：`ConversationHistory` 大接口移除，拆为：
  - `ConversationWriter`：agent runtime / scheduler 写入与分支切换
  - `ConversationReader`：controller / snapshot 读取与 ownership 检查
  - `ConversationOrganizer`：用户侧会话列表整理（rename / pin / delete）
- ✅ `SnapshotAwareConversationHistory` 透传装饰器移除，改为只装饰 `ConversationWriter` 的 `SnapshotAwareConversationWriter`

---

## 一、TradeProviderImpl 依赖调查结论

### 谁调用 TradeRepository？（外部调用全为只读）

| 调用者 | 用途 | 读/写 |
|--------|------|-------|
| `DailyPnlRefresherImpl` | 读取已结算交易重建 PnL | 只读 |
| `HoldingSnapshotRefresherImpl` | 读取已结算交易重建持仓快照 | 只读 |
| `PortfolioEventRecorderImpl` | 读取已结算交易验证数量不会为负 | 只读 |
| `InstrumentEventImpactRecorderImpl` | 查找持有某工具的用户应用分红/拆股 | 只读 |
| `InstrumentEventSyncJob` | 发现组合中已交易的 instrument | 只读 |

### 谁调用 HoldingRepository？

| 调用者 | 用途 | 读/写 |
|--------|------|-------|
| `TradeProviderImpl` | `applyBuy()/applySell()` 写入持仓后立即 refresh | **写入多余**（被 refresh 覆盖） |
| `HoldingSnapshotRefresherImpl` | 重建全部持仓快照 | 读/写（唯一必要写入者） |

### 架构决策

- **移除** `TradeProviderImpl` 中对 `HoldingRepository` 的直接写入（多余，refresh 会覆盖）
- **引入窄角色接口** 对外：`SettledTradeQuery`（只读），`TradedInstrumentQuery`（只读）
- **保留** `TradeProvider` 接口不变（caller 不受影响）
- **`HoldingRepository` 写入归并**到 `HoldingSnapshotRefresherImpl` 唯一入口

---

## 二、代码规范逐条检查（仅 agent/market/portfolio 为非 Scheduling）

### Rule 1-11：低级违规 [Scheduling]

以下违规确认是排期问题，不阻碍本轮推进：

| Rule | 违规 | 模块 | 状态 |
|------|------|------|------|
| 4 | 8 处 TODO + 3 处空方法 | security/user | `[Scheduling]` |
| 4b | `if (...) return false;` 单行 | user | `[Scheduling]` |
| 5 | `AdminUserController` 多类同文件 | server | `[Scheduling]` |
| 7 | space.lingu 非标准 JSpecify | all Java | `[Scheduling]` |
| 7c | `@PrePersist` 命名不一致 | portfolio/user/security | `portfolio ✅ 推进` / 余 `[Scheduling]` |
| 10 | `CreateUserRequest` 在 Controller 文件 | server | `[Scheduling]` |

聚焦范围内保留的违反：

| Rule | 违规 | 模块 | 状态 |
|------|------|------|------|
| 2 | 10 文件非 ASCII 破折号/引号 | agent | ✅ 记入 |
| 4 | `MarketQueryImpl` 注释重述 | market | ✅ 记入 |
| 4 | `MarketNewsRepository` TODO | market | ✅ 记入 |
| 5 | `LoggerExt.kt` 顶级函数（已接受例外） | common | ✅ 例外 |
| 7b | `RateLimiter` 全限定 + 3× `ChronoUnit` | market | ✅ 记入 |

### Rule 12: Avoid Service/Manager suffix

| 当前类 | 模块 | 建议 | 状态 |
|--------|------|------|------|
| `LoginRegisterService` | security | 拆 `AuthenticationHandler` + `RegistrationHandler` + `VerificationTokenStore` | `[Scheduling]` |
| `TokenSubjectScopeProviderService` | security | 保持 | `[Scheduling]` 不重命名 |
| `UserServiceImpl` | user | 拆 `UserCreator` + `UserSearcher` + `UserStatusKeeper` + `UserSigner` | `[Scheduling]` |
| `UserProfileService` | user | 保持 | `[Scheduling]` 不重命名 |
| `UserProviderService` | user | 保持 | `[Scheduling]` 不重命名 |
| `WatchlistServiceImpl` | **market** | `InstrumentWatchlist` | ✅ 推进 |
| `SinaMarketCollector` | **market** | `SinaQuoteCollector` | ✅ 推进 |
| `EastMoneyMarketCollector` | **market** | `EastMoneyQuoteCollector` | ✅ 推进 |
| 9× `*Source` | **market** | `*Collector`（见 §七） | ✅ 推进 |
| `TaskSchedulerService` | agent | `TaskScheduler` | ✅ 推进 |
| `ConversationContextUsageProvider` | agent | `ContextUsageEstimator` | ✅ 推进 |

### Rule 13: Interface + *Impl
✅ **通过**（agent/market/portfolio 均遵循）

### Rule 14: Instrument ID = TYPE.code
✅ **通过**

### Rule 15a-15m: Clean Code & SOLID（仅 agent/market/portfolio）

#### S — Single Responsibility（违反）

| 类 | 模块 | 行/注入 | 问题 |
|-----|------|---------|------|
| `TradeProviderImpl` | portfolio | 433/12deps | god class，`settleTrade()` 11 参数 |
| `MarketQueryImpl` | market | 684/6deps | 缓存+DB+采集+健康+跨域触发 |
| `AdvisorRuntime` | agent | 489/6deps | 取消+构建+LLM+处理程序 |
| `DailyPnlRefresherImpl` | portfolio | 307/8deps | 多仓库+PnL+日历 |
| `PortfolioEventRecorderImpl` | portfolio | 341/7deps | 事件+交易+PnL+快照 |
| `AdvisoryService` | agent | 215/7deps | 15 参数 `adviseStreaming()` |
| `SinaMarketCollector` | market | 257/8deps | 6 client + 2 parser |
| `BoardQueryImpl` | market | 216/6deps | 查询+身份+基金 |
| `DatabaseChatMemoryStore` | agent | ~300/— | `expandAssistantBlocks()` 85 行 |

#### O — Open/Closed（违反 — 大面积）

❌ **type-dispatch `when`/`if` 链，加新类型需改方法体**：

| 类 | 模块 | dispatch 对象 | 位置 |
|-----|------|--------------|------|
| `TaskExecutor` | agent | `TaskActionType` | ✅ 已完成：改为 `ScheduledTaskActionRunner` 策略列表 |
| `TaskScheduleCalculator` | agent | `TaskTriggerType` | ✅ 已完成：改为 `TaskTriggerScheduleRule` 策略列表 |
| `ScheduledTaskServiceImpl` | agent | `TaskTriggerType` | ✅ 已完成：event key / default expiry 由 trigger rule 提供 |
| `TradingCalendarImpl` | market | `MarketRegion`（CN/US/HK/Continuous） | ✅ 已完成：改为 `MarketRegionTradingCalendar` 规则列表 |
| `BoardQueryImpl` | market | `InstrumentType`（STOCK/FUND/ETF） | :55-59 |
| `BoardQueryImpl` | market | `RankingDirection`（UP/DOWN） | :148-150 |
| `NewsDeduplicationStage` | market | source priority 硬编码 map | ✅ 已完成：改为依赖 `NewsSourceReputation` |
| `NewsContentQualityStage` | market | trusted source `when` | ✅ 已完成：改为依赖 `NewsSourceReputation` |
| `InstrumentEventSyncJob` | portfolio | `CorporateActionType` | ✅ 已完成：改为 `CorporateActionInstrumentEventMapper` 策略列表 |
| `InstrumentEventProviderImpl` | portfolio | `InstrumentEventType` | ✅ 已完成：payload 自校验 `isValid()` |
| `PortfolioEventRecorderImpl` | portfolio | `PortfolioEventType` | ✅ 已完成：payload 自校验 `isValid()` |
| `PortfolioEventRecorderImpl` | portfolio | `PortfolioEventPayload` 子类型 | ✅ 已完成：payload 暴露 `quantityChange()` |
| `DailyPnlRefresherImpl` | portfolio | `PortfolioEventPayload` 子类型 | ✅ 已完成：payload 暴露 `cashAdjustments()` / `quantityChange()` |
| `InstrumentEventImpactRecorderImpl` | portfolio | `InstrumentEventPayload` 子类型 | ✅ 已完成：payload 暴露 `portfolioImpacts(quantity)` |
| `HoldingSnapshotRefresherImpl` | portfolio | `PortfolioEventPayload` 子类型 | ✅ 已完成：payload 暴露 `quantityChange()` |
| `TradeFeeScheduleEstimatorImpl` | portfolio | `InstrumentFeeRule` / `InstrumentFeeType` | ✅ 已完成：rule 估算改为 `InstrumentFeeRuleEstimator` 策略；fee type 翻译集中为 enum-name fallback |
| `PriceDateResolverImpl` | portfolio | `Region` | ✅ 已完成：复用 `market.calendar.MarketRegion` |
| `TradeDateResolverImpl` | portfolio | `Region` | ✅ 已完成：复用 `market.calendar.MarketRegion` |

当前状态：portfolio 事件链、portfolio fee/date helper、agent schedule action/trigger、market calendar/news 分发均已收敛；Board daily refresh 按用户要求暂缓。

#### L — Liskov Substitution（违反）

| 类 | 模块 | 位置 | 问题 |
|-----|------|------|------|
| `UnavailableTaskAgentRunner` | agent | ✅ 已完成 | 改为抛 `TaskAgentUnavailableException`，Executor 按预期能力缺失记录失败 |
| `HeadlessTaskAgentRunner` vs `UnavailableTaskAgentRunner` | agent | ✅ 已完成 | headless tier 缺失走 `TaskAgentUnavailableException`，不再 `!!` |
| `SnapshotAwareConversationHistory` | agent | ✅ 已完成 | 透传装饰器移除，仅 `ConversationWriter` 有快照装饰 |

#### I — Interface Segregation（违反）

| 接口 | 模块 | 方法数 | 问题 |
|------|------|--------|------|
| `ConversationHistory` | agent | ✅ 已完成 | 拆为 `ConversationWriter` / `ConversationReader` / `ConversationOrganizer` |
| `MarketQuery` | market | ✅ 已完成 | 收敛为 8 个非空读方法，保留模块级查询门面 |

#### D — Dependency Inversion（违反）

| 类                          | 模块        | 位置     | 问题                                                                                                     |
|----------------------------|-----------|--------|--------------------------------------------------------------------------------------------------------|
| `MarketCollectScheduler`   | market    | ✅ 已修复  | 调度器改为依赖 `WatchedInstrumentQuery`、`CollectedQuoteWriter`、`CollectedCandleWriter`，仓储访问回到各 owning feature |
| `InstrumentEventSyncJob`   | portfolio | ✅ 已完成 | 改为依赖 `InstrumentEventPortfolioScope` 与 corporate-action translator                                  |
| `InstrumentEventImpactJob` | portfolio | ✅ 已完成 | 改为依赖 `DueInstrumentEventQuery`                                                                         |

#### 15e: Encapsulate business rules
✅ **通过**

#### 15f: Low coupling (persistence isolation)
✅ portfolio 主线已完成：事件 Job、PnL、持仓快照、事件影响记录器改为依赖窄读模型；持仓写入回到 `HoldingSnapshotRefresherImpl`。
⚠️ Board daily refresh 相关 persistence 边界暂不处理（Deferred）。

#### 15g: Composition over inheritance
✅ **通过**

#### 15h: Explicit state over null
✅ 主边界已完成：`MarketQuery` 公开读方法非空；`ExchangeRateProvider.latestRate/rateOnDate/convert/sum` 非空并以市场数据异常表达缺失。
⚠️ partial conversion 调用点不暴露 nullable 汇率 API；在本地捕获汇率缺失并显式标记 partial/missing 状态。

#### 15i-15m: 其余规则
✅ **通过**（agent/market/portfolio 范围内）

### Rule 16: Money type
✅ **通过** — `Money(amount, currency)` 在 market/portfolio 一致使用。
⚠️ 确认 `QuoteEntity` price/change 全部使用 `Money`（待查）

### Rule 17: Internal native currency
✅ **通过** — `QuoteEntity` 存 native currency + amount，REST 层 `MarketController` 转换。
⚠️ 确认 `CandleEntity` close/high/low 带 currency（待查）

---

## 三、死代码 / 存根 / 未使用方法

| 文件 | 行 | 问题 | 优先级 |
|------|----|------|--------|
| agent/.../DirectiveSnapshotFetcher | 17-18 | ✅ 已完成：`fetch` 改为非空，捕获器按 occurrence 隔离失败 | Done |
| agent/.../UnavailableTaskAgentRunner.kt | 17-25 | ✅ 已完成：改为 `TaskAgentUnavailableException` | Done |
| market/.../CollectorRegistry.kt | 29,34 | ✅ 已完成：改为 `PriceDataCollectorRegistry`，只负责 price-data collector 候选查找 | Done |
| market/.../BoardQueryImpl.kt | 179 | ⏸ 暂不处理：`refresh()` / board daily refresh 策略先不进入下一批 | Deferred |
| market/.../BoardDailyScheduler.kt | 25-26 | ⏸ 暂不处理：Board daily refresh 策略先不进入下一批 | Deferred |
| market/.../CollectedQuote.kt | 18 | ✅ 已完成：上游 wrapper 已删除，保留的是 admin browsing read model `CollectedQuoteSnapshot` | Done |

以下为 `[Scheduling]`（排期问题，非本轮推进）:

| 文件 | 行 | 问题 | 优先级 |
|------|----|------|--------|
| server/.../UserController.kt | 62 | `throw UnsupportedOperationException` 存根 | P0 |
| user/.../UserInfoSensitiveWordFilter.java | 31 | 空方法返回 SUCCESS | P0 |
| user/.../UserInfoFormatValidateFilter.java | 42 | 方法未实现 | P0 |
| server/.../StoxioSystemExceptionHandler.java | 366-373 | `recordError()` 从未调用 | P1 |
| security/.../PasswordLoginStrategy.java | 61-62 | `sendToken()` 方法体为空 | P2 |

---

## 四、重复代码

| 内容 | 位置 | 建议 |
|------|------|------|
| `pathHash()` SHA-256 | DatabaseChatMemoryStore + ConversationCompactorImpl | 提取到 agent-api |
| `round2()` | MarketAdvisorTool + PortfolioAdvisorTool | 提取到共享工具 |
| `resolve()` 模式 | DynamicChatModel + DynamicStreamingChatModel | 抽象基类 |
| `ChronoUnit.DAYS.between()` | 3 collector 文件 | 统一导入 |

---

## 五、命名改进建议（参考开源项目）

### 命名参考来源
- **Spring Security**: `AuthenticationSuccessHandler`、`TokenStore`、`RequestRejectedHandler`
- **Apache Fineract**: `LoanWritePlatformService`、`LoanJournalEntryPoster`、`LoanTransactionAssembler`
- **OpenGamma Strata**: `TradePricer`、`SecurityTrade`、`TradeInfo`
- **Apache Shiro**: `AuthenticatingRealm`、`JdbcRealm`
- **Axon Framework**: `CommandHandler`、`Saga`、`EventSourcingHandler`

### 具体建议

| 拆分目标 | 建议名称 | 参考来源 | 状态 |
|----------|---------|---------|------|
| TradeProvider 对外接口 | **`TradeProvider`**（不变） | Caller 不受影响 | ✅ 保持 |
| 对外只读交易查询 | **`SettledTradeQuery`** + **`TradedInstrumentQuery`** | Fineract `LoanTransactionQuery` | ✅ 推进 |
| 内部交易持久化 | **`TradeStore`** | Spring Security `TokenStore` | ✅ 推进 |
| 多余持仓写入 | **移除**（由 SnapshotRefresher 唯一入口接管） | 调查结论 | ✅ 推进 |
| LoginRegisterService → 登录 | **`AuthenticationHandler`** | Spring Security `*Handler` 后缀 | ✅ 推进 |
| LoginRegisterService → 注册 | **`RegistrationHandler`** | 同上 | ✅ 推进 |
| LoginRegisterService → 令牌 | **`VerificationTokenStore`** | Spring Security `TokenStore` | ✅ 推进 |
| AdvisoryService | **`ConversationTurnDriver`**（暂保留，因不满足 Processor 链式条件） | Strata `TradePricer` | ❌ 暂缓 |
| WatchlistServiceImpl | **`InstrumentWatchlist`**（原 `WatchedInstrumentRegistry` 被否） | — | ✅ 换名 |
| TaskSchedulerService | **`TaskScheduler`** | 后缀冗余 | ✅ 推进 |
| ConversationContextUsageProvider | **`ContextUsageEstimator`** | Estimator 标识估计角色 | ✅ 推进 |

---

## 六、ConversationHistory 拆分结果

### 当前状态
✅ `ConversationHistory` 大接口已删除，职责拆为三个调用方语义清晰的边界：

- `ConversationWriter`：agent runtime / scheduler 写入 turn、追加 tool result、切换 branch、mark aborted。
- `ConversationReader`：controller / snapshot 读取会话列表、消息树、ownership。
- `ConversationOrganizer`：用户侧会话列表整理，负责 rename / pin / delete。

共享持久化实现为 `ConversationHistoryStore`，同时实现上述三个角色；快照捕获只装饰 primary
`ConversationWriter`，不再让所有读/管理方法穿过快照装饰层。

### 拆分示意

```mermaid
flowchart LR
  subgraph before[Before · ConversationHistory 16 methods]
    CH[ConversationHistory] -->|9 internal| AR[Agent Runtime]
    CH -->|7 external| CC[Controllers]
  end
  subgraph after[After · role interfaces]
    CW[ConversationWriter] --> AR
    CR[ConversationReader] --> CC
    CO[ConversationOrganizer] --> CC
  end
  classDef mixed fill:#fef2f2,stroke:#dc2626;
  class CH mixed
  classDef deep fill:#0f172a,color:#fff;
  class CW,CR,CO deep
```

---

## 七、Market 模块架构重构方案

### 全景 inventory（market-service ~225 文件）

| 角色 | 数量 | 分布问题 |
|------|------|---------|
| `*Collector` | ~30 | 行情叫 `*MarketCollector`，其他叫 `*Collector`，语义不一致 |
| `*Source` | ~12 | 跟 Collector 语义重叠（BoardMembershipSource vs BoardDailyCloseSource） |
| `*Client` | ~35 | HTTP 客户端，与 Collector 在同一文件，分离不彻底 |
| `*Parser` | ~28 | ~18 个 `@Component` bean，~10 个手动构造，政策不一致 |
| `*Provider` | ~6 | `InstrumentProfileProviderImpl`, `ExchangeRateProviderImpl` 等 |
| `*Registry` | ~8 | `CollectorRegistry`, `NewsCollectorRegistry`, `MacroCollectorRegistry` 等 |
| `*Scheduler` | ~4 | `MarketCollectScheduler`, `NewsCollectScheduler`, `MacroCollectScheduler` 等 |
| `*Query Impl` | ~3 | `MarketQueryImpl`(684 行), `BoardQueryImpl`, `FundQueryImpl` |
| `*Entity/Repository` | ~40 | 行情/板块/工具 Entity 混放于 `persistence/` 根目录 |

### 三个根本问题

#### 问题 1：分包按数据源 vs 按领域双标

```
collector/（按数据源——跨域混合）
├── eastmoney/       ← 行情(EastMoneyMarketCollector) + 发现(EastMoneyInstrumentDiscovery) + captcha
├── sina/            ← 行情(SinaMarketCollector) + 期货(SinaFuturesClient) + 港股(SinaHkClient)
├── tencent/         ← 行情
├── yahoo/           ← 行情
├── coingecko/       ← 行情
├── stooq/           ← 行情
├── finnhub/         ← 行情
├── cash/            ← 行情
├── board/           ← ✓ 按领域
├── forex/           ← ✓ 按领域
├── fund/            ← ✓ 按领域
├── corporate/       ← ✓ 按领域
└── macro/           ← ✓ 按领域（但有 macro/collector/ 镜像）

news/collector/      ← 按领域（但不在 collector/ 内）
macro/collector/     ← 按领域（但 collector/macro/ 也有一组 macro collector）
board/collect/       ← 按领域（但叫 collect 不叫 collector）
profile/collection/  ← 拼写错误
fund/collect/        ← 按领域（与 collector/fund/ 重复——有两处 fund 采集代码）
```

**后果**：`collector/sina/SinaMarketCollector` 跟 `collector/sina/SinaFuturesClient` 在同一包但不是同一领域；`collector/fund/EastMoneyFundCollector` 跟 `fund/collect/FundHoldingCollectorImpl` 在不同包但都是基金领域。

#### 问题 2：四种角色命名不统一（Rule 12 违反）

| 当前 | 语义 | 问题 |
|------|------|------|
| `SinaMarketCollector` | 采集新浪行情 | `MarketCollector` 暗示行情，与其他领域 Collector 不一致 |
| `EastMoneyBoardDailyCloseSource` | 采集东方财富板块日线 | "Source" 跟 "Collector" 语义重合 |
| `FundHoldingSource` | 采集基金持仓 | 同上 |
| `EastMoneyFundProfileCollectorImpl` | 采集基金档案 | 这里又叫 `Collector` |
| `CollectorRegistry` | 管理行情 Collector | 只管理 `MarketDataCollector`，不管理 Source |

**命名冲突**：`collector/` 包里的 `*Source` 实际上是 "collector" 的别名。Source 在语义上是 "源头"（提供者），但在架构上是 "采集器"（主动拉取）。不如统一叫 `*Collector`。

#### 问题 3：`persistence/` 根目录扁平化（Rule 15f 违反）

当前 `persistence/` 根目录混合存放：

```
persistence/
├── QuoteEntity.kt          ← 行情
├── CandleEntity.kt         ← 行情
├── InstrumentEntity.kt     ← 工具
├── BoardEntity.kt          ← 板块
├── BoardDailyEntity.kt     ← 板块
├── BoardMembershipEntity.kt← 板块
├── CandleStoragePolicy.kt  ← 行情
├── MarketDataStoragePolicy.kt
└── ...（~20 文件）
```

对比 portfolio 的每个 feature 自管 `persistence/`，market 把行情/板块/工具的 Entity 和 Repository 全部平铺在根 `persistence/` 下。跨领域依赖发生在这里——`BoardQueryImpl` 可以轻易 import `QuoteRepository` 而没有任何 package 屏障。

### 对比 portfolio：领域分包标杆

```
portfolio/                         market/
├── trade/                         ├── quote/
│   ├── TradeProvider.kt            │   ├── collector/ ← 所有行情数据源
│   ├── TradeProviderImpl.kt        │   │   ├── eastmoney/
│   ├── persistence/  ← 自管        │   │   ├── sina/
│   └── ...                         │   │   └── ...
│                                   │   └── persistence/ ← Quote, Candle Entity
├── holding/                       ├── board/
│   ├── HoldingProvider.kt          │   ├── collect/
│   ├── HoldingProviderImpl.kt      │   ├── identity/
│   └── persistence/  ← 自管        │   └── persistence/ ← Board, BoardDaily Entity
│                                   │
├── event/                         ├── forex/
│   └── persistence/                │   ├── collector/
│                                   │   └── persistence/
├── analysis/                      ├── fund/
│   └── pnl/                        │   ├── collect/
│                                   │   ├── persistence/
│                                   │   └── schedule/
│                                   ├── news/
│                                   │   ├── collector/  ✓
│                                   │   ├── persistence/ ✓
│                                   │   ├── pipeline/   ✓
│                                   │   └── schedule/   ✓
│                                   ├── macro/
│                                   │   ├── collector/  ✓
│                                   │   ├── persistence/ ✓
│                                   │   └── schedule/   ✓
│                                   ├── corporate/
│                                   │   ├── collector/
│                                   │   └── persistence/
│                                   ├── profile/
│                                   │   ├── collector/  ← 原 collection/ 修复拼写
│                                   │   └── persistence/
│                                   ├── instrument/
│                                   │   ├── discovery/
│                                   │   └── registry/
│                                   ├── calendar/
│                                   ├── currency/
│                                   ├── query/       ← 聚合查询
│                                   ├── schedule/    ← 调度
│                                   └── service/     ← InstrumentWatchlist
```

### 目标包结构（完整对应关系）

| 当前路径                                                  | 当前文件                                        | 目标路径                              | 理由                                                 |
|-------------------------------------------------------|---------------------------------------------|-----------------------------------|----------------------------------------------------|
| `collector/eastmoney/*`                               | EastMoneyMarketCollector, EastMoneyClient 等 | `quote/collector/eastmoney/`      | 行情专属                                               |
| `collector/sina/*`                                    | SinaMarketCollector, SinaStockClient 等      | `quote/collector/sina/`           | 行情专属                                               |
| `collector/tencent/*`                                 | TencentMarketCollector 等                    | `quote/collector/tencent/`        | 行情专属                                               |
| `collector/yahoo/*`                                   | YahooMarketCollector 等                      | `quote/collector/yahoo/`          | 行情专属                                               |
| `collector/coingecko/*`                               | CoinGeckoMarketCollector 等                  | `quote/collector/coingecko/`      | 行情专属                                               |
| `collector/stooq/*`                                   | StooqMarketCollector 等                      | `quote/collector/stooq/`          | 行情专属                                               |
| `collector/finnhub/*`                                 | FinnHubMarketCollector 等                    | `quote/collector/finnhub/`        | 行情专属                                               |
| `collector/cash/*`                                    | CashMarketCollector 等                       | `quote/collector/cash/`           | 行情专属                                               |
| `collector/futures/*`                                 | FuturesExchangeResolver 等                   | `upstream/eastmoney/futures/`     | 东方财富期货市场 ID 规则，供多个采集场景复用                           |
| `collector/board/*`                                   | EastMoneyBoardDailyCloseSource 等            | `board/collect/`                  | 已存在，移入                                             |
| `collector/forex/*`                                   | EastMoneyForexCollector 等                   | `forex/collector/`                | 新建领域包                                              |
| `collector/fund/*`                                    | EastMoneyFundCollector 等                    | `fund/collect/`                   | 合并到已有 fund/collect/                                |
| `collector/corporate/*`                               | AlphaVantageCorporateActionCollector 等      | `corporate/collector/`            | 新建领域包                                              |
| `collector/macro/*`                                   | EastMoneyMacroClient 等                      | `macro/collector/`                | 已存在，移入                                             |
| `collector/eastmoney/captcha/*`                       | EastMoneyCaptchaSolver 等                    | `upstream/eastmoney/captcha/`     | 东方财富 provider 边界内的跨领域共享                            |
| `collector/eastmoney/ExchangeResolver.kt`             | 东方财富 ID 解析                                  | `upstream/eastmoney/`             | 东方财富 provider 边界内的跨领域共享                            |
| `collector/eastmoney/SecidResolver.kt`                | secid 解析                                    | `upstream/eastmoney/`             | 东方财富 provider 边界内的跨领域共享                            |
| `collector/eastmoney/EastMoneyInstrumentDiscovery.kt` | 工具发现                                        | `instrument/discovery/eastmoney/` | 工具领域                                               |
| `collector/eastmoney/EastMoneyDiscoveryClient.kt`     | 发现 HTTP 客户端                                 | `upstream/eastmoney/`             | 共享东方财富 HTTP client，Discovery 只编排工具发现               |
| `collector/sina/SinaFuturesClient.kt`                 | 新浪期货客户端                                     | `quote/collector/sina/`           | 新浪 provider 下的行情 client，与 Sina price collector 同边界 |
| `collector/sina/SinaHkClient.kt`                      | 新浪港股客户端                                     | `quote/collector/sina/`           | 行情                                                 |
| `profile/collection/*`                                | InstrumentProfileCollector 等                | `profile/collector/`              | 修复拼写                                               |
| `collector/CnExchangeSymbol.kt`                       | 中国交易所符号                                     | `exchange/cn/`                    | 中国交易所符号规则，不属于单一 provider                           |
| `collector/CollectorRegistry.kt`                      | 行情 Collector 注册表                            | `quote/`                          | 行情专属                                               |
| `collector/RateLimiter.kt`                            | 速率限制                                        | `config/`                         | 跨领域共享                                              |
| `collector/SourceHealthMonitor.kt`                    | 源健康监控                                       | `config/`                         | 跨领域共享                                              |
| `collector/MarketSourceConfigKeys.kt`                 | 配置键                                         | `config/`                         | 跨领域共享                                              |
| `persistence/*`                                       | Quote/Candle/Board/Instrument Entity        | 按领域分发                             | Rule 15f 隔离                                        |

### Parser 去 bean 化

**现状**：28 个 Parser 文件，~18 个 `@Component` bean（如 `SinaQuoteParser`, `EastMoneyQuoteParser`, `EastMoneyFundParser`, `SinaBoardParser`, `YahooChartParser` 等），~10 个手动构造（如 `GoogleNewsParser`, `CninfoFundAnnouncementParser` 等）。

**规则**：Parser 是纯转换函数（raw bytes/JSON → domain object），无状态、无生命周期、无 AOP 需求。不应是 Spring bean。

**方案**：
- 删除全部 `@Component` 注解
- 改为构造函数注入 `ObjectMapper`：`class EastMoneyQuoteParser(private val objectMapper: ObjectMapper)`
- 在 Collector 中手动实例化：`val parser = EastMoneyQuoteParser(objectMapper)`
- 参考 `GoogleNewsParser`（已手动构造）的做法

### 命名统一（Rule 12）

| 当前 | 目标 | 类型 |
|------|------|------|
| `BoardMembershipSource` | `BoardMembershipCollector` | Source → Collector |
| `FundHoldingSource` | `FundHoldingCollector` | Source → Collector |
| `BoardDailyCloseSource` | `BoardDailyCloseCollector` | Source → Collector |
| `EastMoneyBoardDailyCloseSource` | `EastMoneyBoardDailyCloseCollector` | Source → Collector |
| `SinaBoardMembershipSource` | `SinaBoardMembershipCollector` | Source → Collector |
| `EastMoneyBoardMembershipSource` | `EastMoneyBoardMembershipCollector` | Source → Collector |
| `EastMoneyFundHoldingSource` | `EastMoneyFundHoldingCollector` | Source → Collector |
| `DanjuanFundHoldingSource` | `DanjuanFundHoldingCollector` | Source → Collector |
| `EastMoneyFundPositionSource` | `EastMoneyFundPositionCollector` | Source → Collector |
| `WatchlistServiceImpl` | `InstrumentWatchlist` | Service → 角色名 |
| `CollectorRegistry` | 保留（明确管理行情 Collector） | — |
| `SinaMarketCollector` | `SinaQuoteCollector` | MarketCollector → QuoteCollector |

### Rule 检查：12 / 13 / 15a-m / 16 / 17

| Rule | 检查结果 | 详情 |
|------|---------|------|
| 12 (Avoid Service/Manager) | ⚠️ | market 已完成 `WatchlistServiceImpl` → `InstrumentWatchlist`、`CollectorRegistry` → `PriceDataCollectorRegistry`；其它模块仍按后续范围处理 |
| 13 (Interface+Impl) | ✅ | 基本遵循，`*Service` 除外 |
| 15a (Design before code) | ⚠️ | `BoardDailyScheduler` 暂不处理；`MarketNewsRepository` TODO 仍待后续确认 |
| 15b (Small cohesive) | ⚠️ | market collector 分包/命名已完成；`MarketQueryImpl` 仍偏大，后续与 null/error 语义一起处理 |
| 15c (Single-purpose) | ⚠️ | `MarketQueryImpl.candles()` 的缓存/DB/采集/持久化边界仍待后续收窄 |
| 15d (SOLID) | ⚠️ | 大多数遵循，但 SIP 不明显 |
| 15e (Encapsulate rules) | ✅ | `BoardIdentityResolverImpl`, `ExchangeRateProviderImpl` 封装良好 |
| 15f (Low coupling / persistence isolation) | ⚠️ | market persistence 根目录平铺已完成拆分；portfolio 跨 feature persistence 隔离仍待继续 |
| 15g (Composition > inheritance) | ✅ | |
| 15h (Explicit state) | ⚠️ | `MarketQueryImpl` 返回 null 表示数据未找到 |
| 15i (Avoid unnecessary abstraction) | ✅ | `MarketDataCollector` 已改为 `PriceDataCollector`，并去掉旧 `CollectedQuote` wrapper |
| 15j (Tell, don't ask) | ⚠️ | `AdminDataController` 拉取 4 个 Repository |
| 15k (Law of Demeter) | ✅ | |
| 15l (No hidden fallback) | ✅ | |
| 15m (Readable over clever) | ✅ | |
| 16 (Money type) | ✅ | 行情模块使用 `Money`（需确认所有 quote/candle 路径一致）|
| 17 (Internal native currency) | ✅ | QuoteEntity 存 native currency + 金额 |

---

## 八、其他发现

### `compenent` 拼写错误
**路径：** `server/src/main/java/com/lamprism/stoxio/server/web/configuration/compenent/`
**文件：** `ForwardedHeaderDelegateFilter.java`, `WebDelegateSecurityHandler.java`
**修正：** `compenent` → `component`

### `impl` 大小写不一致
**路径：** `market/board/collect/impl/ConstituentBoardDailyCloseSource.kt`
**问题：** 使用小写 `impl`，其余模块使用 `Impl`（如 `market/collector/eastmoney/EastMoneyQuoteParser.java` 旁无 `impl`）
**修正：** `impl/` → `Impl/` 保持大写，或与项目规范同步。目前仅此一处。

### 测试覆盖严重不足
仅 **3 个测试文件** 跨整个项目：

| 文件 | 模块 |
|------|------|
| `EastMoneyFundHoldingParserTest.kt` | market-service |
| `EastMoneyCookieIdentityTest.kt` | market-service |
| `ToolArgumentsTest.kt` | agent-service |

**17/19 模块零测试** — 包括 server, portfolio(api+service), security(api+service), user(api+service), config(api+service), push(notification api+service), agent-api, market-api, common, common-data, infra

### `AdminServiceImpl` 9 deps
**位置：** `server/.../service/AdminServiceImpl.kt`
**注入：** userRepository, holdingStatistics, conversationRepository, quoteRepository, marketNewsRepository, macroDataRepository, marketCollectScheduler, newsCollectScheduler, macroCollectScheduler
**评价：** 职责单一（仅 `overview()` 方法），9 deps 可接受但超阈值。考虑引入 `AdminDataGateway` 聚合器或拆为更小查询。

### `TradeProviderImpl.settleTrade()` 11 参数
**位置：** `portfolio/.../trade/TradeProviderImpl.kt:146`
**参数：** userId, instrumentId, amount, tradedAt, feeDetail, side, quantity, feeView, priceResolution, nativeCurrency, fxRate
**建议：** 保持平铺参数（已检查确认无现有领域对象可自然替代，见 §0 参数对象规则检查结果）。

---

## 九、Admin 模块架构问题

Admin 模块位于 `server/` 下，含 11 个 Controller + 1 个 Service (`AdminServiceImpl`)。主要问题：

### 9.1 Controller 直接注入 Repository（DIP 违反）

| Controller | 注入 | 问题 |
|-----------|------|------|
| `AdminDataController` | `InstrumentRepository`, `QuoteRepository`, `MarketNewsRepository`, `MacroDataRepository`（共 **4 个 Repository**） | 绕过 service/query 层，直接使用 JPA 接口 |
| `AdminAiModelController` | `AiModelRepository` | 直接 `repository.save()` entity |

### 9.2 Controller 含业务逻辑

| Controller | 位置 | 逻辑说明 |
|-----------|------|---------|
| `AdminConfigController` | `parse()` :91-109 | 7 种配置类型的字符串→类型转换（String/Int/Long/Float/Double/Boolean/Set），应属于 `ConfigProvider` |
| `AdminAiModelController` | `apply()` :60-69 | entity 字段映射逻辑，应属于 `AiModelAdminService` |
| `AdminConversationController` | :63-86 | 消息过滤/树展平逻辑，应属于 `ConversationHistory` 或专用转换器 |
| `AdminUserDataController` | `detail()` | 组合 7 个 provider 数据为 UserDetailView，建议引入 `UserDetailAssembler` |

### 9.3 高依赖但职责单一

| 类 | deps | 评价 |
|----|------|------|
| `AdminServiceImpl` | **9**（6 repos + 3 schedulers） | 仪表盘聚合门面，职责集中，可接受 |
| `AdminUserDataController` | **7** | 在 controller 层面做视图组合，建议下沉到 `UserDetailAssembler` |

### 9.4 干净 Controller（纯委派，✓）

`AdminOverviewController`(1 dep)、`AdminAnnouncementController`(1 dep)、`AdminInstrumentEventController`(1 dep)、`AdminCollectionController`(2 deps)、`AdminInvitationCodeController`(2 deps)、`AdminUserController`(3 deps)

---

## 十、优先级

### 10.1 已完成

| 状态 | 事项 | 模块 |
|------|------|------|
| ✅ Done | Market 模块主线重构：Parser 去 bean、`*Source` → `*Collector`、按领域/provider 分包、market persistence 拆分、`market.share` 退役 | market |
| ✅ Done | `MarketCollectScheduler` 持久化边界：已改为 `WatchedInstrumentQuery` + `CollectedQuoteWriter` + `CollectedCandleWriter` | market |
| ✅ Done | `FundQueryImpl` provider 依赖：已以 `FundNavReader` 隔离，EastMoney 细节留在 `EastMoneyFundNavReader` | market |
| ✅ Done | `market-api` 根包平铺：根包保留基础语言/入口，其余 API 类型按 feature 分包 | market |
| ✅ Done | `MarketQuery` duplicate/limit-based candle API 清理，REST 和前端 candle 调用改为显式日期范围 | market/server/frontend |
| ✅ Done | `CollectedMarketDataBrowser` admin browsing 边界、server admin data view 去 JPA entity 依赖 | market/server |
| ✅ Done | `WatchlistServiceImpl` → `InstrumentWatchlist`、`MarketDataCollector` → `PriceDataCollector`、`CollectedQuote` wrapper 删除 | market |
| ✅ Done | Portfolio 持久化隔离：事件同步/影响 Job、PnL、持仓快照、事件记录读取改为窄角色接口；`TradeProviderImpl` 不再直接写 holding | portfolio |
| ✅ Done | Agent task runner / error handling：`UnavailableTaskAgentRunner` 改用 `TaskAgentUnavailableException`，headless tier 缺失不再 `!!` | agent |
| ✅ Done | Directive snapshot fetcher 桩清理：`fetch` 非空，捕获失败按 occurrence 隔离 | agent |
| ✅ Done | `ConversationHistory` 拆分为 `ConversationWriter` / `ConversationReader` / `ConversationOrganizer`，快照装饰器改为 writer-only | agent |
| ✅ Done | Portfolio 事件 payload type-dispatch 清理：payload 自校验并暴露 cash/quantity/impact 行为 | portfolio |
| ✅ Done | Agent schedule OCP 清理：action runner 与 trigger schedule rule 策略化，Executor/创建服务不再直接按 action/trigger 类型分发 | agent |
| ✅ Done | Portfolio fee/date OCP 清理：fee rule estimator 策略化；trade/price date 复用 `market.calendar.MarketRegion` | portfolio/market-api |
| ✅ Done | Market 非 Board OCP 清理：`TradingCalendarImpl` 改为 region calendar 规则列表；news pipeline source priority / trusted summary 规则改为 `NewsSourceReputation` | market |
| ✅ Done | Service Layer Nullable Cleanup 主线：`ExchangeRateProvider` 公开汇率方法非空；partial conversion 本地捕获汇率缺失；`PortfolioAnalyzer.findPosition` 表达可缺失查询 | market/portfolio |

### 10.2 继续推进

| 优先级 | 事项 | 模块 |
|--------|------|------|
| **P1** | Service Layer Nullable Cleanup 后续扫描：继续评估其它公开 API 是否需改名或改为异常 | agent/market/portfolio |
| **P2** | AdminConfigController.parse() 逻辑下沉到 ConfigProvider | server |
| **P2** | AdminUserDataController detail() → UserDetailAssembler 抽取 | server |
| **P2** | 非 ASCII 字符清理（agent 10 文件）+ impl 大小写 | agent/market |

### 10.3 暂不处理

| 状态 | 事项 | 模块 |
|------|------|------|
| ⏸ Deferred | Board daily refresh：`BoardDailyScheduler` / `BoardQueryImpl.refresh()` 暂不进入下一批 | market |
| ⏸ Deferred | 测试覆盖扩展 | all |

---
