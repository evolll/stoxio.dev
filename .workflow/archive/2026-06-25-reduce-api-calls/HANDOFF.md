# API Layer Optimization

> Created 2026-06-25. Reviewed and updated 2026-06-30.
>
> Scope: 1) clean unused endpoints 2) redesign HTTP API paths toward resource-oriented REST.
>
> Batch quote/candle endpoints are deferred. They need a separate design pass for response shape,
> partial failures, currency conversion, cache policy, and URL-size limits.
>
> Reference: Google AIP resource-oriented design + GitHub API practical REST.

---

## Part 1: Unused endpoints

See the deleted/replaced endpoint list near the end.

## Part 2: Reduce request count

Deferred for now. Do not add `/quotes?ids=...` or `/candles?ids=...` in this pass.

## Part 3: RESTful Redesign

### Naming conventions

| Principle | Example |
|-----------|---------|
| Collection names are plural | `/instruments`, `/conversations`, `/user/tasks` |
| Resource hierarchy uses nesting | `/instruments/{instrumentId}/quote` |
| Current user is `/user` | `GET /user` |
| User-private data lives under `/user` | `/user/portfolio/positions`, `/user/tasks` |
| Portfolio instrument commands use instrument scope | `/user/portfolio/instruments/{instrumentId}/trades` |
| Path variables are semantic | `{instrumentId}`, `{tradeId}`, `{taskId}`, `{boardId}`, `{conversationId}` |
| Instrument identifiers are canonical `instrumentId` | `/news?instrumentId=STOCK.CN.600519` |
| Search can use a `/search` sub-path | `/instruments/search?keyword=xxx` |
| Command-like actions stay POST sub-paths when no clean resource exists | `/advisor/conversations/{conversationId}/stop` |
| SSE endpoints do not need `stream` suffix | `GET /events` |

### Resource hierarchy overview

```text
/api/v1/
|-- auth/                         authentication, no user context
|-- user/                         current user resource + private data
|-- instruments/                  instrument catalog and market-data sub-resources
|-- boards/                       board classification
|-- trading-day                   trading calendar
|-- advisor/                      AI advisor
|-- news/                         news collection and detail
|-- macro/                        macro indicators
|-- announcements/                broadcast announcements
|-- notifications/                per-user notifications
|-- events                        per-user SSE event stream
|-- health                        health check
`-- admin/                        admin console and system operations
```

---

## Per-group assessment

### 1. Auth: separate from `/user`

Login and registration are authentication workflows, not user-resource mutations.

| Method | Current path | New path |
|--------|--------------|----------|
| POST | `/user/login` | `/auth/login` |
| POST | `/user/register` | `/auth/register` |
| POST | `/user/register/activation` | `/auth/register/activation` |
| POST | `/user/register/verification` | `/auth/register/verification` |
| GET | `/user/register/policy` | `/auth/register/policy` |

### 2. User, portfolio, and tasks

Current-user resources move under `/user`. Portfolio paths are user-private, so they also live under
`/user/portfolio`.

| Method | Current path | New path | Notes |
|--------|--------------|----------|-------|
| GET | `/me` | `/user` | Current authenticated user |
| PUT | `/me/password` | `/user/password` | Current user's password |
| PUT | `/me/email` | `/user/email` | Current user's email |
| GET | `/me/preferences` | `/user/preferences` | Current user's preferences |
| PUT | `/me/preferences` | `/user/preferences` | Same |
| GET | `/portfolio/positions` | `/user/portfolio/positions` | Current user's positions |
| GET | - | `/user/portfolio/positions/{instrumentId}` | Single-instrument position |
| POST | `/portfolio/{instrumentId}/trade` | `/user/portfolio/instruments/{instrumentId}/trades` | Create a trade for an instrument, even before a position exists |
| GET | `/portfolio/summary` | `/user/portfolio/summary` | Current user's portfolio summary |
| GET | `/portfolio/calendar` | `/user/portfolio/calendar` | Current user's P/L calendar |
| GET | `/portfolio/watchlist` | `/user/portfolio/watchlist` | Current user's watchlist |
| POST | `/portfolio/watchlist/{instrumentId}` | `PUT /user/portfolio/watchlist/{instrumentId}` | Idempotent add |
| DELETE | `/portfolio/watchlist/{instrumentId}` | `/user/portfolio/watchlist/{instrumentId}` | Idempotent remove |
| GET | `/portfolio/trades` | `/user/portfolio/trades` | Trade history |
| GET | `/portfolio/trades/{tradeId}` | `/user/portfolio/trades/{tradeId}` | Single trade detail |
| GET | `/portfolio/events` | `/user/portfolio/events` | User-specific portfolio events |
| POST | `/portfolio/{instrumentId}/cash-adjustment` | `/user/portfolio/instruments/{instrumentId}/cash-adjustments` | Create a cash adjustment event |
| POST | `/portfolio/{instrumentId}/quantity-adjustment` | `/user/portfolio/instruments/{instrumentId}/quantity-adjustments` | Create a quantity adjustment event |
| POST | `/portfolio/{instrumentId}/manual-correction` | `/user/portfolio/instruments/{instrumentId}/corrections` | Create a manual correction event |
| GET | `/scheduled-tasks` | `/user/tasks` | Current user's scheduled tasks |
| POST | `/scheduled-tasks` | `/user/tasks` | Create a scheduled task |
| GET | `/scheduled-tasks/{taskId}` | `/user/tasks/{taskId}` | Single task |
| PUT | `/scheduled-tasks/{taskId}/enabled` | `/user/tasks/{taskId}/enabled` | Idempotent enabled flag update |
| DELETE | `/scheduled-tasks/{taskId}` | `/user/tasks/{taskId}` | Cancel/delete task |

Important implementation notes:

- `POST /user/portfolio/instruments/{instrumentId}/trades` is intentionally not nested under
  `positions`, because a buy trade can create the first position.
- No `DELETE /portfolio/{instrumentId}/holdings` replacement is part of this plan. That endpoint is
  not present in the current API and should be removed from the proposal.
- `PUT /user/portfolio/watchlist/{instrumentId}` must be idempotent. The current provider rejects
  duplicates, so the controller/provider behavior must be adjusted before switching from POST to PUT.

### 3. Instruments and market data

The public market namespace becomes instrument-resource oriented. `/market` is removed from public
market-data paths.

| Method | Current path | New path |
|--------|--------------|----------|
| GET | `/market/instruments/{instrumentId}` | `/instruments/{instrumentId}` |
| GET | `/market/quote/{instrumentId}` | `/instruments/{instrumentId}/quote` |
| GET | `/market/candles/{instrumentId}` | `/instruments/{instrumentId}/candles` |
| GET | `/market/calendar/{instrumentId}` | `/instruments/{instrumentId}/calendar` |
| GET | `/market/instruments/{instrumentId}/boards` | `/instruments/{instrumentId}/boards` |
| GET | `/market/fund/{instrumentId}/holdings` | `/instruments/{instrumentId}/holdings` |
| GET | `/market/fund/{instrumentId}/valuation` | `/instruments/{instrumentId}/valuation` |
| GET | `/portfolio/{instrumentId}/instrument-events` | `/instruments/{instrumentId}/events` |
| GET | `/market/instruments/search` | `/instruments/search` |

Path reading:

- `/instruments/{instrumentId}`: instrument metadata.
- `/instruments/{instrumentId}/quote`: latest quote, singular.
- `/instruments/{instrumentId}/candles`: candle collection.
- `/instruments/{instrumentId}/events`: instrument-level corporate/market events, not user-specific.

### 4. System collection set vs user watchlist

Current `/market/instruments` is not the user watchlist. It exposes the market module's global
`WatchlistService`, which controls the scheduler's collected instrument set through
`instrument.watched`. That concept must not remain as a normal user-facing market endpoint.

Unified rule:

- User-facing watchlist lives only at `/user/portfolio/watchlist`.
- Adding a user watchlist item or placing a trade must ensure the instrument is collected by calling
  the market module's collection hook (`WatchlistService.markWatched(...)`).
- Removing a user watchlist item must not blindly remove the instrument from collection, because the
  instrument may still be held, watched by another user, or manually tracked by an admin.
- Manual collection control, if exposed over HTTP, belongs under admin collection operations.

Admin replacement for the old global collection watchlist:

| Method | Current path | New path | Notes |
|--------|--------------|----------|-------|
| GET | `/market/instruments` | `/admin/collection/instruments` | List collected/watched instruments |
| POST | `/market/instruments` | `PUT /admin/collection/instruments/{instrumentId}` | Idempotently mark collected |
| DELETE | `/market/instruments/{instrumentId}` | `/admin/collection/instruments/{instrumentId}` | Unwatch from scheduler |

Implementation note: admin unwatch should flip `watched=false` and preserve the instrument catalog
row. Deleting the instrument row loses search/metadata cache and conflicts with the existing
`watched` flag design.

### 5. Boards

Boards are standalone market classification resources.

| Method | Current path | New path |
|--------|--------------|----------|
| GET | `/market/boards/{boardId}/daily` | `/boards/{boardId}/daily` |
| GET | `/market/boards/{boardId}/members` | `/boards/{boardId}/members` |
| GET | `/market/boards/ranking` | `/boards/ranking` |

### 6. Trading day

Trading-day status is global calendar context, not an instrument sub-resource.

| Method | Current path | New path |
|--------|--------------|----------|
| GET | `/market/trading-day` | `/trading-day` |

### 7. Advisor

Keep the advisor domain prefix. Use semantic path variable names when the controller is updated.

| Method | Current path | New path |
|--------|--------------|----------|
| POST | `/advisor/chat` | Unchanged |
| GET | `/advisor/conversations` | Unchanged |
| GET | `/advisor/conversations/{id}` | `/advisor/conversations/{conversationId}` |
| PUT | `/advisor/conversations/{id}` | `/advisor/conversations/{conversationId}` |
| DELETE | `/advisor/conversations/{id}` | `/advisor/conversations/{conversationId}` |
| POST | `/advisor/conversations/{id}/answer` | `/advisor/conversations/{conversationId}/answer` |
| GET | `/advisor/conversations/{id}/stream` | `/advisor/conversations/{conversationId}/stream` |
| POST | `/advisor/conversations/{id}/stop` | `/advisor/conversations/{conversationId}/stop` |
| POST | `/advisor/conversations/{id}/branch` | `/advisor/conversations/{conversationId}/branch` |
| GET | `/advisor/conversations/{id}/messages` | `/advisor/conversations/{conversationId}/messages` |
| GET | `/advisor/conversations/{id}/snapshots` | `/advisor/conversations/{conversationId}/snapshots` |
| GET | `/advisor/conversations/{id}/context-usage` | `/advisor/conversations/{conversationId}/context-usage` |
| GET | `/advisor/models` | Unchanged |
| GET | `/advisor/conversations/generating` | Delete |

`stop`, `answer`, and `branch` remain POST sub-path commands. They are command-like operations and
fit the current Spring/SSE implementation better than AIP-style `:action` paths.

### 8. News

News is a collection with filters. Symbol-specific paths are replaced by `instrumentId` filters.

| Method | Current path | New path |
|--------|--------------|----------|
| GET | `/news/{id}` | `/news/{newsId}` |
| GET | `/news/search?keyword=xxx` | `/news?q=xxx` |
| GET | `/news/symbol/{symbol}` | `/news?instrumentId=xxx` |
| GET | `/news/category/{category}` | `/news?category=xxx` |

### 9. Macro

Keep the indicator collection name for extensibility while removing the redundant `latest` suffix.

| Method | Current path | New path |
|--------|--------------|----------|
| GET | `/macro/{region}/latest` | `/macro/{region}` |
| GET | `/macro/{region}/indicator/{indicator}` | `/macro/{region}/indicators/{indicator}` |
| GET | `/macro/{region}/indicator/{indicator}/history` | `/macro/{region}/indicators/{indicator}/history` |

### 10. Events and health

| Method | Current path | New path |
|--------|--------------|----------|
| GET | `/events/stream` | `/events` |
| GET | `/common/health` | `/health` |

### 11. Announcements, notifications, and admin

Keep the current resource families, with semantic path variable names when touched:

- `/announcements`
- `/notifications`
- `/admin/*`

---

## Complete before/after path mapping

### Auth

| Method | Current | New |
|--------|---------|-----|
| POST | `/user/login` | `/auth/login` |
| POST | `/user/register` | `/auth/register` |
| POST | `/user/register/activation` | `/auth/register/activation` |
| POST | `/user/register/verification` | `/auth/register/verification` |
| GET | `/user/register/policy` | `/auth/register/policy` |

### User and portfolio

| Method | Current | New |
|--------|---------|-----|
| GET | `/me` | `/user` |
| PUT | `/me/password` | `/user/password` |
| PUT | `/me/email` | `/user/email` |
| GET | `/me/preferences` | `/user/preferences` |
| PUT | `/me/preferences` | `/user/preferences` |
| GET | `/portfolio/positions` | `/user/portfolio/positions` |
| GET | - | `/user/portfolio/positions/{instrumentId}` |
| POST | `/portfolio/{instrumentId}/trade` | `/user/portfolio/instruments/{instrumentId}/trades` |
| GET | `/portfolio/summary` | `/user/portfolio/summary` |
| GET | `/portfolio/calendar` | `/user/portfolio/calendar` |
| GET | `/portfolio/watchlist` | `/user/portfolio/watchlist` |
| POST | `/portfolio/watchlist/{instrumentId}` | `PUT /user/portfolio/watchlist/{instrumentId}` |
| DELETE | `/portfolio/watchlist/{instrumentId}` | `/user/portfolio/watchlist/{instrumentId}` |
| GET | `/portfolio/trades` | `/user/portfolio/trades` |
| GET | `/portfolio/trades/{tradeId}` | `/user/portfolio/trades/{tradeId}` |
| GET | `/portfolio/{instrumentId}/instrument-events` | `/instruments/{instrumentId}/events` |
| GET | `/portfolio/events` | `/user/portfolio/events` |
| POST | `/portfolio/{instrumentId}/cash-adjustment` | `/user/portfolio/instruments/{instrumentId}/cash-adjustments` |
| POST | `/portfolio/{instrumentId}/quantity-adjustment` | `/user/portfolio/instruments/{instrumentId}/quantity-adjustments` |
| POST | `/portfolio/{instrumentId}/manual-correction` | `/user/portfolio/instruments/{instrumentId}/corrections` |
| GET | `/scheduled-tasks` | `/user/tasks` |
| POST | `/scheduled-tasks` | `/user/tasks` |
| GET | `/scheduled-tasks/{taskId}` | `/user/tasks/{taskId}` |
| PUT | `/scheduled-tasks/{taskId}/enabled` | `/user/tasks/{taskId}/enabled` |
| DELETE | `/scheduled-tasks/{taskId}` | `/user/tasks/{taskId}` |

### Instruments and collection

| Method | Current | New |
|--------|---------|-----|
| GET | `/market/instruments/{instrumentId}` | `/instruments/{instrumentId}` |
| GET | `/market/quote/{instrumentId}` | `/instruments/{instrumentId}/quote` |
| GET | `/market/candles/{instrumentId}` | `/instruments/{instrumentId}/candles` |
| GET | `/market/calendar/{instrumentId}` | `/instruments/{instrumentId}/calendar` |
| GET | `/market/instruments/{instrumentId}/boards` | `/instruments/{instrumentId}/boards` |
| GET | `/market/fund/{instrumentId}/holdings` | `/instruments/{instrumentId}/holdings` |
| GET | `/market/fund/{instrumentId}/valuation` | `/instruments/{instrumentId}/valuation` |
| GET | `/market/instruments/search` | `/instruments/search` |
| GET | `/market/instruments` | `/admin/collection/instruments` |
| POST | `/market/instruments` | `PUT /admin/collection/instruments/{instrumentId}` |
| DELETE | `/market/instruments/{instrumentId}` | `/admin/collection/instruments/{instrumentId}` |

### Boards

| Method | Current | New |
|--------|---------|-----|
| GET | `/market/boards/{boardId}/daily` | `/boards/{boardId}/daily` |
| GET | `/market/boards/{boardId}/members` | `/boards/{boardId}/members` |
| GET | `/market/boards/ranking` | `/boards/ranking` |

### Trading day

| Method | Current | New |
|--------|---------|-----|
| GET | `/market/trading-day` | `/trading-day` |

### Advisor

| Method | Current | New |
|--------|---------|-----|
| POST | `/advisor/chat` | Unchanged |
| GET | `/advisor/conversations` | Unchanged |
| GET | `/advisor/conversations/{id}` | `/advisor/conversations/{conversationId}` |
| PUT | `/advisor/conversations/{id}` | `/advisor/conversations/{conversationId}` |
| DELETE | `/advisor/conversations/{id}` | `/advisor/conversations/{conversationId}` |
| POST | `/advisor/conversations/{id}/answer` | `/advisor/conversations/{conversationId}/answer` |
| GET | `/advisor/conversations/{id}/stream` | `/advisor/conversations/{conversationId}/stream` |
| POST | `/advisor/conversations/{id}/stop` | `/advisor/conversations/{conversationId}/stop` |
| POST | `/advisor/conversations/{id}/branch` | `/advisor/conversations/{conversationId}/branch` |
| GET | `/advisor/conversations/{id}/messages` | `/advisor/conversations/{conversationId}/messages` |
| GET | `/advisor/conversations/{id}/snapshots` | `/advisor/conversations/{conversationId}/snapshots` |
| GET | `/advisor/conversations/{id}/context-usage` | `/advisor/conversations/{conversationId}/context-usage` |
| GET | `/advisor/models` | Unchanged |
| GET | `/advisor/conversations/generating` | Delete |

### News

| Method | Current | New |
|--------|---------|-----|
| GET | `/news/{id}` | `/news/{newsId}` |
| GET | `/news/search` | `/news?q=xxx` |
| GET | `/news/symbol/{symbol}` | `/news?instrumentId=xxx` |
| GET | `/news/category/{category}` | `/news?category=xxx` |

### Macro

| Method | Current | New |
|--------|---------|-----|
| GET | `/macro/{region}/latest` | `/macro/{region}` |
| GET | `/macro/{region}/indicator/{indicator}` | `/macro/{region}/indicators/{indicator}` |
| GET | `/macro/{region}/indicator/{indicator}/history` | `/macro/{region}/indicators/{indicator}/history` |

### Events and health

| Method | Current | New |
|--------|---------|-----|
| GET | `/events/stream` | `/events` |
| GET | `/common/health` | `/health` |

---

## Deleted or replaced endpoints

| Path | Decision |
|------|----------|
| `/common/health` | Replace with `/health` |
| `/admin/system/errors` | Delete as unused |
| `/admin/users/{id}/transactions` | Delete because `transaction_record` concept was removed |
| `/advisor/conversations/generating` | Delete; per-user SSE event stream replaces it |
| `/market/instruments` (GET) | Replace with `/admin/collection/instruments` for global collection state |
| `/market/instruments` (POST) | Replace with `PUT /admin/collection/instruments/{instrumentId}` |
| `/market/instruments/{instrumentId}` (DELETE) | Replace with `DELETE /admin/collection/instruments/{instrumentId}` |
| `/portfolio/holdings` | Delete if still unused by frontend and agent tools |
| `/portfolio/watchlist` (GET) | Replace with `/user/portfolio/watchlist` |
| `/portfolio/watchlist/{instrumentId}` (POST) | Replace with `PUT /user/portfolio/watchlist/{instrumentId}` |
| `/portfolio/watchlist/{instrumentId}` (DELETE) | Replace with `DELETE /user/portfolio/watchlist/{instrumentId}` |

---

## Resource hierarchy summary

```text
Resource                                 Path example
------------------------------------------------------
Instruments                              /instruments/{instrumentId}
  quote                                  /instruments/{instrumentId}/quote
  candles                                /instruments/{instrumentId}/candles
  calendar                               /instruments/{instrumentId}/calendar
  boards                                 /instruments/{instrumentId}/boards
  holdings                               /instruments/{instrumentId}/holdings
  valuation                              /instruments/{instrumentId}/valuation
  events                                 /instruments/{instrumentId}/events

User                                     /user
  password                               /user/password
  email                                  /user/email
  preferences                            /user/preferences
  portfolio positions                    /user/portfolio/positions
  single position                        /user/portfolio/positions/{instrumentId}
  portfolio instrument trades            /user/portfolio/instruments/{instrumentId}/trades
  portfolio instrument cash adjustments  /user/portfolio/instruments/{instrumentId}/cash-adjustments
  portfolio instrument quantity changes  /user/portfolio/instruments/{instrumentId}/quantity-adjustments
  portfolio instrument corrections       /user/portfolio/instruments/{instrumentId}/corrections
  portfolio watchlist                    /user/portfolio/watchlist/{instrumentId}
  portfolio trades                       /user/portfolio/trades/{tradeId}
  portfolio events                       /user/portfolio/events
  tasks                                  /user/tasks/{taskId}
  task enabled flag                      /user/tasks/{taskId}/enabled

Boards                                   /boards/{boardId}
  daily                                  /boards/{boardId}/daily
  members                                /boards/{boardId}/members

Advisor                                  /advisor/conversations/{conversationId}
  messages                               /advisor/conversations/{conversationId}/messages
  answer                                 /advisor/conversations/{conversationId}/answer
  stream                                 /advisor/conversations/{conversationId}/stream
  stop                                   /advisor/conversations/{conversationId}/stop
  branch                                 /advisor/conversations/{conversationId}/branch
  context usage                          /advisor/conversations/{conversationId}/context-usage
  snapshots                              /advisor/conversations/{conversationId}/snapshots

News                                     /news/{newsId}
Macro region                             /macro/{region}
Macro indicator                          /macro/{region}/indicators/{indicator}
Macro indicator history                  /macro/{region}/indicators/{indicator}/history
Admin collection instruments             /admin/collection/instruments/{instrumentId}
```

---

## Backend change list

New/remapped endpoints:

| Method | Path | Description |
|--------|------|-------------|
| GET | `/user/portfolio/positions/{instrumentId}` | Single-instrument position |
| POST | `/user/portfolio/instruments/{instrumentId}/trades` | Create trade |
| PUT | `/user/portfolio/watchlist/{instrumentId}` | Idempotently add user watchlist item |
| GET | `/user/portfolio/trades` | Trade history pagination |
| GET | `/user/portfolio/trades/{tradeId}` | Single trade detail |
| GET | `/instruments/{instrumentId}/events` | Instrument events |
| GET | `/user/portfolio/events` | Portfolio events |
| POST | `/user/portfolio/instruments/{instrumentId}/cash-adjustments` | Record cash adjustment |
| POST | `/user/portfolio/instruments/{instrumentId}/quantity-adjustments` | Record quantity adjustment |
| POST | `/user/portfolio/instruments/{instrumentId}/corrections` | Record manual correction |
| GET | `/admin/collection/instruments` | Admin list of collected instruments |
| PUT | `/admin/collection/instruments/{instrumentId}` | Admin mark instrument collected |
| DELETE | `/admin/collection/instruments/{instrumentId}` | Admin unwatch instrument from scheduler |
| GET | `/admin/portfolio/instruments/{instrumentId}/events` | Admin instrument events |

Main remaps:

- `/market/**/instrument` to `/instruments/**`
- `/me/**` to `/user/**`
- `/portfolio/**` to `/user/portfolio/**`
- `/scheduled-tasks/**` to `/user/tasks/**`
- `/user/login|register` to `/auth/**`
- `/events/stream` to `/events`
- `/common/health` to `/health`
- `/market/trading-day` to `/trading-day`
- `/market/boards/**` to `/boards/**`
- `/news/**` path variants to `/news` filters
- `/macro/**` to indicator collection paths

Implementation reminders:

- No compatibility aliases are required. This is a one-time breaking API cleanup.
- Rename controller path variables and method parameters to semantic names while touching endpoints.
- Keep `instrumentId` canonical (`TYPE.REGION.code`) in public paths.
- Do not implement batch quote/candle endpoints in this pass.
- Add collection-set behavior behind role-revealing module APIs, not by injecting repositories across
  module boundaries from the server layer.

### Frontend change list

| File | Change |
|------|--------|
| `services/portfolio.service.ts` | Rename paths; add `position()`, `trades`, `tradeById`, `instrumentEvents`, `events`, adjustment/correction calls, `TradeHistoryQuery` type |
| `services/market.service.ts` | Rename market-data paths to `/instruments`, `/boards`, `/trading-day`; keep single-instrument quote/candle calls |
| `services/schedule.service.ts` | Move `/scheduled-tasks` calls to `/user/tasks` |
| `services/advisor.service.ts` | Rename path variables where paths are touched; remove `generating()` call if still present |
| `services/admin.service.ts` | Remove `userTransactions()`; add admin collection instrument calls if UI exposes them |
| `services/events.service.ts` | Move `/events/stream` to `/events` |
| `services/*.ts` | Update auth, user, news, macro, health paths |
| `types/portfolio.ts` | Keep/add `TradeView`, `InstrumentEventView`, `PortfolioEventView`, adjustment request types |
| `InstrumentView.vue` | Use `/user/portfolio/positions/{instrumentId}` instead of fetching all positions |
| `api.ts` | Adjust cache TTLs only for existing single-resource reads; no batch cache design yet |
