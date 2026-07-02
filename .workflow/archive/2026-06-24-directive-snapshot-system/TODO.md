# Directive Snapshot System — TODO

## Backend

- [x] **Snapshot domain model** (`agent-api` module)
  - `DirectiveSnapshot` value class: `messageId`, `directiveIndex`, `cardType`, `data` (JSON string), `schemaVersion`, `createdAt`
  - `DirectiveSnapshotProvider` interface for read-side API access
  - Service-layer `DirectiveOccurrence` and `DirectiveSnapshotFetcher` abstractions

- [x] **Snapshot persistence** (`agent-service` module)
  - `DirectiveSnapshotEntity` JPA entity: auto-increment `Long id`, `messageId`, `directiveIndex`, `cardType`, `directiveHash`, `data` (TEXT JSON), `schemaVersion`, `createdAt`
  - `DirectiveSnapshotRepository.replaceForMessage(messageId, snapshots)`
  - `@Dao` + `CommonRepository`

- [x] **Snapshot table schema**
  - Add `directive_snapshot` table to `baseline.yaml` (Liquibase)
  - Internal primary key: `id BIGINT AUTO_INCREMENT`
  - Unique constraint on `(message_id, directive_index)`
  - Index on `message_id`

- [x] **Snapshot capture**
  - `tryCapture(message: ChatMessage)`: parse terminal assistant text → extract directive occurrences → filter by captureFetchers → fetch + replace snapshots for message
  - Capture only on terminal assistant writes (`metadata != null` in the current runtime contract)
  - `DirectiveBlockParser`: line-scanning fenced-block parser, no copied frontend regex
  - Injection of `captureFetchers: Map<String, SnapshotFetcher>`

- [x] **SnapshotFetcher implementations**
  - `PortfolioDirectiveSnapshotFetcher`: captures summary + positions
  - `InstrumentDirectiveSnapshotFetcher`: captures quote + compact chart payload
  - `ChartDirectiveSnapshotFetcher`: captures quote + candle payload
  - `CompareDirectiveSnapshotFetcher`: captures multi-series candle payload

- [x] **SnapshotAwareConversationHistory (decorator)**
  - Wraps `ConversationHistory` via `by delegate`
  - Overrides `appendAssistant` + `appendAssistantBlocks`
  - Uses persisted `ChatMessage` returned by history methods as the correctness source
  - Runs snapshot capture only when `metadata != null` and the updated assistant message is available
  - Declared as `@Primary @Bean` in DI configuration

- [x] **ConversationHistory API adjustment**
  - Change `appendAssistantBlocks(...)` from `Boolean` to `ChatMessage?`
  - Return the updated complete active assistant message on success, `null` when no active assistant exists
  - Update `AdvisorRuntime`, `ConversationHistoryImpl`, and askUser resume paths accordingly

- [x] **Snapshot endpoint** (`server` module)
  - `GET /conversations/{id}/snapshots` → flat list of `{messageId, directiveIndex, cardType, schemaVersion, data, createdAt}`
  - Batch return: all snapshots for a conversation; frontend normalizes to lookup map

## Frontend

- [x] **DirectiveRenderer.vue**
  - Accept snapshot map per assistant message
  - Track directive occurrence index per assistant message while rendering parsed segments
  - Pass matching snapshot to by-reference card components

- [x] **ChartCard.vue**
  - Render captured snapshot payload when present
  - Fall back to live quote/candles when snapshot is absent

- [x] **CompareCard.vue**
  - Render captured snapshot series when present
  - Fall back to live candles when snapshot is absent

- [ ] **CalendarCard.vue**
  - Accept `createdAt?: string` prop
  - Pass as `initial-date` to `GainLossCalendar`

- [ ] **GainLossCalendar.vue**
  - Accept `initialDate?: string` prop
  - If provided, use for `currentYear`/`currentMonth` init instead of `new Date()`

- [x] **InstrumentCard.vue**
  - Check for snapshot data → render quote/chart from snapshot if available
  - If no snapshot → fall back to live `marketApi.quote(id)` and candles
  - News remains live when no snapshot is present

- [x] **PortfolioCard.vue**
  - Check for snapshot data → render from snapshot if available
  - If no snapshot → fall back to live `portfolioApi.summary()` + `portfolioApi.positions()`

- [x] **advisor.service.ts**
  - New `snapshots(conversationId): Promise<DirectiveSnapshot[]>`
  - Called after message loads and branch switches; frontend normalizes to lookup map

- [x] **Snapshot adapter**
  - Inline in `DirectiveRenderer` and card components
  - Snapshot lookup uses `(messageId, directiveIndex)`, not `(messageId, cardType)`

## Follow-up Completed

- [x] **Generic diagram directive**
  - Implemented as a by-value frontend-only directive after the snapshot work
  - No Mermaid runtime, backend rendering, backend API, or new Agent tool
  - LLM outputs only graph structure plus general UI tags: `primary`, `secondary`, `info`, `success`, `warning`, `danger`
  - Frontend owns colors, badge-like tag labels, node styling, layout, and rounded elbow SVG paths
  - Files: `frontend/src/components/chat/DiagramCard.vue`, `frontend/src/lib/controlledDiagram.ts`, `frontend/src/lib/types/advisor.ts`, `DirectiveRenderer.vue`, `AdvisorSystemPrompt.kt`

## Verification

- [ ] **Backend compile**: `./gradlew compileKotlin compileJava` — blocked by unrelated portfolio compile errors in current worktree
- [x] **Agent-service compile**: `./gradlew :agent:agent-service:compileKotlin :agent:agent-service:compileJava`
- [x] **Frontend typecheck**: `pnpm exec vue-tsc -b`
- [x] **Frontend build**: `pnpm run build` — green with existing dependency/chunk warnings
- [ ] **Decorator smoke test**: verify `appendAssistant` + `appendAssistantBlocks` are intercepted
- [ ] **Replace test**: terminal capture replaces the snapshot set for the message by `(message_id, directive_index)`
- [ ] **Graceful degradation**: fetcher timeout/error → snapshot absent → frontend falls back to live API
- [ ] **Streaming compatibility**: during live streaming (no `createdAt` yet), cards render with live data
