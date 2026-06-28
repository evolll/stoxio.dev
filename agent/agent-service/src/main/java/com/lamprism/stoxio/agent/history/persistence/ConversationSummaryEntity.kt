package com.lamprism.stoxio.agent.history.persistence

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
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * A compacted summary of the earlier part of one conversation, used to bound the tokens sent to the
 * model on long chats. It is NOT part of the conversation tree: the transcript and the active-path /
 * window machinery never see it. Instead [DatabaseChatMemoryStore] projects the [ACTIVE][status]
 * summary over the early window rows when building the model's context.
 *
 * The summary covers the active path from the root up to and including [anchorMessageId].
 * [coveredPathHash] is a hash of that prefix's ordered message ids; if the active path changes (a
 * branch switch or abort) so the prefix no longer matches, the summary is ignored and recomputed.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "conversation_summary",
    indexes = [
        Index(name = "idx_conversation_summary_conv", columnList = "conversation_id, status"),
    ],
)
class ConversationSummaryEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "conversation_id", nullable = false, length = 64)
    var conversationId: String = ""

    @Column(name = "summary_text", columnDefinition = "text", nullable = false)
    var summaryText: String = ""

    /** The last window message (inclusive) this summary covers; the model context resumes after it. */
    @Column(name = "anchor_message_id", nullable = false, length = 64)
    var anchorMessageId: String = ""

    /** Hash of the covered prefix's ordered message ids; mismatch means the active path changed, so ignore. */
    @Column(name = "covered_path_hash", nullable = false, length = 64)
    var coveredPathHash: String = ""

    /** How many messages the summary folded, for diagnostics and re-trigger decisions. */
    @Column(name = "covered_count", nullable = false)
    var coveredCount: Int = 0

    @Column(name = "model", length = 64)
    var model: String? = null

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    var status: ConversationSummaryStatus = ConversationSummaryStatus.ACTIVE

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = ConversationSummaryResourceKind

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

    companion object {
        fun create(
            conversationId: String,
            summaryText: String,
            anchorMessageId: String,
            coveredPathHash: String,
            coveredCount: Int,
            model: String?,
        ): ConversationSummaryEntity = ConversationSummaryEntity().apply {
            this.conversationId = conversationId
            this.summaryText = summaryText
            this.anchorMessageId = anchorMessageId
            this.coveredPathHash = coveredPathHash
            this.coveredCount = coveredCount
            this.model = model
            this.status = ConversationSummaryStatus.ACTIVE
        }
    }
}
