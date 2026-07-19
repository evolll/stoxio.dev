# Financial Agent — Enhancement Phases

> 2026-06-25. Extracted from `2026-06-11-financial-agent-capabilities` (archived).
> Core agent capabilities done. These are the remaining optional enhancement phases.

> Status refresh 2026-07-19: technical analysis, facts, portfolio performance/risk, event-triggered reminders,
> and crypto market fallback have corresponding implementations. Remaining product work is mainly daily-brief
> specialization and production qualification; the local workspace currently has no JDK for verification.

Note: R3-6（价格提醒）is implemented through the general scheduling system and event matchers. R3-8（每日简报）is technically achievable through the same system but remains deferred as a dedicated product feature.

## TODO

- [x] R3-4 技术指标（MA/EMA/MACD/RSI/KDJ/布林带）
- [x] R3-5 基本面/财务数据（PE/PB/ROE/营收/利润）
- [x] R3-6 价格提醒（通用 Job 事件路由与价格匹配器已实现）
- [x] R3-7 组合风险分析（波动率/最大回撤/夏普/集中度/相关性）
- [ ] R3-8 每日简报（已确认延期，继续使用 Agent 通用定时任务）
- [x] R3-9 加密货币（CoinGecko 与 Yahoo fallback 已接入）
