package com.lamprism.stoxio.market.profile.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.profile.InstrumentProfile
import com.lamprism.stoxio.market.profile.InstrumentProfilePayload
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraintsProfile
import com.lamprism.stoxio.market.profile.TradeUnknownConstraints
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
import java.time.LocalDate
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent typed profile row for one instrument and effective date.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "instrument_profile",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_instrument_profile_effective",
            columnNames = ["instrument_id", "profile_type", "effective_date"],
        ),
    ],
    indexes = [
        Index(name = "idx_instrument_profile_lookup", columnList = "instrument_id,profile_type,effective_date"),
    ],
)
class InstrumentProfileEntity : DataEntity<Long> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "instrument_id", nullable = false, length = 64)
    var instrumentId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "profile_type", nullable = false, length = 64)
    var profileType: InstrumentProfileType = InstrumentProfileType.TRADE_CONSTRAINTS

    @Column(name = "effective_date", nullable = false)
    var effectiveDate: LocalDate = LocalDate.MIN

    @Convert(converter = InstrumentProfilePayloadConverter::class)
    @Column(name = "payload", nullable = false, columnDefinition = "text")
    var payload: InstrumentProfilePayload = InstrumentTradeConstraintsProfile(TradeUnknownConstraints())

    @Column(name = "collected_at", nullable = false)
    var collectedAt: Instant = Instant.EPOCH

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = InstrumentProfileResourceKind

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

    fun toProfile(): InstrumentProfile {
        return InstrumentProfile(
            instrumentId = InstrumentId.parse(instrumentId),
            type = profileType,
            effectiveDate = effectiveDate,
            payload = payload,
            collectedAt = collectedAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    companion object {
        fun from(profile: InstrumentProfile): InstrumentProfileEntity {
            return InstrumentProfileEntity().also { entity ->
                entity.instrumentId = profile.instrumentId.canonical
                entity.profileType = profile.type
                entity.effectiveDate = profile.effectiveDate
                entity.payload = profile.payload
                entity.collectedAt = profile.collectedAt
                entity.createdAt = profile.createdAt
                entity.updatedAt = profile.updatedAt
            }
        }
    }
}
