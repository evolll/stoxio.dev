package com.lamprism.stoxio.agent.memory

import com.lamprism.stoxio.DataEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * A durable per-user memory entry recorded by the advisor. Think of it as the agent's notebook for
 * one user — preferences, facts, watch targets, and trading philosophy — persisted across
 * conversations so the advisor can pick up where it left off.
 *
 * Two-tier loading, following the Claude-Code memory model:
 * - The system prompt receives only a lightweight **Memory Index** (one `name — description` line per
 *   entry), so a user with many entries still has a short prompt.
 * - The advisor fetches the full [content] on demand via a `recallMemory` tool.
 *
 * Each entry is unique per user by [name] (a slug). Structured preferences such as risk tolerance or
 * display currency still flow through the typed `UserPreference` store and the `{{profile}}` section
 * of the prompt — they are not free-text memories.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "user_memory",
    uniqueConstraints = [
        UniqueConstraint(
            columnNames = ["user_id", "name"],
            name = "uk_user_memory_user_name",
        ),
    ],
    indexes = [
        Index(name = "idx_user_memory_user", columnList = "user_id"),
    ],
)
class UserMemoryEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    /**
     * Stable slug used as the key in the index and the handle for [recalMemory]. Must be unique per
     * user. Lowercase, kebab-case by convention (e.g. "risk-tolerance", "favorite-sectors").
     */
    @Column(name = "name", nullable = false, length = 64)
    var name: String = ""

    /**
     * One-line summary shown in the Memory Index so the model can decide whether to fetch the full
     * entry. Examples: "risk tolerance: aggressive", "planning to retire in 5 years".
     */
    @Column(name = "description", nullable = false, length = 256)
    var description: String = ""

    /**
     * Full content of the memory entry. Unbounded text — the model fetches this on demand only when
     * the description hints it is relevant, so a long entry costs tokens only when recalled.
     */
    @Column(name = "content", columnDefinition = "text", nullable = false)
    var content: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    var type: MemoryEntryType = MemoryEntryType.PREFERENCE

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = UserMemoryResourceKind

    @PrePersist
    fun onCreate() {
        val now = Instant.now()
        createdAt = now
        updatedAt = now
    }

    @PreUpdate
    fun onUpdate() {
        updatedAt = Instant.now()
    }

    /**
     * The one-line index summary sent in the system prompt. Keeps the prompt short while letting the
     * model know what it has stored.
     */
    fun toIndexLine(): String = "$name — $description"

    /**
     * Maps this row to its domain model.
     */
    fun toUserMemory(): UserMemory = UserMemory(
        userId = userId,
        name = name,
        description = description,
        content = content,
        type = type,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}
