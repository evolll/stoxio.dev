# Trade Fee And Instrument Profile Handoff

> Updated: 2026-06-30
>
> Scope: user-recorded trade fee facts, fee-aware portfolio calculation, and a conservative instrument profile model for collected trade constraints and fee schedules.
>
> Participants: RollW, user

## Current Status

This workflow replaces the archived trade/portfolio redesign workflow:

- Archived: `.workflow/archive/2026-06-25-trade-portfolio-redesign/`
- Active follow-up: this folder.

No implementation has been completed for this workflow yet. The purpose of this handoff is to fix the design before code changes.

This document is intentionally more specific than a normal handoff. Future implementation should follow the command and data-source boundaries here rather than inventing a generic event/profile framework.

Important current-state notes:

- `transaction_record` is not part of the current design. Trade history is based on `trade`.
- The `portfolio_event` write loop already has business-command entry points for cash adjustment, quantity adjustment, and manual correction. Fee handling should not create a generic event endpoint.
- Existing holding rebuild currently replays settled trades and portfolio events. Trade replay still derives cost from `quantity * price`, so fee-aware cost calculation requires explicit code changes later.
- Existing daily P/L currently consumes trade quantity deltas and portfolio-event cash/quantity effects. Trade fee lines are not consumed yet.

## Final Decisions

- Do not add a `trade.fee_mode` column.
- Keep real user trade fee facts inside `trade.fee_detail`.
- `fee_detail` remains a formal domain object, not a miscellaneous metadata blob.
- Add a compact enum to `FeeDetail`:

```kotlin
enum class FeeInclusion {
    EXCLUDED,
    INCLUDED,
}
```

```kotlin
data class FeeDetail(
    val inclusion: FeeInclusion = FeeInclusion.EXCLUDED,
    val lines: List<FeeLine> = emptyList(),
)
```

- `feeDetail == null` means no explicit user fee statement was submitted. If no estimator fills it before persistence, existing calculation paths should behave as `FeeInclusion.EXCLUDED` with empty fee lines for backward compatibility.
- `EXCLUDED` means the user states the submitted trade amount should be used as the fee-free trade amount. Fee lines may be kept as user-provided notes/details, but they do not affect holding cost or daily P/L.
- `INCLUDED` means the user states the submitted trade amount already includes any fee impact. Fee lines split that amount for analytics and calculation. Empty lines under `INCLUDED` means the user explicitly recorded the fee as zero.
- If the user does not submit fee data or does not state whether there is no fee, the system may estimate/prefill fee data from an applicable instrument profile, but the submitted `trade.fee_detail` remains the authoritative trade snapshot.
- `instrument_profile` should model dated, typed instrument facts collected from market/product sources. It should not be a fund-specific table and should not expose source governance until required.
- `instrument_profile` has no `resource_id`, no `source`, no `source_profile_key`, and no `as_of_date` in the first design.
- Profile storage is an input to user assistance and validation. It must not rewrite old trades or override user-recorded fee facts.

## Trade Fee Rules

### Domain

Current domain objects:

- `FeeDetail`
- `FeeLine`
- `FeeType`

Required domain change:

- Add `FeeInclusion`.
- Add `inclusion` to `FeeDetail` with default `EXCLUDED`.

Validation:

- `FeeDetail.lines` may be empty.
- Each non-empty `FeeLine.amount` must be positive.
- `FeeLine.amount.currency` is normalized by `Money`.
- `FeeLine.type` must be one of the formal `FeeType` enum values.
- `FeeInclusion.EXCLUDED` with non-empty `lines` is valid, but those lines do not affect calculations.
- `FeeInclusion.INCLUDED` with empty `lines` is valid and means fee is explicitly zero.
- If `FeeInclusion.INCLUDED`, the sum of included fee lines must not exceed the absolute trade amount after currency conversion.
- If the trade quantity is explicitly submitted by the user, fee inclusion still affects cost/cash interpretation, but quantity should not be recomputed from price.
- Existing `fee_detail` JSON without `inclusion` must deserialize as `EXCLUDED` for backward compatibility.

### Calculation

Only `INCLUDED` fee lines affect calculations.

- Buy:
  - `trade.amount` remains the recorded positive absolute user input amount after the existing signed buy/sell interpretation.
  - Included fee lines are part of that amount, so the total holding cost should include the fee impact.
  - When deriving quantity from amount and price, calculate tradable notional as `trade.amount - includedFee`.
  - When quantity is provided directly, do not change quantity. Use the recorded amount as the cost basis when fee inclusion is `INCLUDED`.
- Sell:
  - `trade.amount` remains the recorded positive absolute user input amount after the existing signed buy/sell interpretation.
  - Included fee lines are part of that amount, so realized cash impact remains `trade.amount`.
  - If a calculation needs gross notional, derive it as `trade.amount + includedFee`.
  - Quantity sold remains the user-provided quantity or the quantity derived from the gross notional, depending on the trade-input path implemented.

Existing portfolio views are derived from holdings and daily P/L:

- Holding rebuild must account for included fees when deriving buy quantity from amount.
- Holding rebuild must stop relying only on `quantity * price` for fee-aware buy cost. It needs a small role object that produces a trade cost/notional view from `Trade`.
- Holding cost for buy should include the recorded cash amount when fees are included.
- Daily P/L should not double-count included fees. The trade amount already carries the fee effect when inclusion is `INCLUDED`.
- Excluded fee lines are not consumed by holding or P/L.

Cross-currency fee handling:

- Included fee lines in a different currency need FX for the trade market date.
- If required FX is unavailable, the trade should remain pending FX rather than silently assuming a 1:1 rate.
- FX lookup should use the same business date used by trade settlement, not the server date.
- Do not call `ExchangeRateProvider.convert()` for this validation path if its fallback would hide a missing rate. Use nullable rate lookup and fail/pending explicitly.

### User Input Semantics

The trade form should allow three states:

- User omits `feeDetail`: no explicit statement. Backend may estimate from profile only if that feature is implemented and the effective profile exists. If it does not estimate, the persisted value may remain null.
- User submits `FeeDetail(EXCLUDED, lines = emptyList())`: user explicitly says the trade amount excludes fees, and no fee line should affect calculation.
- User submits `FeeDetail(INCLUDED, lines = emptyList())`: user explicitly says fees are included and the fee amount is zero.

Do not collapse these states in the UI. The first state means unknown/unprovided; the second and third are user facts.

### Fee Estimation Policy

Profile-based fee estimation is allowed only as a prefill/defaulting step:

- If the user submits explicit `feeDetail`, persist it as-is after validation.
- If the user omits `feeDetail`, the backend may look up `FEE_SCHEDULE` by `instrument_id + tradeDate`.
- If an applicable schedule is found and the estimator can calculate a deterministic result, persist a complete `FeeDetail` snapshot with `INCLUDED`.
- If no applicable schedule exists, or required inputs are missing, persist `feeDetail = null` and keep existing trade behavior.
- The estimator must not write a portfolio event. Fees are part of the trade fact, not a later correction.
- The estimator result must be reproducible from stored trade fields and the effective profile; if the profile later changes, the trade snapshot should not silently change.

First implementation can skip automatic estimation and only support explicit user fee input. If it does, it should still add the enum and validation so later estimation can reuse the same contract.

## Instrument Profile

Do not create a special fund table. Use one conservative, typed profile table:

```sql
CREATE TABLE instrument_profile (
    id             BIGINT        NOT NULL PRIMARY KEY,
    instrument_id  CIVARCHAR(64) NOT NULL,
    profile_type   CIVARCHAR(64) NOT NULL,
    effective_date DATE          NOT NULL,
    payload        TEXT          NOT NULL,
    collected_at   TIMESTAMP(6)  NOT NULL,
    created_at     TIMESTAMP(6)  NOT NULL,
    updated_at     TIMESTAMP(6)  NOT NULL
);
```

Constraints and indexes:

```text
unique(instrument_id, profile_type, effective_date)
index(instrument_id, profile_type, effective_date)
```

No `resource_id` for now. Read and update operations address profiles by `instrument_id`, `profile_type`, and date.

No `source` for now. Collector/provider ordering decides what the single best profile is before storage.

No `source_profile_key` for now.

No `as_of_date` for now. `effective_date` is the business date from which the profile applies.

Use internal auto-increment `id` only. `instrument_profile` is internal market storage, not an externally referenced resource.

### Profile Types

`profile_type` is an enum, not an open key.

Initial candidates:

- `TRADE_CONSTRAINTS`
- `FEE_SCHEDULE`
- `CONTRACT_SPEC`

`payload` is typed by `profile_type` and must deserialize into formal domain objects, for example:

- `InstrumentTradeConstraints`
- `InstrumentFeeSchedule`
- `InstrumentContractSpec`

Do not use `payload` as arbitrary metadata.

### Initial Payload Scope

Keep the first payloads narrow and typed. The goal is to support trade input, validation, and fee prefill without creating a generic metadata table.

`InstrumentTradeConstraints` should cover constraints that affect whether a user can register or prefill a trade:

```kotlin
data class InstrumentTradeConstraints(
    val minBuyAmount: Money? = null,
    val maxBuyAmount: Money? = null,
    val minSellQuantity: BigDecimal? = null,
    val buyStepAmount: Money? = null,
    val sellStepQuantity: BigDecimal? = null,
    val buyStatus: TradeAvailability = TradeAvailability.UNKNOWN,
    val sellStatus: TradeAvailability = TradeAvailability.UNKNOWN,
)
```

`InstrumentFeeSchedule` should cover fee-rate rules that can estimate fee lines:

```kotlin
data class InstrumentFeeSchedule(
    val currency: String,
    val buyRules: List<InstrumentFeeRule> = emptyList(),
    val sellRules: List<InstrumentFeeRule> = emptyList(),
)
```

```kotlin
data class InstrumentFeeRule(
    val type: FeeType,
    val rate: BigDecimal? = null,
    val fixedAmount: Money? = null,
    val minAmount: Money? = null,
    val maxAmount: Money? = null,
    val thresholdAmount: Money? = null,
    val thresholdMode: FeeThresholdMode = FeeThresholdMode.NONE,
)
```

`InstrumentContractSpec` should cover exchange/contract facts that affect quantity and notional:

```kotlin
data class InstrumentContractSpec(
    val lotSize: BigDecimal? = null,
    val priceTick: BigDecimal? = null,
    val contractMultiplier: BigDecimal? = null,
)
```

These shapes are starting points, not an invitation to model every upstream field. Add fields only when a user workflow or portfolio calculation consumes them.

### Lookup Semantics

For a trade date:

```text
where instrument_id = ?
  and profile_type = ?
  and effective_date <= tradeDate
order by effective_date desc
limit 1
```

For current UI details, use today's date with the same lookup rule.

Free sources often only provide current rules. In that case, store:

```text
effective_date = collected_date
```

Do not apply a current profile to historical trades before the first known effective profile. Historical trades without an applicable profile should rely on explicit user fee input or no automatic fee calculation.

When a user records a historical trade, lookup must use the trade business date:

- If `effective_date <= tradeDate` exists, use the latest matching profile.
- If all stored profiles are after `tradeDate`, do not use them.
- If the source provides an explicit effective date, store that date.
- If the source only provides "current" data, store the local collection date as `effective_date`.
- Do not backfill current profile rows to old dates unless the upstream source explicitly supplies historical effective dates.

### Data Sources And Collection Boundaries

Current production market sources are mostly quote, candle, NAV, holding, corporate-action, FX, board, macro, and news sources. They should not be treated as fee/profile sources unless a dedicated parser maps their payload into the typed profile objects above.

Known production-supported fund-related sources:

- EastMoney Fund NAV and daily NAV are production sources for fund quote/NAV data.
- EastMoney/Tiantian fund corporate actions are production sources for fund distributions and split conversions.
- EastMoney fund catalog is production discovery/cache data for fund identity.
- EastMoney F10 fund holdings are production structured sources for fund holdings.
- Danjuan fund detail is currently a holdings fallback only. It must fail quietly and must not be assumed to provide fee or trade-constraint data without a verified parser.
- Tonghuashun fund support is currently a low-priority NAV fallback only.
- CNINFO fund report PDFs are candidate/offline work. They are not production structured sources for profile storage.

Potential first profile sources:

- EastMoney/Tiantian fund detail pages or fundf10 endpoints can be investigated for fund purchase status, redemption status, min/max amount, rate tiers, and other fund trade constraints.
- Exchange or public rule sources can be investigated for stock/ETF lot size, tick size, and board-specific constraints.
- Broker imports can later provide user-specific fee schedules, but that is a separate product decision. The first table design does not include account- or broker-specific scoping.
- User-entered profile overrides can later be stored in the same table shape only if they are clearly instrument-level rules. They must not be mixed with per-trade facts.

Collection boundaries:

- Profile collectors fetch and parse upstream data into typed domain objects. They should not persist directly.
- Persistence belongs in an `InstrumentProfileProvider` or store owned by the market module.
- Network calls must not run inside `@Transactional`. Persist rows only after fetch/parse completes.
- Upsert by `(instrument_id, profile_type, effective_date)`.
- Because this design intentionally omits `source`, source priority and conflict resolution happen before storage.
- If two sources produce conflicting profile data for the same instrument/date/type, choose one profile in the provider layer or skip storage with a logged reason. Do not store parallel source rows.
- Do not store raw upstream blobs in `payload`. Store the normalized typed profile only.
- `collected_at` records when Stoxio collected the normalized profile. It is not a business-effective date.

### Source Status Matrix

| Need | Current support | First action |
|------|-----------------|--------------|
| Fund NAV/valuation | Supported by existing EastMoney/Tiantian, EastMoney daily NAV, exchange quote, and THS fallback paths | No new profile row needed |
| Fund holdings | Supported by EastMoney F10 with Danjuan top-holding fallback | No new profile row needed |
| Fund distribution/split | Supported by existing corporate-action collection | No new profile row needed |
| Fund fee schedule | Not supported yet | Survey EastMoney/Tiantian detail endpoints, then add `FEE_SCHEDULE` collector only if fields are stable |
| Fund purchase/redemption limits | Not supported yet | Survey EastMoney/Tiantian detail endpoints, then add `TRADE_CONSTRAINTS` collector |
| Stock/ETF lot size and tick size | Not stored as profile yet | Add `CONTRACT_SPEC` only when trade UI/validation consumes it |
| Broker-specific user fee rules | Not designed yet | Do not add until account/broker scoping is explicitly designed |
| Historical fee schedules | Not supported by current sources | Use only explicit source-effective dates; otherwise do not back-apply current data |

## API Direction

Trade write API remains:

```text
POST /api/v1/portfolio/{instrumentId}/trade
```

`TradeRequest.feeDetail` gains `inclusion`.

If the request omits `feeDetail`, backend may attempt profile-based estimation/prefill only when the product behavior is explicitly implemented. If no applicable profile exists, persist `feeDetail = null` and keep existing behavior.

Manual portfolio event endpoints remain business-specific:

```text
POST /api/v1/portfolio/{instrumentId}/cash-adjustment
POST /api/v1/portfolio/{instrumentId}/quantity-adjustment
POST /api/v1/portfolio/{instrumentId}/manual-correction
```

These endpoints are not fee-entry points. Trade fees are registered through the trade write API.

Instrument profile read API should be query-oriented, not resource-id-oriented:

```text
GET /api/v1/market/instruments/{instrumentId}/profiles/{profileType}?date=yyyy-MM-dd
```

This endpoint can be deferred until profile storage exists.

The profile read response should return the effective row and make lookup behavior visible:

```json
{
  "instrumentId": "FUND.CN.005827",
  "profileType": "FEE_SCHEDULE",
  "effectiveDate": "2026-06-30",
  "collectedAt": "2026-06-30T10:00:00Z",
  "payload": {}
}
```

If no row applies to the requested date, return an empty 404/not-found style domain response instead of falling back to the newest profile.

### UI Direction

Trade entry should expose fee handling as an explicit user choice:

- No fee information provided: leave fee detail empty and allow backend default behavior.
- Amount excludes fees: submit `FeeDetail(EXCLUDED, lines)`.
- Amount includes fees: submit `FeeDetail(INCLUDED, lines)`.

The UI should not use a separate `feeMode` field. It should map directly to `feeDetail.inclusion`.

Portfolio adjustment UI can be added later under holding detail or trade/history advanced actions. It should not be shown as a generic "create event" form.

## Implementation Notes

- Read `.agents/memory/MEMORY.md` and `.agents/memory/code-style-conventions.md` before production code changes.
- Keep Java-style Kotlin: one top-level class per file, no top-level functions.
- Do not add generic profile controllers or generic event creation endpoints.
- Do not add `trade_fee_line`, `portfolio_fee_event`, `fund_trade_rule`, or `fund_fee_tier` tables.
- Do not add `resource_id` or `source` to `instrument_profile` unless a concrete API or product need appears.
- Maintain persistence isolation: market profile entities/repositories stay inside market persistence; portfolio code consumes provider/domain interfaces.
- Do not use `transaction_record` as a dependency or migration source for this work.
- Do not place profile estimators in controllers. Controllers should convert request/response only.
- Do not put market persistence repositories directly into portfolio services. Expose a small market-api provider if portfolio needs profile lookup.
- Any profile payload converter should use Spring's global `ObjectMapper`, consistent with existing JPA converter practice.
- Keep enum names compact: `EXCLUDED` and `INCLUDED`.

## Implementation Slices

Use this order to keep the work small and verifiable:

1. Explicit fee input slice:
   - Add `FeeInclusion`.
   - Add `FeeDetail.inclusion`.
   - Update backend and frontend DTOs.
   - Validate fee lines and inclusion semantics.
   - Do not add `instrument_profile` yet.
2. Portfolio calculation slice:
   - Add a small portfolio-domain role that interprets a `Trade` into fee-aware quantity notional, cost basis, and realized cash view.
   - Use that role in trade settlement and holding rebuild.
   - Keep Daily P/L from consuming fee lines as separate cash events.
3. UI slice:
   - Add a trade-entry control that maps to `feeDetail.inclusion`.
   - Preserve the omitted `feeDetail` state as different from explicit included-zero or excluded-empty.
4. Profile storage slice:
   - Add `instrument_profile` table and typed payload converter only when a first `FEE_SCHEDULE` or `TRADE_CONSTRAINTS` source is ready.
   - Add provider lookup by `instrumentId + profileType + date`.
5. Data-source slice:
   - Survey and implement one source at a time.
   - Record unsupported/missing upstream fields in code tests or workflow notes before enabling estimator behavior.
6. Estimator slice:
   - Add fee prefill only after profile lookup and source tests exist.
   - Persist the generated `FeeDetail` snapshot on the trade.

## Acceptance Checks

Before considering implementation complete:

- Old `fee_detail` rows without `inclusion` still read successfully.
- Trade API accepts omitted `feeDetail`, `EXCLUDED` empty lines, `EXCLUDED` non-empty lines, `INCLUDED` empty lines, and `INCLUDED` non-empty lines.
- Invalid negative/zero fee lines are rejected.
- Included fee total greater than trade amount is rejected or leaves trade pending only when FX is the missing dependency.
- Buy amount-derived quantity uses `amount - includedFee`.
- Buy holding cost includes included fee impact.
- Sell gross notional derivation does not double-count fees.
- Daily P/L still counts portfolio-event cash adjustments exactly once.
- Daily P/L does not add included trade fees as separate cash events.
- Historical trade profile lookup never uses a profile whose `effective_date` is after the trade date.
- Profile collection has tests for current-only source behavior: `effective_date = collected_date`.
- Network-backed profile collection methods are not annotated with `@Transactional`.
- No new generic event creation endpoint is introduced.
- No new special fund fee/rule table is introduced.

## Recommended Next Steps

1. Add `FeeInclusion` and `FeeDetail.inclusion`.
2. Validate fee lines in trade write path.
3. Update holding rebuild and daily P/L consumption according to included-fee semantics.
4. Add frontend trade dialog controls for fee inclusion and fee lines.
5. Add tests for null fee detail, excluded fee lines, included zero fee, included non-zero fee, and old JSON compatibility.
6. Survey EastMoney/Tiantian fund detail fields for `FEE_SCHEDULE` and `TRADE_CONSTRAINTS`; record unsupported fields explicitly.
7. Add `instrument_profile` only when implementing collected fee schedules or trade constraints.
8. Add profile lookup API only after storage and provider semantics are implemented.
