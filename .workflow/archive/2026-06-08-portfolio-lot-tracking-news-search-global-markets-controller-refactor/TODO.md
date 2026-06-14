# TODO

## High Priority

### 1. Replace in-memory cache with Caffeine
- `EastMoneyInstrumentDiscovery` uses plain `ConcurrentHashMap` with TTL for catalog cache
- Replace with Caffeine for proper eviction, size-bounded caching, stats

---

## Design Decisions (confirmed)

### 2. Buy price lookup: 成本回溯
- 用户只输入买入日期，系统自动查那天收盘价作为买入价
- 参考同花顺"成本回溯"功能
- **流程：** 用户输入买入日期 → 查本地 price_cache → 未命中则调上游 API 获取 → 缓存到 price_cache → 返回收盘价
- 允许用户手动覆盖自动填充的价格（如记得是限价单）

### 3. Cost basis: 移动加权平均 + Lot 追踪
- **用户看到的：** 移动加权平均成本（同花顺/雪球标准，用户最熟悉）
- **内部追踪：** 按 FIFO 保留 lot 记录，支持未来税务计算
- **数据模型：**
  ```
  transactions: 记录每笔交易（买入/卖出/分红/拆股）
  lots: 追踪每个买入批次的剩余数量和成本
  price_cache: 缓存历史收盘价（不可变，永久保留）
  corporate_actions: 记录分红/拆股等公司行为
  ```
- **多次买入同一股票：** 每次买入创建一个 lot，卖出时按选定方法（默认 FIFO）消费 lot
- **分红再投资：** 视为一笔新的买入交易，创建新 lot
- **拆股：** 调整所有 lot 的数量和成本价

### 4. 持仓数据流（设计确认）
```
用户加持仓: {symbol: "600519", buyDate: "2023-01-15", quantity: 100}
  → 查 price_cache 获取买入日收盘价
  → 缓存未命中则调上游 fetchCandles(buyDate, buyDate) 获取并缓存
  → 创建 transaction 记录（type=BUY）
  → 创建 lot（buyDate, buyPrice, quantity, remainingQty=quantity）
  → 拉取 buyDate 到今天的 K 线并落库（用于技术分析）
  → 计算当前 P&L: (currentPrice - avgCost) * totalQuantity
```

### 5. Market info search: 实时搜索 + 混合存储
- **不做全量落库**（成本太高，个人项目不需要）
- **查询策略：** 先搜本地 DB → 不够则实时调上游 API → 返回给 Agent
- **适用场景：** 新闻、公告、研报、宏观数据
- **上游 API：** EastMoney 搜索 API（已有 EastMoneyNewsClient）
- **Agent 工具：** 提供 `searchNews(symbol, keyword, dateRange)` 工具，自动走混合查询
- **不引入 Elasticsearch/pgvector**（过度工程，当前阶段 PostgreSQL + 上游 API 足够）
- 未来如果需要 RAG，再考虑向量数据库

### 6. Text/image recognition for adding holdings
- 用户粘贴文字或截图 → Agent 识别 → 自动加持仓
- **Agent 只提取 3 个字段：** 代码/名称 + 买入日期 + 数量
- **系统处理其余：** 买入价查询、自选注册、K 线拉取、P&L 计算
- **Tool chain:**
  1. `searchInstrument(keyword)` — 已有
  2. `getPriceOnDate(symbol, date)` — 新增，查历史收盘价
  3. `addHolding(symbol, buyDate, quantity)` — 新增，组合上述能力
  4. `fetchCandles(symbol, period, startDate, endDate)` — 已有
  5. `getQuote(symbol)` — 已有
- **Phase 1:** 文字识别（LLM 自然语言理解）
- **Phase 2:** 图片识别（vision API / OCR）

### 7. Hong Kong and other market data (analysis only, no storage)
- 港股 + 全球市场数据，按需获取，不落库
- Agent 调上游 API → 返回分析结果
- EastMoney 港股: market prefix 116
- 典型场景：A/H 股联动、美股隔夜影响、全球市场概览

---

## Open Items (需要进一步讨论)

### 8. 拆股/分红处理
- A 股较少拆股，但港股/美股常见
- 分红在 A 股很普遍，需要考虑除权除息对 P&L 的影响
- **建议：** 第一版忽略拆股/分红调整，后续按需添加 corporate_actions 表
- 参考：同花顺/雪球都是后续才加的这个功能

### 9. 汇率处理
- 用户同时持有 A 股和美股，P&L 需要统一货币展示
- **建议：** 第一版只展示本币 P&L，不做汇率换算
- 后续可加简单汇率转换（央行中间价）
