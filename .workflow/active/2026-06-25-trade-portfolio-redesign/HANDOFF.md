# Trade & Portfolio Redesign: Lifecycle, Fee, Settlement, Cash Flow

> 2026-06-25. Full trade system redesign: introduce Trade lifecycle state machine, fee handling,
> settlement rules, cash accounts, and corporate actions.
>
> Participants: RollW, user

## Background

The current system goes from `amount → Holding + TransactionRecord` in one step, with no lifecycle concept. Missing:

| Missing Item | Manifestation |
|-------------|---------------|
| Fee | No fee field on trade records, PnL deviation |
| Settlement rules (T+N) | No concept of tradeDate/settlementDate |
| Fund NAV uncertainty | Cannot record trade when NAV is not yet available |
| Deposit/Withdrawal | No cash account, total investment unknown |
| Dividends/Splits | Cost basis not adjusted, PnL distortion |
| Subscription restrictions | No check when fund subscription is suspended |

## Core Design Principles

1. **Lean fields** — No redundant data, no copying fields from other tables
2. **Generic first** — No instrument-specific tables/columns
3. **Cross-DB compatible** — New columns use `varchar`, not `CIVARCHAR` (PG-specific collation)
4. **FeeDetail as JSON(text)** — No separate columns, no fee sub-table

## Architecture Changes Overview

### Table-level changes

```
BEFORE:                AFTER:
┌─────────────┐       ┌──────────────────┐
│holding      │       │ holding (unchanged)│
├─────────────┤       ├──────────────────┤
│transaction_ ├──→ DEL│ trade     (new)   │
│record      │       ├──────────────────┤
├─────────────┤       │ cash_flow (new)   │
│portfolio_   │       ├──────────────────┤
│daily_pnl    │       │ corporate_action │
└─────────────┘       │ (designed now, implem. later)│
                       ├──────────────────┤
                       │ portfolio_daily_ │
                       │ pnl   (+fee impact)│
                       ├──────────────────┤
                       │ instrument       │
                       │ (+ settlement_   │
                       │  days, trading_  │
                       │  status)         │
                       └──────────────────┘
```

### State Machine

```
                 Manual price/quantity
                 ┌─────────────────────┐
                 ▼                     │
User input → PENDING_PRICE ──→ PENDING_SETTLEMENT ──→ SETTLED
                 NAV/price confirm     settlement done    immutable
                                                      │
                                                      ├→ create/update holding
                                                      └→ update cash_pnl
                                                      
All states can → CANCELLED (user cancel)
```

| State | Meaning | price | quantity | settlement_date |
|-------|---------|-------|----------|-----------------|
| PENDING_PRICE | Awaiting pricing | null | null | null |
| PENDING_SETTLEMENT | Price set, awaiting settlement | filled | filled | null |
| SETTLED | Complete | filled | filled | filled |
| CANCELLED | Cancelled | any | any | any |

## Trade Table Definition

```sql
CREATE TABLE trade (
    -- Identity
    id              VARCHAR(64)     PRIMARY KEY,             -- ULID
    
    -- Owner & instrument
    user_id         BIGINT          NOT NULL,
    instrument_id   VARCHAR(32)     NOT NULL,                -- canonical "TYPE.REGION.code"
    
    -- Core trade data
    direction       VARCHAR(8)      NOT NULL,                -- BUY / SELL
    status          VARCHAR(20)     NOT NULL DEFAULT 'PENDING_PRICE',  -- PENDING_PRICE / PENDING_SETTLEMENT / SETTLED / CANCELLED
    
    -- Financial fields
    amount           NUMERIC(19,4)  NOT NULL,                -- user-entered amount
    input_currency   VARCHAR(8)     NOT NULL,                -- input currency
    
    quantity         NUMERIC(19,4)  NULL,                    -- shares/units
    price            NUMERIC(19,4)  NULL,                    -- unit price
    price_currency   VARCHAR(8)     NULL,                    -- pricing currency
    price_source     VARCHAR(16)    NULL,                    -- MANUAL / MARKET / NAV
    fx_rate          NUMERIC(19,8)  NULL,                    -- input_currency → price_currency
    
    -- Dates
    trade_date       DATE           NOT NULL,                -- trade date
    settlement_date  DATE           NULL,                    -- settlement date
    
    -- Fee: JSON text, cross-DB compatible
    -- {"items":[{"type":"COMMISSION","value":5.0,"currency":"CNY"}],"total":5.0,"currency":"CNY"}
    fee_detail       TEXT           NULL,
    
    -- Auditing
    created_at       TIMESTAMP(6)   NOT NULL,
    updated_at       TIMESTAMP(6)   NOT NULL
);

CREATE INDEX idx_trade_user_instrument ON trade(user_id, instrument_id);
CREATE INDEX idx_trade_status           ON trade(status);
CREATE INDEX idx_trade_date             ON trade(trade_date);
CREATE INDEX idx_trade_pending_processing ON trade(status, created_at)
    WHERE status IN ('PENDING_PRICE', 'PENDING_SETTLEMENT');
```

### Field mapping vs transaction_record

| transaction_record | trade | Description |
|--------------------|-------|-------------|
| id | id | Same ULID |
| user_id | user_id | - |
| instrument_id | instrument_id | - |
| tx_type (BUY/SELL) | direction (BUY/SELL) | Renamed |
| — | status | New, PENDING/SETTLED |
| — | amount | New, input amount |
| — | input_currency | New (original currency field semantics changed) |
| quantity | quantity | Same, now nullable |
| price | price | Same, now nullable |
| — | price_currency | New |
| — | price_source | New: MANUAL/MARKET/NAV |
| currency | — | Split into input_currency + price_currency |
| fx_rate | fx_rate | Same, now nullable |
| tx_date | trade_date | Renamed |
| — | settlement_date | New |
| — | fee_detail | New |
| created_at | created_at | Same |
| — | updated_at | New (frozen after SETTLED) |

## CashFlow Table Definition

```sql
CREATE TABLE cash_flow (
    id              VARCHAR(64)     PRIMARY KEY,             -- ULID
    user_id         BIGINT          NOT NULL,
    
    direction       VARCHAR(12)     NOT NULL,                -- DEPOSIT / WITHDRAWAL / DIVIDEND
    amount          NUMERIC(19,4)   NOT NULL,
    currency        VARCHAR(8)      NOT NULL,
    
    trade_id        VARCHAR(64)     NULL,                    -- linked trade (if cash change is from a trade)
    note            TEXT            NULL,
    
    created_at      TIMESTAMP(6)    NOT NULL
);

CREATE INDEX idx_cash_flow_user ON cash_flow(user_id);
```

Notes:
- `direction = DIVIDEND` links to `corporate_action` (future)
- `trade_id` links to trade: BUY → cash outflow, SELL → cash inflow
- Total investment = SUM(amount WHERE DEPOSIT) - SUM(amount WHERE WITHDRAWAL)

## CorporateAction Table Definition (Designed Now, Implement Later)

```sql
CREATE TABLE corporate_action (
    id              VARCHAR(64)     PRIMARY KEY,             -- ULID
    instrument_id   VARCHAR(32)     NOT NULL,                -- canonical instrument id
    
    type            VARCHAR(20)     NOT NULL,                -- DIVIDEND / SPLIT / REVERSE_SPLIT / RIGHTS / MERGER
    
    announce_date   DATE            NOT NULL,
    ex_date         DATE            NOT NULL,                -- ex-dividend/ex-rights date
    record_date     DATE            NULL,                    -- record date
    pay_date        DATE            NULL,                    -- payment date
    
    ratio           NUMERIC(12,6)   NULL,                    -- split ratio: 2.0 = 2-for-1 split
    amount          NUMERIC(19,4)   NULL,                    -- dividend per share
    currency        VARCHAR(8)      NULL,
    
    created_at      TIMESTAMP(6)    NOT NULL,
    updated_at      TIMESTAMP(6)    NOT NULL
);

CREATE INDEX idx_ca_instrument ON corporate_action(instrument_id, ex_date);
```

## instrument Table Changes

```sql
ALTER TABLE instrument ADD COLUMN settlement_days SMALLINT  NULL;  -- NULL = use derived default rules
ALTER TABLE instrument ADD COLUMN trading_status    VARCHAR(16) NULL;  -- NORMAL / SUSPENDED / LIMIT_DOWN / LIMIT_UP

COMMENT ON COLUMN instrument.settlement_days IS 'Settlement days: 0=T+0, 1=T+1, 2=T+2. NULL=derived from (type,region)';
COMMENT ON COLUMN instrument.trading_status IS 'Trading status: NORMAL, SUSPENDED, LIMIT_UP/DOWN';
```

## holding Table Changes

holding table structure unchanged, but semantics change:
- Only created/updated by **SETTLED** trades
- No PENDING/unconfirmed data
- `cost_price` stays NOT NULL (SETTLED always has a price)
- `price_source` NOT stored in holding (queried from trade)

## Domain Models

### Fee Model Family

```kotlin
package com.lamprism.stoxio.portfolio

enum class FeeType(val description: String) {
    COMMISSION("Commission"),
    STAMP_DUTY("Stamp duty"),
    TRANSFER_FEE("Transfer fee"),
    SUBSCRIPTION_FEE("Subscription fee"),
    REDEMPTION_FEE("Redemption fee"),
    MANAGEMENT_FEE("Management fee"),
    CUSTODY_FEE("Custody fee"),
    SALES_SERVICE_FEE("Sales service fee"),
}

data class FeeItem(
    val type: FeeType,
    val value: BigDecimal,
    val currency: String,
)

data class FeeDetail(
    val items: List<FeeItem>,
    val total: BigDecimal,
    val currency: String,
)
```

### Trade Domain Model

```kotlin
package com.lamprism.stoxio.portfolio

import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

enum class TradeDirection { BUY, SELL }

enum class TradeStatus {
    PENDING_PRICE,
    PENDING_SETTLEMENT,
    SETTLED,
    CANCELLED,
}

enum class PriceSource {
    MANUAL,     // user manually entered
    MARKET,     // parsed from market quote
    NAV,        // fund net asset value
}

data class Trade(
    val id: String,
    val userId: Long,
    val instrumentId: InstrumentId,
    val direction: TradeDirection,
    val status: TradeStatus,

    val amount: BigDecimal,
    val inputCurrency: String,

    val quantity: BigDecimal? = null,
    val price: BigDecimal? = null,
    val priceCurrency: String? = null,
    val priceSource: PriceSource? = null,
    val fxRate: BigDecimal? = null,

    val tradeDate: LocalDate,
    val settlementDate: LocalDate? = null,

    val feeDetail: FeeDetail? = null,

    val createdAt: Instant,
    val updatedAt: Instant,
)
```

### TradeStatus Constraints

| Transition | Condition |
|-----------|-----------|
| PENDING_PRICE → PENDING_SETTLEMENT | price + quantity confirmed (manual or system-resolved) |
| PENDING_SETTLEMENT → SETTLED | settlement_date confirmed |
| PENDING_PRICE → CANCELLED | user cancelled |
| PENDING_SETTLEMENT → CANCELLED | user cancelled (already has price/quantity) |

SETTLED is immutable (enforced at application layer).

## Pricing & Settlement Rules

### SettlementRule (code-derived, instrument.settlement_days as override)

```kotlin
object SettlementRule {
    fun settlementDays(id: InstrumentId): Int = when (id.type) {
        STOCK -> when (id.region) {
            CN -> 1      // T+1
            US -> 1      // T+1 (since 2024)
            HK -> 2      // T+2
            else -> 0
        }
        FUND -> 1        // T+1
        ETF -> 0         // T+0
        FUTURES, CRYPTO -> 0
        else -> 0
    }

    fun cutoffTime(id: InstrumentId): LocalTime = when (id.type) {
        FUND -> LocalTime.of(15, 0)   // OTC fund 15:00 cutoff
        else -> LocalTime.of(15, 0)   // A-share market close
    }

    fun settleDate(
        id: InstrumentId,
        tradeDate: LocalDate,
        calendar: TradingCalendar,
        overrideDays: Int? = null,
    ): LocalDate {
        val days = overrideDays ?: settlementDays(id)
        if (days <= 0) return tradeDate
        var date = tradeDate
        var remaining = days
        while (remaining > 0) {
            date = date.plusDays(1)
            if (calendar.isTradingDay(id.region, date)) remaining--
        }
        return date
    }
}
```

### FundPriceResolver (Fund-specific pricing strategy)

```
User enters Trade(FUND, amount=1000, 10:00)
  → status = PENDING_PRICE
  → Scheduled task processes:
    ① Determine NAV date:
       - 10:00 < 15:00 → T day NAV
       - 16:00 > 15:00 → T+1 day NAV
    ② Query FundQuery.valuation(navDate).officialNav
    ③ Exists → compute quantity = amount / nav, fill price, status → PENDING_SETTLEMENT
    ④ Not exists → retry next cycle
```

Multi-source fallback:
1. EastMoney Fund (current)
2. Tencent Fund
3. Sina Fund

All unavailable → keep PENDING_PRICE, retry later.

### StockPriceResolver (Existing BuyPriceResolver logic)

```
manualPrice → use directly
  otherwise:
  has intraday kline → use latest minute bar close
  none → closePriceOnDate(date)
```

For PENDING_PRICE:
- If price was manually provided, skip PENDING_PRICE, go directly to PENDING_SETTLEMENT
- If not provided, auto-resolve; on failure, keep PENDING_PRICE

## Core Service Flow

### TradeProcessor (New)

```kotlin
@Component
class TradeProcessor(
    private val tradeRepository: TradeRepository,
    private val fundQuery: FundQuery,
    private val buyPriceResolver: BuyPriceResolver,
    private val settlementRule: SettlementRule,
    private val tradingCalendar: TradingCalendar,
) {
    @Scheduled(fixedDelay = 60_000)  // sweep every minute
    fun processPendingPriceTrades() {
        val pending = tradeRepository.findByStatus(PENDING_PRICE)
        for (trade in pending) {
            resolvePrice(trade)
        }
    }

    @Scheduled(fixedDelay = 60_000)
    fun processPendingSettlementTrades() {
        val pending = tradeRepository.findByStatus(PENDING_SETTLEMENT)
        for (trade in pending) {
            resolveSettlement(trade)
        }
    }
}
```

### HoldingProviderImpl Changes

```
BEFORE: trade() → executeBuy/executeSell → create Holding + TransactionRecord
AFTER:  trade() → create Trade (PENDING_PRICE or PENDING_SETTLEMENT)
        TradeProcessor → on SETTLED → create/update Holding
```

Interface changes:

```kotlin
interface HoldingProvider {
    fun trade(
        userId: Long,
        instrumentId: InstrumentId,
        amount: BigDecimal,
        time: OffsetDateTime = OffsetDateTime.now(),
        inputCurrency: String? = null,
        manualPrice: BigDecimal? = null,
        quantity: BigDecimal? = null,     // new: optional if share count known
        feeDetail: FeeDetail? = null,     // new
    ): Trade
}
```

### PortfolioAnalyzer Changes

- Positions/summary continue reading from `holding` → unchanged
- Historical trade records read from `trade WHERE status = 'SETTLED'` (replaces `transaction_record`)
- PnL calculation now considers `fee` (read from trade.fee_detail)
- Calendar output should expose native currency breakdown and FX projection status so the frontend can show partial/missing FX data instead of silently hiding it

### DailyPnlBackfiller Changes

- Only triggered by SETTLED trades (not every trade())
- PnL adds optional fee component

## API Changes

### TradeRequest

```kotlin
data class TradeRequest(
    val amount: BigDecimal,          // >0 = BUY, <0 = SELL
    val buyTime: OffsetDateTime?,
    val currency: String?,           // input currency
    val manualPrice: BigDecimal?,    // manual unit price
    val quantity: BigDecimal?,       // known shares (when broker confirmed)
    val feeDetail: FeeDetail?,      // fee detail
)
```

### Response

```kotlin
// returns trade instead of holding
data class TradeView(
    val id: String,
    val instrumentId: String,
    val direction: String,
    val status: String,
    val amount: BigDecimal,
    val quantity: BigDecimal?,
    val price: BigDecimal?,
    val feeDetail: FeeDetail?,
    val tradeDate: LocalDate,
    val settlementDate: LocalDate?,
    val createdAt: Instant,
)
```

## Cross-Database Compatibility Notes

| Aspect | Original | New |
|--------|----------|-----|
| String type | `CIVARCHAR` (PG ICU collation) | `VARCHAR` (universal across DBs) |
| JSON storage | None | TEXT column stores JSON string (no jsonb dependency) |
| Case-insensitive lookup | collation layer | Application layer `.lowercase()` or `LOWER()` |
| New column defaults | No default | Explicit defaults |

`CIVARCHAR` is a legacy issue; existing columns are not changed in this work.

## Legacy Data Migration

```sql
-- Step 1: Create trade table
-- (DDL above)

-- Step 2: Import existing transaction_record data into trade
-- All legacy records treated as SETTLED
INSERT INTO trade (
    id, user_id, instrument_id, direction, status,
    amount, input_currency,
    quantity, price, price_currency, price_source, fx_rate,
    trade_date, settlement_date,
    fee_detail,
    created_at, updated_at
)
SELECT
    id, user_id, instrument_id,
    CASE WHEN tx_type = 'BUY' THEN 'BUY' ELSE 'SELL' END,
    'SETTLED',                              -- all legacy trades considered settled
    quantity * price,                       -- amount = quantity × price (legacy has no original amount)
    currency,                               -- input_currency = original currency
    quantity, price, currency,
    CASE WHEN price != 0 THEN 'MARKET' END,
    fx_rate,
    tx_date, tx_date,                       -- settlement_date = tx_date (legacy has no settlement concept)
    NULL,                                   -- legacy has no fee
    created_at, created_at
FROM transaction_record;

-- Step 3: Legacy holding unchanged

-- Step 4: After confirmation, drop transaction_record table
-- DROP TABLE transaction_record;
```

## File Change List

### New Files

| File | Content |
|------|---------|
| `portfolio-api/.../Trade.kt` | Trade domain model |
| `portfolio-api/.../TradeDirection.kt` | BUY/SELL enum |
| `portfolio-api/.../TradeStatus.kt` | Status enum |
| `portfolio-api/.../FeeType.kt` | Fee type enum |
| `portfolio-api/.../FeeDetail.kt` | FeeItem + FeeDetail |
| `portfolio-api/.../PortfolioErrorCode.java` | New error codes |
| `portfolio-service/.../persistence/TradeEntity.kt` | JPA entity |
| `portfolio-service/.../persistence/TradeRepository.kt` | JPA repo |
| `portfolio-service/.../persistence/CashFlowEntity.kt` | JPA entity |
| `portfolio-service/.../persistence/CashFlowRepository.kt` | JPA repo |
| `portfolio-service/.../service/TradeProcessor.kt` | Scheduled task for pending trades |
| `portfolio-service/.../service/SettlementRule.kt` | Settlement rule derivation |
| `portfolio-service/.../service/FundPriceResolver.kt` | Fund pricing strategy |
| `portfolio-api/.../CashFlow.kt` | Domain model |
| `portfolio-api/.../CashFlowProvider.kt` | Deposit/withdrawal interface |
| `portfolio-service/.../service/CashFlowProviderImpl.kt` | Deposit/withdrawal implementation |

### Modified Files

| File | Change |
|------|--------|
| `HoldingProviderImpl.kt` | trade() creates Trade instead of directly creating Holding |
| `HoldingProvider.kt` | Interface signature change (returns Trade, accepts fee/quantity params) |
| `PortfolioController.kt` | Trade endpoint returns TradeView |
| `TradeRequest.kt` | New feeDetail, quantity fields |
| `PortfolioAnalyzerImpl.kt` | Trade record queries changed to read trade table |
| `PortfolioPosition.kt` | May add fee-related fields |
| `PortfolioSummary.kt` | May add fee-related fields |
| `DailyPnlBackfiller.kt` | Only triggered by SETTLED, considers fee impact |

### Deleted Files

| File | Reason |
|------|--------|
| `TransactionRecordEntity.kt` | Merged into TradeEntity |
| `TransactionRecordRepository.kt` | No longer needed |
| `TransactionRecord.kt` | Domain model merged into Trade |
| `TransactionType.kt` | Merged into TradeDirection |

## TODO

### Phase 1 (trade + fee + settlement)

- [ ] Implement Trade domain model, entity, repository
- [ ] Implement SettlementRule
- [ ] Modify HoldingProviderImpl: trade() → create Trade (with fee)
- [ ] Implement TradeProcessor: PENDING_PRICE → PENDING_SETTLEMENT → SETTLED
- [ ] FundPriceResolver: multi-source fund NAV fallback pricing
- [ ] Modify PortfolioAnalyzer: read trade for historical records
- [ ] Modify DailyPnlBackfiller: triggered by SETTLED, include fee
- [ ] New PortfolioErrorCode: ERROR_PRICE_PENDING, ERROR_SUBSCRIPTION_SUSPENDED, ERROR_ALREADY_SETTLED
- [ ] API migration: TradeRequest + TradeView
- [ ] Liquibase: create trade, cash_flow tables, alter instrument
- [ ] Legacy data migration script

### Phase 2 (deposit/withdrawal)

- [ ] CashFlow domain model, entity, repository
- [ ] CashFlowProvider: deposit/withdraw/list
- [ ] Total investment calculation: SUM(deposits) - SUM(withdrawals)
- [ ] PnL display integration
  - [ ] Calendar API returns native breakdown by currency
  - [ ] Calendar API returns FX conversion status (`CONVERTED` / `SAME_CURRENCY` / `PARTIAL` / `MISSING_RATE`)
  - [ ] Frontend displays partial/missing FX warning for calendar entries

### Phase 3 (corporate actions)

- [ ] CorporateAction domain model, entity, repository
- [ ] Dividend data collection (multi-source)
- [ ] Holding cost basis adjustment
- [ ] Dividend tax handling

### Open Issues

- [ ] `fund_holding` table needs restructuring (instrument-specific table, should be extracted as `instrument_relation` or alternative) → separate design

## Related Files

| File | Role |
|------|------|
| `portfolio-api/.../TransactionRecord.kt` | Will be merged into Trade |
| `portfolio-api/.../HoldingProvider.kt` | Interface signature will change |
| `portfolio-service/.../HoldingProviderImpl.kt` | Core logic rewrite |
| `portfolio-service/.../BuyPriceResolver.kt` | Pricing strategy (will be split into StockPriceResolver + FundPriceResolver) |
| `portfolio-service/.../DailyPnlBackfiller.kt` | PnL calculation adjustment |
| `market-api/.../FundQuery.kt` | Fund NAV query interface (multi-source fallback) |
| `market-api/.../TradingCalendar.kt` | Trading calendar (settlement date calculation depends on this) |
| `server/.../PortfolioController.kt` | API endpoint |
| `server/.../TradeRequest.kt` | Request body |
| `server/.../baseline/baseline.yaml` | Baseline DDL (civarchar legacy issue) |
