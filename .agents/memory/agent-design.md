# Agent Design Decisions

## Chat storage (Anthropic content-blocks model, finalized 2026-06-12)

One conversation = multiple turns. Each turn = 2 DB rows:
- **user row**: `role=user`, content = `{ blocks: [{ type:"text", text:"..." }] }`
- **assistant row**: `role=assistant`, content = `{ blocks: [thinking?, tool_call/tool_result pairs, text] }`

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

## Runtime-configurable model and prompt (no restart)

- `DynamicStreamingChatModel`: resolves provider/base-url/api-key/model-name from config on each call.
  Caches delegate keyed by the tuple, rebuilds on change.
- `returnThinking(true)` + `sendThinking(true)` for DeepSeek thinking mode support.
- System prompt: `AdvisorSystemPrompt.TEXT` with `<instruments>`, `<analysis>`, `<rules>`, `<format>` sections.
  Interpolated per request via `SystemPromptProvider` (username, preferences, profile, current_date_time).

## SSE streaming format

`ChatStreamEvent` sealed interface, JSON discriminated by `type` field:
- Token, Thinking, Tool(phase/name/args/resultPreview), Directive, Done(conversationId, usage), Error

## Agent tools

- Single `instrumentId` parameter (canonical id like "STOCK_CN.600519")
- `resolveInstrument(query)` for discovery → returns `InstrumentMatch { id, type, name }`
- Money amounts formatted as `Money.toCompactString()` ("CNY1800.00") for LLM
- `ToolCallResult<T>` wraps all returns (data vs error separation)
- `@P` annotation on every parameter with name + description
