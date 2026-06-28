# Trade & Portfolio Redesign Handoff

> Updated: 2026-06-28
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
- Quotes and portfolio calendar remain date-semantics. Candles use `barAt + period` so daily, hourly, and minute bars share one model.
- `instrument_event` is the market-level company action fact. It is not created by users, frontend flows, or admin screens.
- `portfolio_event` is the user-specific projection of an `instrument_event`. It is produced by internal business projection only.
- `trade` remains the core user-entered investment fact and must not be copied into `portfolio_event`.
- Company action projection is best-effort analytics, not exchange-grade entitlement or settlement accounting. The goal is to give P/L and agents better context.
- Instrument events carry a normalized `eligibilityDate` for deciding whether a user position is eligible. Prefer upstream record date or entitlement date when available; fall back to a conservative inferred date when the source does not provide one.
- Instrument events carry an `effectiveDate` for when the event affects portfolio quantities, cash impact, and P/L. Dividends use the ex-dividend date for analytics P/L, while payment date can be modeled later for cash-account views.
- Historical instrument events are valid inputs. Projection must only create portfolio events for users with positive eligible quantity on `eligibilityDate`.
- P/L and holding snapshots are derived views. When portfolio events change, derived rows should be rebuilt from `trade + portfolio_event` rather than by mutating trade facts.
- Corporate actions are now ingested as normalized market `CorporateAction` facts and upserted into `instrument_event` by source identity.
- Candle storage identifies one bar by `instrument + period + barAt + adjustmentBasis`, so minute/hour/day bars and raw/adjusted bars can coexist without overwriting each other.
- Candle APIs still expose `date` for daily consumers, and also expose `barAt` and `period` for intraday consumers.
- Explicit event accounting uses raw daily bars while chart/display paths can continue using forward-adjusted bars.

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

### Instrument Event

`instrument_event` stores normalized company actions for one instrument.

Important date semantics:

- `event_date`: source event or announcement date.
- `eligibility_date`: best-effort date used to decide which user positions are eligible.
- `effective_date`: date when the event affects analytics P/L and portfolio projection.

Important rules:

- It is written by market/company-action ingestion, not user, frontend, or admin commands.
- Source collector details should stay outside portfolio controllers.
- Source identity is persisted through `source` and `source_event_key`, with an idempotency constraint on that pair.
- Current source coverage is EastMoney for CN/HK stock and ETF actions, EastMoney/Tiantian for CN FUND distributions/splits, and Alpha Vantage for overseas stock and ETF dividends/splits when an API key is configured.

### Portfolio Event

`portfolio_event` stores the user-specific impact of an instrument event.

Important rules:

- It is written by internal projection from `instrument_event` only.
- Projection uses the user's positive quantity on `eligibility_date`.
- Projection is idempotent per `source_instrument_event_id + user_id`.
- Event date is the effective date, so daily P/L can rebuild from the first affected day.
- Cash dividends become cash adjustments. Splits, reverse splits, and bonus-share style actions become quantity adjustments.
- Portfolio event writes trigger holding snapshot rebuild from settled `trade + portfolio_event`.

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

- Add more authoritative or paid company-action sources if exchange-grade coverage is needed.
- Add operational visibility for company-action sync jobs, including last successful sync and source error summaries.
- Add overseas fund/ETF distribution fallback from Yahoo actions/capital-gains data if Alpha Vantage quota or coverage is insufficient.
- Wire the existing legacy `transaction_record` migration SQL into the executed Liquibase changelog, or explicitly archive it if no deployed data still needs it.
- Add a migration audit report only if legacy production data must be verified after import.

## Database Compatibility Rules

- Use Liquibase portable definitions.
- Project-defined compatible types such as `CIVARCHAR` are allowed.
- Store enums as `VARCHAR` values and validate in application code.
- Avoid native database-only types such as `jsonb`, arrays, generated columns, partial indexes, and expression indexes.
- Do not add catch-all `details`, `metadata`, or `extra` columns for unrelated data.
- `fee_detail` remains acceptable because it is a formal domain object for fee/tax breakdown, not a miscellaneous details field.

## Decision Required

No product decision is currently open for the completed core redesign.

Future decisions should be raised before adding paid/exchange-grade action sources, overseas distribution fallback semantics, or legacy migration verification behavior.
