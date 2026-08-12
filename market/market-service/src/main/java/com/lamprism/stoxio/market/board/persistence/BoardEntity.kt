package com.lamprism.stoxio.market.board.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.Board
import com.lamprism.stoxio.market.board.BoardType
import com.lamprism.stoxio.market.persistence.StringMapAttributeConverter
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent storage for a unified classification board.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "board",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_board_resource_id", columnNames = ["resource_id"]),
    ],
)
class BoardEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 16)
    var type: BoardType = BoardType.INDUSTRY

    @Column(name = "parent_resource_id", nullable = true, length = 64)
    var parentResourceId: String? = null

    @Column(name = "display_name", nullable = false, length = 128)
    var displayName: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "region", nullable = false, length = 8)
    var region: Region = Region.GLOBAL

    @Column(name = "taxonomy_code", nullable = false, length = 128)
    var taxonomyCode: String = ""

    @Column(name = "labels", nullable = false, columnDefinition = "text")
    @Convert(converter = StringMapAttributeConverter::class)
    var labels: Map<String, String> = emptyMap()

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = BoardResourceKind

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
     * Converts this row to its domain model.
     */
    fun toBoard(): Board = Board(
        id = resourceId,
        type = type,
        name = displayName,
        region = region(),
        taxonomyCode = taxonomyCode(),
        parentId = parentResourceId,
    )

    fun region(): Region {
        if (region != Region.GLOBAL) {
            return region
        }
        return labels[REGION_LABEL]?.let { value -> runCatching { Region.valueOf(value) }.getOrNull() }
            ?: Region.GLOBAL
    }

    fun taxonomyCode(): String = taxonomyCode.ifEmpty { labels[TAXONOMY_CODE_LABEL].orEmpty() }

    companion object {
        const val REGION_LABEL = "region"
        const val TAXONOMY_CODE_LABEL = "taxonomyCode"
        const val TAXONOMY_VERSION_LABEL = "taxonomyVersion"
    }
}
