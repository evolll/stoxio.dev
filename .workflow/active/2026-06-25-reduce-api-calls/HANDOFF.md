# API Layer Optimization

> 2026-06-25. Three parts: 1) Clean up unused endpoints  2) Reduce request count  3) RESTful redesign
>
> Reference: Google AIP (resource-oriented design) + GitHub API (practical REST)

---

## Part 1: Unused endpoints

(Ready to delete) See list at end.

## Part 2: Reduce request count (see end)

---

## Part 3: RESTful Redesign

### Naming conventions

| Principle | Source | Example |
|-----------|--------|---------|
| Collection names **plural** | AIP-122, GitHub | `/instruments`, `/conversations` |
| **Resource hierarchy** nesting | AIP-121 | `/instruments/{id}/quote` |
| Current user as `/user` | GitHub | `GET /user` (not `/users/me`) |
| User private data under `/user` | GitHub | `/user/portfolio/positions`, `/user/tasks` |
| Domain namespace `/user/portfolio` | Resource hierarchy | `/user/portfolio/positions`, `/user/portfolio/summary` |
| Consistent `instrumentId` identifier | Precision | `/news?instrumentId=xxx` instead of `{symbol}` |
| Search as `/search` sub-path | GitHub | `/instruments/search?q=xxx` |
| Action as POST to sub-path | GitHub | `POST /conversations/{id}/stop` |
| Batch via `GET ?ids=` | Stripe convention | `/quotes?ids=a,b` (cacheable, idempotent) |
| Pagination `?page=&size=` | Keep existing | Unchanged |
| SSE endpoints no suffix | Path is resource | `GET /events` instead of `/events/stream` |

### Resource hierarchy overview

```
/api/v1/
├── auth/                         authentication (no user context)
├── user/                         current user (resource + private data)
├── instruments/                  instrument catalog (market data)
├── quotes                        cross-instrument batch quotes
├── candles                       cross-instrument batch candles
├── boards/                       board classification
├── trading-day                   trading calendar
├── advisor/                      AI advisor
├── news/                         news
├── macro/                        macro indicators
├── announcements/                broadcast announcements
├── notifications/                per-user notifications
├── events                        SSE event stream
├── health                        health check
└── admin/                        admin console
```

---

### Per-group assessment

#### 1. Auth — separate from `/user`

Currently auth and user share `/user` prefix, semantically confusing. Login/register are auth operations, not user resources.

| Method | Current path | New path | Reason |
|--------|--------------|----------|--------|
| POST | `/user/login` | **`/auth/login`** | auth ops in independent domain |
| POST | `/user/register` | **`/auth/register`** | same |
| POST | `/user/register/activation` | **`/auth/register/activation`** | registration sub-flow |
| POST | `/user/register/verification` | **`/auth/register/verification`** | registration sub-flow |
| GET | `/user/register/policy` | **`/auth/register/policy`** | registration config |

#### 2. User — current user resource + private data

Current bare `/me` has no domain, `/portfolio/watchlist` is semantically fragmented. All user private data unified under `/user`.

| Method | Current path | New path | Reason |
|--------|--------------|----------|--------|
| GET | `/me` | **`/user`** | GitHub: `GET /user` is current user |
| PUT | `/me/password` | **`/user/password`** | password is user's sub-resource |
| PUT | `/me/email` | **`/user/email`** | email is user's sub-resource |
| GET | `/me/preferences` | **`/user/preferences`** | preferences are user's sub-resource |
| PUT | `/me/preferences` | **`/user/preferences`** | same |
| GET | `/portfolio/positions` | **`/user/portfolio/positions`** | positions belong to user |
| GET | — | **`/user/portfolio/positions/{id}`** | new: single-instrument position |
| POST | `/portfolio/{instrumentId}/trade` | **`/user/portfolio/positions/{id}/trade`** | trade is position action |
| DELETE | `/portfolio/{instrumentId}/holdings` | **`/user/portfolio/positions/{id}`** | delete position |
| GET | `/portfolio/summary` | **`/user/portfolio/summary`** | summary belongs to user |
| GET | `/portfolio/calendar` | **`/user/portfolio/calendar`** | calendar belongs to user |
| GET | `/portfolio/watchlist` | **`/user/portfolio/watchlist`** | watchlist belongs to user |
| POST | `/portfolio/watchlist/{instrumentId}` | ➡️ use PUT | GitHub: PUT idempotent add |
| DELETE | `/portfolio/watchlist/{instrumentId}` | **`/user/portfolio/watchlist/{id}`** | GitHub: DELETE remove |
| GET | `/scheduled-tasks` | **`/user/tasks`** | tasks belong to user, shorter path |
| POST | `/scheduled-tasks` | **`/user/tasks`** | same |
| GET | `/scheduled-tasks/{id}` | **`/user/tasks/{id}`** | same |
| PUT | `/scheduled-tasks/{id}/enabled` | **`/user/tasks/{id}/enabled`** | same |
| DELETE | `/scheduled-tasks/{id}` | **`/user/tasks/{id}`** | same |
| — | — | **`PUT /user/watchlist/{id}`** | new: GitHub-style idempotent add |

**Rationale**: Positions, watchlist, tasks, summary, calendar are all **user-owned private data**. Grouping under `/user` is natural. GitHub follows the same pattern: `/user/repos`, `/user/starred`, `/user/subscriptions`.

**`{id}` means instrumentId**: In `/user/portfolio/positions/{id}`, `{id}` is instrumentId (each instrument has at most one position per user), no need for a separate ID.

**Watchlist add semantics**: GitHub uses `PUT /repos/{owner}/{repo}/collaborators/{user}` (idempotent add), `DELETE` to remove. Analogous: `PUT /user/portfolio/watchlist/{id}` adds, `DELETE /user/portfolio/watchlist/{id}` removes.

#### 3. Instruments — market data belongs to instruments

**Problem**: `/market/quote`, `/market/candles`, `/market/fund` scattered everywhere. Quote/candle are instrument sub-resources, not under `/market`.

**Principle**: Quote (singular = latest), Candles (plural = collection), Calendar, Boards, Holdings, Valuation are all **instrument sub-resources**.

| Method | Current path | New path | Depth |
|--------|--------------|----------|-------|
| GET | `/market/instruments/{id}` | **`/instruments/{id}`** | 1 |
| GET | `/market/quote/{id}` | **`/instruments/{id}/quote`** | 2 |
| GET | `/market/candles/{id}` | **`/instruments/{id}/candles`** | 2 |
| GET | `/market/calendar/{id}` | **`/instruments/{id}/calendar`** | 2 |
| GET | `/market/instruments/{id}/boards` | **`/instruments/{id}/boards`** | 2 |
| GET | `/market/fund/{id}/holdings` | **`/instruments/{id}/holdings`** | 2 |
| GET | `/market/fund/{id}/valuation` | **`/instruments/{id}/valuation`** | 2 |

Path reading:
- `/instruments/{id}` — instrument resource
- `/instruments/{id}/quote` — instrument sub-resource quote (singular: one latest quote per instrument)
- `/instruments/{id}/candles` — instrument sub-collection candles (plural: multiple candles)

#### 4. Batch queries — reduce request count

New independent collection resources `/quotes` and `/candles` with `?ids=` filter.

| Method | New path | Description |
|--------|----------|-------------|
| GET | **`/quotes?ids=a,b`** | batch quote lookup, returns `Map<id, QuoteView>` |
| GET | **`/candles?ids=a,b&period=DAILY&limit=30`** | batch candle lookup, returns `Map<id, List<CandleView>>` |

**Rationale**:
- GET is cacheable and idempotent
- `?ids=` follows Stripe batch convention, no RPC style needed
- Max 30 IDs, URL length safe
- `{id}` means `instrumentId`, globally consistent

#### 5. Instruments search

| Method | Current path | New path |
|--------|--------------|----------|
| GET | `/market/instruments/search` | **`/instruments/search`** |

`/search` is GitHub-style action sub-path.

#### 6. Boards

| Method | Current path | New path |
|--------|--------------|----------|
| GET | `/market/boards/{boardId}/daily` | **`/boards/{id}/daily`** |
| GET | `/market/boards/{boardId}/members` | **`/boards/{id}/members`** |
| GET | `/market/boards/ranking` | **`/boards/ranking`** |

Board is a standalone entity, deserves its own root path.

#### 7. Trading Day

| Method | Current path | New path |
|--------|--------------|----------|
| GET | `/market/trading-day` | **`/trading-day`** |

Global context, does not belong to instrument or market.

#### 8. Advisor

Keep `/advisor` domain prefix. Two adjustments:

| Method | Current path | New path |
|--------|--------------|----------|
| GET | `/advisor/conversations/generating` | **Delete** (unused, SSE replaces) |
| Rest | Unchanged | Unchanged |

`stop`/`answer`/`branch` are POST to sub-path actions (GitHub style), more Spring-friendly than AIP's `:action`.

#### 9. News — symbol to instrumentId, flatter paths

| Method | Current path | New path | Reason |
|--------|--------------|----------|--------|
| GET | `/news/{id}` | Unchanged | — |
| GET | `/news/search?keyword=xxx` | **`/news?q=xxx`** | query filter replaces path |
| GET | `/news/symbol/{symbol}` | **`/news?instrumentId=xxx`** | symbol deprecated, unified instrumentId |
| GET | `/news/category/{category}` | **`/news?category=xxx`** | query filter replaces path |

**symbol → instrumentId**: The parameter in code is already `instrumentId`, the path name should follow. Same resource uses a single identifier.

**Query filters**: Use `?` params instead of `/symbol/{s}` and `/category/{c}` paths, following collection filter semantics (`/news?instrumentId=X&category=Y`).

#### 10. Macro

| Method | Current path | New path |
|--------|--------------|----------|
| GET | `/macro/{region}/latest` | **`/macro/{region}`** |
| GET | `/macro/{region}/indicator/{indicator}` | **`/macro/{region}/{indicator}`** |
| GET | `/macro/{region}/indicator/{indicator}/history` | **`/macro/{region}/{indicator}/history`** |

Remove redundant `/latest` and `/indicator/` intermediate levels.

#### 11. Events — remove stream suffix

| Method | Current path | New path | Reason |
|--------|--------------|----------|--------|
| GET | `/events/stream` | **`/events`** | SSE identified by content-type, `/stream` suffix is redundant |

#### 12. Others (unchanged)

| Resource | Path | Description |
|----------|------|-------------|
| Announcements | `/announcements/*` | broadcast announcements, system-level |
| Notifications | `/notifications/*` | per-user notifications |
| Health | `/common/health` or `/health` | health check |
| Admin | `/admin/*` | admin console, unchanged |

---

### Complete before/after path mapping

#### Auth

| Method | Current | New |
|--------|---------|-----|
| POST | `/user/login` | `/auth/login` |
| POST | `/user/register` | `/auth/register` |
| POST | `/user/register/activation` | `/auth/register/activation` |
| POST | `/user/register/verification` | `/auth/register/verification` |
| GET | `/user/register/policy` | `/auth/register/policy` |

#### User (current user + private data)

| Method | Current | New |
|--------|---------|-----|
| GET | `/me` | `/user` |
| PUT | `/me/password` | `/user/password` |
| PUT | `/me/email` | `/user/email` |
| GET | `/me/preferences` | `/user/preferences` |
| PUT | `/me/preferences` | `/user/preferences` |
| GET | `/portfolio/positions` | `/user/portfolio/positions` |
| GET | — | `/user/portfolio/positions/{id}` |
| POST | `/portfolio/{instrumentId}/trade` | `/user/portfolio/positions/{id}/trade` |
| DELETE | `/portfolio/{instrumentId}/holdings` | `/user/portfolio/positions/{id}` |
| GET | `/portfolio/summary` | `/user/portfolio/summary` |
| GET | `/portfolio/calendar` | `/user/portfolio/calendar` |
| GET | `/portfolio/watchlist` | `/user/portfolio/watchlist` |
| POST | `/portfolio/watchlist/{id}` | use PUT |
| PUT | — | `/user/portfolio/watchlist/{id}` |
| DELETE | `/portfolio/watchlist/{id}` | `/user/portfolio/watchlist/{id}` |
| GET | `/scheduled-tasks` | `/user/tasks` |
| POST | `/scheduled-tasks` | `/user/tasks` |
| GET | `/scheduled-tasks/{id}` | `/user/tasks/{id}` |
| PUT | `/scheduled-tasks/{id}/enabled` | `/user/tasks/{id}/enabled` |
| DELETE | `/scheduled-tasks/{id}` | `/user/tasks/{id}` |

#### Instruments

| Method | Current | New |
|--------|---------|-----|
| GET | `/market/instruments/{id}` | `/instruments/{id}` |
| GET | `/market/quote/{id}` | `/instruments/{id}/quote` |
| GET | `/market/candles/{id}` | `/instruments/{id}/candles` |
| GET | `/market/calendar/{id}` | `/instruments/{id}/calendar` |
| GET | `/market/instruments/{id}/boards` | `/instruments/{id}/boards` |
| GET | `/market/fund/{id}/holdings` | `/instruments/{id}/holdings` |
| GET | `/market/fund/{id}/valuation` | `/instruments/{id}/valuation` |
| GET | `/market/instruments/search` | `/instruments/search` |
| GET | — | `/quotes?ids=a,b` |
| GET | — | `/candles?ids=a,b` |

#### Boards

| Method | Current | New |
|--------|---------|-----|
| GET | `/market/boards/{id}/daily` | `/boards/{id}/daily` |
| GET | `/market/boards/{id}/members` | `/boards/{id}/members` |
| GET | `/market/boards/ranking` | `/boards/ranking` |

#### Trading Day

| Method | Current | New |
|--------|---------|-----|
| GET | `/market/trading-day` | `/trading-day` |

#### Advisor

| Method | Current | New |
|--------|---------|-----|
| POST | `/advisor/chat` | Unchanged |
| GET | `/advisor/conversations` | Unchanged |
| GET | `/advisor/conversations/{id}` | Unchanged |
| PUT | `/advisor/conversations/{id}` | Unchanged |
| DELETE | `/advisor/conversations/{id}` | Unchanged |
| POST | `/advisor/conversations/{id}/answer` | Unchanged |
| GET | `/advisor/conversations/{id}/stream` | Unchanged |
| POST | `/advisor/conversations/{id}/stop` | Unchanged |
| POST | `/advisor/conversations/{id}/branch` | Unchanged |
| GET | `/advisor/conversations/{id}/messages` | Unchanged |
| GET | `/advisor/conversations/{id}/context-usage` | Unchanged |
| GET | `/advisor/models` | Unchanged |
| GET | `/advisor/conversations/generating` | **Delete** |

#### News

| Method | Current | New |
|--------|---------|-----|
| GET | `/news/{id}` | Unchanged |
| GET | `/news/search` | `/news?q=xxx` |
| GET | `/news/symbol/{symbol}` | `/news?instrumentId=xxx` |
| GET | `/news/category/{category}` | `/news?category=xxx` |

#### Macro

| Method | Current | New |
|--------|---------|-----|
| GET | `/macro/{region}/latest` | `/macro/{region}` |
| GET | `/macro/{region}/indicator/{indicator}` | `/macro/{region}/{indicator}` |
| GET | `/macro/{region}/indicator/{indicator}/history` | `/macro/{region}/{indicator}/history` |

#### Events / Health

| Method | Current | New |
|--------|---------|-----|
| GET | `/events/stream` | `/events` |
| GET | `/common/health` | Unchanged or `/health` |

#### Deleted endpoints

| Path | Reason |
|------|--------|
| `/common/health` | Unused |
| `/admin/system/errors` | Unused |
| `/post/admin/users` | Unused |
| `/advisor/conversations/generating` | Unused, SSE replaces |
| `/market/instruments` (GET) | Replaced by `/user/portfolio/watchlist` |
| `/market/instruments` (POST) | Duplicates `PUT /user/portfolio/watchlist/{id}` |
| `/market/instruments/{id}` (DELETE) | Duplicates `DELETE /user/portfolio/watchlist/{id}` |
| `/portfolio/holdings` | Unused |
| `/portfolio/watchlist` (GET) | Replaced by `/user/portfolio/watchlist` |
| `/portfolio/watchlist/{id}` (POST) | Replaced by `PUT /user/portfolio/watchlist/{id}` |
| `/portfolio/watchlist/{id}` (DELETE) | Replaced by `DELETE /user/portfolio/watchlist/{id}` |

---

### Resource hierarchy summary

```
Resource              Depth       Path example
───────────────────────────────────────────────
Instruments           1           /instruments/{id}
  ├── quote          2           /instruments/{id}/quote
  ├── candles        2           /instruments/{id}/candles
  ├── calendar       2           /instruments/{id}/calendar
  ├── boards         2           /instruments/{id}/boards
  ├── holdings       2           /instruments/{id}/holdings
  └── valuation      2           /instruments/{id}/valuation

User                 1           /user
  ├── password       2           /user/password
  ├── email          2           /user/email
  ├── preferences    2           /user/preferences
  ├── portfolio      2           /user/portfolio
  │   ├── positions  3           /user/portfolio/positions
  │   │   └── {id}   4           /user/portfolio/positions/{id}
  │   │       └── trade 5       /user/portfolio/positions/{id}/trade
  │   ├── summary    3           /user/portfolio/summary
  │   ├── calendar   3           /user/portfolio/calendar
  │   └── watchlist  3           /user/portfolio/watchlist
  │       └── {id}   4           /user/portfolio/watchlist/{id}
  └── tasks          2           /user/tasks
      └── {id}       3           /user/tasks/{id}
          └── enabled 4          /user/tasks/{id}/enabled

Boards               1           /boards/{id}
  ├── daily          2           /boards/{id}/daily
  └── members        2           /boards/{id}/members

Advisor              1           /advisor
  └── conversations  2           /advisor/conversations/{id}
      ├── messages   3           /advisor/conversations/{id}/messages
      ├── answer     3           /advisor/conversations/{id}/answer
      ├── stream     3           /advisor/conversations/{id}/stream
      ├── stop       3           /advisor/conversations/{id}/stop
      ├── branch     3           /advisor/conversations/{id}/branch
      └── context-usage 3       /advisor/conversations/{id}/context-usage

News                 1           /news/{id}
Macro                1           /macro/{region}
  └── {indicator}    2           /macro/{region}/{indicator}
      └── history    3           /macro/{region}/{indicator}/history

(Batch)
Quotes               1           /quotes?ids=a,b
Candles              1           /candles?ids=a,b
```

Max depth 5 (`/user/portfolio/positions/{id}/trade`), GitHub max is 5 (`/repos/{owner}/{repo}/releases/{release_id}/assets`), well within reason.

---

### Backend change list

**New endpoints:**

| Method | Path | Description |
|--------|------|-------------|
| GET | `/quotes?ids=a,b` | batch quotes |
| GET | `/candles?ids=a,b` | batch candles |
| GET | `/user/portfolio/positions/{id}` | single-instrument position |
| PUT | `/user/portfolio/watchlist/{id}` | add to watchlist (idempotent) |

**Remapped endpoints:**

~30 endpoints with path changes, mainly:
- `/market/**/instrument` → `/instruments/**`
- `/me/**` → `/user/**`
- `/portfolio/**` → `/user/portfolio/**`
- `/scheduled-tasks/**` → `/user/tasks/**`
- `/user/login|register` → `/auth/**`
- `/events/stream` → `/events`
- `/market/trading-day` → `/trading-day`
- `/market/boards/**` → `/boards/**`
- `/news/**` → (query filters)
- `/macro/**` → (simplified paths)

**Deleted endpoints:** ~12 (see list above)

### Frontend change list

| File | Change |
|------|--------|
| `services/*.ts` | All path updates |
| `InstrumentView.vue` | Use `/user/portfolio/positions/{id}` instead of `positions()`, pass candles to PriceChart |
| `DashboardView.vue` | Watchlist quotes use `/quotes?ids=...` |
| `PortfolioView.vue` | Quotes + candles + index quotes use batch endpoints |
| `api.ts` | Longer TTL for low-frequency data |
