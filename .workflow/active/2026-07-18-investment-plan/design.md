# 定投计划设计

**日期**: 2026-07-19  
**状态**: 方案已确认，当前工作区实现进行中，尚未完成验收

## 1. 目标与范围

定投计划由 portfolio 模块负责，根据用户配置的规则生成虚拟买入交易，供现有持仓、成本、收益和 Agent 分析使用。

定投只表达“定期、定额买入”，不连接真实资金、券商或支付渠道，也不承担自动扣款或自动投顾职责。

第一版支持以下标的类型:

- `FUND`
- `STOCK`
- `ETF`
- `BOND`

第一版暂不支持 `CRYPTO` 和 `FUTURES`。期货需要独立处理合约乘数、保证金、杠杆、到期和换月，不能直接复用固定金额买入规则。

## 2. 业务规则

### 2.1 计划配置

- 一个计划只绑定一个 `instrumentId`。
- 同一用户可以对同一标的创建多个有效计划；每个计划独立生成交易。
- 每期使用固定总投入金额，不固定买入数量。
- 金额使用 `Money(amount, currency)` 保存，币种在创建时固定，不随用户展示货币变化。
- 费用包含在每期总投入金额内，先扣除费用，再计算买入数量。
- 定投只支持买入，不包含止盈、赎回或自动卖出。
- 创建计划时 `startDate` 不得早于当前日期；创建计划不补写历史交易。
- `endDate` 可选且包含当天。`scheduledAt <= endDate` 的周期可以执行，之后不再生成新周期。

### 2.2 周期与日期

不向用户暴露 Cron，支持三种结构化频率:

- `DAILY`: 每个标的交易日执行；非交易日不产生执行，不额外补投。
- `WEEKLY`: 指定星期几执行。
- `MONTHLY`: 指定每月 1 到 31 日执行。

日期调整规则:

- `WEEKLY` 和 `MONTHLY` 的计划日遇到非交易日时，顺延到下一个有效交易日。
- 月度目标日不存在时，先取当月最后一个日历日，再按交易日规则顺延。例如 2 月 31 日先按 2 月 28 日或 29 日处理。
- 执行时间按标的所属市场的本地时区解释。
- 计划时间落在午休、收盘后等非交易时段时，顺延到下一个交易时段；跨日时顺延到下一个交易日开盘。
- 只为到期或逾期周期生成执行记录，不预先创建未来周期。

### 2.3 价格、汇率与费用

- `FUND` 使用基金交易日的 NAV；NAV 尚未可用时，关联交易进入现有 `PENDING_PRICE` 流程。
- `STOCK`、`ETF`、`BOND` 在计划配置的盘中执行时间使用所属市场的最新行情或分钟线价格。
- 不对非基金标的统一假设收盘价。收盘价模式属于未来明确的回测或模拟执行能力。
- 价格或汇率暂时不可用时分别使用现有 `PENDING_PRICE` 或 `PENDING_FX` 交易状态，不使用错误的替代值。
- 没有费用配置时按零费用处理。
- 买入数量使用扣除费用后的可交易金额计算，继续使用现有 `BigDecimal` 数量模型，不模拟真实券商整手限制。

## 3. 计划生命周期

计划状态只有以下四种:

| 状态 | 语义 |
| --- | --- |
| `ACTIVE` | 正常生成到期和逾期执行记录 |
| `PAUSED` | 停止生成新的执行记录；已生成的执行继续处理；恢复后不补暂停期间 |
| `CANCELED` | 用户永久结束计划，不可恢复；停止未来周期生成；已生成的执行和交易继续处理 |
| `COMPLETED` | 到达包含当天的 `endDate` 后由系统自动完成；已生成的执行继续处理 |

单期执行失败不改变计划状态。计划保持 `ACTIVE`，后续周期继续按规则生成。

计划修改规则:

- 金额、频率、周期参数、执行时间和 `endDate` 可以修改。
- 修改生效前，先按旧规则物化已经到期但尚未生成的周期；之后的周期使用新规则。
- 已生成的执行记录保留自己的规则快照，不因计划修改而改变。
- `instrumentId` 不允许修改。更换标的时结束旧计划并创建新计划。
- 第一版不提供执行记录级别的取消、替换或手工重试接口。
- 计划取消不自动取消已生成的交易；交易纠错沿用通用交易能力，不在定投模块中增加来源专用逻辑。

## 4. 执行记录

`InvestmentPlanExecution` 表示计划的一个周期事实和待处理工作，不镜像交易生命周期。

### 4.1 状态

| 状态 | 语义 |
| --- | --- |
| `PENDING` | 周期已物化，但交易尚未创建成功或创建流程仍待重试 |
| `CREATED` | 已创建并关联交易；不关心交易当前是 `PENDING_PRICE`、`PENDING_FX`、`SETTLED` 还是 `CANCELLED` |
| `FAILED` | 由于不可重试的业务错误无法创建交易 |

价格、汇率或系统暂时不可用时，执行保持 `PENDING`，由 Job 自动重试。参数非法、标的不支持等业务错误进入 `FAILED`，不自动重试。重试只更新原执行记录，不生成第二条执行记录或第二笔交易。

失败信息使用稳定的 `InvestmentPlanFailureReason` 类型代码和结构化详情保存，不持久化展示文案。

### 4.2 规则快照

每条执行记录保存当期的强类型规则快照，至少包含:

- `schemaVersion`
- `instrumentId`
- amount and currency
- frequency and cycle parameters
- execution time
- start and end boundary used for the cycle

快照使用版本化 JSON payload。第一版不建立 `InvestmentPlanRevision` 表，也不把快照字段拆成大量独立列。

## 5. 调度与交易写入

定投使用 portfolio 自己的 Job Runner，不复用 `ScheduledAgentTask`，也不让 Agent 或 LLM 参与执行判断。

### 5.1 周期物化

Job 分页扫描 `ACTIVE` 计划，根据 `startDate`、`endDate`、最新执行记录和交易日历计算到期周期，并按 `(planResourceId, scheduledAt)` 生成唯一执行记录。

系统停机导致的有效周期全部补生成，不丢弃中间周期。每次恢复批次最多处理 100 个周期，后续批次继续处理剩余周期。用户主动暂停期间的周期不补生成。

新建计划只从自身 `startDate` 开始，不追溯生成历史周期。

### 5.2 交易创建

交易数据解析、价格查询、汇率查询和费用解析全部在数据库事务之外完成。解析完成后，使用短事务完成以下写入:

1. 锁定并重新检查 `InvestmentPlanExecution` 仍为 `PENDING`。
2. 写入交易记录。
3. 写入交易与执行记录的关联。
4. 将执行记录更新为 `CREATED`。

交易、执行状态和关联关系在同一数据库事务中提交。事务提交前发生崩溃时不会留下半条关联关系；并发处理同一执行记录时，只有持有执行记录锁的处理者可以写入交易。

`TradeProvider` 保持来源无关，不接收 `TradeOrigin`、调用方提供的 `idempotencyKey` 或交易 `resourceId`。交易身份由交易持久化流程生成。现有交易流程需要拆分出可复用的、来源无关的交易数据解析和数据库写入边界，定投执行器只负责计划规则和执行记录。

关联交易创建后，交易自己的 `PENDING_PRICE`、`PENDING_FX`、`SETTLED` 和 `CANCELLED` 生命周期继续由 portfolio 交易模块负责。现有 `PendingTradeSettlementScheduler` 负责价格和汇率待结算，不增加定投专用的 `retryAt` 或 `attempt` 字段，也不把交易状态同步回执行状态。

## 6. 最小数据库结构

### 6.1 `investment_plan`

使用项目约定的双重身份:

- 内部自增 `Long id`
- 对外 `resourceId`，使用 ULID

业务列:

- `userId`
- `instrumentId`
- `amount` and `currency`
- `frequency`
- `weekday` or `dayOfMonth`
- `executionTime`
- `startDate` and optional `endDate`
- `status`
- `createdAt` and `updatedAt`

不增加 `nextExecutionAt`。下一执行时间由计划规则、交易日历和最新执行记录计算得到。

建议索引:

- unique `resourceId`
- `(userId, status, resourceId)`

### 6.2 `investment_plan_execution`

使用同样的双重身份:

- 内部自增 `Long id`
- 对外 `resourceId`，使用 ULID

业务列:

- `planResourceId`
- `scheduledAt`
- `status`
- typed rule snapshot JSON
- optional `tradeResourceId`
- `failureReasonCode`
- structured `failureDetails` JSON
- `createdAt` and `updatedAt`

约束和索引:

- unique `(planResourceId, scheduledAt)`，保证一个计划周期最多一条执行记录
- `(status, scheduledAt)`，供待处理执行扫描
- `(planResourceId, scheduledAt)`，供计划历史和周期定位

执行表不增加以下字段:

- `nextExecutionAt`
- `TradeStatus` 或其他交易状态镜像
- 实际交易价格、数量或结算时间
- 通知状态和通知文案
- 独立的计划版本号或 `InvestmentPlanRevision` 外键

金额字段遵循项目 Money 和精度约定，数据库使用金额数值列和独立币种列；Liquibase 不使用未声明大小写语义的原始 `varchar`。

## 7. REST、Agent 与前端

### 7.1 REST API

资源路径统一使用短资源名 `/plans`:

| Method | Path | Purpose |
| --- | --- | --- |
| `GET` | `/api/v1/user/portfolio/plans` | List plans |
| `POST` | `/api/v1/user/portfolio/plans` | Create a plan |
| `GET` | `/api/v1/user/portfolio/plans/{planId}` | Get plan details |
| `PATCH` | `/api/v1/user/portfolio/plans/{planId}` | Update plan rules |
| `PUT` | `/api/v1/user/portfolio/plans/{planId}/status` | Pause, resume, or cancel a plan |
| `GET` | `/api/v1/user/portfolio/plans/{planId}/executions` | Get execution history |
| `GET` | `/api/v1/user/portfolio/plans/previews` | Preview future execution dates |

`COMPLETED` 只能由系统自动设置。执行记录只有查询接口，没有定投专用取消、替换或重试接口。

预览接口使用 GET，不产生数据库写入，接收 `instrumentId`、`amount`、`currency`、`frequency`、`weekday` 或 `dayOfMonth`、`executionTime` 和 `startDate`，返回未来 3 到 5 次经过交易日调整的执行日期。

接口返回的下一执行时间是计算结果，不对应数据库列。

### 7.2 Agent

第一版只提供两个只读工具:

- `portfolio_list_plans`
- `portfolio_list_plan_executions`

不提供创建、修改、暂停、取消或重试工具，不自动注入定投上下文。执行历史只在用户明确查询时读取。

### 7.3 前端

- 在 `/portfolio/plans` 提供独立计划页面，不增加顶层导航。
- Portfolio 入口链接到计划列表。
- 列表展示标的、金额、周期、状态、计算出的下一执行日和累计投入。
- 详情展示计划规则、执行历史和关联交易摘要。
- 创建和编辑使用同一套表单，并显示未来 3 到 5 次日期预览。
- 暂停、恢复和取消只操作计划状态，不直接操作已生成交易。

第一版暂不接入通知模块。待处理、失败、暂停、取消和自动完成状态通过 REST、前端和 Agent 查询获得。

## 8. 明确不纳入第一版

- `CRYPTO` 和 `FUTURES` 定投
- 自动扣款、真实资金和券商连接
- 计划版本表
- 交易来源字段、通用幂等键或调用方指定交易身份
- 定投专用交易取消、替换和重试接口
- 执行记录对交易状态的镜像或同步 Job
- 通知发送和通知字段
- 新增单元测试

## 9. 当前状态

- 定投方案已完成设计确认。
- 本文已按最终结论整理，旧的开放问题和已撤回方案不再作为实现依据。
- 当前工作区已经出现 portfolio 定投领域模型、持久化、Liquibase 表结构、Job 调度、周期物化、执行处理、REST Controller，以及来源无关的交易准备拆分。
- 当前工作区仍未形成可验收基线：前端 `/portfolio/plans` 页面和 Agent 只读工具尚未接入，定投专项测试尚未添加，代码尚未提交；当前环境也缺少 JDK，无法执行编译验证。
- 在这些条件完成前，不能把定投标记为生产已完成，也不能把工作区代码作为后续设计的稳定依赖。
