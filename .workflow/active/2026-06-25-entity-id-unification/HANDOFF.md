# Entity ID Unification

> 2026-06-25. Unify Entity ID format across the project: external-facing entities use "auto-increment PK + ULID", internal entities use "single auto-increment PK". No "single ULID PK" allowed.
>
> Participants: user

## Rules

- **External Entity** (API returns its ID): `Long auto-increment PK (id)` + `ULID resourceId` (unique index, external references use this)
- **Internal Entity** (API does not return its ID): `Long auto-increment PK (id)`
- **Forbidden**: String ULID as primary key
- `UserEntity` is excluded from this change (keep existing auto-increment Long PK)

## Current state & change plan

### [Keep] No change needed

| Entity | Scheme | Reason |
|--------|--------|--------|
| UserEntity | single auto-increment | excluded |
| UserPreferenceEntity | single auto-increment | internal |
| BoardMembershipEntity | single auto-increment | internal |
| BoardDailyEntity | single auto-increment | internal |
| QuoteEntity | single auto-increment | internal |
| CandleEntity | single auto-increment | internal |
| FundHoldingEntity | single auto-increment | internal |
| MarketNewsSymbolEntity | single auto-increment | internal |
| MacroDataEntity | single auto-increment | internal |
| DailyPnlEntity | single auto-increment | internal |
| AnnouncementReadEntity | single auto-increment | internal |
| AnnouncementEntity | auto-increment+ULID | already correct |
| UserNotificationEntity | auto-increment+ULID | already correct |
| AiModelEntity | auto-increment+ULID | already correct |
| BoardEntity | business-key PK | business key, not ULID |
| SystemConfigEntity | business-key PK | business key, not ULID |
| InstrumentEntity | auto-increment+code | code is business key, not ULID |
| InvitationCodeEntity | auto-increment+code | code is business key, not ULID |
| RegisterTokenEntity | auto-increment+token | token is business key, not ULID |

### [Change] Single ULID PK → single auto-increment PK

| Entity | Reason | Key changes |
|--------|--------|-------------|
| HoldingEntity | holding ID never exposed externally | PK String→Long, remove ULID generation, Entity/domain remove id field |
| WatchlistItemEntity | never exposed, domain has no id field | PK String→Long, remove ULID generation, unique constraint `(user_id, instrument_id)` |
| ConversationSummaryEntity | purely internal compression artifact, no API reference | PK String→Long, remove ULID generation |

### [Change] Single ULID PK → auto-increment PK + ULID

| Entity | Reason | Key changes |
|--------|--------|-------------|
| TransactionRecordEntity | user will view trade history, needs exposed ID | PK String→Long, add `resource_id` (unique ULID), domain model exposes `resourceId` |
| ConversationEntity | already exposed in API/SSE/path params | PK String→Long, add `resource_id` (unique ULID), external refs use `resourceId` |
| ChatMessageEntity | already exposes `id`/`parentId`/`activeChildId` in View | PK String→Long, add `resource_id` (unique ULID); related columns (`parent_id`, `active_child_id`, `conversation_id`) may keep String ULID refs or change to Long |
| ScheduledAgentTaskEntity | already exposed in View/path params | PK String→Long, add `resource_id` (unique ULID), external refs use `resourceId` |
| MarketNewsEntity | already exposed in `MarketNewsView.id` | PK String→Long, existing `resource_id` becomes unique index, add auto-increment `id` column |

## Notes

- **Cross-entity references must use resourceId**: When Entity A references Entity B, use B's `resourceId` (ULID string), NOT B's auto-increment PK. For example, `ChatMessageEntity.conversationId` references `ConversationEntity.resourceId`, not Long FK. This guarantees stable references across sharding and migration.
- **ULID generation**: Currently handled by application code in Entity/service layer (`UlidIdentifierGenerator`), no `@GenericGenerator`. Confirm generation location.
- **Flyway migration**: Each table needs a separate migration script in two steps: ① add new columns / change PK  ② migrate data.
- **Domain models**: Some domain records (e.g. `Holding`) have an `id` field. After the change, decide whether to keep or remove it.
