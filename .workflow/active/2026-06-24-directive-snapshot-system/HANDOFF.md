# Directive Snapshot System — HANDOFF

> 2026-06-24. A snapshot mechanism for assistant message directives, preserving the data as it was
> when the message was created — without modifying the original LLM output.
>
> Supersedes the current by-reference directive model (cards carry only IDs, widgets fetch live data)
> with a dual-write snapshot architecture. Extends the directive system designed in
> `2026-06-11-financial-agent-capabilities`.

## Motivation

Assistant directives (`chart`, `instrument`, `portfolio`, `calendar`, `compare`) are currently
by-reference — a directive carries only an instrument ID (e.g. `{"type":"chart","instrumentId":"STOCK.CN.600519","period":"3m"}`),
and the frontend widget fetches live data on render.

**Problem**: When viewing historical conversations, the displayed data reflects current state, not
the state at conversation time. A "3-month chart" from January now shows February–May instead of
October–January. A portfolio summary shows today's holdings and prices, not what the user was
looking at in the original conversation.

**Non-goal**: By-value directives (`timeline`, `steps`) already embed their data inline — they are
already snapshot-capable and are not part of this work.

## Constraints

The user defined two levels of "read-only" on `chat_message`:

| Constraint | Meaning |
|-----------|---------|
| **L1** | `chat_message` rows are never UPDATEd after initial INSERT |
| **L2** | `chat_message` stores the raw LLM output — no injected post-processing data |

> **L2 discussion (resolved)**: One design review argued L2 could be redefined as "LLM semantic
> output (type/params/text) is not tampered; execution results (snapshot) can be inlined" — this
> would allow embedding snapshot data into the directive JSON in `chat_message.content`. Rejected:
> user confirmed strict L2. `chat_message` must be a pure conversation audit log. The choice is
> asymmetric (dual→inline requires mass UPDATE of historical messages violating L1; inline→dual is
> a cheap backfill), so the direction is firm.

## Alternatives Considered

### Inline sync (rejected)

LLM output → parse directives → fetch snapshot data → embed into directive JSON → insert into
`chat_message.content` as a single write.

**Advantages**: single table, single query, zero JOIN, atomic write.

**Rejected because**: Violates L2. Stored content mixes LLM decisions ("which card type?")
with system-computed data ("what was the price at that time?"). When debugging LLM behavior,
the reader must mentally strip embedded fields.

### Async dual-write with worker (rejected)

Store `chat_message` immediately → enqueue snapshot job → async worker fetches data → writes
`directive_snapshot` → WS pushes `snapshotId` → frontend replaces live data with snapshot.

**Advantages**: message write is fast (~0ms extra).

**Rejected because**:
1. UX flash — first render shows live data, then switches to snapshot mid-view
2. Added infrastructure — queue + worker + WS + frontend state machine
3. Latency saving invisible to user — `appendAssistant` runs after streaming completes, user
   already sees the response

### Sync dual-write with decorator (SELECTED)

Store `chat_message` (raw LLM output) → parse directives in decorator → fetch with fetchers →
UPSERT `directive_snapshot`. All synchronously, through a `ConversationHistory` decorator.

**Advantages**: L1+L2 satisfied. No UX flash (data ready in save path). No async infrastructure.
Fetcher failure → silent degradation to live API (same as pre-snapshot).

## Architecture

### Storage

```sql
-- chat_message: UNTOUCHED. LLM raw output, INSERT only (L1+L2).

CREATE TABLE directive_snapshot (
    message_id   VARCHAR NOT NULL,
    card_type    VARCHAR NOT NULL,       -- e.g. 'portfolio', 'instrument'
    data         JSONB   NOT NULL,
    schema_ver   VARCHAR NOT NULL,       -- e.g. 'portfolio_v1'
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (message_id, card_type)
);
```

**Why JSONB per-row instead of per-card-type tables**: The snapshot service is content-agnostic —
it receives `(message_id, card_type, data)` and stores it. A new card type needs only a new
fetcher registration, zero schema change.

**Why UPSERT**: During streaming, `appendAssistant` may be called multiple times per message.
The final call carries the complete text with directives. Intermediate calls parse zero directives
→ no rows inserted → UPSERT conflicts are rare. When they occur, the latest capture wins.

### Write Path

#### Decorator

```kotlin
class SnapshotAwareConversationHistory(
    private val delegate: ConversationHistory,        // interface → Spring proxy
    private val snapshotService: SnapshotService,
) : ConversationHistory by delegate {

    // Per-conversation state: maps conversationId → (messageId, accumulated blocks).
    // model.chat() is blocking — one response per conversation at a time. No race.
    private val latestMsgId   = ConcurrentHashMap<String, String>()
    private val accumulated   = ConcurrentHashMap<String, MutableList<ContentBlock>>()

    override fun appendAssistant(
        conversationId: String,
        parentId: String,
        content: ChatMessageContent,
        metadata: ChatMessageMetadata?,
        status: ChatMessageStatus,
    ): ChatMessage {
        val msg = delegate.appendAssistant(conversationId, parentId, content, metadata, status)
        latestMsgId[conversationId] = msg.id
        accumulated[conversationId] = content.blocks.toMutableList()
        snapshotService.tryCapture(msg.id, accumulated[conversationId]!!)
        if (metadata != null) cleanup(conversationId)   // handleError early path (pre-start)
        return msg
    }

    override fun appendAssistantBlocks(
        conversationId: String,
        blocks: List<ContentBlock>,
        metadata: ChatMessageMetadata?,
    ): Boolean {
        val result = delegate.appendAssistantBlocks(conversationId, blocks, metadata)
        if (result) {
            accumulated[conversationId]?.addAll(blocks)
            val msgId = latestMsgId[conversationId]
            if (msgId != null) {
                snapshotService.tryCapture(msgId, accumulated[conversationId]!!)
            }
            if (metadata != null) cleanup(conversationId)   // terminal paths
        }
        return result
    }

    private fun cleanup(conversationId: String) {
        accumulated.remove(conversationId)
        latestMsgId.remove(conversationId)
    }
}
```

**Why accumulate blocks?** `appendAssistantBlocks` receives only the new blocks, not the full
message text. Accumulating them lets the parser see complete text and correctly extract directives
that may be split across persist calls. The alternative (re-read from DB on each
`appendAssistantBlocks` call) adds one SELECT per tool-loop cycle.

**Cleanup signal**: `metadata != null`. All terminal paths pass non-null metadata:
`completeFinalResponse` (token-usage metadata), `handleCancellation`/`handleError` (incomplete=true),
`HeadlessTaskAgentRunner.run` (model tier). Intermediate `continueWithTools` calls pass `null`.

#### SnapshotService

```kotlin
class SnapshotService(
    private val captureFetchers: Map<String, SnapshotFetcher>,
    private val snapshotRepo: SnapshotRepository,
) {
    fun tryCapture(msgId: String, blocks: List<ContentBlock>) {
        val text = blocks.filterIsInstance<TextContentBlock>()
            .joinToString("") { it.text }
        val directives = parseDirectiveBlocks(text)
        val toCapture = directives.filter { it.type in captureFetchers }
        if (toCapture.isEmpty()) return     // fast no-op for partial content

        toCapture.forEach { directive ->
            runCatching {
                val data = captureFetchers[directive.type]!!.fetch(directive)
                snapshotRepo.upsert(msgId, directive.type, data)
            }.onFailure {
                log.warn("Snapshot capture failed for {}/{}", msgId, directive.type, it)
            }
        }
    }
}
```

`parseDirectiveBlocks(text)` uses the same regex as `frontend/src/lib/directives.ts` to extract
` ```directive` fenced JSON blocks from the message text.

#### DI Configuration

```kotlin
@Bean @Primary
fun conversationHistory(
    @Qualifier("conversationHistoryImpl") delegate: ConversationHistory,
    snapshotService: SnapshotService,
): ConversationHistory = SnapshotAwareConversationHistory(delegate, snapshotService)
```

**Spring proxy note**: The `delegate` parameter is declared as `ConversationHistory` (interface),
not `ConversationHistoryImpl`. This guarantees Spring injects the JDK dynamic proxy, preserving
`@Transactional` on `delegate.appendAssistant()`. Declaring the impl class directly could deliver
the raw instance in edge cases (circular deps, `@Lazy`).

### Transaction Model

Code verification (2026-06-24) confirmed:

| Component | `@Transactional`? |
|-----------|------------------|
| `ConversationHistoryImpl.appendAssistant` | **Yes** (method-level annotation) |
| `AdvisorRuntime` (all callers: `persistBlocks`, `handleError`, etc.) | **No** |
| `HeadlessTaskAgentRunner.run` | **No** (documented "outside any transaction") |
| `SnapshotAwareConversationHistory` (decorator) | **No** |

Call chain:

```
decorator.appendAssistant
  → proxy.appendAssistant (Spring AOP → @Transactional starts)
    → ConversationHistoryImpl.appendAssistant → INSERT chat_message → commit
  → snapshotService.tryCapture (runs AFTER commit, outside transaction)
  → snapshotRepo.upsert (independent transaction)
```

External IO (fetcher calling portfolio API / quote API) runs entirely outside any DB transaction —
no connection held.

### Read Path

```
GET /conversations/{id}/snapshots
→ Map<messageId, Map<cardType, SnapshotData>>
```

Fetched in parallel with messages during conversation load. Snapshot data is ready before the
first render — no live→snapshot flash.

### Frontend resolveCardData

```typescript
function resolveCardData(directive, createdAt, snapshotMap) {
  const snapshot = snapshotMap[directive.messageId]?.[directive.type]

  // capture → snapshot data
  if (snapshot) return { data: snapshot, source: 'snapshot', snapshotAt: snapshot.createdAt }

  // asof → use createdAt as query end date
  if (isAsof(directive.type)) return fetchAsof(directive, createdAt)

  // none → live API (original behavior)
  return fetchRealtime(directive)
}
```

**Three-way routing**: `capture` (snapshot from DB), `asof` (time-mapped query with `createdAt`),
`none` (live API — original behavior). The switch is type-level, not per-directive-instance.

### Card Type Strategy Classification

| Directive type | Strategy | Backend capture? | Frontend resolution |
|---------------|----------|-----------------|-------------------|
| `chart` | **asof** | No | `createdAt` as end date → candles API |
| `compare` | **asof** | No | Same |
| `calendar` | **asof** | No | `createdAt` as initial calendar month |
| `instrument` | **capture** (quote) + **asof** (mini chart) + **none** (news) | Quote only | Composite |
| `portfolio` | **capture** | Yes — summary + positions | Snapshot data → render |
| `timeline` / `steps` | **none** | N/A (already by-value) | Inline data — no API call |

### Instrument Composite Strategy

The `instrument` card is composite (quote + mini chart + news). Each component has its own strategy:

| Component | Strategy | Data source |
|-----------|----------|------------|
| Quote (price, change%) | **capture** | `directive_snapshot.data.quote` |
| Mini chart (30-day OHLCV) | **asof** | `candles(id, { end: createdAt.split('T')[0] })` |
| News (4 recent items) | **none** | `newsApi.bySymbol(id, 4)` — always current |

Rationale: quote has no historical API → must be captured. Mini chart and news can be
time-anchored or are always-current respectively.

### Capture Fetchers

```kotlin
/**
 * Cards registered here require backend capture (fetch data + write directive_snapshot).
 * Cards NOT here are handled entirely on the frontend (asof → createdAt, none → realtime).
 */
private val captureFetchers = mapOf<String, SnapshotFetcher>(
    "portfolio"  to SnapshotFetcher { userId, directive ->
        val summary = portfolioService.getSummary(userId)
        val positions = portfolioService.getPositions(userId)
        mapOf("summary" to summary, "positions" to positions)
    },
    "instrument" to SnapshotFetcher { _, directive ->
        val quote = quoteService.getQuote(directive.instrumentId)
        mapOf("quote" to quote)
    },
)
```

### asof Registration Condition

One design review argued for registering asof types with a `timeMapper` (e.g. round to market
close time). Current position:

> **register asof only when** the `timeMapper` requires backend domain knowledge (exchange timezone,
> special holiday schedule, instrument-specific trading hours). Pure computation (round to hour,
> trunc to day) is display logic and belongs in the frontend adapter.
>
> This is NOT triggered by "we have 5+ card types" — it's about knowledge ownership.

## Coverage Matrix

| Write path | First persist | Final persist | tryCapture | cleanup |
|-----------|--------------|---------------|------------|---------|
| completeFinalResponse | — | `appendAssistantBlocks(metadata != null)` | ✅ Full text | ✅ |
| continueWithTools (first) | `appendAssistant(metadata = null)` | — | ✅ Skip (no directive) | — |
| continueWithTools (empty final) | — | `appendAssistantBlocks(metadata != null)` | ✅ | ✅ |
| handleCancellation | `appendAssistant` or `appendAssistantBlocks(metadata: incomplete)` | Same | ✅ Partial text | ✅ |
| handleError (started) | — | `appendAssistantBlocks` | ✅ Partial text | ✅ (if metadata != null) |
| handleError (not started) | `appendAssistant(metadata: incomplete)` | — | ✅ | ✅ |
| HeadlessTaskAgentRunner.run | `appendAssistant(metadata != null)` — complete | — | ✅ Full text | ✅ |

## Design Discussion Log

### Stream — appendAssistantBlocks blind spot
**Found**: `completeFinalResponse` calls `persistBlocks` after `state.assistantStarted = true`,
routing to `appendAssistantBlocks` — not `appendAssistant`. The initial decorator only overrode
`appendAssistant`, missing this path. Discovered via code-read of `AdvisorRuntime.persistBlocks`
and `completeFinalResponse`.

### Block accumulation necessity
**Raised**: `appendAssistantBlocks` only receives new blocks, not full text. If the LLM splits
a ` ```directive` block across two persist calls, the partial text won't parse. Fix: accumulate
blocks in-memory, pass accumulated list to `tryCapture` each time.

### Cleanup signal — metadata vs dedicated callback
**Chosen**: `metadata != null` as the cleanup trigger. `continueWithTools` passes `null`,
all terminal paths pass non-null. Alternative (dedicated `complete` method on interface) was
rejected as too invasive.

### handleError metadata null edge case
If `handleError` has a path with `null` metadata, cleanup won't fire. The stale entry for that
conversationId is harmless (overwritten by next user message; if no more messages, lives until
process restart). A background TTL scavenger can serve as safety net if this path exists.

### L1+L2 constraint interactions
L2 (faithful LLM output in chat_message) is the binding constraint:
- `chat_message.content` = raw LLM tokens, never post-processed
- Snapshot data goes to `directive_snapshot` → completely decoupled lifecycle
- `directive_snapshot` can be deleted/recreated independently (backfill, schema migration)

### async alternative (discussed, rejected)
**Key argument against async**: `persistBlocks` → `appendAssistant` → `tryCapture` adds ~50ms
to the save path. This save path runs AFTER the streaming completes and the user has already seen
the response. The 50ms is invisible — no UX trade-off to justify async's queue+WS+state complexity.

### Decorator vs injection into ConversationHistoryImpl
**Chosen**: decorator over inheritance. Keeps ConversationHistoryImpl clean (storage layer only).
`SnapshotService` is independently testable. Feature can be removed by reverting the `@Primary`
bean. Downside: decorator maintains internal state (`latestMsgId`, `accumulated`).

## New Files

### Backend

| File | Purpose |
|------|---------|
| `agent/agent-service/.../snapshot/SnapshotAwareConversationHistory.kt` | Decorator |
| `agent/agent-service/.../snapshot/SnapshotService.kt` | Capture orchestration |
| `agent/agent-service/.../snapshot/SnapshotFetcher.kt` | Interface + implementations |
| `agent/agent-service/.../snapshot/persistence/SnapshotEntity.kt` | JPA entity |
| `agent/agent-service/.../snapshot/persistence/SnapshotRepository.kt` | UPSERT repo |
| `agent/agent-service/.../snapshot/persistence/SnapshotEntityConverter.kt` | JSON converter |
| `agent/agent-api/.../snapshot/DirectiveSnapshot.kt` | Domain value |
| `agent/agent-api/.../snapshot/SnapshotFetcher.kt` | Interface (API module) |
| `server/.../controller/advisor/SnapshotController.kt` | REST endpoint |

### Frontend

| File | Change |
|------|--------|
| `DirectiveRenderer.vue` | Add `createdAt` prop; `isAsof` check; pass to cards |
| `ChartCard.vue` | Use `createdAt` as `end` for candles API |
| `CompareCard.vue` | Same |
| `CalendarCard.vue` | Use `createdAt` as initial date |
| `InstrumentCard.vue` | Render snapshot quote if available; mini chart → asof |
| `PortfolioCard.vue` | Render snapshot if available |
| `advisor.service.ts` | New `getSnapshots(conversationId)` |
| `GainLossCalendar.vue` | Accept `initialDate` prop |

## Related Files (no change)

| File | Note |
|------|------|
| `ConversationHistory.kt` / `ConversationHistoryImpl.kt` | No change — decorator wraps interface |
| `AdvisorRuntime.kt` | No change — `appendAssistant`/`appendAssistantBlocks` are transparently intercepted |
| `HeadlessTaskAgentRunner.kt` | No change — injects `ConversationHistory`, gets decorator |
| `ChatMessageContent.kt` / `ContentBlock.kt` | No change — snapshots stored in separate table |
| `MarketController.kt` | No change — candles API already supports `start`/`end` |

## Open Questions

1. **handleError metadata values** — verify every handleError path passes non-null metadata.
   If a null path exists, implement a `try-finally` block or TTL scavenger as safety net.

2. **Snapshot endpoint shape** — `Map<messageId, Map<cardType, Data>>` (nested) or
   `List<{messageId, cardType, data}>` (flat)? Nested matches the frontend lookup pattern.
   Confirm with frontend team.

3. **ConversationHistory readback method** — `getActiveAssistantMessageId(conversationId)` would
   let the decorator avoid internal state. If the interface already has a compatible method, use it.
   If not, current state map is correct under the blocking model.chat() assumption.
