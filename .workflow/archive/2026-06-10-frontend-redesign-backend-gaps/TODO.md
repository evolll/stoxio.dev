# Frontend Redesign — Backend API Gaps

> Generated from frontend–backend gap analysis, 2026-06-10.

---

## P0 — Frontend features broken without these

### 1. Admin: Enable/Disable user endpoint

**Frontend call:** `PUT /api/v1/admin/users/{id}/enabled`  
**Status:** 404 — endpoint does not exist in `AdminUserController.kt`  
**Contract:**
```json
// Request
{ "enabled": true }
// Response → UserView
```
**File:** `server/.../controller/admin/AdminUserController.kt`  
**Depends on:** `UserManageService.setUserEnabled(id, enabled)`

### 2. Admin: Change user role endpoint

**Frontend call:** `PUT /api/v1/admin/users/{id}/role`  
**Status:** 404 — endpoint does not exist  
**Contract:**
```json
// Request
{ "role": "ADMIN" }
// Response → UserView
```
**File:** `server/.../controller/admin/AdminUserController.kt`  
**Depends on:** `UserManageService.setUserRole(id, role)`

### 3. Admin: User list pagination

**Frontend call:** `GET /api/v1/admin/users?page=0&size=20`  
**Status:** Backend returns `List<UserView>` (flat), frontend expects `Page<UserVo>` with `{ content, page, size, total, totalPages }`  
**Fix:** Either add Spring `Pageable` support to the endpoint, or update the frontend to handle a flat list.  
**File:** `server/.../controller/admin/AdminUserController.kt`

---

## P1 — Nice-to-have, improves experience

### 4. Portfolio summary: add `totalProfitLossPercent`

**Frontend type:** `PortfolioSummary.totalProfitLossPercent?: number`  
**Status:** Backend `PortfolioSummaryView` only returns `totalValue` and `totalProfitLoss`. The percent field is missing.  
**Calculation:** `totalProfitLoss / (totalValue - totalProfitLoss) * 100`  
**File:** `server/.../controller/portfolio/model/PortfolioSummaryView.kt`  
**Impact:** Frontend conditionally hides the percentage — no crash, but the data is never shown.

### 5. Holding update endpoint (sell/reduce)

**Current workaround:** Frontend deletes holding and re-creates with reduced quantity.  
**Better:** `PUT /api/v1/portfolio/holdings/{id}` with `{ quantity: N }`  
**File:** `server/.../controller/portfolio/PortfolioController.kt`  
**Impact:** Sell flow works but is fragile (race condition between delete + insert).

### 6. News search endpoint

**Backend has:** `MarketNewsQuery.searchNews(keyword, limit)` in the service interface.  
**Missing:** No REST endpoint in `NewsController.kt`.  
**Suggestion:** `GET /api/v1/news/search?keyword=X&limit=N`  
**File:** `server/.../controller/news/NewsController.kt`

---

## P2 — Dead code / unused endpoints

These backend endpoints exist but the frontend never calls them:

| Endpoint | Description | Suggestion |
|----------|-------------|------------|
| `POST /api/v1/admin/users` | Create user | Add frontend UI or remove |
| `GET /api/v1/macro/indicator/{name}` | Single indicator | Frontend now uses `allLatest()` — keep for detail views |
| `GET /api/v1/macro/indicator/{name}/history` | Indicator history | Frontend could show charts — keep |
| `GET /api/v1/advisor/conversations` | List conversations | No UI for conversation history — keep for future |
| `GET /api/v1/advisor/conversations/{id}/messages` | Conversation messages | Same as above |
| `PUT /api/v1/me/password` | Change password | No settings page — keep |
| `PUT /api/v1/me/email` | Update email | No settings page — keep |

---

## Notes

- All frontend holding management (buy/sell/remove) works with existing endpoints. Sell uses a remove+recreate workaround.
- Macro indicators (GDP, CPI, PPI, PMI, M2, LPR) are now displayed on the Portfolio page.
- News detail page renders `content` field from `GET /news/{id}` — backend already supports this.
- News `searchNews` exists in `MarketNewsQuery` but has no REST endpoint.
