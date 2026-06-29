# Stoxio Project Memory Index

## Domain knowledge

| Topic | File |
|-------|------|
| Code style & naming conventions | [code-style-conventions.md](code-style-conventions.md) |
| Build & run setup | [build-setup.md](build-setup.md) |
| Project structure & patterns | [project-structure.md](project-structure.md) |
| Agent design (memory index, model catalog, scheduling, tools) | [agent-design.md](agent-design.md) |
| Chat directives & askUser (inline fenced blocks, interactive feedback) | [chat-directives-and-askuser.md](chat-directives-and-askuser.md) |
| Market module capabilities | [market-module.md](market-module.md) |
| Market HTTP client & malformed Content-Type guard | [market-http-client.md](market-http-client.md) |
| Lampray framework patterns | [lampray-patterns.md](lampray-patterns.md) |
| Instrument ID & Money type design | [instrument-id-design.md](instrument-id-design.md) |
| Identifier vocabulary (instrumentId/code/type/symbol) | [identifier-vocabulary.md](identifier-vocabulary.md) |
| instrument table watched flag (scheduler set vs catalog) | [instrument-table-watched.md](instrument-table-watched.md) |
| Frontend conventions | [frontend-conventions.md](frontend-conventions.md) |
| Data sources & reachability | [data-source-reachability.md](data-source-reachability.md) |
| Overseas sources design (name i18n, content storage, compliance) | [overseas-sources-design.md](overseas-sources-design.md) |
| Macro data region design (CN/US, region-required API) | [macro-region-design.md](macro-region-design.md) |
| Social sentiment sources (cost/commercial limits, DEFERRED) | [social-sentiment-sources.md](social-sentiment-sources.md) |
| Market query strategy | [market-query-strategy.md](market-query-strategy.md) |
| No @Transactional around network I/O (pool exhaustion) | [no-transaction-around-network-io.md](no-transaction-around-network-io.md) |
| EastMoney captcha (reverse-engineered) | [eastmoney-captcha.md](eastmoney-captcha.md) |
| Portfolio aggregation, daily-PnL, trading calendar, boards | [portfolio-board-trading-calendar.md](portfolio-board-trading-calendar.md) |
| User lifecycle status (single enum, no booleans) | [user-status-design.md](user-status-design.md) |
| Notification module (push sub-module, Announcement + UserNotification, watermark reads) | [notification-module.md](notification-module.md) |
| Admin console patterns (lampray drill-in, config grouping, data browsing, provider layer) | [admin-console-patterns.md](admin-console-patterns.md) |

## Active work

| Workflow | Folder |
|----------|--------|
| Agent scheduling remaining (L3 credit, H hooks, S3 cadence) | `.workflow/active/2026-06-25-agent-scheduling-remaining/` |
| Cross-currency PnL + transaction_record fix | `.workflow/active/2026-06-25-cross-currency-pnl-transaction-record/` |
| Data source survey | `.workflow/active/2026-06-25-data-source-survey/` |
| Entity ID unification | `.workflow/active/2026-06-25-entity-id-unification/` |
| Financial agent enhancement phases | `.workflow/active/2026-06-25-financial-agent-enhancement-phases/` |
| Overseas social sources (phase 3 & 4, paused) | `.workflow/active/2026-06-25-overseas-social-sources/` |
| Reduce API calls + RESTful redesign | `.workflow/active/2026-06-25-reduce-api-calls/` |
| Service nullable cleanup | `.workflow/active/2026-06-25-service-nullable-cleanup/` |
| Trade fee and instrument profile | `.workflow/active/2026-06-30-trade-fee-and-instrument-profile/` |
| Directive snapshot system | `.workflow/active/2026-06-24-directive-snapshot-system/` |
| News acquisition optimization | `.workflow/active/2026-06-26-news-acquisition-optimization/` |

## Reference checkouts

- Lampray framework source: `/tmp/lampray/` (https://github.com/roll-w/lampray)
- AKShare (Python data-source reference): `/tmp/AKShare/`

## User preferences

- Respond in Chinese (mandatory instruction)
