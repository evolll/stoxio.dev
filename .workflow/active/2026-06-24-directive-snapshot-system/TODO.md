# Directive Snapshot System — TODO

## Backend

- [ ] **Snapshot domain model** (`agent-api` module)
  - `DirectiveSnapshot` value class: `messageId`, `cardType`, `data` (JsonNode), `schemaVer`, `createdAt`
  - `SnapshotFetcher` interface: `suspend fun fetch(userId: Long, directive: Directive): JsonNode`

- [ ] **Snapshot persistence** (`agent-service` module)
  - `SnapshotEntity` JPA entity: `messageId` + `cardType` composite PK, `data` (TEXT → JSONB), `schemaVer`, `createdAt`
  - `SnapshotEntityConverter`: TEXT ↔ JsonNode `AttributeConverter`
  - `SnapshotRepository`: `upsert(messageId, cardType, data)` — native SQL `ON CONFLICT DO UPDATE`
  - `@Dao` + `CommonRepository` as needed

- [ ] **Snapshot table schema**
  - Add `directive_snapshot` table to `baseline-2.0.0.yaml` (Liquibase)
  - PK on `(message_id, card_type)`, indexes TBD

- [ ] **SnapshotService**
  - `tryCapture(msgId, blocks: List<ContentBlock>)`: parse text → extract directives → filter by captureFetchers → fetch + upsert
  - `parseDirectiveBlocks(text)`: replicate `frontend/src/lib/directives.ts` regex in Kotlin
  - Injection of `captureFetchers: Map<String, SnapshotFetcher>`

- [ ] **SnapshotFetcher implementations**
  - `PortfolioFetcher`: calls `portfolioService.getSummary(userId)` + `portfolioService.getPositions(userId)`
  - `InstrumentQuoteFetcher`: calls `quoteService.getQuote(instrumentId)` — quote only, no chart/news

- [ ] **SnapshotAwareConversationHistory (decorator)**
  - Wraps `ConversationHistory` via `by delegate`
  - Overrides `appendAssistant` + `appendAssistantBlocks`
  - Manages `latestMsgId` + `accumulated` maps per conversation
  - Cleanup on `metadata != null`
  - Declared as `@Primary @Bean` in DI configuration

- [ ] **SnapshotController** (`server` module)
  - `GET /conversations/{id}/snapshots` → `Map<messageId, Map<cardType, SnapshotData>>`
  - Batch return: all snapshots for a conversation

## Frontend

- [ ] **DirectiveRenderer.vue**
  - Accept `createdAt?: string` prop
  - Pass `createdAt` to all by-reference card components
  - `isAsof` helper: `['chart', 'compare', 'calendar'].includes(type)`

- [ ] **ChartCard.vue**
  - Accept `createdAt?: string` prop
  - If `createdAt`, compute `end = createdAt.split('T')[0]`, pass to `marketApi.candles(id, { limit, end })`

- [ ] **CompareCard.vue**
  - Same as ChartCard

- [ ] **CalendarCard.vue**
  - Accept `createdAt?: string` prop
  - Pass as `initial-date` to `GainLossCalendar`

- [ ] **GainLossCalendar.vue**
  - Accept `initialDate?: string` prop
  - If provided, use for `currentYear`/`currentMonth` init instead of `new Date()`

- [ ] **InstrumentCard.vue** (composite: capture + asof + none)
  - Check for snapshot data → render quote from snapshot if available
  - If no snapshot quote → fall back to live `marketApi.quote(id)`
  - Mini chart: always use `createdAt` as end date (30 candles window)
  - News: always live

- [ ] **PortfolioCard.vue**
  - Check for snapshot data → render from snapshot if available
  - If no snapshot → fall back to live `portfolioApi.summary()` + `portfolioApi.positions()`

- [ ] **advisor.service.ts**
  - New `getSnapshots(conversationId): Promise<Map<string, Map<string, any>>>`
  - Called in `loadHistory` or equivalent, parallel to messages fetch

- [ ] **resolveCardData** composable or adapter
  - Three-way switch: capture (snapshot) / asof (createdAt query) / none (live API)
  - May be inline in `DirectiveRenderer` or extracted to `lib/resolvers.ts`

## Verification

- [ ] **Backend compile**: `./gradlew compileKotlin compileJava` — must be green
- [ ] **Frontend typecheck**: `vue-tsc --noEmit` — must be green
- [ ] **Decorator smoke test**: verify `appendAssistant` + `appendAssistantBlocks` are intercepted
- [ ] **UPSERT test**: calling `tryCapture` twice with same `(message_id, card_type)` → second write updates
- [ ] **Graceful degradation**: fetcher timeout/error → snapshot absent → frontend falls back to live API
- [ ] **Streaming compatibility**: during live streaming (no `createdAt` yet), cards render with live data
