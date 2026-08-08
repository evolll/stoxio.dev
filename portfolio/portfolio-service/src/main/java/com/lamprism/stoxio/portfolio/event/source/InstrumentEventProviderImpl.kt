package com.lamprism.stoxio.portfolio.event.source

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.event.InstrumentEvent
import com.lamprism.stoxio.portfolio.event.InstrumentEventPayload
import com.lamprism.stoxio.portfolio.event.InstrumentEventProvider
import com.lamprism.stoxio.portfolio.event.InstrumentEventType
import com.lamprism.stoxio.portfolio.event.impact.InstrumentEventImpactRequestedEvent
import com.lamprism.stoxio.portfolio.event.persistence.InstrumentEventEntity
import com.lamprism.stoxio.portfolio.event.persistence.InstrumentEventRepository
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Repository-backed instrument event provider.
 *
 * @author RollW
 */
@Service
class InstrumentEventProviderImpl(
    private val instrumentEventRepository: InstrumentEventRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val eventPublisher: ApplicationEventPublisher,
    private val clock: Clock,
) : InstrumentEventProvider {
    @Transactional
    override fun upsert(
        source: String,
        sourceEventKey: String,
        instrumentId: InstrumentId,
        type: InstrumentEventType,
        eventDate: LocalDate,
        eligibilityDate: LocalDate,
        effectiveDate: LocalDate,
        payload: InstrumentEventPayload,
    ): InstrumentEvent {
        validate(type, payload)
        val existing = instrumentEventRepository.findBySourceEvent(source, sourceEventKey)
        val entity = existing
            ?: InstrumentEventEntity().apply {
                resourceId = identifierGenerator.nextId()
                this.source = source
                this.sourceEventKey = sourceEventKey
            }
        val changed = existing == null || hasChanged(
            entity = entity,
            instrumentId = instrumentId,
            type = type,
            eventDate = eventDate,
            eligibilityDate = eligibilityDate,
            effectiveDate = effectiveDate,
            payload = payload,
        )
        if (changed) {
            entity.instrumentId = instrumentId.canonical
            entity.type = type
            entity.eventDate = eventDate
            entity.eligibilityDate = eligibilityDate
            entity.effectiveDate = effectiveDate
            entity.payload = payload
        }
        val saved = if (changed) instrumentEventRepository.saveAndFlush(entity) else entity
        val event = saved.toInstrumentEvent()
        if (changed) {
            publishImpactIfDue(event)
        }
        return event
    }

    override fun list(instrumentId: InstrumentId): List<InstrumentEvent> {
        return instrumentEventRepository.findByInstrument(instrumentId).map { it.toInstrumentEvent() }
    }

    private fun validate(type: InstrumentEventType, payload: InstrumentEventPayload) {
        if (payload.type != type || !payload.isValid()) {
            throw StoxioException(PortfolioErrorCode.ERROR_INVALID_PORTFOLIO_EVENT)
        }
    }

    private fun hasChanged(
        entity: InstrumentEventEntity,
        instrumentId: InstrumentId,
        type: InstrumentEventType,
        eventDate: LocalDate,
        eligibilityDate: LocalDate,
        effectiveDate: LocalDate,
        payload: InstrumentEventPayload,
    ): Boolean {
        return entity.instrumentId != instrumentId.canonical ||
                entity.type != type ||
                entity.eventDate != eventDate ||
                entity.eligibilityDate != eligibilityDate ||
                entity.effectiveDate != effectiveDate ||
                entity.payload != payload
    }

    private fun publishImpactIfDue(event: InstrumentEvent) {
        val today = clock.instant().atZone(ZoneOffset.UTC).toLocalDate()
        if (!event.effectiveDate.isAfter(today)) {
            eventPublisher.publishEvent(InstrumentEventImpactRequestedEvent(event))
        }
    }
}
