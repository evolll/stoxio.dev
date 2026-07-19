# Agent Design Decisions

## Chat storage (Anthropic content-blocks model, finalized 2026-06-12)

One conversation = multiple turns. Each turn = 2 DB rows:
- **user row**: `role=user`, content = `{ blocks: [{ type:"text", text:"..." }] }`
- **assistant row**: `role=assistant`, content = `{ blocks: [thinking?, tool_call/tool_result pairs, text, directive?] }`

`ChatMessageContent` stores ordered `List<ContentBlock>`. No separate `message_type` column.
`ChatMessageMetadata` column stores `{ model?, inputTokens?, outputTokens?, totalTokens? }`.

All DB writes happen atomically in `onCompleteResponse`. `onError` writes nothing (no orphan data).

## Memory store (Caffeine-backed, NOT no-op)

`DatabaseChatMemoryStore` implements langchain4j `ChatMemoryStore`:
- `getMessages`: loads from Caffeine cache, falls back to DB on miss
- `updateMessages`: writes to Caffeine cache (langchain4j's tool-call loop needs this)
- After turn completes: `evict(conversationId)` so next turn re-reads from fresh DB state
- Cache: 10min expiry, max 200 entries

**memoryId == conversationId, NOT userId.** Each conversation has its own memory window.

## Window rebuild from blocks

`expandAssistantBlocks()` rebuilds langchain4j message sequence from stored blocks:
- thinking block → sets `AiMessage.thinking` field
- tool_call block → `AiMessage` with `ToolExecutionRequest`
- tool_result block → `ToolExecutionResultMessage` (id paired with preceding tool_call)
- text block → final `AiMessage.text`
- directive block → appended as text (frontend parses inline fences)

## Model catalog with tiers (replaces global config keys, since 2026-06-20)

**No longer reads model config from `AgentConfigKeys`** (MODEL_NAME/BASE_URL/API_KEY/PROVIDER/CONTEXT_WINDOW removed; only SYSTEM_PROMPT remains).

Instead, a DB-backed **model catalog** with tiered providers:

- `AiModelEntity` — dual-id (Long PK + ULID resourceId), unique per `AiModelTier`
- `AiModelTier` enum: FREE, PLUS, PREMIUM (each with credit cost, context window)
- `AiModelProviderImpl` — resolves `(tier) → model connection params` from DB
- `TieredAdvisorFactory` — builds 3 `StreamingInvestmentAdvisor` + 3 `InvestmentAdvisor` proxies at startup, keyed by tier
- `DynamicStreamingChatModel`/`DynamicChatModel` — immutable, tier as constructor param; delegate cache keyed by `(baseUrl, apiKey, modelName)` — admin swapping a tier's model auto-detected on next turn
- `ChatRequest.tier` (String, optional, defaults to FREE) — parsed to `AiModelTier` in controller
- `ConversationCompactor`/`ConversationTitleGenerator` — use per-tier advisors from the same map
- `@AdminApi` CRUD: `AdminAiModelController` — `GET /admin/models`, `GET|PUT /admin/models/{tier}`
- User-facing: `GET /advisor/models` → `ModelTierView[]` (resourceId, tier, contextWindow)
- Frontend: `TierSelector.vue` dropdown, `ContextUsageBar` uses selected tier's contextWindow

System prompt: `AdvisorSystemPrompt.TEXT` with `<instruments>`, `<analysis>`, `<rules>`, `<format>`, `<directives>`, `<asking>` sections. `SystemPromptProvider` returns it as a static prompt to preserve provider prompt-cache stability. Dynamic user context is moved out of the system prompt:
- New conversations get a hidden persisted synthetic tool pair named `stoxio_context_snapshot`, carrying username, profile, and a fixed Memory Index snapshot.
- Each user turn still persists model-only turn context with request time and page context.
- The bootstrap snapshot is a pinned model-window prefix but is filtered from user/admin transcript views.

`returnThinking(true)` + `sendThinking(true)` for DeepSeek thinking mode support.

## SSE streaming format

`ChatStreamEvent` sealed interface, JSON discriminated by `type` field:
- Token, Thinking, Tool(phase/name/args/resultPreview), Done(conversationId, usage), Error
- **No `Directive` event type** — directives are rendered inline via fenced code blocks (see chat-directives-and-askuser.md)

## Agent tools

- Single `instrumentId` parameter (canonical id like "STOCK_CN.600519")
- `market_resolve_instrument(query)` for discovery -> returns `InstrumentMatch { id, type, name }`
- Money amounts formatted as `Money.toCompactString()` ("CNY1800.00") for LLM
- `ToolCallResult<T>` wraps all returns (data vs error separation)
- `@P` annotation on every parameter with name + description
- `@field:Description` on POJO fields for structured tool params (langchain4j reads declared fields, not Kotlin getter)
- Tool names are explicit snake_case capability names grouped by domain (`market_*`, `news_*`,
  `portfolio_*`, `macro_*`, `memory_*`, `schedule_*`, `user_ask`). `news_get_article` returns bounded
  content slices with `offset` / `nextOffset` instead of dumping the full article by default.
- `portfolio_record_trade` is a mutation and must not accept date-only trade time. It requires an
  exact `tradedAt` (`yyyy-MM-dd HH:mm:ss` interpreted in the instrument market timezone, or ISO
  offset date-time). If the user gives only a date or relative time, the model must ask with
  `user_ask` before recording because trade price resolution is time-sensitive.

## Memory index (two-tier, since 2026-06-20)

`UserMemoryEntity` stores individual memory entries per user:
- Fields: `name`, `description`, `content`, `type` (PREFERENCE/FACT/WATCHLIST/TRADE_STYLE)
- Unique constraint: `(user_id, name)`
- `UserMemoryRepository`: `listForUser`, `findByName`, `upsertByName`, `deleteByName`

Conversation bootstrap sees a fixed Memory Index snapshot. The model can call `memory_list` when the snapshot may be stale, then fetch full content via `memory_recall(name)` only for relevant entries.

`risk_tolerance` migrated from `UserPreference` KV into `UserMemory` (removed from `PreferenceKeys.ALLOWED_KEYS`).

Agent tools: `memory_list`, `memory_save`, `memory_recall`, `memory_delete` on `UserMemoryAdvisorTool`. UserId resolved from conversationId lookup (not the buggy `@MemoryId userId: Long` pattern other tools use).

## Scheduling system (since 2026-06-20)

`ScheduledAgentTask` entity + repository for polymorphic scheduled tasks:
- `TaskTrigger`: Once (fixed datetime), Cron, Interval (seconds), Event (quote update)
- `TaskAction`: StaticNotify (bell/email), AgentRun (headless LLM)
- Status CAS: `PENDING → RUNNING → PENDING|DONE` for idempotency
- Self-arming `TaskSchedulerService`: arm earliest `nextFireAt`, re-arm on fire and on create/cancel. On startup, arm from DB (restart recovery).
- `ScheduledTaskReconciler`: low-frequency `@Scheduled` safety net for overdue tasks
- Guardrails: default `expiresAt` for periodic, `maxRuns`, per-run budget, anti-self-recursion
- Agent tools: `ScheduleTaskTool` -> `schedule_create_task`, `schedule_list_tasks`, `schedule_cancel_task`

**Headless agent runner** (`HeadlessTaskAgentRunner`): appends instruction as user turn, runs non-streaming `InvestmentAdvisor`, persists assistant turn, returns summary.

**Event triggers**: `QuoteUpdatedEvent` published from `MarketCollectScheduler.store()` (best-effort, post-commit). `PriceAlertEventListener` checks cheap predicate for the updated instrument only.

**Notifications**: `PushTaskNotifier` writes `UserNotification` (bell) for SYSTEM_MESSAGE, routes EMAIL via push strategy.

## Post-turn hooks

- `ConversationCompactor` — compresses old turns when context window is near limit, uses same-tier model
- `ConversationTitleGenerator` — generates conversation title from content, uses same-tier model
- `CreditAccountingHook` (planned) — records `tokens × tier.creditCost` per turn

## User-id resolution for agent tools

Tools that need the current user receive it via conversationId lookup in `AdvisoryService`, NOT via langchain4j's `@MemoryId` parameter (which was buggy — it was treated as `userId` by the framework but actually received the conversation ID at the tool level).

## Web search and page fetch (implemented 2026-07-11)

`web_search` and `web_fetch_page` are agent-only capabilities and do not replace structured market, news, or macro tools.

- `CompositeWebSearchProviderImpl` selects at most three healthy engines and runs them concurrently under an eight-second code deadline.
- Current free engines are DuckDuckGo, Brave HTML, Startpage, Mojeek, Baidu, and Bing HTML. Brave API and Google Custom Search are opt-in through credentials; Google HTML remains deferred.
- Successful general results use a ten-minute cache; freshness-constrained results use a two-minute cache. Source permits, classified failures, cooldowns, and Micrometer source metrics are handled through the shared network health layer.
- `web_fetch_page` is constrained to public HTTP/HTTPS pages with SSRF, redirect, content-size, prompt-injection, and bounded-text protections. It is not a general-purpose network client.
- Captured-response parser fixtures and a custom administrator source-health view remain deferred qualification work.

## Runtime state and mail quota (implemented 2026-07-16)

- `RuntimeStateStore` persists small operational state outside the business database; the server implementation is a versioned file-backed store with atomic read/write handling and corruption errors.
- `RuntimeStateMailDeliveryQuota` uses that store to retain mail quota state across restarts. Mail quota exhaustion is isolated to the mail channel; in-app notifications and job results remain authoritative.
- Tool result rendering is separated by domain (`market`, `portfolio`, `news`, `macro`, `memory`, `recommendation`, `schedule`, and web tools), keeping structured tool output out of generic conversation formatting.

## Remaining agent work

- `CreditAccountingHook` is still planned and is not part of the current turn-completion path.
- Productized daily briefs remain deferred in favor of general scheduled Agent runs.
