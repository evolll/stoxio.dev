# Overseas Data Sources — Social Sources (Phase 3 & 4)

> 2026-06-25. Extracted from `2026-06-14-overseas-data-sources` (archived).
> Phase 1 (market data) and Phase 2 (news) are complete. Phase 3 & 4 were paused due to
> free + commercially-safe social source scarcity. Resume when feasible.

## Phase 3: Social Media Sources

### SocialPost 抽象模型
- [ ] `SocialPost` domain model: `id`, `platform`, `author`, `content`, `postedAt`, `sentiment` (score), `symbols` (mentioned instrument codes), `url`
- [ ] `SocialMediaCollector` 接口平行于 `NewsCollector`
- [ ] `SocialMediaCollectorRegistry` 注册表，按 `(type, region)` 路由
- [ ] `social_post` 表 + entity/repository
- [ ] 情绪打分逻辑（text 分析 → bull%/bear%/neutral）

### 候选源实测
- [ ] **StockTwits** 商用可用性实测
- [ ] **Reddit** 免费档商用条款确认
- [ ] 其他候选源评估（如可行）

## Phase 4: Agent Social Tools

- [ ] `SocialAdvisorTool`:
  - `socialSentiment(symbol, n)` → `SentimentScore`
  - `trendingTickers(n)` → 热议榜
- [ ] `AdvisorSystemPrompt`：加入社交情绪引用说明
- [ ] `SocialBrief` 模型（对标 `NewsBrief`）
- [ ] 统一 config keys：`market.source.reddit.*`, `market.social.*`

## 前提条件
- 免费+商用安全的社交数据源确认可用
