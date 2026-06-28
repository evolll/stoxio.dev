package com.lamprism.stoxio.portfolio.event.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.InstrumentEvent
import com.lamprism.stoxio.portfolio.event.InstrumentEventPayload
import com.lamprism.stoxio.portfolio.event.InstrumentEventType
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
 * Persistent market-level instrument event.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "instrument_event",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_instrument_event_resource_id", columnNames = ["resource_id"]),
        UniqueConstraint(name = "uk_instrument_event_source_key", columnNames = ["source", "source_event_key"]),
    ],
    indexes = [
        Index(name = "idx_instrument_event_instrument_date", columnList = "instrument_id,effective_date"),
        Index(name = "idx_instrument_event_eligibility_date", columnList = "instrument_id,eligibility_date"),
        Index(name = "idx_instrument_event_type", columnList = "event_type"),
    ],
)
class InstrumentEventEntity : DataEntity<Long> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "source", nullable = false, length = 64)
    var source: String = ""

    @Column(name = "source_event_key", nullable = false, length = 160)
    var sourceEventKey: String = ""

    @Column(name = "instrument_id", nullable = false, length = 64)
    var instrumentId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 32)
    var type: InstrumentEventType = InstrumentEventType.CORRECTION

    @Column(name = "event_date", nullable = false)
    var eventDate: LocalDate = LocalDate.EPOCH

    @Column(name = "eligibility_date", nullable = false)
    var eligibilityDate: LocalDate = LocalDate.EPOCH

    @Column(name = "effective_date", nullable = false)
    var effectiveDate: LocalDate = LocalDate.EPOCH

    @Convert(converter = InstrumentEventPayloadConverter::class)
    @Column(name = "payload", nullable = false, columnDefinition = "text")
    var payload: InstrumentEventPayload? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = InstrumentEventResourceKind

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

    fun toInstrumentEvent(): InstrumentEvent {
        return InstrumentEvent(
            id = resourceId,
            source = source,
            sourceEventKey = sourceEventKey,
            instrumentId = InstrumentId.parse(instrumentId),
            type = type,
            eventDate = eventDate,
            eligibilityDate = eligibilityDate,
            effectiveDate = effectiveDate,
            payload = payload ?: error("Instrument event payload must not be null"),
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }
}
