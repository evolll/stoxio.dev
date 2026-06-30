---
name: notification-module
description: Notification system — push sub-module, Announcement + UserNotification, watermark read-state, dual-ID
metadata:
  type: project
---

# Notification Module

Notification is a **sub-module of push**: `push:notification-api` + `push:notification-service`.
Registered in `settings.gradle.kts` and wired into server via `server/build.gradle.kts`.

## Two complementary notification types

| Type | Scope | Read state | Author |
|------|-------|-----------|--------|
| `Announcement` | Broadcast (all users) | Watermark `read_until` (per user, one row) | Admin console |
| `UserNotification` | Single recipient | Intrinsic `readAt` column | Scheduling agent (price alerts, timed tasks) |

**The bell aggregates both sources**: unread count = `Announcement.unread + UserNotification.unread`.

## Announcement (broadcast)

- Interface: `push/notification-api/.../Announcement.kt` (Kotlin, extends `TimeAttributed`)
- Entity: `AnnouncementEntity` — **dual identity**: auto-increment `id` (internal PK) + `resourceId` (ULID, external handle)
- Read state: `AnnouncementReadEntity` — one row per user, column `read_until` (Instant watermark).
  Announcements published at or before `read_until` are considered read.
- Provider: `AnnouncementProvider` (interface in api, Impl in service) — explicit field parameters, no wrapper class
- Admin endpoints: `@AdminApi` CRUD under `/api/v1/admin/announcements`
- User endpoints: `@Api` under `/api/v1/announcements` (active/feed/unread-count/read state) and
  `/api/v1/notifications` (feed/unread-count/read state). Read-all uses `PUT /announcements/read`
  and `PUT /notifications/read`.

**Key design decisions:**
- No `*Params` wrapper class — provider methods take explicit fields
- `resourceId` exposed to clients, internal `id` never surfaced
- Read watermark avoids per-(user,announcement) rows — one row per user regardless of announcement count
- Watermark advances monotonically (concurrent inserts retry-safe via unique constraint)

## UserNotification (single recipient)

- Added by the parallel **scheduling agent** (2026-06-20 workflow).
- Interface: `UserNotification` (Kotlin, extends `TimeAttributed`)
- Fields: `resourceId`, `userId`, `type` (`INFO`/`ALERT`), `title`, `content`, `link`, `conversationId`, `readAt`
- Controller (`/api/v1/notifications`) provided by scheduling agent

## Frontend

- `GlobalBanner.vue` — active announcements shown at top of app shell (App.vue), dismissible, type-colored left accent border
- `NotificationBell.vue` — navbar bell with unread badge, dropdown feed aggregating both sources, poll interval
- `stores/notifications.ts` — Pinia store: merged feed, per-source unread counts, dismissed persistence (`localStorage`)
- `AnnouncementsView.vue` — admin CRUD (Dialog form, border rows)
- Dismissed banners persist to `localStorage` (cleared on logout)

**Why:** One-row watermark beats per-row read state for storage; dual-ID keeps sequential PKs internal; the bell aggregates two independent notification channels into a unified user-facing feed.
