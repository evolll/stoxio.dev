package com.lamprism.stoxio.agent.history.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.agent.history.ChatMessage
import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.history.ChatMessageRole
import com.lamprism.stoxio.agent.history.ChatMessageStatus
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * One row of the conversation transcript. Each row is either a user message or an assistant
 * message. The [content] column stores a JSON [ChatMessageContent] containing an ordered list
 * of content blocks.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "chat_message",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_chat_message_resource_id", columnNames = ["resource_id"]),
    ],
    indexes = [
        Index(name = "idx_chat_message_conversation", columnList = "conversation_id"),
        Index(
            name = "idx_chat_message_window",
            columnList = "conversation_id, included_in_window, created_at",
        ),
    ],
)
class ChatMessageEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "conversation_id", nullable = false, length = 64)
    var conversationId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 32)
    var role: ChatMessageRole = ChatMessageRole.USER

    @Convert(converter = ChatMessageContentConverter::class)
    @Column(name = "content", columnDefinition = "text", nullable = false)
    var content: ChatMessageContent = ChatMessageContent()

    @Convert(converter = ChatMessageMetadataConverter::class)
    @Column(name = "metadata", columnDefinition = "text")
    var metadata: ChatMessageMetadata? = null

    /**
     * The parent message in the conversation tree. A user message points at the assistant message
     * that preceded it (or null at the conversation root); an assistant message points at the user
     * message it answers. User messages sharing a [parentId] are edit versions of one turn (the
     * sibling group the transcript renders as a version switcher).
     */
    @Column(name = "parent_id", length = 64)
    var parentId: String? = null

    /**
     * Of this message's children, the one currently on the active path. Switching an edit version
     * re-points the parent's [activeChildId]. Null for a leaf or a node whose children are all
     * off-path / aborted.
     */
    @Column(name = "active_child_id", length = 64)
    var activeChildId: String? = null

    @Column(name = "included_in_window", nullable = false)
    var includedInWindow: Boolean = true

    /**
     * Lifecycle status of the row. [ChatMessageStatus.ABORTED] rows were stopped mid-turn by the
     * user: kept for audit (the row is never deleted) but filtered out of both the user-visible
     * transcript and the memory window. Orthogonal to [includedInWindow].
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    var status: ChatMessageStatus = ChatMessageStatus.ACTIVE

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    // A chat message row is effectively immutable once written (only branch pointers change, and those
    // carry no business-meaningful update instant), so there is no separate updated_at column; the
    // TimeAttributed contract is satisfied by reporting the creation instant.
    override val updatedAt: Instant
        get() = createdAt

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = ChatMessageResourceKind

    @PrePersist
    fun onCreate() {
        createdAt = Instant.now()
    }

    fun toMessage(): ChatMessage = ChatMessage(
        id = resourceId,
        conversationId = conversationId,
        role = role,
        content = content,
        createdAt = createdAt,
        parentId = parentId,
        activeChildId = activeChildId,
        // The window flag is maintained to equal "ACTIVE and on the active path", so for the ACTIVE
        // rows the transcript exposes it is exactly the active-path membership.
        onActivePath = includedInWindow,
        metadata = metadata,
    )

    companion object {
        fun create(
            resourceId: String,
            conversationId: String,
            role: ChatMessageRole,
            content: ChatMessageContent,
            metadata: ChatMessageMetadata? = null,
            status: ChatMessageStatus = ChatMessageStatus.ACTIVE,
            includedInWindow: Boolean = true,
            parentId: String? = null,
        ): ChatMessageEntity = ChatMessageEntity().apply {
            this.resourceId = resourceId
            this.conversationId = conversationId
            this.role = role
            this.content = content
            this.metadata = metadata
            this.status = status
            this.includedInWindow = includedInWindow
            this.parentId = parentId
        }
    }
}
