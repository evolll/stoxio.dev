# Job Execution Framework Handoff

> Created: 2026-07-08
>
> Scope: replace scattered `@Scheduled` usage and agent-only scheduled tasks with a small generic Job
> execution framework that supports time triggers, event triggers, execution claiming, lightweight
> execution history, and a future manual-run/admin surface.
>
> Participants: RollW, user

## Current Status

Design direction is confirmed. The core framework and first migration slice have been implemented and
compiled.

The original agent scheduling code was used as the implementation seed, but the new framework does
not live inside the `agent` module. It is now a generic `job` capability, with business modules
registering runners and optional business-side projection tables.

Original implementation patterns that were mined:

- `TaskSchedulerService`: self-arms the earliest `nextFireAt` from durable storage.
- `TaskExecutor`: short transaction claim, run outside transaction, short transaction settle.
- `ScheduledTaskReconciler`: safety-net sweep, not the primary hot path.
- `PriceAlertEventListener`: event-triggered path for quote updates.

The legacy agent-only scheduling chain has now been removed. `TaskExecutor`, `TaskSchedulerService`,
and `ScheduledTaskReconciler` no longer exist as agent scheduling entry points.

Implemented first slice:

- `:job`, `:job:job-api`, and `:job:job-service` modules.
- Code-owned `JobDefinition`, `JobRunner`, `JobScheduleDefinition`, trigger, event, policy, rule,
  result, and execution contracts.
- `job_schedule` and `job_execution` JPA entities, repositories, resource kinds, and JSON converters.
- In-memory runner, trigger rule, eligibility rule, and event matcher registries.
- Default ONCE, INTERVAL, CRON, and EVENT trigger rules.
- Definition-owned eligibility expression evaluator with ALL, ANY, NOT, and RULE composition.
- Generic executor with execution records, structured `result.error`, disallow-concurrent claim,
  skipped execution records, and schedule settle.
- Self-arming time scheduler, slow reconcile sweep, and generic event dispatcher.
- Gradle and server module wiring.
- Baseline Liquibase tables for `job_schedule` and `job_execution`.

Implemented integration slice:

- Migrated market and portfolio system schedules from direct annotation triggers to
  `JobRunner + JobScheduleContributor`.
- Removed direct annotation-based trigger points from job, market, portfolio, and agent scheduling
  paths.
- Agent scheduled tasks now create and control a corresponding generic `job_schedule` with
  `parameters = { "taskId": "..." }`.
- Existing active `scheduled_agent_task` rows are registered into `job_schedule` on application
  startup.
- Quote update events are bridged into `JobEventGateway`; price-cross matching is handled by an
  agent-owned `JobEventMatcherRule`.
- AGENT_RUN task fires now create a fresh conversation per run instead of appending every run to one
  persistent task conversation.
- Existing active `scheduled_agent_task.nextFireAt` values are preserved when the task is first
  materialized into `job_schedule`.
- Legacy agent self-scheduler query methods were removed from `ScheduledAgentTaskRepository`.

Validation:

- `cmd.exe /c gradlew.bat :server:compileKotlin :server:compileJava` passed after the framework,
  integration, and legacy agent scheduler cleanup.
- `rg -n "@Scheduled|scheduling\.annotation\.Scheduled" . -S --glob '*.kt' --glob '*.java' --glob
  '!**/build/**'` returned no direct annotation-based scheduling usage.
- Unit tests were intentionally not added because the user explicitly said they were not needed for
  this slice.

Still remaining:

- Job management API for viewing schedules, viewing executions, enabling/disabling schedules, and
  manual triggering.
- More structured business action results, especially returning `conversationId` and notification
  details from agent scheduled task actions into `job_execution.result`.
- Incremental Liquibase changelog if this must run against an existing database. The current table
  changes are in baseline.
- Definition change synchronization for already-materialized code-owned schedules.
- Execution-history retention/pruning for `job_execution`.

## Final Decisions

### Framework Name And Module

Use a generic Job vocabulary, not a Scheduler vocabulary.

Proposed modules:

- `:job`
- `:job:job-api`
- `:job:job-service`

Package root:

```text
com.lamprism.stoxio.job
```

The framework is a Job execution framework. Scheduling is only one trigger type.

### Core Boundary

The Job framework must not know business semantics.

It may know:

- `jobKey`
- trigger type and trigger routing fields
- enablement and framework status
- `nextFireAt` / `lastFiredAt`
- run count
- execution policy declared by `JobDefinition`
- execution history

It must not know:

- `userId`
- `conversationId`
- delivery channels as agent semantics
- model tier
- portfolio concepts
- market instrument semantics beyond opaque event routing keys
- notification content

Business modules interpret their own parameters and own their own projection tables.

### JobDefinition Registration

Do not persist `JobDefinition` as the source of truth.

`JobDefinition` is code capability. It should be registered by Spring beans in the owning business
module and collected by the job framework at startup.

Preferred simple contract:

```kotlin
interface JobRunner {
    val definition: JobDefinition

    fun run(context: JobContext): JobResult
}
```

`job-service` builds an in-memory `jobKey -> JobRunner` registry from `List<JobRunner>`.

`JobDefinition` is not only display metadata. It also declares the execution policy the engine must
apply before the runner is called.

```kotlin
data class JobDefinition(
    val key: String,
    val name: String,
    val description: String,
    val executionPolicy: JobExecutionPolicy = JobExecutionPolicy(),
)
```

Do not put a broad `validate(command)` callback on `JobRunner` in the first design. The framework
should validate and apply triggers, parameters, and execution policy through registered framework
roles before the business runner is invoked. The runner's responsibility is the business action.

### Persistence Rule

Persist runtime state, not code capability.

Persist:

- `job_schedule`: durable trigger/runtime schedule state.
- `job_execution`: lightweight execution metadata and error summary.

Do not persist:

- `JobDefinition` as a database-owned entity.
- `JobDefinition.executionPolicy`.
- eligibility rules or rule trees for the first implementation.
- full business objects.
- large execution outputs.
- full event payloads in the first implementation.

The database stores a schedule instance and runtime state. It does not store the job's execution
policy. Every schedule has a non-null `definitionKey`. Some definitions are registered from code at
startup, and some are produced by user/business flows when they create a schedule. The framework does
not need a separate "system schedule" category.

### Schedule Definition Registration

Code-declared schedules are registered into memory at startup and materialized into `job_schedule`
only when the framework needs them. User/business-created schedules are materialized immediately by
their owning create flow, using the same `JobScheduleDefinition` shape.

Do not eagerly persist all schedule definitions at startup.

Use one definition shape:

```kotlin
data class JobScheduleDefinition(
    val definitionKey: String,
    val jobKey: String,
    val trigger: JobTrigger,
    val parameters: JobParameters = JobParameters(),
    val metadata: JobScheduleMetadata = JobScheduleMetadata(),
    val initialFireAt: Instant? = null,
)
```

`initialFireAt` exists for bridge/migration flows that already own a computed next fire time. It is
used by the agent scheduled task bridge to preserve `scheduled_agent_task.nextFireAt` when the
generic schedule row is first created.

`definitionKey` is a stable code key such as:

```text
market.collect.watched.default
```

For user/business-created schedules, the owning module provides a stable generated key such as:

```text
agent.task.01H...
```

Lazy materialization means:

```text
schedule definition creates an in-memory candidate
when the engine needs to arm or fire that candidate, it ensures the DB row exists
after registration, normal DB claim / execution / settle handles it like any other schedule
```

Do not create rows from inside `JobRunner.run`. Registration belongs to the framework path before
claiming and running, otherwise the execution path becomes business-owned and hard to reason about.

After a schedule definition is materialized once, its next fire state lives in DB. If the process
restarts before a code-declared definition is first materialized, the code definition can recreate the
in-memory candidate. User/business-created schedules are already DB rows after creation.

The first implementation does not include an admin policy override surface. Any admin or business
operation that creates or edits a schedule can change only the schedule instance fields supported by
the owning API, not `JobDefinition.executionPolicy`.

### Parameters Rule

`job_schedule.parameters` is allowed, but it must stay small and stable.

Use it for:

- no-arg built-in jobs.
- small scalar inputs for fixed jobs.
- opaque references to business-owned rows, for example `{ "taskId": "..." }`.

Do not use it for:

- full agent task payloads.
- user profile data.
- complete notification payloads.
- LLM output.
- large event payloads.

Complex business configuration belongs in a business table keyed by a resource id, then the job
schedule references that id.

### Minimal Tables

Start with two core tables.

#### `job_schedule`

Column fields should be only the framework hot-path fields:

```text
id
resource_id
definition_key
job_key
enabled
status
trigger_type
event_type
event_key
next_fire_at
last_fired_at
run_count
created_at
updated_at
```

JSON fields:

```text
trigger
parameters
metadata
```

Index direction:

```text
resource_id unique
definition_key unique
enabled, status, next_fire_at
enabled, trigger_type, event_type, event_key
job_key
```

#### `job_execution`

Column fields:

```text
id
resource_id
schedule_id
job_key
trigger_source
status
planned_fire_at
started_at
ended_at
attempt
created_at
updated_at
```

JSON fields:

```text
parameters_snapshot
result
metadata
```

Index direction:

```text
resource_id unique
schedule_id, started_at
job_key, started_at
status, started_at
```

`result` is structured and owns any error-like detail. The `status` column carries the final meaning:
`FAILED` means the run failed, while `SKIPPED` with `result.error` means the candidate was rejected by
execution policy.

Execution history is required for restart recovery, debugging, retry/backoff decisions, manual
reruns, admin visibility, event-trigger auditing, and future alerting. Keep it lightweight and prune
by retention later.

### Agent Task Integration

The old `scheduled_agent_task` model has been integrated without leaking agent fields into
`job_schedule`.

Current implemented bridge:

```text
job_schedule
  job_key = agent.scheduled-task.fire
  parameters = { "taskId": "..." }

agent_scheduled_task
  remains the business source of truth for user_id, title, trigger, action, delivery, run_count,
  max_runs, expires_at, and next_fire_at
```

Creation, enable/disable, and cancel flows now create or update the corresponding generic
`job_schedule`. On application ready, existing active `scheduled_agent_task` rows are registered into
`job_schedule` if needed.

The old agent-only scheduler has been removed. Quote update events now enter through
`JobEventGateway`; price-cross filtering is handled by the agent-owned `PriceCrossJobEventMatcherRule`.

AGENT_RUN currently creates a new conversation per fire. The conversation id is delivered in the
notification, but it is not yet persisted in a dedicated agent task run table.

Future target shape:


```text
job_schedule
  job_key = agent.scheduled-task.fire
  parameters = { "taskId": "..." }

agent_scheduled_task
  task_id
  schedule_id
  user_id
  title
  instruction
  tier
  delivery
  output_mode
  created_at
  updated_at

agent_scheduled_task_run
  run_id
  task_id
  job_execution_id
  conversation_id
  title
  summary
  created_at
  updated_at
```

Move `conversationId` out of the task configuration and into the run table for report-like tasks.

Default output model:

```text
PER_RUN_CONVERSATION
```

This is the right default for daily reports, weekly reports, pre-market briefs, and close reviews.

Future extension:

```text
APPEND_TO_EXISTING_CONVERSATION
```

Use that only for long-running research or monitoring threads where each run intentionally continues
the previous context.

### Event Trigger Model

Event trigger support belongs in the generic framework, but event payload storage is out of scope for
the first implementation.

The generic event ingress should accept:

```text
eventType
eventKey
occurredAt
payload
```

The hot path matches schedules by indexed `event_type + event_key`, then delegates any predicate
checks to runner-owned or trigger-rule-owned code.

Quote alert latency remains tied to quote refresh cadence until a later slice adds per-instrument
quote cadence boosting for active alerts.

### Definition-Owned Execution Policy And Pluggable Rules

Do not hard-code calendar variants such as "weekdays only" or "trading days only" into the core
engine, and do not force every runner to repeat these checks.

Use registered rules, but let `JobDefinition.executionPolicy` declare which rules apply to that job.
The first implementation does not persist or expose per-schedule policy overrides.

The engine flow:

```text
trigger rule creates a candidate
definition-owned eligibility policy decides whether the candidate may execute
executor claims and runs only eligible candidates
settle computes the next candidate through trigger rules and predictable eligibility
```

`JobTriggerRule` answers "when or which event creates a candidate".

```kotlin
interface JobTriggerRule {
    val type: JobTriggerType

    fun firstFire(trigger: JobTrigger, from: Instant): Instant?

    fun nextFireAfter(trigger: JobTrigger, from: Instant): Instant?

    fun eventRoute(trigger: JobTrigger): JobEventRoute?

    fun matchesEvent(trigger: JobTrigger, event: JobEvent): Boolean
}
```

`JobEligibilityRule` answers "is this candidate allowed to execute now".

```kotlin
interface JobEligibilityRule {
    val key: String

    val predictability: RulePredictability

    fun evaluate(context: JobEligibilityContext, config: JobRuleConfig): JobEligibilityResult
}
```

Eligibility rules can be composed in code through a small tree:

```text
ALL
ANY
NOT
RULE
```

`JobDefinition.executionPolicy` owns the tree:

```kotlin
data class JobExecutionPolicy(
    val eligibility: JobEligibilityExpression? = null,
    val manualRunPolicy: ManualRunPolicy = ManualRunPolicy.BYPASS_ELIGIBILITY,
    val concurrencyPolicy: JobConcurrencyPolicy = JobConcurrencyPolicy.DISALLOW_CONCURRENT,
)
```

The first implementation supports only:

```text
DISALLOW_CONCURRENT
```

If a schedule is already running, the next candidate does not start another concurrent execution.
Additional concurrency modes such as `ALLOW_CONCURRENT` or `QUEUE` are future extensions.

The first implementation supports only `SKIP` for ineligible candidates. It does not implement a
separate `DEFER_TO_NEXT_ELIGIBLE_TIME` semantic. For fully predictable eligibility trees, the engine
may compute `nextFireAt` by skipping ineligible trigger candidates. For runtime-only or mixed
eligibility trees, the engine computes `nextFireAt` from the trigger and evaluates eligibility at
fire time.

Rule predictability:

```text
PREDICTABLE
RUNTIME_ONLY
```

- `PREDICTABLE`: may participate in future `nextFireAt` calculation.
- `RUNTIME_ONLY`: evaluated only when the candidate fires.

If runtime eligibility rejects a due candidate, write a `job_execution` row with `status = SKIPPED`.
The structured `result.error` records the eligibility reason. Predictable candidates skipped while
calculating `nextFireAt` do not create execution rows because they were never armed.

Examples:

- `cron`: built-in trigger rule.
- `interval`: built-in trigger rule.
- `once`: built-in trigger rule.
- `event`: built-in trigger rule that routes by `eventType + eventKey`.
- `weekday`: built-in eligibility rule for Mon-Fri in a configured zone.
- `market.trading-day`: market-service eligibility rule that injects `TradingCalendar`; the job
  framework only sees a registered rule key and does not depend on market semantics.
- `agent.price-cross`: agent-service event matcher for price alerts. This belongs to the
  event trigger matcher, not to eligibility, because it decides whether the event creates a candidate.

Cron remains the coarse candidate generator. It should not encode every business calendar.
For example, a daily cron plus a definition-owned `market.trading-day` eligibility means weekends and
holidays produce no run.

### Event Ingress

Use a framework-owned event gateway instead of making each listener fire jobs directly.

```kotlin
interface JobEventGateway {
    fun publish(event: JobEvent)
}
```

Business modules can adapt existing Spring events into job events:

```text
QuoteUpdatedEvent -> JobEvent(type = "market.quote.updated", key = instrumentId, payload = quote)
```

The gateway path:

```text
business event
adapter publishes JobEvent
job-service finds enabled EVENT schedules by event_type + event_key
trigger/event rules check payload predicates
definition-owned eligibility rules check calendar/session/custom policies
executor claim/run/settle handles idempotency and history
```

First implementation can be in-process and best-effort. Reliable event replay can be added later
with an inbox/outbox if product requirements need it.

## Implementation Plan

### Slice 1: Framework Skeleton

- Status: done.
- Added `job-api` and `job-service` modules.
- Added core domain models and interfaces:
  - `JobDefinition`
  - `JobRunner`
  - `JobContext`
  - `JobResult`
  - `JobTrigger`
  - `JobExecutionPolicy`
  - `JobScheduleDefinition`
  - `JobScheduleStatus`
  - `JobExecutionStatus`
  - `JobTriggerRule`
  - `JobEligibilityRule`
  - `JobEligibilityExpression`
  - `JobEvent`
  - `JobEventGateway`
- Added runner, schedule definition, trigger rule, eligibility rule, and event matcher registries
  that collect Spring beans.

### Slice 2: Persistence And Execution Engine

- Status: done.
- Added `JobScheduleEntity` and `JobExecutionEntity`.
- Added JSON converters for trigger, parameters, metadata, and structured result.
- Added repositories with specification queries.
- Added lazy schedule materialization by `definitionKey`.
- Implemented claim/run/settle with short transactions.
- Business code runs outside transactions.

### Slice 3: Time Trigger Engine

- Status: mostly done.
- Implemented self-arming engine based on earliest `nextFireAt`.
- Rebuilds arm from DB on application ready.
- Includes unmaterialized code-owned schedule definitions when computing the earliest arm.
- Ensures schedule rows exist through lazy materialization before normal DB claim/execution.
- Added a framework-owned reconcile mechanism without business `@Scheduled` methods.
- Spring `TaskScheduler` is kept as the low-level clock only.
- Added built-in `once`, `cron`, `interval`, and `event` trigger rules.
- Remaining: deeper future-time calculation through predictable eligibility rules is designed but not
  fully productized beyond fire-time eligibility checks.
- Remaining: built-in `weekday` rule was not added because no migrated job required it yet.

### Slice 4: Event Ingress And Custom Rules

- Status: partially done.
- Implemented `JobEventGateway`.
- Implemented event schedule lookup by indexed `event_type + event_key`.
- Added adapter from quote updates to generic job events.
- Added agent-owned price-cross event matcher for scheduled agent task alerts.
- Remaining: market-owned trading-day eligibility rule is still future work.

### Slice 5: Built-In Job Migration

- Status: done for currently identified direct annotation jobs.
- Migrated existing direct annotation jobs into `JobRunner` implementations and code-owned schedule
  definitions:

- market watched quote/candle collection.
- board daily collection.
- instrument profile collection.
- news collection.
- macro collection.
- fund composition refresh.
- pending trade settlement.
- instrument event sync.
- instrument event impact recording.

### Slice 6: Agent Task Bridge

- Status: done for the bridge.
- Added `agent.scheduled-task.fire` runner.
- Kept old agent task table as the business task table.
- Routed agent scheduled task firing through the generic job engine.
- Removed the old agent-owned scheduling engine.

### Slice 7: Agent Task Model Cleanup

- Status: partially done.
- Replaced one-task-one-conversation runtime behavior with per-run conversation creation.
- Remaining: add `agent_scheduled_task_run`.
- Remaining: persist `job_execution_id`, `conversation_id`, title, and summary per agent task run.
- Remaining: migrate existing UI/API reads to task plus runs after the run table exists.

### Slice 8: Event Trigger Migration

- Status: done for price alert event firing.
- Routed quote update events into job event matching.
- Migrated price alert firing away from the agent-only direct listener.

## Progress Snapshot

As of 2026-07-09:

- Core job framework: complete enough for MVP.
- Time-triggered system task migration: complete for currently identified direct `@Scheduled` jobs.
- Event-triggered price alert migration: complete.
- Agent scheduled task bridge: complete enough for MVP.
- Legacy agent scheduling engine removal: complete.
- Compile verification: complete.
- Direct annotation scheduling removal: verified.
- Management API: not started.
- Agent task run table: not started.
- Incremental database changelog: not started.
- Execution retention: not started.

## Design Constraints

- Keep implementation minimal and extensible.
- No generic workflow engine in the first version.
- No business semantics in the job framework core schema.
- No long transactions around network IO or LLM calls.
- JSON is appropriate for fields that are not used for hot-path querying, filtering, or sorting.
- Use database state as the durable source of truth; in-memory timers are only optimization.
- Do not use `@Scheduled` for business jobs after migration.
- Do not commit changes without explicit permission.

## Open Questions

- Exact default retention for `job_execution` rows.
- Whether the first event trigger implementation needs event payload snapshots for debugging, or only
  execution metadata.
