package com.lamprism.stoxio.agent.history.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.agent.history.ConversationSummary
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.time.OffsetDateTime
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

    @Column(name = "create_time", nullable = false, updatable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): String? = id.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = ConversationResourceKind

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

    /**
     * Maps this entity to its domain model.
     */
    fun toSummary(): ConversationSummary = ConversationSummary(id, userId, title, createTimeColumn)
}
