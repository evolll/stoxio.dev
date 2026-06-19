package com.lamprism.stoxio.agent.memory

import com.lamprism.stoxio.DataEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.time.Instant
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

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): String? = id.ifEmpty { null }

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
}
