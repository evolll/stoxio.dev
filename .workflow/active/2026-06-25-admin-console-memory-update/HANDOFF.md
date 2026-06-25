# Admin Console — Update Memory Docs

> 2026-06-25. Extracted from `2026-06-20-admin-console-revamp-notifications` (archived).
> All implementation done. Only remaining: update `.agents/memory/` for the 3 changes.

## TODO

- [ ] Update `.agents/memory/` for:
  - UserStatus 合并（`UserStatus` 枚举取代三布尔）
  - Notification 模块（`push:notification-api/service`，`Announcement`/`UserNotification`）
  - Config 分组约定（ConfigView 按 key 前缀分组）
