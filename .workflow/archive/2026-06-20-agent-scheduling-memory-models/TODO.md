# TODO — Agent Scheduling · Memory Index · Model Tiers

Status legend: `[ ]` todo · `[~]` in progress · `[x]` done. See HANDOFF.md for design + rationale.

Dependency order: `M1` and `L1` have no prereqs (start in parallel). `L2`→`H`→(`S2'`,`S3` AgentRun).
`S1` only needs itself. `L3` last.

---

## Track M — Memory index (independent, ship first)

### M1. Two-tier memory store
- [x] Upgrade `UserMemoryEntity`: `key`/`value` → `name`/`description`/`content`/`type` (enum:
      PREFERENCE/FACT/WATCHLIST/TRADE_STYLE). Unique constraint (user_id, name).
- [x] `UserMemoryRepository`: `listForUser` (all), `findByName`, `upsertByName`, `deleteByName`.
- [x] `SystemPromptProvider.formatMemories` → Memory Index block (one `name — description` per
      line, bulleted). `{{profile}}` (structured prefs) unchanged, `risk_tolerance` removed from it.
- [x] `UserMemoryAdvisorTool`: `saveMemory`/`recallMemory`/`deleteMemory`. Safe userId resolution
      via conversationId lookup (not the buggy `@MemoryId userId: Long`).
- [x] `AdvisorSystemPrompt.TEXT` updated: `<context>` section labels it as Memory Index; `<capabilities>`
      documents the index→recall pattern (`recallMemory` only when description hints relevance).
- [x] `risk_tolerance` merged from `PreferenceKeys` into UserMemory (removed from `UserPreferenceController`
      ALLOWED_KEYS too).
- [x] `MemoryEntryType` in agent-api; `MemoryValue`/`MemoryAck` cleaned (no `error` field).
- [x] Compile green; index-only prompt verified by design.

---

## Track L — Model catalog / tiers / switching

### L1. Model catalog (DB + Admin)
- [x] `AiModelEntity` (dual-id: Long PK + resourceId ULID, unique per tier) + `AiModelDao` +
      `AiModelRepository` (Optional, no findAllForAdmin) + `AiModelResourceKind` + seeder (one row
      per tier, idempotent).
- [x] `AiModelTier` enum with credit costs + user-facing `AiModelInfo`/`ModelConnection` domain models.
- [x] `AiModelProvider` interface + `AiModelProviderImpl` (never expose Repository directly).
- [x] Global `AgentConfigKeys` removed (MODEL_NAME/BASE_URL/API_KEY/PROVIDER/CONTEXT_WINDOW only
      SYSTEM_PROMPT remains). `DynamicStreamingChatModel`/`DynamicChatModel` read from catalog.
- [x] `ai_model` table in baseline (resource_id column + uk_ai_model_tier).
- [x] `ConversationCompactorImpl`/`ConversationTitleGeneratorImpl` use per-tier advisors from map.
- [x] `@AdminApi` CRUD controller (`AdminAiModelController`): `GET /admin/models`, `GET/PUT
      /admin/models/{tier}`. Admin-side entity CRUD (never expose to users).
- [x] `GET /advisor/models` → `ModelTierView` list (user-facing: resourceId + tier + contextWindow).
      Replaces the old `/advisor/model` single-model endpoint (removed).
- [x] Admin frontend: `ModelsView.vue` (per-tier edit form), `adminApi.models/getModel/updateModel`,
      sidebar "AI Models" entry + route.
- [x] `ModelInfoView` removed; `ModelInfo` type removed from frontend. ContextUsageBar now derives
      contextWindow from `chat.tiers[tier]`.

### L2. Runtime tier selection (needs L1)
- [x] `TieredAdvisorFactory`: builds 3 `StreamingInvestmentAdvisor` + 3 `InvestmentAdvisor` proxies
      at startup, keyed by tier. No mutable state, no ThreadLocal, no per-request allocation.
- [x] `DynamicStreamingChatModel`/`DynamicChatModel`: immutable, tier as constructor param. Same
      delegate cache (keyed by baseUrl/apiKey/modelName) — admin swapping a tier's model
      auto-detected on next turn.
- [x] `ChatRequest.tier` (String, optional, defaults to FREE). `AdvisorController` parses to
      `AiModelTier`, passes to `AdvisoryService`.
- [x] `AdvisoryService` selects proxy: `streamingAdvisors[tier]!!.advise(...)` — one map lookup.
- [x] `HeadlessTaskAgentRunner` resolves tier from `TaskAction.tier`, same map lookup for proxy.
- [x] `ConversationCompactor` interface + impl accept `tier` param; compaction uses same-tier model.
- [x] Old beans removed: `InvestmentAdvisorProducer`, `ConfiguredChatModelProducer`, `ModelSelectionContext`.
- [x] `TaskAction.modelId` → `tier: AiModelTier?`.
- [x] Frontend tier selector: `TierSelector.vue` dropdown from `chat.tiers`→ `chatStream(..., tier)`.
      ContextUsageBar uses selected tier's contextWindow.

### L3. Credit accrual hook  (last)
- [ ] `CreditAccountingHook : PostTurnHook` — record `tokens × tier.creditCost` per turn (accrue only,
      no charge). Persist a `CreditLedger` row. tier already available in `PostTurnContext`.
- [ ] Ensure headless AgentRun turns also pass through accounting; StaticNotify accrues nothing.

---

## Shared — Headless runner

### H. HeadlessAdvisorRunner  (needs L2)
- [x] Extract a run-once path: `HeadlessTaskAgentRunner` implements `TaskAgentRunner` — appends the
      instruction as a user turn, runs non-streaming `InvestmentAdvisor`, persists the assistant turn,
      returns a summary. Supersedes the `UnavailableTaskAgentRunner` fallback.
- [~] Reuse `PostTurnHook`s — title/compaction not yet invoked on the headless path; `modelId`
      selection deferred to L2 (logged + uses default model for now). Note left in code.

---

## Track S — Scheduling

### S1. Scheduling core
- [x] `ScheduledAgentTask` entity + repo (fields per HANDOFF data model). Polymorphic `TaskTrigger`
      (Once/Cron/Interval/Event) and `TaskAction` (StaticNotify/AgentRun) as JSON converters.
- [x] `TaskExecutor` dispatching on action; `status` CAS (`PENDING`→`RUNNING`→`PENDING`/`DONE`) for
      idempotency. Recompute `nextFireAt` (or archive on `maxRuns`/`expiresAt`) after each fire.
- [x] Self-arming time scheduler: wrap `TaskScheduler`, arm earliest `nextFireAt`, re-arm on fire and
      on a create/cancel event. On startup, arm from DB (restart recovery).
- [x] Low-frequency `@Scheduled` reconcile (safety net): fire overdue tasks that the arm missed.
- [x] Guardrails: default `expiresAt` for periodic, `maxRuns`, per-run budget, anti-self-recursion.
      (Note: per-run budget + anti-self-recursion deferred to when AGENT_RUN is wired — H/S2'.)
- [x] `@EnableScheduling` added (was missing — collectors had never run); `TaskNotifier` /
      `TaskAgentRunner` seams with `@ConditionalOnMissingBean` fallbacks; `ScheduledTaskService`
      management facade (create/list/setEnabled/cancel) that re-arms on change.
- Backend compiles green (`./gradlew compileKotlin compileJava`).

### S2. Time trigger + StaticNotify  (needs S1)
- [x] Plain-reminder path end to end: create → arm → fire → `PushTaskNotifier` (server) → SYSTEM_MESSAGE
      writes a `UserNotification` (bell), EMAIL routes via push strategy. No LLM, no thread.
- [x] Agent tools `ScheduleTaskTool` (`scheduleReminder` / `scheduleAgentTask` / `schedulePriceAlert` /
      `listTasks` / `cancelTask`); kind chosen by which tool the model calls. userId resolved from the
      conversation (NOT the buggy `@MemoryId userId: Long` other tools use — see HANDOFF note).

### S2'. Time trigger + AgentRun  (needs S1 + H)
- [x] Cron/once AgentRun: fire → `HeadlessTaskAgentRunner` → append turn to the task's per-task
      `conversationId` → `PushTaskNotifier` pushes the summary.
- [x] Auto-create the per-task conversation thread on first run (`TaskExecutor.ensureConversation`).
      (Scheduled-source tag on the thread: not yet — minor, deferred.)

### S3. Event trigger + price alert  (needs S1; pairs with quote cadence)
- [x] Publish `QuoteUpdatedEvent(instrumentId, quote)` from `MarketCollectScheduler.store()`
      (event class in market-api; best-effort, post-commit).
- [x] `PriceAlertEventListener` (`@Async @EventListener`) checks the cheap predicate for the updated
      instrument only; match → `TaskExecutor.fire`. One-shot semantics: EVENT task → DONE after firing.
- [ ] Per-instrument quote-cadence boost for instruments with active alerts (avoid full-fleet refresh;
      respect EastMoney rate limit). DEFERRED — current collection cadence is daily; alert latency =
      that cadence until this is built.
- [x] StaticNotify alerts supported. (AGENT_RUN-on-trigger possible via the action axis, untested.)

---

## Per-user notification (coordinated with notifications agent)

- [x] `UserNotification` value/provider in notification-api; `UserNotificationEntity` + DAO + repo +
      `*Impl` in notification-service; `user_notification` table in baseline (dual-id, intrinsic
      `readAt`). Distinct from broadcast `Announcement`.
- [x] `PushTaskNotifier` (server) implements `TaskNotifier`: SYSTEM_MESSAGE → `UserNotificationProvider`,
      EMAIL → push strategy (guarded by mail-disabled check).
- [x] `UserNotificationController` (@Api RESTful): `GET /notifications`, `/notifications/unread-count`,
      `POST /notifications/{id}/read`, `/notifications/read-all`. View aligned to the other agent's
      `UserNotificationVo` (`readAt` + `updatedAt`).
- [x] Bell aggregation + frontend bell: OWNED BY the notifications agent; their `notification.service.ts`
      already consumes my `/notifications` endpoints. Do NOT build a second bell.

## Frontend — Tasks surface

- [x] Sidebar switcher (Chat | Tasks) via real routes: `SidebarModeSwitch` + `/tasks` route.
      Took the lighter path — NOT a shared `AgentShell` refactor. `TasksView` mirrors the 3-col shell.
- [x] `TaskList` component (sibling to `ConversationList`): rows with kind badge, schedule summary,
      enable toggle pill, `+ new`.
- [x] Tasks-mode center column = **decision A**: `TaskDetail` for config + open-thread; `TaskCreateForm`
      for the 3 kinds (reminder / AI task / price alert).
- [x] `scheduleApi` service + `schedule.ts` types.
- [x] i18n (en + zh-Hans): full `schedule.*` block in both locales; camelCase keys only; Cron
      technical details NOT exposed to users (labels simplified to "Schedule" / "Recurring").
- [x] Build verify: backend `./gradlew compileKotlin compileJava` green; frontend `vue-tsc --noEmit`
      exit 0.

---

## Done
- [x] Design + sequencing in HANDOFF.md (2026-06-20).
