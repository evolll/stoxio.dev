# Trade & Portfolio Redesign Handoff

> Updated: 2026-06-27
>
> Scope: portfolio trade records and current holding snapshots for a virtual investment tracking system.
> This is not a brokerage account, not an execution system, and not a cash-account ledger.
>
> Participants: RollW, user

## Current Status

The core trade/portfolio redesign loop is complete and verified.

Implemented scope:

- `trade.traded_at` is the user investment record time. It is not a settlement date, NAV date, or T+N date.
- `TradeProvider` is the public trade write/read boundary with flat parameters. There is no `TradeCommand`, `TradeQuery`, or service-layer request object.
- `trade.trade_date`, `trade.settlement_date`, `holding.buy_date`, `PENDING_SETTLEMENT`, `TradeSettlementResolver`, and related UI/API fields were removed.
- `holding` now represents the current holding snapshot only. It has one row per `user_id + instrument_id`; zero quantity is removed.
- Buy trades merge into the current holding snapshot with weighted average cost. Sell trades reduce the snapshot and reject insufficient quantity.
- Trade history has a dedicated paged page at `/portfolio/trades` with `instrumentId`, `direction`, `status`, `startTime`, `endTime`, `page`, and `size` query support.
- Agent has a trade-history listing tool with instrument, direction, status, time range, and limit filters.
- Daily P/L derives the instrument market-local date from `trade.tradedAt` when needed instead of persisting `tradeDate` on trade.

The workflow remains active only for long-term event/migration work that is outside the completed trade/holding loop.

## Verified Commands

All commands were run from `D:/Code/lamprism/stoxio` on the host environment unless noted.

- `gradlew.bat -Dkotlin.incremental=false :portfolio:portfolio-api:compileKotlin` passed.
- `gradlew.bat -Dkotlin.incremental=false :portfolio:portfolio-service:compileKotlin` passed.
- `gradlew.bat -Dkotlin.incremental=false :agent:agent-service:compileKotlin` passed.
- `gradlew.bat -Dkotlin.incremental=false :server:compileKotlin` passed.
- `pnpm build` passed from `D:/Code/lamprism/stoxio/frontend`.

Known validation notes:

- Kotlin LSP was unavailable in the container because `kotlin-lsp` is not installed.
- Gradle output included Kotlin incremental-cache registration noise, but the relevant compile commands exited with code 0.
- Frontend build emitted existing Rolldown/VueUse pure annotation and chunk-size warnings, but completed successfully.

## Final Design Decisions

- `traded_at` is retained and means only the time the user made or recorded the investment action.
- T+N, settlement, and fund 15:00 cutoff behavior must not reuse `traded_at` as their derived date.
- Fund NAV attribution, if implemented later, needs a separate pricing attribution concept such as `priceDate` or `navDate`.
- `PENDING_PRICE` remains valid because price or fund NAV may be unavailable when the user records the investment.
- `PENDING_FX` remains valid because FX may be unavailable after price resolution.
- `PENDING_SETTLEMENT` is removed because this system does not model real trade settlement.
- `holding` must not store transaction details such as buy date. It is a current-state snapshot.
- To know how a current holding cost was formed, read trade history and future portfolio events. Do not add transaction history fields to `holding`.
- Dates used by market data, candles, quotes, and portfolio calendar remain date semantics and are not part of this trade cleanup.

## Data Model

### Trade

Current `trade` columns:

```sql
CREATE TABLE trade (
    id             BIGINT        NOT NULL PRIMARY KEY,
    resource_id    CIVARCHAR(64) NOT NULL UNIQUE,
    user_id        BIGINT        NOT NULL,
    instrument_id  CIVARCHAR(64) NOT NULL,
    direction      VARCHAR(8)    NOT NULL,
    status         VARCHAR(20)   NOT NULL,
    amount         NUMERIC(20,6) NOT NULL,
    input_currency VARCHAR(8)    NOT NULL,
    quantity       NUMERIC(20,6) NULL,
    price          NUMERIC(20,6) NULL,
    price_currency VARCHAR(8)    NULL,
    price_source   VARCHAR(32)   NULL,
    fx_rate        NUMERIC(20,10) NULL,
    fee_detail     TEXT          NULL,
    traded_at      TIMESTAMP(6)  NOT NULL,
    created_at     TIMESTAMP(6)  NOT NULL,
    updated_at     TIMESTAMP(6)  NOT NULL
);
```

Indexes and constraints:

- `uk_trade_resource_id` on `resource_id`.
- `idx_trade_user_instrument` on `user_id, instrument_id`.
- `idx_trade_status` on `status`.
- `idx_trade_pending` on `status, updated_at`.
- `idx_trade_traded_at` on `traded_at`.

### Holding

`holding` is a current snapshot table. It no longer stores `buy_date`.

Important constraints:

- `idx_holding_user` on `user_id`.
- `uk_holding_user_instrument` on `user_id, instrument_id`.

## API and Tool Surface

### REST

Write endpoint:

```text
POST /api/v1/portfolio/{instrumentId}/trade
```

`TradeRequest` uses:

- `amount`
- `tradedAt`
- `currency`
- `manualPrice`
- `quantity`
- `feeDetail`

Read endpoints:

```text
GET /api/v1/portfolio/trades
GET /api/v1/portfolio/trades/{tradeId}
```

The paged list accepts:

- `instrumentId`
- `direction`
- `status`
- `startTime`
- `endTime`
- `page`
- `size`

### Agent

`PortfolioTradeAdvisorTool` supports:

- Recording an investment entry with `tradedAt`.
- Listing investment records with optional `instrumentId`, `direction`, `status`, `startTime`, `endTime`, and `limit`.

## Frontend

Implemented UI behavior:

- Recent trades remain embedded in portfolio/instrument surfaces through `TradeHistoryPanel`.
- Full trade history is a dedicated route instead of a dialog or inline expansion.
- `/portfolio/trades` uses route query as the single source of truth for filters and page number.
- The route keeps filters when paging.
- Time filters use the shared `DateTimePicker`, which emits an offset-aware timestamp suitable for backend `OffsetDateTime` binding.
- Admin holding display no longer shows `buyDate`.

## Completed File Areas

Important updated areas:

- `portfolio/portfolio-api/src/main/java/com/lamprism/stoxio/portfolio/trade/`
- `portfolio/portfolio-api/src/main/java/com/lamprism/stoxio/portfolio/holding/`
- `portfolio/portfolio-service/src/main/java/com/lamprism/stoxio/portfolio/trade/`
- `portfolio/portfolio-service/src/main/java/com/lamprism/stoxio/portfolio/holding/`
- `portfolio/portfolio-service/src/main/java/com/lamprism/stoxio/portfolio/analysis/pnl/`
- `server/src/main/java/com/lamprism/stoxio/server/web/controller/portfolio/`
- `server/src/main/resources/db/changelog/0.1.0/0.1.0-01-changelog.yaml`
- `server/src/main/resources/db/baseline/baseline.yaml`
- `agent/agent-service/src/main/java/com/lamprism/stoxio/agent/tools/portfolio/`
- `frontend/src/views/TradeHistoryView.vue`
- `frontend/src/components/trade-history/`
- `frontend/src/components/TradeDialog.vue`
- `frontend/src/views/admin/UserHoldingsView.vue`
- `frontend/src/lib/services/portfolio.service.ts`
- `frontend/src/lib/types/portfolio.ts`
- `frontend/src/lib/types/user-data.ts`

## Residual Searches

Final residual scan found no matches for obsolete trade/holding redesign terms:

- `TradeCommand`
- `TradeQuery`
- `requestedAt`
- `requested_at`
- `settlementDate`
- `settlement_date`
- `TradeSettlementResolver`
- `PENDING_SETTLEMENT`
- `HoldingLot`
- `activeLots`
- `findActiveLots`
- `buyDate`
- `buy_date`

Remaining `tradeDate` or `trade_date` references are market quote/candle/session concepts or admin market-data display and should not be removed as part of portfolio trade cleanup.

Remaining `startDate` or `endDate` references are market collector/calendar date ranges or portfolio calendar date ranges and are not the trade-history `startTime/endTime` API.

## Remaining Long-Term Work

These tasks are not part of the completed trade/holding loop and remain open:

- Implement `instrument_event` for dividends, splits, reverse splits, and corrections.
- Implement `portfolio_event` for user-specific event impact and manual corrections.
- Extend daily P/L rebuild to include instrument events and portfolio events.
- Decide and implement fund NAV attribution if needed, using a separate concept such as `priceDate` or `navDate`; do not overload `traded_at`.
- Build legacy `transaction_record` migration/import only if historical data must be preserved.
- Build a migration audit report comparing legacy records, current holdings, cost basis, FX availability, and P/L deltas.
- Drop or archive legacy transaction paths only after an explicit checkpoint.

## Database Compatibility Rules

- Use Liquibase portable definitions.
- Project-defined compatible types such as `CIVARCHAR` are allowed.
- Store enums as `VARCHAR` values and validate in application code.
- Avoid native database-only types such as `jsonb`, arrays, generated columns, partial indexes, and expression indexes.
- Do not add catch-all `details`, `metadata`, or `extra` columns for unrelated data.
- `fee_detail` remains acceptable because it is a formal domain object for fee/tax breakdown, not a miscellaneous details field.

## Decision Required

No product decision is currently open for the completed core redesign.

Future decisions should be raised before implementing fund NAV attribution, instrument events, portfolio events, or legacy migration behavior.
