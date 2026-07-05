package com.lamprism.stoxio.market.composition.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.composition.CompositionConstituent
import com.lamprism.stoxio.market.composition.CompositionConstituentMetadata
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
import java.math.BigDecimal
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent constituent inside a composition snapshot.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "composition_constituent",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_composition_constituent",
            columnNames = ["snapshot_resource_id", "constituent_instrument_id"],
        ),
    ],
    indexes = [
        Index(name = "idx_composition_constituent_snapshot", columnList = "snapshot_resource_id"),
        Index(name = "idx_composition_constituent_instrument", columnList = "constituent_instrument_id"),
    ],
)
class CompositionConstituentEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "snapshot_resource_id", nullable = false, length = 64)
    var snapshotResourceId: String = ""

    @Column(name = "constituent_instrument_id", nullable = false, length = 64)
    var constituentInstrumentId: InstrumentId = InstrumentId(InstrumentType.STOCK, Region.CN, "")

    @Column(name = "weight_percent", nullable = true, precision = 12, scale = 6)
    var weightPercent: BigDecimal? = null

    @Column(name = "metadata", nullable = false, columnDefinition = "text")
    @Convert(converter = CompositionConstituentMetadataAttributeConverter::class)
    var metadata: CompositionConstituentMetadata = CompositionConstituentMetadata()

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = CompositionConstituentResourceKind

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

    fun toConstituent(): CompositionConstituent =
        CompositionConstituent(
            instrumentId = constituentInstrumentId.canonical,
            weightPercent = weightPercent,
            metadata = metadata,
        )
}
