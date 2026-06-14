package com.lamprism.stoxio.agent.history.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.agent.history.ChatMessage
import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.time.OffsetDateTime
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
    indexes = [
        Index(name = "idx_chat_message_conversation", columnList = "conversation_id"),
        Index(
            name = "idx_chat_message_window",
            columnList = "conversation_id, included_in_window, create_time",
        ),
    ],
)
class ChatMessageEntity : DataEntity<String> {

    @Id
    @Column(name = "id", nullable = false, length = 64)
    var id: String = ""

    @Column(name = "conversation_id", nullable = false, length = 64)
    var conversationId: String = ""

    @Column(name = "role", nullable = false, length = 32)
    var role: String = ROLE_USER

    @Convert(converter = ChatMessageContentConverter::class)
    @Column(name = "content", columnDefinition = "text", nullable = false)
    var content: ChatMessageContent = ChatMessageContent()

    @Convert(converter = ChatMessageMetadataConverter::class)
    @Column(name = "metadata", columnDefinition = "text")
    var metadata: ChatMessageMetadata? = null

    @Column(name = "included_in_window", nullable = false)
    var includedInWindow: Boolean = true

    @Column(name = "create_time", nullable = false, updatable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): String? = id.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = ChatMessageResourceKind

    override fun getCreateTime(): OffsetDateTime = createTimeColumn

    override fun getUpdateTime(): OffsetDateTime = updateTimeColumn

    @PrePersist
    fun onCreate() {
        val now = OffsetDateTime.now()
        createTimeColumn = now
        updateTimeColumn = now
    }

    @PreUpdate
    fun onUpdate() {
        updateTimeColumn = OffsetDateTime.now()
    }

    fun toMessage(): ChatMessage = ChatMessage(
        id = id,
        conversationId = conversationId,
        role = role,
        content = content,
        createdAt = createTimeColumn,
    )

    companion object {
        const val ROLE_USER = "user"
        const val ROLE_ASSISTANT = "assistant"

        fun create(
            id: String,
            conversationId: String,
            role: String,
            content: ChatMessageContent,
            metadata: ChatMessageMetadata? = null,
        ): ChatMessageEntity = ChatMessageEntity().apply {
            this.id = id
            this.conversationId = conversationId
            this.role = role
            this.content = content
            this.metadata = metadata
        }
    }
}
