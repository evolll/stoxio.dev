---
name: user-status-design
description: User lifecycle status — single enum replacing orthogonal booleans, Spring Security derivation
metadata:
  type: project
---

# User Status Design

`UserStatus` is the single lifecycle state of a user account: `ACTIVE` / `DISABLED` / `LOCKED` / `CANCELED`.
Replaces the former three orthogonal booleans (`enabled`, `locked`, `canceled`).

**Key files:**
- Enum: `user/user-api/.../UserStatus.java`
- Interface: `user/user-api/.../AttributedUser.java` (`getStatus(): UserStatus`)
- Domain: `user/user-service/.../User.java`
- Entity: `user/user-service/.../repository/UserEntity.kt` (column `status`, `@Enumerated(STRING)`)

**How it works:**
- `AttributedUser.getStatus()` is the single source of truth.
- `isEnabled()`, `isLocked()`, `isCanceled()` are **default methods** on `AttributedUser` that derive from `status`.
- `isNormal()` returns `status == ACTIVE`.
- Spring Security account flags (`isEnabled`, `isAccountNonLocked`, `isAccountNonExpired`) flow through `ScopeBasedUserDetails` which delegates to these default methods — **the adapter layer needed zero changes**.

**Admin API:**
- `PUT /api/v1/admin/users/{id}/status` with `{ "status": "ACTIVE"|"DISABLED"|... }`
- `GET /api/v1/admin/users` returns `UserView.status: UserStatus` string
- Frontend: dropdown select replacing old Enable/Disable button

**Migration note:**
- DB column changed from three boolean columns to one `status VARCHAR(20)`.
- No data compatibility kept — `UserOperator.setStatus(UserStatus)` replaces `setEnabled`/`setLocked`/`setCanceled`.
- `UserManageService.setUserStatus(id, status)` replaces `setUserEnabled(id, boolean)`.
- First registered user gets `ACTIVE` (was `setEnabled(true)`).
- Account deletion sets `CANCELED` (was `setCanceled(true)`).

**Why:** Single mutually exclusive status prevents impossible states (e.g. "locked AND canceled") and makes admin UI a single dropdown instead of three buttons.
