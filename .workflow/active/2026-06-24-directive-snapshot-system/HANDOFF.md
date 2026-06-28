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

**Follow-up completed (2026-06-27)**: Added a by-value `diagram` directive after the snapshot work.
It is intentionally outside the snapshot capture path: the assistant emits a small graph structure
inline and the frontend renders it directly. No backend renderer, Mermaid runtime, new tool, or new
snapshot table behavior was added for diagrams.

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

Store `chat_message` (raw LLM output) → parse directives in decorator on terminal writes → fetch with
fetchers → replace that message's `directive_snapshot` rows. All synchronously, through a
`ConversationHistory` decorator.

**Advantages**: L1+L2 satisfied. No UX flash (data ready in save path). No async infrastructure.
Fetcher failure → silent degradation to live API (same as pre-snapshot).

## Architecture

### Storage

```sql
-- chat_message: UNTOUCHED. LLM raw output, INSERT only (L1+L2).

CREATE TABLE directive_snapshot (
    id              BIGSERIAL PRIMARY KEY,
    message_id      VARCHAR NOT NULL,
    directive_index INT     NOT NULL,
    card_type       VARCHAR NOT NULL,       -- e.g. 'portfolio', 'instrument'
    directive_hash  VARCHAR NOT NULL,
    data            TEXT    NOT NULL,       -- JSON payload
    schema_version  INT     NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (message_id, directive_index)
);
```

**Why a Long primary key instead of a composite primary key**: `directive_snapshot` is an internal
entity. The API does not expose snapshot ids directly, so it follows the project's internal-entity
pattern: a single auto-increment `Long id` primary key. Business uniqueness is expressed separately
with `UNIQUE (message_id, directive_index)`.

**Why `directive_index` instead of `(message_id, card_type)`**: a single assistant message may contain
multiple directives of the same type. For example, an answer can show two `instrument` cards or several
`chart` cards. The directive list is ordered, so the stable lookup key is the directive occurrence index
inside that message, not the directive type.

**Why JSON payload per-row instead of per-card-type tables**: The snapshot service is content-agnostic —
it receives `(message_id, directive_index, card_type, data)` and stores it. A new card type needs only
a new fetcher registration, zero schema change.

**Why replace/upsert by message**: During streaming, assistant blocks are appended incrementally.
Snapshot capture should parse the complete persisted assistant message and then replace the snapshot
set for that message transactionally, or upsert the current `directive_index` rows and delete stale
rows beyond the new maximum index. This keeps capture idempotent when directives appear, disappear,
or move while the message is still being assembled.

### Write Path

#### Decorator

```kotlin
class SnapshotAwareConversationHistory(
    private val delegate: ConversationHistory,        // interface → Spring proxy
    private val snapshotService: SnapshotService,
) : ConversationHistory by delegate {

    // Optional short-lived optimization only. Correctness must come from the persisted assistant
    // message returned by ConversationHistory, not from JVM-local accumulated state.

    override fun appendAssistant(
        conversationId: String,
        parentId: String,
        content: ChatMessageContent,
        metadata: ChatMessageMetadata?,
        status: ChatMessageStatus,
    ): ChatMessage {
        val msg = delegate.appendAssistant(conversationId, parentId, content, metadata, status)
        snapshotService.tryCapture(msg)
        return msg
    }

    override fun appendAssistantBlocks(
        conversationId: String,
        blocks: List<ContentBlock>,
        metadata: ChatMessageMetadata?,
    ): Boolean {
        val result = delegate.appendAssistantBlocks(conversationId, blocks, metadata)
        if (metadata != null && result != null) {
            snapshotService.tryCapture(result)
        }
        return result
    }
}
```

**Why return the updated assistant message?** `appendAssistantBlocks` currently returns only `Boolean`,
which forces a decorator to infer the active assistant row through in-memory maps. That is fragile for
askUser pause/resume, service restarts, multi-instance deployment, and new terminal paths. The durable
source of truth is the persisted assistant message. Evolve `appendAssistantBlocks` to return the updated
`ChatMessage?`.

**Terminal signal**: `metadata != null` is the terminal persist signal for current assistant write paths.
Snapshot capture runs on terminal writes only and is based on the persisted full assistant message
returned by `ConversationHistory`, not JVM-local accumulated state.

#### SnapshotService

```kotlin
class SnapshotService(
    private val captureFetchers: Map<String, SnapshotFetcher>,
    private val snapshotRepo: SnapshotRepository,
) {
    fun tryCapture(message: ChatMessage) {
        val text = message.content.blocks.filterIsInstance<TextContentBlock>()
            .joinToString("") { it.text }
        val directives = directiveParser.parse(text)
        val toCapture = directives.filter { it.type in captureFetchers }
        if (toCapture.isEmpty()) return     // fast no-op for partial content

        snapshotRepo.replaceForMessage(message.id, toCapture.map { directive ->
            runCatching {
                val data = captureFetchers[directive.type]!!.fetch(directive)
                SnapshotWrite(
                    messageId = message.id,
                    directiveIndex = directive.index,
                    cardType = directive.type,
                    directiveHash = directive.hash,
                    data = data,
                    schemaVersion = captureFetchers[directive.type]!!.schemaVersion,
                )
            }.onFailure {
                log.warn("Snapshot capture failed for {}/{}", message.id, directive.type, it)
            }.getOrNull()
        }.filterNotNull())
    }
}
```

`DirectiveBlockParser` should be a small line scanner, not a copy of the frontend regex. It scans fenced
blocks, accepts an info string whose first token is `directive`, collects the body until the closing
fence, and parses the body with Jackson. Malformed JSON and unclosed fences are ignored.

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
→ List<{messageId, directiveIndex, cardType, schemaVersion, data, createdAt}>
```

Fetched in parallel with messages during conversation load. Snapshot data is ready before the
first render — no live→snapshot flash.

### Frontend snapshot lookup

```typescript
const snapshot = snapshotsByMessage.get(messageId)?.get(directiveIndex)
return snapshot ?? liveFallback(directive)
```

Snapshot data wins when present. Missing snapshots degrade to the original live API behavior.

### Card Type Strategy Classification

### Controlled diagram directive (completed follow-up)

The generic diagram capability is a by-value directive. The stored assistant message remains raw LLM
output, but the directive carries only semantic graph data:

```json
{
  "type": "diagram",
  "title": "Rate shock thesis",
  "nodes": [
    { "id": "a", "label": "Rate shock", "tag": "primary" },
    { "id": "b", "label": "Valuation compression", "tag": "warning" },
    { "id": "c", "label": "Reduce position size", "tag": "success" }
  ],
  "edges": [
    { "from": "a", "to": "b", "label": "raises hurdle" },
    { "from": "b", "to": "c", "label": "respond" }
  ]
}
```

Frontend contract:

- `DiagramCard.vue` renders SVG directly, not Mermaid.
- `controlledDiagram.ts` normalizes nodes and edges, computes simple layered layout, and produces
  rounded elbow SVG paths.
- Allowed tags are general UI intents only: `primary`, `secondary`, `info`, `success`, `warning`,
  `danger`.
- Unknown tags degrade to `secondary`.
- The model must not output colors, CSS, `classDef`, icons, shape names, theme variables, or layout
  styling. Colors and label appearance are fixed by frontend token mappings.
- The tag label is rendered as a small badge-like pill inside each node.

Files added or updated for diagram follow-up:

- `frontend/src/lib/types/advisor.ts`: `diagram` directive, `DiagramNode`, `DiagramEdge`, `DiagramTag`
- `frontend/src/lib/controlledDiagram.ts`: normalization, layout, tag theme mapping, rounded paths
- `frontend/src/components/chat/DiagramCard.vue`: SVG renderer
- `frontend/src/components/chat/DirectiveRenderer.vue`: `diagram` branch
- `frontend/src/i18n/locales/en.ts`, `frontend/src/i18n/locales/zh-Hans.ts`: `chat.noDiagram`
- `agent/agent-service/src/main/java/com/lamprism/stoxio/agent/service/AdvisorSystemPrompt.kt`:
  directive contract for the model
- `.workflow/active/2026-06-24-directive-snapshot-system/xmind-like-controlled-demo.html`:
  static visual exploration artifact used before implementation

| Directive type | Strategy | Backend capture? | Frontend resolution |
|---------------|----------|-----------------|-------------------|
| `chart` | **capture** | Yes — quote + candles | Snapshot data → render; missing snapshot → live |
| `compare` | **capture** | Yes — candle series | Snapshot data → render; missing snapshot → live |
| `calendar` | **asof** | No | `createdAt` as initial calendar month |
| `instrument` | **capture** (quote) + **asof** (mini chart) + **none** (news) | Quote only | Composite |
| `portfolio` | **capture** | Yes — summary + positions | Snapshot data → render |
| `timeline` / `steps` / `diagram` | **none** | N/A (already by-value) | Inline data — no API call |

### Generic Diagram Directive (Completed)

Generic diagrams are now implemented as a by-value frontend directive. They remain outside backend
snapshot capture because their graph data is already embedded in the directive JSON. Earlier Mermaid
exploration artifacts in this workflow folder are references only; the implemented renderer is custom
frontend SVG.

### Instrument Composite Strategy

The `instrument` card is composite (quote + mini chart + news). Each component has its own strategy:

| Component | Strategy | Data source |
|-----------|----------|------------|
| Quote (price, change%) | **capture** | `directive_snapshot.data.quote` |
| Mini chart (30-day OHLCV) | **capture** | `directive_snapshot.data.candles` |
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
a ` ```directive` block across two persist calls, the partial text won't parse. Final position:
do not accumulate blocks in JVM memory for correctness. Change `appendAssistantBlocks` to return the
updated full `ChatMessage?`, and capture only on terminal writes.

### Terminal signal — metadata vs dedicated callback
**Chosen**: `metadata != null` as the terminal capture signal. `continueWithTools` passes `null`,
terminal paths pass non-null. Alternative (dedicated `complete` method on interface) was rejected as
too invasive for this workflow.

### handleError metadata null edge case
If a terminal error path persists assistant content with `null` metadata, snapshot capture will not run.
Verify every terminal persist path before implementation. If such a path exists, fix the caller to pass
incomplete metadata rather than adding a background scavenger.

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
bean. The earlier downside (decorator-owned accumulated state) is removed by returning the updated
assistant message from `appendAssistantBlocks`.

## New Files

### Backend

| File | Purpose |
|------|---------|
| `agent/agent-service/.../snapshot/SnapshotAwareConversationHistory.kt` | Decorator |
| `agent/agent-service/.../snapshot/SnapshotService.kt` | Capture orchestration |
| `agent/agent-service/.../snapshot/SnapshotFetcher.kt` | Interface + implementations |
| `agent/agent-service/.../snapshot/persistence/SnapshotEntity.kt` | JPA entity |
| `agent/agent-service/.../snapshot/persistence/SnapshotRepository.kt` | Replace-by-message repository |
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

## Related Files (changed by signature)

| File | Note |
|------|------|
| `ConversationHistory.kt` / `ConversationHistoryImpl.kt` | Change `appendAssistantBlocks` to return `ChatMessage?` |
| `AdvisorRuntime.kt` | Update callers that expect `Boolean` from `appendAssistantBlocks` |
| `HeadlessTaskAgentRunner.kt` | No change — injects `ConversationHistory`, gets decorator |
| `ChatMessageContent.kt` / `ContentBlock.kt` | No change — snapshots stored in separate table |
| `MarketController.kt` | No change — candles API already supports `start`/`end` |

## Open Questions

1. **handleError metadata values** — verify every handleError path passes non-null metadata.
   If a null path exists, implement a `try-finally` block or TTL scavenger as safety net.

2. **Snapshot endpoint shape** — resolved: return a flat list of snapshot records and let the frontend
   normalize it for lookup. Shape:
   `List<{messageId, directiveIndex, cardType, schemaVersion, data, createdAt}>`.

3. **ConversationHistory readback method** — `getActiveAssistantMessageId(conversationId)` would
   let the decorator avoid internal state. If the interface already has a compatible method, use it.
   If not, current state map is correct under the blocking model.chat() assumption.
