# Agent Scheduling — Remaining Items

> 2026-06-25. Extracted from `2026-06-20-agent-scheduling-memory-models` (archived).
> Only the incomplete items below remain. See original HANDOFF.md in archive for full design context.

## Track L — Model catalog / tiers / switching

### L3. Credit accrual hook (last, no deps)

- [ ] `CreditAccountingHook : PostTurnHook` — record `tokens × tier.creditCost` per turn (accrue only, no charge). Persist a `CreditLedger` row. Tier already available in `PostTurnContext`.
- [ ] Ensure headless AgentRun turns also pass through accounting; `StaticNotify` accrues nothing.

## Shared — Headless runner

### H. HeadlessAdvisorRunner — PostTurnHook reuse

- [ ] Reuse `PostTurnHook`s — title/compaction not yet invoked on the headless path; `modelId` selection deferred to L2 (logged + uses default model for now).

## Track S — Scheduling

### S3. Event trigger + price alert — quote-cadence boost

- [ ] Per-instrument quote-cadence boost for instruments with active alerts (avoid full-fleet refresh; respect EastMoney rate limit). DEFERRED — current collection cadence is daily; alert latency = that cadence until this is built.
