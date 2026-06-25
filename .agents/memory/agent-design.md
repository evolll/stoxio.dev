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

System prompt: `AdvisorSystemPrompt.TEXT` with `<instruments>`, `<analysis>`, `<rules>`, `<format>`, `<directives>`, `<asking>` sections. Interpolated per request via `SystemPromptProvider` (username, preferences, profile, current_date_time, memory index).

`returnThinking(true)` + `sendThinking(true)` for DeepSeek thinking mode support.

## SSE streaming format

`ChatStreamEvent` sealed interface, JSON discriminated by `type` field:
- Token, Thinking, Tool(phase/name/args/resultPreview), Done(conversationId, usage), Error
- **No `Directive` event type** — directives are rendered inline via fenced code blocks (see chat-directives-and-askuser.md)

## Agent tools

- Single `instrumentId` parameter (canonical id like "STOCK_CN.600519")
- `resolveInstrument(query)` for discovery → returns `InstrumentMatch { id, type, name }`
- Money amounts formatted as `Money.toCompactString()` ("CNY1800.00") for LLM
- `ToolCallResult<T>` wraps all returns (data vs error separation)
- `@P` annotation on every parameter with name + description
- `@field:Description` on POJO fields for structured tool params (langchain4j reads declared fields, not Kotlin getter)

## Memory index (two-tier, since 2026-06-20)

`UserMemoryEntity` stores individual memory entries per user:
- Fields: `name`, `description`, `content`, `type` (PREFERENCE/FACT/WATCHLIST/TRADE_STYLE)
- Unique constraint: `(user_id, name)`
- `UserMemoryRepository`: `listForUser`, `findByName`, `upsertByName`, `deleteByName`

Prompt only sees the **index** (bullet list of `name — description` lines), injected via `SystemPromptProvider.formatMemories()` as a `<memory_index>` block. The model fetches full content via `recallMemory(name)` tool — keeps prompt small and avoids loading all memories on every turn.

`risk_tolerance` migrated from `UserPreference` KV into `UserMemory` (removed from `PreferenceKeys.ALLOWED_KEYS`).

Agent tools: `saveMemory`, `recallMemory`, `deleteMemory` on `UserMemoryAdvisorTool`. UserId resolved from conversationId lookup (not the buggy `@MemoryId userId: Long` pattern other tools use).

## Scheduling system (since 2026-06-20)

`ScheduledAgentTask` entity + repository for polymorphic scheduled tasks:
- `TaskTrigger`: Once (fixed datetime), Cron, Interval (seconds), Event (quote update)
- `TaskAction`: StaticNotify (bell/email), AgentRun (headless LLM)
- Status CAS: `PENDING → RUNNING → PENDING|DONE` for idempotency
- Self-arming `TaskSchedulerService`: arm earliest `nextFireAt`, re-arm on fire and on create/cancel. On startup, arm from DB (restart recovery).
- `ScheduledTaskReconciler`: low-frequency `@Scheduled` safety net for overdue tasks
- Guardrails: default `expiresAt` for periodic, `maxRuns`, per-run budget, anti-self-recursion
- Agent tools: `ScheduleTaskTool` — `scheduleReminder`, `scheduleAgentTask`, `schedulePriceAlert`, `listTasks`, `cancelTask`

**Headless agent runner** (`HeadlessTaskAgentRunner`): appends instruction as user turn, runs non-streaming `InvestmentAdvisor`, persists assistant turn, returns summary.

**Event triggers**: `QuoteUpdatedEvent` published from `MarketCollectScheduler.store()` (best-effort, post-commit). `PriceAlertEventListener` checks cheap predicate for the updated instrument only.

**Notifications**: `PushTaskNotifier` writes `UserNotification` (bell) for SYSTEM_MESSAGE, routes EMAIL via push strategy.

## Post-turn hooks

- `ConversationCompactor` — compresses old turns when context window is near limit, uses same-tier model
- `ConversationTitleGenerator` — generates conversation title from content, uses same-tier model
- `CreditAccountingHook` (planned) — records `tokens × tier.creditCost` per turn

## User-id resolution for agent tools

Tools that need the current user receive it via conversationId lookup in `AdvisoryService`, NOT via langchain4j's `@MemoryId` parameter (which was buggy — it was treated as `userId` by the framework but actually received the conversation ID at the tool level).
