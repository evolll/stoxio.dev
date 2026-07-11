package com.lamprism.stoxio.market.facts.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.facts.InstrumentSnapshot
import com.lamprism.stoxio.market.facts.InstrumentSnapshotPayload
import com.lamprism.stoxio.market.facts.InstrumentSnapshotType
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
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent upstream observation for a typed instrument fact.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "instrument_snapshot",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_instrument_snapshot_observation",
            columnNames = ["instrument_id", "data_type", "observed_at"],
        ),
    ],
    indexes = [
        Index(
            name = "idx_instrument_snapshot_lookup",
            columnList = "instrument_id, data_type, observed_at",
        ),
    ],
)
class InstrumentSnapshotEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "instrument_id", nullable = false, length = 64)
    var instrumentId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "data_type", nullable = false, length = 32)
    var dataType: InstrumentSnapshotType = InstrumentSnapshotType.VALUATION

    @Column(name = "observed_at", nullable = false)
    var observedAt: Instant = Instant.EPOCH

    @Convert(converter = InstrumentSnapshotPayloadConverter::class)
    @Column(name = "payload", nullable = false, columnDefinition = "text")
    lateinit var payload: InstrumentSnapshotPayload

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = InstrumentSnapshotResourceKind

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

    fun toSnapshot(): InstrumentSnapshot = InstrumentSnapshot(
        instrumentId = InstrumentId.parse(instrumentId),
        type = dataType,
        observedAt = observedAt,
        payload = payload,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    companion object {

        fun from(snapshot: InstrumentSnapshot): InstrumentSnapshotEntity = InstrumentSnapshotEntity().also { entity ->
            entity.instrumentId = snapshot.instrumentId.canonical
            entity.dataType = snapshot.type
            entity.observedAt = snapshot.observedAt
            entity.payload = snapshot.payload
            entity.createdAt = snapshot.createdAt
            entity.updatedAt = snapshot.updatedAt
        }
    }
}
