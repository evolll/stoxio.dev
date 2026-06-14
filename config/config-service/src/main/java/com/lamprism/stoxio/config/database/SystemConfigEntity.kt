package com.lamprism.stoxio.config.database

import com.lamprism.stoxio.DataEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.OffsetDateTime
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

    @Column(name = "create_time", nullable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): String? = key.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = SystemConfigResourceKind

    override fun getCreateTime(): OffsetDateTime = createTimeColumn

    override fun getUpdateTime(): OffsetDateTime = updateTimeColumn
}
