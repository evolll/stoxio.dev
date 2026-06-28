package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.event.persistence.InstrumentEventEntity
import com.lamprism.stoxio.portfolio.event.persistence.InstrumentEventRepository
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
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
    private val instrumentEventImpactRecorder: InstrumentEventImpactRecorder,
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
        val entity = instrumentEventRepository.findBySourceEvent(source, sourceEventKey)
            ?: InstrumentEventEntity().apply {
                resourceId = identifierGenerator.nextId()
                this.source = source
                this.sourceEventKey = sourceEventKey
            }
        entity.instrumentId = instrumentId.canonical
        entity.type = type
        entity.eventDate = eventDate
        entity.eligibilityDate = eligibilityDate
        entity.effectiveDate = effectiveDate
        entity.payload = payload
        val event = instrumentEventRepository.save(entity).toInstrumentEvent()
        recordImpactIfDue(event)
        return event
    }

    override fun list(instrumentId: InstrumentId): List<InstrumentEvent> {
        return instrumentEventRepository.findByInstrument(instrumentId).map { it.toInstrumentEvent() }
    }

    private fun validate(type: InstrumentEventType, payload: InstrumentEventPayload) {
        if (payload.type != type) {
            throw StoxioException(PortfolioErrorCode.ERROR_INVALID_PORTFOLIO_EVENT)
        }
        when (type) {
            InstrumentEventType.CASH_DIVIDEND -> validateCashDividend(payload)
            InstrumentEventType.SPLIT,
            InstrumentEventType.REVERSE_SPLIT -> validateSplit(payload)
            InstrumentEventType.CORRECTION -> validateCorrection(payload)
        }
    }

    private fun validateCashDividend(payload: InstrumentEventPayload) {
        val dividend = payload as? CashDividendPayload ?: invalidEvent()
        if (!dividend.cash.isPositive()) {
            invalidEvent()
        }
    }

    private fun validateSplit(payload: InstrumentEventPayload) {
        val split = payload as? SplitPayload ?: invalidEvent()
        validateSplitValues(split)
    }

    private fun validateCorrection(payload: InstrumentEventPayload) {
        val correction = payload as? InstrumentCorrectionPayload ?: invalidEvent()
        if (correction.cash == null && correction.split == null) {
            invalidEvent()
        }
        correction.split?.let { validateSplitValues(it) }
    }

    private fun validateSplitValues(split: SplitPayload) {
        if (split.numerator > BigDecimal.ZERO && split.denominator > BigDecimal.ZERO) {
            return
        }
        invalidEvent()
    }

    private fun invalidEvent(): Nothing {
        throw StoxioException(PortfolioErrorCode.ERROR_INVALID_PORTFOLIO_EVENT)
    }

    private fun recordImpactIfDue(event: InstrumentEvent) {
        val today = clock.instant().atZone(ZoneOffset.UTC).toLocalDate()
        if (!event.effectiveDate.isAfter(today)) {
            instrumentEventImpactRecorder.recordImpacts(event)
        }
    }
}
