package com.lamprism.stoxio.market.board.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.persistence.StringMapAttributeConverter
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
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
 * Provider code mapped to one unified board.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "board_mapping",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_board_mapping_provider_code", columnNames = ["provider", "code"]),
    ],
    indexes = [
        Index(name = "idx_board_mapping_board", columnList = "board_resource_id"),
    ],
)
class BoardMappingEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "board_resource_id", nullable = false, length = 64)
    var boardResourceId: String = ""

    @Column(name = "provider", nullable = false, length = 32)
    var provider: String = ""

    @Column(name = "code", nullable = false, length = 128)
    var code: String = ""

    @Column(name = "payload", nullable = false, columnDefinition = "text")
    @Convert(converter = StringMapAttributeConverter::class)
    var payload: Map<String, String> = emptyMap()

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = BoardMappingResourceKind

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
