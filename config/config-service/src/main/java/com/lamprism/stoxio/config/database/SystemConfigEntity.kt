package com.lamprism.stoxio.config.database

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
 * @author RollW
 */
@Entity
@Table(name = "system_config")
class SystemConfigEntity : DataEntity<String> {
    @Id
    @Column(name = "key", nullable = false, length = 255)
    var key: String = ""

    @Column(name = "value")
    var value: String? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): String? = key.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = SystemConfigResourceKind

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
