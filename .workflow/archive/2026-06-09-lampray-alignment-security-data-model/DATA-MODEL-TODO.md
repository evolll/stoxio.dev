# Data Model Refactor - TODO & HANDOFF

## Goal

Restructure all entity primary keys to align with lampray's pattern:
- **External-facing entities**: hidden auto-increment `Long id` + ULID `resource_id` as JPA `@Id`
- **Internal-only entities**: single auto-increment `Long id` as JPA `@Id`
- **User**: auto-increment `Long id` as JPA `@Id` (align with lampray's UserEntity)
- **SystemConfigEntity**: keep natural key `String key` as JPA `@Id` (exception)

## Reference Pattern (lampray ReviewJobEntity)

```kotlin
@Entity
@Table(name = "review_job")
class ReviewJobEntity(
    @Column(name = "id", nullable = false, insertable = false, updatable = false)
    @Generated(event = [EventType.INSERT])
    var id: Long? = null,

    @Id
    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = "",
    // ...
) : DataEntity<String> {
    override val entityId: String? get() = resourceId
}
```

Key points:
- `resource_id` is `@Id` (JPA primary key, ULID)
- `id` is `@Generated` + `insertable=false, updatable=false` (hidden auto-increment)
- Entity implements `DataEntity<String>` (entityId = resourceId)
- Database has both columns: `id BIGINT AUTO_INCREMENT` + `resource_id VARCHAR(64) PRIMARY KEY`

**Exception**: User model uses `id` as `@Id` directly (no resourceId), aligning with lampray's UserEntity.

## Changelog Already Updated

`server/src/main/resources/db/baseline/baseline-2.0.0.yaml` has been rewritten with:
- All tables use `id BIGINT AUTO_INCREMENT` as the first column
- External-facing tables add `resource_id VARCHAR(64)` with unique constraint
- Foreign keys changed from `VARCHAR(64)` to `BIGINT` where referencing `user.id`
- `user_id` columns in portfolio/agent tables changed to `BIGINT`

## Entity Changes Required

### Rule 1: User (auto-increment Long, align with lampray)

| Entity | File | Change |
|--------|------|--------|
| UserEntity | `user/user-service/.../UserEntity.kt` | ✅ DONE: `@Id var id: Long?` with `@GeneratedValue(IDENTITY)`, `DataEntity<Long>` |

**Still needs**:
- Update `User` domain model: `userId` should be `Long` (not `String`)
- Update `UserIdentity` interface: `getUserId()` returns `long`
- Update `UserRegistrarImpl`: remove `IdentifierGenerator` usage, let JPA generate ID
- Update `UserFinderImpl`: query by `id: Long` instead of `userId: String`
- Update `UserView`: expose `id: Long`
- Update `UserRepository`: change `findById(String)` to `findById(Long)`
- Update all service files that reference `userId: String`

### Rule 2: External-facing (hidden Long + ULID resourceId)

| Entity | File | View Exposes PK? | Change |
|--------|------|-------------------|--------|
| InstrumentEntity | `market/market-service/.../InstrumentEntity.kt` | No | Add `@Generated id`, `@Id resourceId`, `DataEntity<String>` |
| QuoteEntity | `market/market-service/.../QuoteEntity.kt` | No | Same pattern |
| CandleEntity | `market/market-service/.../CandleEntity.kt` | No | Same pattern |
| MarketNewsEntity | `market/market-service/.../MarketNewsEntity.kt` | Yes (id) | Same pattern, rename exposed field to `resourceId` |
| MacroDataEntity | `market/market-service/.../MacroDataEntity.kt` | No | Same pattern |
| WatchlistItemEntity | `portfolio/portfolio-service/.../WatchlistItemEntity.kt` | No | Same pattern |
| HoldingEntity | `portfolio/portfolio-service/.../HoldingEntity.kt` | Yes (id) | Same pattern, rename exposed field to `resourceId` |
| ConversationEntity | `agent/agent-service/.../ConversationEntity.kt` | Yes (id) | Same pattern, rename exposed field to `resourceId` |
| ChatMessageEntity | `agent/agent-service/.../ChatMessageEntity.kt` | Yes (id) | Same pattern, rename exposed field to `resourceId` |

**For each entity, also update**:
- Corresponding Repository: change `findById(String)` to `findById(Long)` for id-based queries, add `findByResourceId(String)` for ULID-based queries
- Corresponding View/DTO: rename `id` field to `resourceId` where exposed
- Service layer: update ID generation to use `IdentifierGenerator` for resourceId, let JPA generate `id`
- Foreign key references: update from `VARCHAR(64)` to `BIGINT` where referencing these entities

### Rule 3: Internal-only (single auto-increment Long)

| Entity | File | Change |
|--------|------|--------|
| TransactionRecordEntity | `portfolio/portfolio-service/.../TransactionRecordEntity.kt` | Change `@Id var id: String` to `@Id @GeneratedValue var id: Long?`, `DataEntity<Long>` |
| FundNetValueEntity | `market/market-service/.../FundNetValueEntity.kt` | Same pattern |
| UserMemoryEntity | `agent/agent-service/.../UserMemoryEntity.kt` | Same pattern |
| ChatMemoryRecordEntity | `agent/agent-service/.../ChatMemoryRecordEntity.kt` | Same pattern |

### Rule 4: Special cases (keep as-is)

| Entity | File | Reason |
|--------|------|--------|
| SystemConfigEntity | `config/config-service/.../SystemConfigEntity.kt` | Natural key `String key` as `@Id` |
| AgentChatMemoryEntity | `agent/agent-service/.../AgentChatMemoryEntity.kt` | LangChain4j integration, `memory_id` is the natural key |

## Foreign Key Changes

All `user_id` columns referencing `user.id` must change from `VARCHAR(64)` to `BIGINT`:
- `watchlist_item.user_id`
- `holding.user_id`
- `transaction_record.user_id`
- `user_memory.user_id`
- `conversation.user_id`

All `conversation_id` columns referencing `conversation.id` must change from `VARCHAR(64)` to `BIGINT`:
- `chat_message.conversation_id`

## Dependency Chain

1. **First**: Update `User` domain model and `UserIdentity` interface (user-api)
2. **Then**: Update `UserEntity` (already done)
3. **Then**: Update all repositories and services that reference user IDs
4. **Then**: Update external-facing entities (market, portfolio, agent)
5. **Then**: Update internal-only entities
6. **Then**: Update foreign key references in dependent entities
7. **Finally**: Update View/DTO classes

## ULID Generation

- `ResourceIdGenerator` (Java, common-data) — legacy, for `SystemResourceKind`
- `IdentifierGenerator` (Kotlin, common) — modern, `nextId(): String`
- `UlidIdentifierGenerator` (Kotlin, common) — implementation using `UlidCreator`

Use `IdentifierGenerator` for new code. Remove `ResourceIdGenerator` usage where possible.

## Notes

- No backward compatibility needed — direct schema replacement
- Liquibase baseline has been rewritten
- `objectQuotingStrategy: QUOTE_ONLY_RESERVED_WORDS` kept for PostgreSQL `user` table
- All timestamps use `timestamptz` (timezone-aware)
