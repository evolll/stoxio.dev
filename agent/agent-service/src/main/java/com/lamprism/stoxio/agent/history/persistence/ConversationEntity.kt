package com.lamprism.stoxio.agent.history.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.agent.history.ConversationSummary
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * A persisted conversation owned by one user. Messages reference it by id; this row only carries the
 * conversation level metadata.
 *
 * @author RollW
 */
@Entity
@Table(name = "conversation")
class ConversationEntity : DataEntity<String> {

    @Id
    @Column(name = "id", nullable = false, length = 64)
    var id: String = ""

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "title", nullable = false, length = 256)
    var title: String = ""

    /**
     * The selected root user message: the active-path pointer for the conversation's root branch
     * group (sibling user messages with a null parent). Null until the first message is appended.
     */
    @Column(name = "active_root_message_id", length = 64)
    var activeRootMessageId: String? = null

    /** Whether the user pinned this conversation to the top of the history list. */
    @Column(name = "pinned", nullable = false)
    var pinned: Boolean = false

    /** Soft-delete flag: a deleted conversation is hidden from the list but kept for audit. */
    @Column(name = "deleted", nullable = false)
    var deleted: Boolean = false

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): String? = id.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = ConversationResourceKind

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
     * Maps this entity to its domain model.
     */
    fun toSummary(): ConversationSummary =
        ConversationSummary(id, userId, title, createdAt, updatedAt, pinned)
}
