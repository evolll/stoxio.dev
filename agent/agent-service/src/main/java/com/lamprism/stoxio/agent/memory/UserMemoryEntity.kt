package com.lamprism.stoxio.agent.memory

import com.lamprism.stoxio.DataEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.time.OffsetDateTime
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Durable per-user preference recorded by the advisor (for example risk tolerance or favourite
 * sectors). Distinct from chat memory, which is transient conversation context.
 *
 * @author RollW
 */
@Entity
@Table(name = "user_memory")
class UserMemoryEntity : DataEntity<String> {

    @Id
    @Column(name = "id", nullable = false, length = 64)
    var id: String = ""

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "key", nullable = false, length = 64)
    var key: String = ""

    @Column(name = "value", nullable = false, length = 256)
    var value: String = ""

    @Column(name = "create_time", nullable = false, updatable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): String? = id.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = UserMemoryResourceKind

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
}
