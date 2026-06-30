# Trade Fee And Instrument Profile Handoff

> Updated: 2026-07-01 (session 5 — frontend/profile availability/fund holding status)
>
> Scope: user-recorded trade fee facts, fee-aware portfolio calculation, and a conservative instrument profile model for collected trade constraints and fee schedules.
>
> Participants: RollW, user

## Current Status

This workflow replaces the archived trade/portfolio redesign workflow:

- Archived: `.workflow/archive/2026-06-25-trade-portfolio-redesign/`
- Active follow-up: this folder.

Implementation progress:

- **Slice 1 (explicit fee input)**: Complete (session 2).
  - `FeeInclusion` enum (`EXCLUDED` / `INCLUDED`), `FeeDetail.inclusion` field (default `EXCLUDED`).
  - `ERROR_INVALID_FEE("P5011", 400)`.
  - Validation in `TradeProviderImpl`: positive fee amounts; for `INCLUDED` same-currency fees, sum ≤ abs(trade amount). Cross-currency fee sum check deferred.
  - Old JSON without `inclusion` deserializes as `EXCLUDED` via Jackson + kotlin-module default handling.
  - Compile + full test suite passes.
- **Main product flow**: Complete (session 5).
  - Trade fee domain, backend request handling, `totalFee` split, `FeeType.TOTAL` fallback, and frontend trade dialog fee input are implemented.
  - Fee-aware portfolio calculation is implemented through `TradeFeeView`; buy quantity derivation uses tradable notional and buy holding cost uses native trade amount.
  - `instrument_profile` storage, typed payload conversion, effective-date lookup, REST read surface, profile collection scheduling, change-detection upsert, and portfolio-service profile lookup are implemented.
  - `InstrumentProfileResolver` now makes profile reads repository-first and collects on demand when no effective row exists; the market REST profile endpoint and trade fee splitting both use this resolver, so first page view / first trade can populate `instrument_profile`.
  - Instrument detail frontend now shows trade constraints and fee schedule in the right column.
  - Profile collectors are implemented for EastMoney/Tiantian, Howbuy, Sina, and CNINFO PDF historical trade-constraint timelines.
  - Project compile validation: `cmd.exe /c gradlew.bat compileKotlin` passes.
  - Frontend type validation: `cmd.exe /c pnpm --dir frontend exec vue-tsc -b` passes.
- **Remaining scope**: Data-source coverage and cross-source validation only.
  - Danjuan fee-schedule cross-check is not connected.
  - THS trade-constraint and purchase-minimum cross-check is not connected.
  - Multi-source same-day conflict handling is still simple collector-priority fallback.
  - Unit-test acceptance items were intentionally skipped by user request (`不用补充单测`) and are not blocking the current implementation status.

This document is intentionally more specific than a normal handoff. Future implementation should follow the command and data-source boundaries here rather than inventing a generic event/profile framework.

Important current-state notes:

- `transaction_record` is not part of the current design. Trade history is based on `trade`.
- The `portfolio_event` write loop already has business-command entry points for cash adjustment, quantity adjustment, and manual correction. Fee handling should not create a generic event endpoint.
- Holding rebuild now uses native trade amount for buy cost and fee-aware quantity derivation when quantity is omitted.
- Daily P/L remains mark-to-market and does not consume trade fee lines as separate cash events.
- Fund holding reads are storage-only. The query path no longer triggers holding collection; current collector calls also skip when any report date is already stored. A TODO remains to add a dedicated background refresh policy that compares reports before replacing rows.

## Final Decisions

### Trade Fee (user-recorded)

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

### Instrument Profile

- `instrument_profile` should model dated, typed instrument facts collected from market/product sources. It should not be a fund-specific table and should not expose source governance until required.
- `instrument_profile` has no `resource_id`, no `source`, no `source_profile_key`, and no `as_of_date` in the first design.
- Profile storage is an input to user assistance and validation. It must not rewrite old trades or override user-recorded fee facts.

### Instrument Fee Rule (session 2)

- **`InstrumentFeeRule` is a sealed interface**, not a flat data class. Three variants:
  - `ByAmount` — rate applied to a monetary tier, with optional `minFeeAmount`/`maxFeeAmount` clamping
  - `ByHoldingDays` — rate based on holding period tier
  - `Fixed` — flat fee per transaction
- **`InstrumentFeeSchedule` uses a single ordered list** `rules: List<InstrumentFeeRule>`, not split buy/sell/ongoing sub-lists. `FeeType` distinguishes direction.
- **First-match-wins ordering**: rules list order is significant; the first rule whose tier matches the trade is used.
- Tier boundary fields (`minApplicableAmount`, `maxApplicableAmount`, `minHoldingDays`, `maxHoldingDays`) are **separate from fee constraint fields** (`minFeeAmount`, `maxFeeAmount`).

### Fee-Aware Calculation Role (session 3)

- A portfolio-service internal helper (`TradeFeeView`, no API exposure) that interprets a `Trade` into fee-aware views:
  - `tradableNotional()` — buy: `amount - includedFee`, sell: `amount - includedFee` (净收入)
  - `grossNotional()` — buy: `amount`, sell: `amount` (毛收入, 未扣除手续费)
  - `holdingCost()` — buy: `amount` (总现金流出), sell: N/A
- Cross-currency: do FX conversion via nullable rate lookup; if FX unavailable, trade stays `PENDING_FX`.

### Cross-Module Dependency (session 3 — grill)

- Estimator lives in **portfolio-service** (option B).
- Portfolio calls market-api provider for read-only profile lookup.
- Market module provides `InstrumentProfileProvider` interface consumed by portfolio.
- Market persistence repositories are NOT placed directly into portfolio services.

### Data Source Strategy (session 3 — grill)

- **Fee rate schedule (FEE_RULES)**: primary = 天天基金 jjfl, independent cross-check = Danjuan API.
- **Trade constraints**:
  - 申购/赎回状态 for ETF/LOF: EastMoney + THS (双来源).
  - 申购/赎回状态 for OTC funds: **三层来源**: EastMoney 天天基金 (主, 批量) + 好买基金 howbuy.com (第二, 批量 JSON API) + Sina (第三, 单只基金 HTML 抓取).
  - **CNINFO 基金公告 PDF 解析**: 用于重建历史状态时间线 (TRADE_CONSTRAINTS profile 的精细 effective_date). 自动化可行, 覆盖 >95%. 证监会标准格式统一, 正则提取 `暂停申购起始日: YYYY年M月D日` 等.
  - **Poll 数据 (东财/好买/Sina 当前状态)**: 每天定时拉取, 与最新记录比对. 有差异才写入 `instrument_profile`, effective_date=变化发现日. 无差异则 skip. 不存储重复状态.
  - **三方不一致时**: 取收集时间 (collected_at) 最新的为准.
  - 购买起点/首次最低金额: EastMoney + THS 交叉验证.
  - 日累计限定金额: 单来源 (EastMoney) 可接受，暂不实现.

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
- Cross-currency INCLUDED: fees and trade amount must be converted to a common currency (native or input) via FX. If FX unavailable, trade stays `PENDING_FX`. Same-currency path passes immediately.
- If the trade quantity is explicitly submitted by the user, fee inclusion still affects cost/cash interpretation, but quantity should not be recomputed from price.
- If the trade quantity is explicitly submitted by the user, fee inclusion still affects cost/cash interpretation, but quantity should not be recomputed from price.
- Existing `fee_detail` JSON without `inclusion` must deserialize as `EXCLUDED` for backward compatibility.

### Calculation

Only `INCLUDED` fee lines affect calculations.

- Buy:
  - `trade.amount` = 用户实际付出的总金额 (含手续费).
  - `tradableNotional()` = `amount - includedFee` (真正用于买资产的部分).
  - `grossNotional()` = `amount` (毛支付).
  - `holdingCost()` = `amount` (总现金流出).
- Sell:
  - `trade.amount` = **毛收入** (未扣除手续费). 用户输入的是交易总价值, 非实收净额.
  - `tradableNotional()` = `amount - includedFee` (净收入, 实际到账).
  - `grossNotional()` = `amount` (毛收入, 分析用).

Existing portfolio views are derived from holdings and daily P/L:

- **Holding rebuild**: `addedCost` must use **`nativeAmount`** (trade.amount 经 FX 转换后的本币金额), not `qty × price`. This ensures fee impact is absorbed into `costPrice`.
  - `addedCost = nativeAmount` (always, regardless of inclusion).
  - `costPrice = (prevCost + nativeAmount) / nextQuantity`.
  - Quantity derivation (when `quantity == null`): `qty = (nativeAmount - includedFeeNative) / price` for INCLUDED; unchanged for EXCLUDED.
  - When user provides quantity directly, no derivation needed.
  - No table schema change needed: `HoldingEntity` (quantity, costPrice, currency) is sufficient.
- **Daily P/L**: mark-to-market, `PnL = (closePrice - prevClosePrice) × quantity + cashEvents`. Trade amounts are NOT consumed. Fee impact is invisible in daily PnL (intentional).
  - Daily P/L does not add included trade fees as separate cash events.
  - The estimator must not write portfolio events for fees.
- **Total return** (PortfolioAnalyzer): `(lastPrice - costPrice) × quantity`. Fee impact flows through costPrice.
- Excluded fee lines are not consumed by holding or P/L.

Cross-currency fee handling:

- Included fee lines in a different currency need FX for the trade market date.
- If required FX is unavailable, the trade should remain pending FX rather than silently assuming a 1:1 rate.
- FX lookup should use the same business date used by trade settlement, not the server date.
- Do not call `ExchangeRateProvider.convert()` for this validation path if its fallback would hide a missing rate. Use nullable rate lookup and fail/pending explicitly.

### User Input Semantics (session 3 — grill)

The trade form should allow three states:

- User omits `feeDetail`: no explicit statement. Backend may estimate from profile only if that feature is implemented and the effective profile exists. If it does not estimate, the persisted value may remain null.
- User submits `FeeDetail(EXCLUDED, lines = emptyList())`: user explicitly says the trade amount excludes fees, and no fee line should affect calculation.
- User submits `FeeDetail(INCLUDED, lines = emptyList())`: user explicitly says fees are included and the fee amount is zero.

Do not collapse these states in the UI. The first state means unknown/unprovided; the second and third are user facts.

**Fee input format**: `TradeRequest` additionally accepts a `totalFee: Money?` field (input-only, not persisted):
- `totalFee != null` → backend splits into individual `FeeLine` entries using FEE_SCHEDULE profile.
  - If FEE_SCHEDULE available: calculate proportional split by fee type, store as `FeeDetail.lines`.
  - If FEE_SCHEDULE unavailable: store as single `FeeLine(FeeType.TOTAL, totalFee)` placeholder.
- `totalFee == null && lines.isNotEmpty()` → user manually split lines, store as-is.
- `totalFee == null && lines.isEmpty()` → estimator estimate or leave null.
- Split result is a **快照**: frozen at trade creation time. Profile changes later do NOT recalculate stored fee lines.

`FeeType` enum gains a `TOTAL` value for unsplit total fee placeholders.

### Fee Estimation Policy

Profile-based fee estimation is allowed only as a prefill/defaulting step:

- If the user submits explicit `feeDetail`, persist it as-is after validation.
- If the user omits `feeDetail`, the backend may look up `FEE_SCHEDULE` by `instrument_id + tradeDate`.
- If an applicable schedule is found and the estimator can calculate a deterministic result, persist a complete `FeeDetail` snapshot with `EXCLUDED` (estimated fees are informational/analytical only and do not affect holding cost or notional).
- The estimator must never change the inclusion semantics of the user's original amount. Since the user omitted feeDetail, the amount's semantics are unknown; `EXCLUDED` is the conservative default that preserves existing calculation behavior.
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

`InstrumentTradeConstraints` should cover constraints that affect whether a user can register or prefill a trade. Sealed interface with three concrete variants + a Jackson `@JsonTypeInfo` annotation for polymorphic deserialization:

```kotlin
sealed interface InstrumentTradeConstraints {
    fun buyStatus(): BuyStatus
    fun sellStatus(): SellStatus
}

sealed interface BuyStatus {
    data object Open : BuyStatus
    data class LargeLimited(val maxBuyAmount: Money) : BuyStatus
    data class Closed(val reason: ClosedReason? = null) : BuyStatus
    data object Unknown : BuyStatus
}

enum class SellStatus {
    OPEN,
    CLOSED,
    UNKNOWN,
}

enum class ClosedReason {
    SUSPENDED,       // 暂停申购/赎回
    PERIODIC_CLOSED, // 定期开放基金 封闭期
    NOT_YET_OPEN,    // 新基金未开放
}
```

Concrete variants:

```kotlin
data class TradeOpen(
    val minBuyAmount: Money? = null,
    val minSellQuantity: BigDecimal? = null,
    val buyStepAmount: Money? = null,
    val sellStepQuantity: BigDecimal? = null,
    val sellStatus: SellStatus = SellStatus.OPEN,
) : InstrumentTradeConstraints {
    override fun buyStatus() = BuyStatus.Open
    override fun sellStatus() = sellStatus
}

data class TradeLargeLimited(
    val maxBuyAmount: Money,
    val minBuyAmount: Money? = null,
    val minSellQuantity: BigDecimal? = null,
    val buyStepAmount: Money? = null,
    val sellStepQuantity: BigDecimal? = null,
    val sellStatus: SellStatus = SellStatus.OPEN,
) : InstrumentTradeConstraints {
    override fun buyStatus() = BuyStatus.LargeLimited(maxBuyAmount)
    override fun sellStatus() = sellStatus
}

data class TradeClosed(
    val reason: ClosedReason? = null,
) : InstrumentTradeConstraints {
    override fun buyStatus() = BuyStatus.Closed(reason)
    override fun sellStatus() = SellStatus.CLOSED
}

data object TradeConstraintsUnknown : InstrumentTradeConstraints {
    override fun buyStatus() = BuyStatus.Unknown
    override fun sellStatus() = SellStatus.UNKNOWN
}
```

Semantics:
- `TradeOpen`: 普通+大额申购都开放. `maxBuyAmount` 不存在于此类型中.
- `TradeLargeLimited`: 普通申购可, 超 `maxBuyAmount` 不可. `maxBuyAmount` 必填非 null.
- `TradeClosed`: 完全不可申购.
- `TradeConstraintsUnknown`: 无足够数据.

`InstrumentFeeSchedule` should cover fee-rate rules that can estimate fee lines:

```kotlin
data class InstrumentFeeSchedule(
    val currency: String,
    val rules: List<InstrumentFeeRule> = emptyList(),
)
```

`InstrumentFeeRule` is a sealed interface with three concrete variants (one file per variant):

```kotlin
sealed interface InstrumentFeeRule {
    val type: FeeType
}

data class ByAmount(
    override val type: FeeType,
    val rate: BigDecimal,
    val minFeeAmount: Money? = null,
    val maxFeeAmount: Money? = null,
    val minApplicableAmount: Money? = null,
    val maxApplicableAmount: Money? = null,
) : InstrumentFeeRule

data class ByHoldingDays(
    override val type: FeeType,
    val rate: BigDecimal,
    val minHoldingDays: Int? = null,
    val maxHoldingDays: Int? = null,
) : InstrumentFeeRule

data class Fixed(
    override val type: FeeType,
    val fixedAmount: Money,
) : InstrumentFeeRule
```

Tier vs clamp distinction:
- `minApplicableAmount` / `maxApplicableAmount` (ByAmount): rule applies when trade amount is within this range.
- `minFeeAmount` / `maxFeeAmount` (ByAmount): calculated fee is clamped to `[minFee, maxFee]` after `rate * amount`.
- `minHoldingDays` / `maxHoldingDays` (ByHoldingDays): rule applies when holding days are within this range.

`InstrumentContractSpec` should cover exchange/contract facts that affect quantity and notional:

```kotlin
data class InstrumentContractSpec(
    val lotSize: BigDecimal? = null,
    val priceTick: BigDecimal? = null,
    val contractMultiplier: BigDecimal? = null,
)
```

These shapes are starting points, not an invitation to model every upstream field. Add fields only when a user workflow or portfolio calculation consumes them.

### Lookup Semantics (session 3 — grill: unified effective_date)

For a trade date:

```text
where instrument_id = ?
  and profile_type = ?
  and effective_date <= tradeDate
order by effective_date desc
limit 1
```

For current UI details, use today's date with the same lookup rule.

**effective_date 统一定义**: "该状态自该日期起生效".

- CNINFO 来源: effective_date = 公告中的实际生效日期 (精确, 如 "自2025年7月3日起暂停申购" → 2025-07-03).
- Poll 来源 (东财/好买/Sina 当前状态): effective_date = 变化发现日. Poll 仅在有变化时才写入, 不存在同一天冲突问题:
  - 如果 poll 检测到状态与最新记录不同 → INSERT {effective_date=today, new_status}.
  - 如果状态相同 → skip, 不写入.
- 区间终点: 由同 `(instrument_id, profile_type)` 的下一条 `effective_date` 自然确定. 无需改 schema.

```text
005827 CLOSED  2025-07-03  ← CNINFO 精确日期
005827 OPEN    2025-07-10  ← CNINFO 精确日期
005827 CLOSED  2025-11-01  ← CNINFO 精确日期
005827 OPEN    2025-12-01  ← Poll 检测到变化 (前一记录 CLOSED)

查询 2025-07-05 → CLOSED  [2025-07-03, 2025-07-10)
查询 2025-07-15 → OPEN    [2025-07-10, 2025-11-01)
查询 2025-11-15 → CLOSED  [2025-11-01, 2025-12-01)
查询 2025-12-10 → OPEN    [2025-12-01, null)
```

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
| Fund fee schedule (FEE_RULES) | Implemented with EastMoney/Tiantian F10 as the primary source. Danjuan cross-check is not connected. | Optional follow-up: verify and add a Danjuan fee schedule source only after its endpoint and payload are stable. |
| Fund purchase/redemption limits (TRADE_CONSTRAINTS) | Implemented for OTC/current status with EastMoney, Howbuy, and Sina. Implemented for historical timelines with CNINFO PDF announcements. THS cross-check for ETF/LOF and purchase minimums is not connected. | Optional follow-up: add THS profile collectors and strengthen multi-source conflict handling. |
| Stock/ETF lot size and tick size | Not stored as profile yet | Add `CONTRACT_SPEC` only when trade UI/validation consumes it |
| Broker-specific user fee rules | Not designed yet | Do not add until account/broker scoping is explicitly designed |
| Historical fee schedules | Not supported by current sources | Use only explicit source-effective dates; otherwise do not back-apply current data |

## API Direction

Trade write API remains:

```text
POST /api/v1/portfolio/{instrumentId}/trade
```

`TradeRequest.feeDetail` gains `inclusion`.

If the request omits `feeDetail`, backend may attempt profile-based estimation/prefill when an applicable profile exists. If no applicable profile exists, persist `feeDetail = null` and keep existing behavior.

Manual portfolio event endpoints remain business-specific:

```text
POST /api/v1/portfolio/{instrumentId}/cash-adjustment
POST /api/v1/portfolio/{instrumentId}/quantity-adjustment
POST /api/v1/portfolio/{instrumentId}/manual-correction
```

These endpoints are not fee-entry points. Trade fees are registered through the trade write API.

Instrument profile read API is query-oriented, not resource-id-oriented:

```text
GET /api/v1/market/instruments/{instrumentId}/profiles/{profileType}?date=yyyy-MM-dd
```

The exact controller base path follows the existing market controller conventions.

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
   - **Status: COMPLETE (session 2).**
2. Portfolio calculation slice:
   - Add `TradeFeeView` (internal portfolio-service helper): `tradableNotional()`, `holdingCost()`, `grossNotional()`.
   - Cross-currency: nullable FX lookup → PENDING_FX if unavailable.
   - **Holding rebuild change**: `addedCost = nativeAmount` (not `qty × price`).
   - **Quantity derivation**: `qty = (nativeAmount - includedFeeNative) / price` for INCLUDED.
   - Keep Daily P/L unchanged (mark-to-market, trade amounts not consumed).
   - **Status: COMPLETE (session 4).**
3. UI slice:
   - Add a trade-entry control that maps to `feeDetail.inclusion`.
   - Preserve the omitted `feeDetail` state as different from explicit included-zero or excluded-empty.
   - Add `totalFee: Money?` input field for "总手续费" (optional, auto-split on backend).
   - **Status: COMPLETE (session 4).**
4. Data-source slice:
   - Implement 好买 fund status collector (batch JSON API).
   - Implement Sina fund status collector (per-fund HTML scrape).
   - Validate CNINFO PDF parsing approach with a representative sample.
   - **Status: CORE COMPLETE (session 4). Remaining work is optional source coverage: Danjuan fee-schedule cross-check and THS trade-constraint/purchase-minimum cross-check.**
5. Profile storage slice:
   - Add `instrument_profile` table and typed payload converter.
   - Add provider lookup by `instrumentId + profileType + date`.
   - Add resolver lookup by `instrumentId + profileType + date` that collects on demand when no effective row exists.
   - Implement CNINFO PDF → TRADE_CONSTRAINTS profile pipeline.
   - Implement daily poll → change-detection upsert pipeline.
   - **Status: COMPLETE (session 5).**
6. Estimator slice:
   - Add fee prefill only after profile lookup and source tests exist.
   - Use FEE_SCHEDULE profile to split `totalFee` into per-type lines.
   - Fallback to `FeeLine(FeeType.TOTAL, totalFee)` when no FEE_SCHEDULE.
   - Persist the generated `FeeDetail` snapshot on the trade (快照, 不重算).
   - **Status: COMPLETE (session 4).**

## Acceptance Checks

Core implementation status:

- Main product flow is complete and global `compileKotlin` passes.
- Remaining items are data-source coverage/cross-check enhancements, not missing core workflow pieces.
- Unit tests from the original acceptance list were not added because the user explicitly requested no additional tests.

Before considering data-source coverage complete:

- Danjuan fee-schedule source is verified and connected if a stable endpoint is available.
- THS trade-constraint source is connected for ETF/LOF and purchase-minimum cross-checks if the source remains reachable.
- Conflict handling for same-day multi-source profile candidates is explicitly defined beyond collector priority when that product requirement appears.

## Recommended Next Steps

1. ~~Add `FeeInclusion` and `FeeDetail.inclusion`.~~ **(DONE)**
2. ~~Validate fee lines in trade write path.~~ **(DONE)**
3. ~~Research OTC 申购/赎回状态 second source.~~ **(DONE: EastMoney + 好买 + Sina + CNINFO PDF)**
4. ~~Implement `TradeFeeView` internal role + holding rebuild changes + quantity derivation (Slice 2).~~ **(DONE)**
5. ~~Add frontend trade dialog controls for fee inclusion, fee lines, and totalFee input (Slice 3).~~ **(DONE)**
6. Add tests for: null fee detail, excluded fee lines, included zero fee, included non-zero fee, totalFee split, old JSON compatibility. **(SKIPPED BY USER REQUEST: no new tests)**
7. ~~Implement `InstrumentFeeRule` sealed interface + `InstrumentFeeSchedule` profile type + `InstrumentTradeConstraints` sealed interface domain models.~~ **(DONE)**
8. ~~Add FeeType.TOTAL enum value.~~ **(DONE)**
9. ~~Implement 好买 fund status collector (batch JSON API, Slice 4).~~ **(DONE)**
10. ~~Implement Sina fund status collector (per-fund HTML, Slice 4).~~ **(DONE)**
11. ~~Validate CNINFO PDF parsing approach with representative sample.~~ **(DONE: implementation connected through PDFBox text extraction)**
12. ~~Add `instrument_profile` table + typed converter + provider lookup.~~ **(DONE)**
13. ~~Implement CNINFO PDF → TRADE_CONSTRAINTS pipeline.~~ **(DONE)**
14. ~~Implement daily poll → change-detection upsert pipeline.~~ **(DONE)**
15. ~~Implement fee prefill/estimator with totalFee split and TOTAL fallback.~~ **(DONE)**
16. Optional follow-up: add Danjuan fee-schedule cross-check if a stable endpoint can be verified.
17. Optional follow-up: add THS profile cross-check for ETF/LOF trade constraints and purchase minimums.
