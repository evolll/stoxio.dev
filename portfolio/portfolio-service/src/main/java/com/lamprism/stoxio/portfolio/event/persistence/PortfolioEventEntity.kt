package com.lamprism.stoxio.portfolio.event.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import com.lamprism.stoxio.portfolio.event.PortfolioEventPayload
import com.lamprism.stoxio.portfolio.event.PortfolioEventType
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
 * Persistent user-specific portfolio event.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "portfolio_event",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_portfolio_event_resource_id", columnNames = ["resource_id"]),
        UniqueConstraint(
            name = "uk_portfolio_event_source_user",
            columnNames = ["source_instrument_event_id", "user_id"],
        ),
    ],
    indexes = [
        Index(name = "idx_portfolio_event_user_instrument_date", columnList = "user_id,instrument_id,event_date"),
        Index(name = "idx_portfolio_event_type", columnList = "event_type"),
        Index(name = "idx_portfolio_event_source_instrument_event", columnList = "source_instrument_event_id"),
    ],
)
class PortfolioEventEntity : DataEntity<Long> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "instrument_id", nullable = false, length = 64)
    var instrumentId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 32)
    var type: PortfolioEventType = PortfolioEventType.CORRECTION

    @Column(name = "event_date", nullable = false)
    var eventDate: LocalDate = LocalDate.EPOCH

    @Column(name = "source_instrument_event_id", length = 64)
    var sourceInstrumentEventId: String? = null

    @Convert(converter = PortfolioEventPayloadConverter::class)
    @Column(name = "payload", nullable = false, columnDefinition = "text")
    var payload: PortfolioEventPayload? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = PortfolioEventResourceKind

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

    fun toPortfolioEvent(): PortfolioEvent {
        return PortfolioEvent(
            id = resourceId,
            userId = userId,
            instrumentId = InstrumentId.parse(instrumentId),
            type = type,
            eventDate = eventDate,
            sourceInstrumentEventId = sourceInstrumentEventId,
            payload = payload ?: error("Portfolio event payload must not be null"),
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }
}
