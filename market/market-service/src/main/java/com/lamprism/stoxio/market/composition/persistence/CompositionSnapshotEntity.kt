package com.lamprism.stoxio.market.composition.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.composition.CompositionConstituent
import com.lamprism.stoxio.market.composition.CompositionMetadata
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionQuality
import com.lamprism.stoxio.market.composition.CompositionSnapshot
import com.lamprism.stoxio.market.composition.CompositionSnapshotHeader
import com.lamprism.stoxio.market.composition.CompositionType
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
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent snapshot for a composed owner and one provider batch.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "composition_snapshot",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_composition_snapshot_resource_id", columnNames = ["resource_id"]),
        UniqueConstraint(
            name = "uk_composition_snapshot_batch",
            columnNames = ["owner_type", "owner_resource_id", "composition_type", "as_of_date", "provider"],
        ),
    ],
    indexes = [
        Index(
            name = "idx_composition_snapshot_owner",
            columnList = "owner_type, owner_resource_id, composition_type, as_of_date",
        ),
        Index(name = "idx_composition_snapshot_provider", columnList = "provider, as_of_date"),
    ],
)
class CompositionSnapshotEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, length = 16)
    var ownerType: CompositionOwnerType = CompositionOwnerType.INSTRUMENT

    @Column(name = "owner_resource_id", nullable = false, length = 64)
    var ownerResourceId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "composition_type", nullable = false, length = 32)
    var compositionType: CompositionType = CompositionType.PORTFOLIO_CONSTITUENT

    @Column(name = "as_of_date", nullable = false)
    var asOfDate: LocalDate = LocalDate.EPOCH

    @Column(name = "provider", nullable = false, length = 32)
    var provider: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "quality", nullable = false, length = 32)
    var quality: CompositionQuality = CompositionQuality.OFFICIAL

    @Column(name = "coverage", nullable = true, precision = 12, scale = 6)
    var coverage: BigDecimal? = null

    @Column(name = "constituent_count", nullable = false)
    var constituentCount: Int = 0

    @Column(name = "content_hash", nullable = false, length = 64)
    var contentHash: String = ""

    @Column(name = "metadata", nullable = false, columnDefinition = "text")
    @Convert(converter = CompositionMetadataAttributeConverter::class)
    var metadata: CompositionMetadata = CompositionMetadata()

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = CompositionSnapshotResourceKind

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

    fun toSnapshot(constituents: List<CompositionConstituent>): CompositionSnapshot =
        CompositionSnapshot(
            id = resourceId,
            ownerType = ownerType,
            ownerId = ownerResourceId,
            type = compositionType,
            asOfDate = asOfDate,
            provider = provider,
            quality = quality,
            coverage = coverage,
            metadata = metadata,
            constituents = constituents,
        )

    fun toHeader(): CompositionSnapshotHeader =
        CompositionSnapshotHeader(
            id = resourceId,
            ownerType = ownerType,
            ownerId = ownerResourceId,
            type = compositionType,
            asOfDate = asOfDate,
            provider = provider,
            quality = quality,
            coverage = coverage,
            metadata = metadata,
            constituentCount = constituentCount,
        )
}
