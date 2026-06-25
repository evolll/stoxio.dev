# Agent Scheduling · Memory Index · Model Tiers - HANDOFF

> 2026-06-20. Three parallel tracks that deepen the agent platform:
> 1. **Scheduling (S)** — a general scheduled-task capability for the agent (timers + event triggers).
> 2. **Memory (M)** — rework user memory into a two-tier index (Claude-Code-style) so it is not all
>    loaded into every prompt.
> 3. **Models (L)** — a model catalog with tiers, runtime user model switching, and credit accounting
>    groundwork (future Credit billing).
>
> Supersedes/absorbs `R3-6 Price alerts` and `R3-8 Daily brief` from
> `2026-06-11-financial-agent-capabilities`: those are no longer two bespoke features but two
> instances of the one general scheduling capability designed here.

## Coordination with the notifications agent (`2026-06-20-admin-console-revamp-notifications`)

A parallel agent owns the **`push/notification` module** (global `Announcement` broadcast + banner +
notification bell + admin console). Boundary agreed with the user — **per-user notifications go in a
new table** in that module, distinct from broadcast announcements:

- **This track owns**: `UserNotification` (per-user, `readAt` intrinsic) — `UserNotification` /
  `UserNotificationType` / `UserNotificationProvider` / `UserNotificationParams` (notification-api),
  entity + DAO + repo + `*Impl` (notification-service), `user_notification` table in baseline. Plus
  the `UserNotificationController` REST + bell feed for per-user notifications, and `TaskNotifier`
  (server) writing into it.
- **That agent owns**: `Announcement` / `AnnouncementRead` / banner / admin announcement CRUD / the
  bell shell. The bell **aggregates both sources** (announcements + per-user notifications); do NOT
  build a second bell — feed theirs.
- **Do NOT touch** their files (`Announcement*`, `AnnouncementController`, their `*Impl`).
- ⚠️ **Known transient breakage (2026-06-20)**: their `AnnouncementProviderImpl.kt` is mid-refactor
  and currently does NOT compile (references `ReadBitset` / `readBits` / `EMPTY_BITS` that don't exist
  yet). This breaks `:push:notification-service:compileKotlin` as a whole. **My `UserNotification*`
  files are clean** (verified: no error names them). The module will go green once they finish their
  refactor — do not "fix" their file.

## Current state (end of session 2026-06-20)

Backend: `./gradlew compileKotlin compileJava` green. Frontend: `vue-tsc --noEmit` exit 0.

- **S (Scheduling)**: Fully wired — `ScheduledAgentTask` entity/table/REST/Agent tools/frontend `/tasks`
  page + sidebar switcher. `TaskExecutor` (3-segment short-transaction CAS claim), `TaskSchedulerService`
  (self-arming + restart recovery), `ScheduledTaskReconciler` (5-min safety net). `PushTaskNotifier` →
  `UserNotification` bell. `HeadlessTaskAgentRunner` (AGENT_RUN tasks). `QuoteUpdatedEvent` +
  `PriceAlertEventListener` (zero-polling price alerts). `@EnableScheduling` also fixes the 5 dormant
  collection schedulers.
- **M (Memory)**: Two-tier index — entity upgraded (name/description/content/type), prompt only
  sees index lines, model fetches full content via `recallMemory()`. `risk_tolerance` merged from
  KV preference into `UserMemory`. Global model config keys all removed (catalog is the source of truth).
- **L1 (Model catalog)**: `AiModelEntity` (dual-id, unique per tier) + seeder + `AiModelProvider` +
  `*Impl`. `ai_model` table in baseline. Catalog supersedes global `AgentConfigKeys`.
- **L2 (Runtime tier switching)**: `TieredAdvisorFactory` builds 3 proxies at startup; `AdvisoryService`
  selects via map lookup. `DynamicStreamingChatModel`/`DynamicChatModel` are immutable (tier as constructor
  param). `ChatRequest.tier` → `TierSelector.vue` frontend dropdown. Compactor uses same-tier model.
- **Per-user notification**: `UserNotification` entity/provider/table/controller in notification module.
  Bell aggregation owned by the notifications agent; my API consumed by their `notification.service.ts`.

Remaining: L3 credit accounting hook · event-path per-instrument quote-cadence boost (deferred).

## Scope decision (confirmed with user)

Scheduling is a **general capability**, not a fixed set of features. It is modelled on two
independent axes — **trigger × action** — and everything else (price alerts, daily briefs, plain
reminders) is just a point in that grid.

```
        ┌─ Time trigger  (once / cron / interval) ──┐
trigger ┤                                            ├─→ action
        └─ Event trigger (quote update → predicate) ─┘
```

|                    | **StaticNotify** (zero LLM)        | **AgentRun** (runs the agent)            |
|--------------------|------------------------------------|------------------------------------------|
| **Time trigger**   | plain reminder "look at Moutai 3pm"| daily holdings brief                     |
| **Event trigger**  | basic price alert "Moutai > 1800"  | "when Moutai drops 5%, analyse why"      |

Key consequences:
- A **plain reminder does NOT call the LLM.** Its content is fixed at creation time; firing just
  pushes the pre-stored text. No token cost, no conversation turn.
- The **action axis is what differs**, not the trigger. `StaticNotify` is a trivial executor (push
  only); `AgentRun` runs the agent headless. Both share the same scheduling / dedup / guardrail /
  delivery pipeline.
- Who picks the action? The **agent decides at creation time** by intent: "remind me…" → StaticNotify;
  "analyse / brief / summarise…" → AgentRun. User can change it in the management UI.

## How existing infra maps (verified this session)

- **Push**: `push/push-api` already has `PushType { EMAIL, SMS, CHAT, SYSTEM_MESSAGE }` and
  `PushMessageStrategy` / `PushMessageBody`. Delivery reuses this; the notification bell is fed via
  `SYSTEM_MESSAGE`.
- **Scheduling primitives**: `@EnableScheduling` is on; the codebase already uses `@Scheduled(cron)`
  (e.g. `MarketCollectScheduler`, `NewsCollectScheduler`). No Quartz, **no Redis, no MQ**.
- **In-process events**: Spring `ApplicationEventPublisher` is already in use (config / security /
  user). Event triggers ride this — zero new dependency.
- **Quote write point** (the only place a price changes): `MarketCollectScheduler.store()` →
  `quoteRepository.saveQuote(...)` (`market/.../schedule/MarketCollectScheduler.kt`). This is where a
  `QuoteUpdatedEvent` is published.
- **Headless agent**: non-streaming `InvestmentAdvisor` bean already exists
  (`InvestmentAdvisorProducer.kt`). The `AgentRun` executor reuses it; no new model proxy needed.
- **Post-turn hook**: `AdvisoryService` already injects `postTurnHooks: List<PostTurnHook>` — credit
  accounting (L3) is a new hook, not a core change.
- **Tools registration**: agent tools are collected as `List<AdvisorTool>`; new tools
  (`scheduleTask`, `recallMemory`, …) are one `@Component` each.

## Verified infra facts (checked 2026-06-20, affect implementation)

- **No `@EnableScheduling` anywhere** — the existing `@Scheduled` collectors (market / news / macro /
  board / fund) have therefore **never run** (Spring silently ignores `@Scheduled` without it). This
  is a pre-existing latent bug.
- **Decision (user):** S1 adds `@EnableScheduling` globally and **fixes collection at the same time**
  — the 5 dormant collectors activate. Safe because their crons have sane defaults
  (`MarketCollectScheduler` `0 0 9 * * ?`, `NewsCollectScheduler` every 30 min) and `IsolatedCollection`
  already isolates per-item failures. Confirm EastMoney rate-limit headroom when they go live.
- **Schema is Liquibase, not auto-DDL** (`ddl-auto: none`, `liquibase.enabled: true`,
  `classpath:db/changelog.yaml`). **Decision (user): the project is pre-launch, no data-compatibility
  concern — new tables go straight into `db/baseline/baseline-2.0.0.yaml`, NO incremental changeset.**
  All agent tables (`conversation` / `chat_message` / `conversation_summary` / `user_memory`) already
  live in the baseline; `scheduled_agent_task` was appended after `user_memory` there. Memory upgrade
  (M1) and model catalog (L1) follow the same rule — edit the baseline in place.
  Style: `createTable` / `createIndex`, `text` columns for JSON, `timestamp` for Instant.
- **Persistence pattern**: `DataEntity<String>` + `@Convert` JSON `AttributeConverter` (see
  `ChatMessageContentConverter`) + `@Dao CommonDao<E,String>` + `CommonRepository<E,String>`.
- **No `TaskScheduler` bean exists** — S1 provides one. Reuse the virtual-thread style of
  `AsyncConfiguration` (`VirtualThreadTaskExecutor`); a `SimpleAsyncTaskScheduler` on virtual threads
  fits the self-arming model.

## Scheduling mechanics (no polling on the hot path)

DB polling was rejected as the primary path. Instead, **two paths feed one executor**:

> **Persistence is the invariant (user requirement): the DB is the single source of truth; the
> in-memory "sleep until fire" is only an optimization. A restart must never lose a task.** Every task
> lives in `scheduled_agent_task` with its `nextFireAt`. On startup, an `ApplicationReadyEvent`/
> `SmartLifecycle` hook re-arms all enabled tasks from the DB. The in-memory `TaskScheduler` arm holds
> no durable state of its own — kill -9 at any moment loses nothing, because re-arming from DB +
> reconcile reconstructs the exact schedule.


- **Time triggers** → self-scheduling via Spring `TaskScheduler.schedule(runnable, nextFireAt)`. Arm
  the single earliest `nextFireAt`; on fire, recompute and re-arm. A create/cancel publishes an event
  that re-evaluates the arm time. N tasks = 0 idle polls (the Claude-Code `CronCreate` model).
- **Event triggers** → `@EventListener(QuoteUpdatedEvent)` (async). A **cheap predicate** (price ≥ X,
  no LLM) is checked **only for the instrument that just updated** — never a full-table scan. Match →
  fire the action.
- **Low-frequency reconcile** (e.g. every 5 min `@Scheduled`) is a *safety net only*: it picks up
  tasks whose `nextFireAt` passed but never fired (process restart lost the in-memory arm, event
  delivery failed). Normal case scans zero rows. This is also the restart-recovery path.

Caveats recorded:
- **Price-alert latency = quote refresh cadence.** Current collection cron is daily (`0 0 9 * * ?`).
  Minute-level alerts require raising collection frequency **for alerted instruments only** (avoid
  full-fleet refresh → EastMoney rate limit). Paired work, see TODO S3.
- **Multi-instance**: in-memory arming double-fires across instances. Designed **single-instance**;
  firing does a `status` CAS (`PENDING`→`RUNNING`) as a dedup/idempotency guard. Horizontal scale →
  distributed lock later (likely arrives with Redis). Left as an extension point, not built now.

## Data model (Track S)

```
ScheduledAgentTask
  id, userId, title, enabled
  trigger: TaskTrigger        // polymorphic JSON: Once / Cron / Interval / Event(eventType + predicate)
  action:  TaskAction         // polymorphic JSON: StaticNotify(title, body, link?) | AgentRun(instruction, modelId?)
  conversationId: String?     // AgentRun only: the per-task thread (see UX below). null for StaticNotify.
  delivery: DeliverySpec      // channel(s) + whether to actively push
  status, nextFireAt, lastFiredAt, runCount, maxRuns?, expiresAt?
```

Executor `TaskExecutor` dispatches on `action`:
- `StaticNotify` → `PushMessageStrategy.push(body)`; no LLM, no turn.
- `AgentRun` → CAS lock → build a `<scheduled_task>` context block (tells the agent it runs
  unattended for a user and must reach them via a notify tool, not just narrate) → run
  `InvestmentAdvisor` (non-streaming) with `modelId` → append a turn to the task's `conversationId` →
  push per `delivery`.

Guardrails (both copied from mature products): periodic tasks default `expiresAt` (Claude Code uses
7 days), `maxRuns` cap, per-run budget, and anti-self-recursion (an AgentRun task scheduling new
tasks must be bounded).

Agent tools: `scheduleTask` / `listTasks` / `cancelTask` so the agent can set tasks from chat
("from now on, give me a holdings brief every trading-day morning" → a Cron + AgentRun task).

## UX / display form (confirmed with user)

Three surfaces, layered onto the existing **agent-first three-column home** (left `ConversationList`,
center chat, right `PortfolioSidebar`):

1. **Sidebar mode switch (Chat | Tasks)** — a segmented control at the top of the LEFT column,
   ChatGPT-style. **It drives a real route, not an in-component `v-if`** (shareable / refreshable /
   back-forward / correct title). Implemented as a shared shell with nested routes:
   ```
   /          name:agent   left=ConversationList   center=chat
   /tasks     name:tasks   left=TaskList           center=task detail
   ```
   Both routes reuse the same three-column shell + switcher + right Portfolio. `<KeepAlive include
   ['AgentChatView']>` still keeps the streaming chat alive across the switch.

2. **Notification bell** in the navbar — the single unified delivery surface; **every** fired task
   (reminder or AI) lands here. Unread badge. Fed by the `SYSTEM_MESSAGE` push channel.

3. **Conversation thread (AgentRun only)** — AI-task output is a normal conversation turn, so it
   **reuses the existing chat rendering**, no new content view. One persistent thread per AgentRun
   task (turns appended per run), tagged as scheduled to distinguish from manual chats.

**Center column in Tasks mode = decision A (ChatGPT-style), CONFIRMED:**
- Click an **AgentRun** task → center shows its **conversation thread** (the run history as a turn
  stream), identical to opening a chat, and the user can **continue chatting** from there.
- Click a **StaticNotify** (plain reminder) task → center shows a **config + trigger-history card**
  (no conversation — reminders never create a thread).

Net new frontend: one `/tasks` route + `TaskList` component (sibling to `ConversationList`) + the
sidebar switcher + a notification bell dropdown. Chat rendering is reused as-is.

Per-task-thread context growth is bounded by the existing `ConversationCompactor` (same mechanism as
manual chats) — this is *why* a persistent thread is viable here where ChatGPT chose new-chat-per-run.

## Track M — Memory index (two-tier)

Current gap: `UserMemoryEntity` is flat KV (value ≤ 256) and `SystemPromptProvider.formatMemories`
dumps **all** rows into every prompt — the thing to avoid.

- Upgrade schema: `name` (slug) + `description` (used for the index line) + `content` (full text,
  relaxed length) + `type` (preference / fact / watchlist / trade-style).
- **Two-tier load**: system prompt injects only a **Memory Index** (one `name — description` line per
  memory, lightweight). The agent fetches full text on demand via a new `recallMemory(name)` tool.
- **Structured prefs stay separate**: `risk_tolerance / currency / language` keep flowing through
  `UserPreferenceProvider` into `{{profile}}`. Free-form memories go through the new store + index.
- Write tools `saveMemory / updateMemory / deleteMemory` replace `rememberPreference`.
- First version does **no relevance filtering** (advisor memories are tens of rows; the full index is
  cheap). Interface left for it.

## Track L — Model catalog / tiers / switching (DB + Admin, confirmed)

Current gap: `AgentConfigKeys` is a single global model; `ModelInfoView` returns one active model.

- **`AiModelCatalog` DB table** (`slug / displayName / provider / baseUrl / apiKey / modelName / tier /
  creditCost / enabled`), `@AdminApi` CRUD (the project already has an admin backoffice). Migrate the
  current global single model into one catalog row.
- **Runtime model selection**: a request-scoped `ModelSelectionContext`; `DynamicStreamingChatModel`/
  `DynamicChatModel` resolve their key from this context instead of global config — **reuse the
  existing delegate cache keyed by (baseUrl, apiKey, modelName)**; do NOT build a bean per model.
- User choice persisted in `UserPreferenceProvider` (`agent.model`); a chat request may carry
  `modelId` to override. `GET /advisor/models` returns the user-visible catalog; frontend gets a model
  picker; `ModelInfoView` becomes a list.
- **Credit groundwork**: a `CreditAccountingHook : PostTurnHook` records `tokens × tier` — **accrue
  only, do not charge** at first. Headless AgentRun counts too. StaticNotify is free. Billing /
  subscription deferred.

## Sequencing (3 tracks; I scheduled by dependency)

```
M1 memory two-tier ───────●            (most independent — ship first)
L1 model catalog ──●                   (DB + Admin)
L2 runtime select ─────────●           (needed before H can specify a model)
H  HeadlessRunner ──────────●          (depends on L2)
S1 schedule core ───────────●          (TaskScheduler self-arm + reconcile + CAS)
S2 time + StaticNotify ──────●         (reminders; depends on S1)
S2'time + AgentRun ──────────●         (briefs; depends on H + S1)
S3 event + price alert ───────●        (QuoteUpdatedEvent; pairs with quote-cadence work)
L3 credit accrual hook ───────●        (PostTurnHook; safe last)
```

`H depends on L2` (headless must be able to pick a model). `S2'/S3 AgentRun depends on H`.
Track M is fully decoupled — ship independently.

## S1 implemented (2026-06-20, backend compiles green)

- **Values (agent-api `…/schedule/`)**: `TaskTriggerType`, `TaskActionType`, `TaskTrigger`
  (once/cron/interval/priceCross factories), `TaskComparator`, `TaskAction` (staticNotify/agentRun),
  `DeliverySpec` (channel names; `SYSTEM_MESSAGE` default), `ScheduledTaskStatus`, `TaskNotification`
  + `TaskNotifier` seam, `TaskAgentRunner` + `TaskAgentRunResult` seam, `ScheduledTaskService` +
  `CreateScheduledTaskCommand` + `ScheduledTaskView`.
- **Persistence (agent-service `…/schedule/persistence/`)**: `ScheduledAgentTaskEntity` (denormalized
  `triggerType` + `eventKey` for indexed routing), 3 JSON `@Convert` converters, `ResourceKind`,
  `Dao`, `Repository`. Table appended to `baseline-2.0.0.yaml` with 3 indexes.
- **Services (agent-service `…/schedule/service/`)**: `TaskScheduleCalculator` (Spring
  `CronExpression`), `TaskExecutor` (the one fire path), `TaskSchedulerService` (self-arming),
  `ScheduledTaskReconciler` (`@Scheduled` safety net), `ScheduledTaskServiceImpl` (management),
  `TaskSchedulingFallbackConfig` + `LoggingTaskNotifier` + `UnavailableTaskAgentRunner`.
- **`@EnableScheduling`**: `SchedulingConfiguration` in the server module.

Key decisions (pre-existing conventions enforced mid-build):
- **No `@Modifying`/`@Query`** (project has none). CAS claim is a short `@Transactional` method using
  `EntityManager.find(…, LockModeType.PESSIMISTIC_WRITE)` + status check + flip. User-chosen over
  app-level serialization.
- **No long transactions** (user requirement, same as collectors): a fire is THREE tiny
  transactions — `claim()` (lock + flip RUNNING, commit) → action runs with NO transaction / NO
  connection held (push, or a headless run of tens of seconds) → `settle()` (counters + next
  state). RUNNING status, not a held lock, marks in-flight.
- **Restart durability**: `TaskSchedulerService.onReady()` re-arms from `findArmable()` on
  `ApplicationReadyEvent`; the single in-memory `ScheduledFuture` holds no durable state; reconcile
  heals anything missed. Verified by design, not yet by an integration test.
- **Seams for not-yet-built deps**: `TaskNotifier` (real push lives in server — agent-service does
  NOT depend on push) and `TaskAgentRunner` (real impl = workflow item H), both with
  `@ConditionalOnMissingBean` fallbacks so S1 runs standalone.

Next on this track: wire `TaskNotifier` → push in server + a `SYSTEM_MESSAGE` strategy/bell (S2),
`QuoteUpdatedEvent` + event path (S3), `TaskAgentRunner` → headless runner (H/S2'), REST controller +
agent tools, frontend.

## OPEN questions

- (resolved) Tasks-mode center column → **A (ChatGPT-style)**.
- Minute-level price alerts need per-instrument quote-cadence boost — design in S3, confirm rate-limit
  headroom against EastMoney.
- Multi-instance distributed locking — deferred; revisit if/when Redis lands.

## Conventions (memory in .agents/memory/)
- Reply to user in Chinese. Code: English, ASCII, one class per file, blocks always braced+multiline,
  KDoc multi-line, no FQN in bodies. Avoid generic `Service`/`Manager`; beans are interface + impl;
  don't over-create beans.
- Frontend: shadcn-vue only; routes (not in-component tabs) for shareable views.
- Build: `./gradlew compileKotlin compileJava`; frontend `pnpm vue-tsc --noEmit`.
