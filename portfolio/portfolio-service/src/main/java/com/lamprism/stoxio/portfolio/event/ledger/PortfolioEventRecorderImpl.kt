package com.lamprism.stoxio.portfolio.event.ledger

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.event.CashAdjustmentPayload
import com.lamprism.stoxio.portfolio.event.CorrectionPayload
import com.lamprism.stoxio.portfolio.event.InstrumentEvent
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import com.lamprism.stoxio.portfolio.event.PortfolioEventPayload
import com.lamprism.stoxio.portfolio.event.PortfolioEventType
import com.lamprism.stoxio.portfolio.event.QuantityAdjustmentPayload
import com.lamprism.stoxio.portfolio.event.impact.InstrumentEventImpactStaleException
import com.lamprism.stoxio.portfolio.event.persistence.InstrumentEventRepository
import com.lamprism.stoxio.portfolio.event.persistence.PortfolioEventEntity
import com.lamprism.stoxio.portfolio.event.persistence.PortfolioEventRepository
import com.lamprism.stoxio.portfolio.holding.availability.HoldablePolicy
import com.lamprism.stoxio.portfolio.holding.projection.HoldingLotProjectionGate
import com.lamprism.stoxio.portfolio.holding.projection.HoldingLotProjectionStaleException
import com.lamprism.stoxio.portfolio.projection.PortfolioSourceChangePublisher
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate

/**
 * Repository-backed writer for portfolio event facts.
 *
 * @author RollW
 */
@Service
class PortfolioEventRecorderImpl(
    private val portfolioEventRepository: PortfolioEventRepository,
    private val instrumentEventRepository: InstrumentEventRepository,
    private val portfolioQuantityTimeline: PortfolioQuantityTimeline,
    private val identifierGenerator: IdentifierGenerator,
    private val holdingLotProjectionGate: HoldingLotProjectionGate,
    private val portfolioSourceChangePublisher: PortfolioSourceChangePublisher,
    private val clock: Clock,
    private val transactionTemplate: TransactionTemplate,
) : PortfolioEventRecorder {
    override fun recordCashAdjustment(
        userId: Long,
        instrumentId: InstrumentId,
        eventDate: LocalDate,
        cash: Money,
    ): PortfolioEvent {
        return recordManualEvent(
            userId = userId,
            instrumentId = instrumentId,
            type = PortfolioEventType.CASH_ADJUSTMENT,
            eventDate = eventDate,
            payload = CashAdjustmentPayload(cash = cash),
        )
    }

    override fun recordQuantityAdjustment(
        userId: Long,
        instrumentId: InstrumentId,
        eventDate: LocalDate,
        quantityDelta: BigDecimal,
    ): PortfolioEvent {
        return recordManualEvent(
            userId = userId,
            instrumentId = instrumentId,
            type = PortfolioEventType.QUANTITY_ADJUSTMENT,
            eventDate = eventDate,
            payload = QuantityAdjustmentPayload(quantityDelta = quantityDelta),
        )
    }

    override fun recordManualCorrection(
        userId: Long,
        instrumentId: InstrumentId,
        eventDate: LocalDate,
        cash: Money?,
        quantityDelta: BigDecimal?,
    ): PortfolioEvent {
        return recordManualEvent(
            userId = userId,
            instrumentId = instrumentId,
            type = PortfolioEventType.CORRECTION,
            eventDate = eventDate,
            payload = CorrectionPayload(cash = cash, quantityDelta = quantityDelta),
        )
    }

    override fun recordFromInstrumentEvent(
        userId: Long,
        source: InstrumentEvent,
        payload: PortfolioEventPayload,
    ): PortfolioEvent {
        return reconcileFromInstrumentEvent(userId, source, payload)
            ?: error("Instrument event impact was removed instead of recorded.")
    }

    override fun reconcileFromInstrumentEvent(
        userId: Long,
        source: InstrumentEvent,
        payload: PortfolioEventPayload?,
    ): PortfolioEvent? = reconcileSourceImpact(userId, source, payload, null)

    override fun reconcileFromInstrumentEvent(
        userId: Long,
        source: InstrumentEvent,
        payload: PortfolioEventPayload?,
        expectedSourceVersion: Instant,
    ): PortfolioEvent? = reconcileSourceImpact(userId, source, payload, expectedSourceVersion)

    private fun reconcileSourceImpact(
        userId: Long,
        source: InstrumentEvent,
        payload: PortfolioEventPayload?,
        expectedSourceVersion: Instant?,
    ): PortfolioEvent? {
        val existing = portfolioEventRepository.findBySourceInstrumentEventAndUser(source.id, userId)
        val existingInstrumentId = existing?.instrumentId?.let { InstrumentId.parse(it) }
        if (existingInstrumentId != null && existingInstrumentId != source.instrumentId) {
            removeSourceImpact(userId, existingInstrumentId, source, expectedSourceVersion)
        }
        if (payload == null) {
            if (existingInstrumentId != null && existingInstrumentId == source.instrumentId) {
                removeSourceImpact(userId, source.instrumentId, source, expectedSourceVersion)
            }
            return null
        }
        return record(
            userId = userId,
            instrumentId = source.instrumentId,
            type = payload.type,
            eventDate = source.effectiveDate,
            source = source,
            payload = payload,
            expectedSourceVersion = expectedSourceVersion,
        )
    }

    private fun recordManualEvent(
        userId: Long,
        instrumentId: InstrumentId,
        type: PortfolioEventType,
        eventDate: LocalDate,
        payload: PortfolioEventPayload,
    ): PortfolioEvent {
        return mutate(
            userId = userId,
            instrumentId = instrumentId,
            validate = { validateManualEvent(userId, instrumentId, eventDate, type, payload) },
            reprocessInstrumentEvents = payload.quantityChange().signum() != 0,
        ) {
            SourceMutation(
                value = createEvent(
                    userId = userId,
                    instrumentId = instrumentId,
                    type = type,
                    eventDate = eventDate,
                    sourceInstrumentEventId = null,
                    payload = payload,
                ),
                changed = true,
            )
        }
    }

    private fun record(
        userId: Long,
        instrumentId: InstrumentId,
        type: PortfolioEventType,
        eventDate: LocalDate,
        source: InstrumentEvent,
        payload: PortfolioEventPayload,
        expectedSourceVersion: Instant?,
    ): PortfolioEvent {
        return mutate(
            userId = userId,
            instrumentId = instrumentId,
            validate = { validate(type, payload) },
            reprocessInstrumentEvents = payload.quantityChange().signum() != 0,
            expectedSourceVersion = expectedSourceVersion,
        ) {
            requireCurrentSource(source)
            val existing = portfolioEventRepository.findBySourceInstrumentEventAndUser(source.id, userId)
            if (existing != null) {
                if (existing.instrumentId != instrumentId.canonical) {
                    throw IllegalStateException("Source instrument event is linked to a different instrument.")
                }
                if (matches(existing, type, eventDate, payload)) {
                    SourceMutation(existing.toPortfolioEvent(), false)
                } else {
                    existing.type = type
                    existing.eventDate = eventDate
                    existing.payload = payload
                    SourceMutation(portfolioEventRepository.save(existing).toPortfolioEvent(), true)
                }
            } else {
                SourceMutation(
                    value = createEvent(
                        userId = userId,
                        instrumentId = instrumentId,
                        type = type,
                        eventDate = eventDate,
                        sourceInstrumentEventId = source.id,
                        payload = payload,
                    ),
                    changed = true,
                )
            }
        }
    }

    private fun removeSourceImpact(
        userId: Long,
        instrumentId: InstrumentId,
        source: InstrumentEvent,
        expectedSourceVersion: Instant?,
    ) {
        mutate(
            userId = userId,
            instrumentId = instrumentId,
            validate = {},
            reprocessInstrumentEvents = true,
            expectedSourceVersion = expectedSourceVersion,
        ) {
            requireCurrentSource(source)
            val existing = portfolioEventRepository.findBySourceInstrumentEventAndUser(source.id, userId)
            if (existing == null || existing.instrumentId != instrumentId.canonical) {
                SourceMutation(Unit, false)
            } else {
                portfolioEventRepository.delete(existing)
                SourceMutation(Unit, true)
            }
        }
    }

    private fun createEvent(
        userId: Long,
        instrumentId: InstrumentId,
        type: PortfolioEventType,
        eventDate: LocalDate,
        sourceInstrumentEventId: String?,
        payload: PortfolioEventPayload,
    ): PortfolioEvent {
        validate(type, payload)
        val entity = PortfolioEventEntity().apply {
            resourceId = identifierGenerator.nextId()
            this.userId = userId
            this.instrumentId = instrumentId.canonical
            this.type = type
            this.eventDate = eventDate
            this.sourceInstrumentEventId = sourceInstrumentEventId
            this.payload = payload
        }
        return portfolioEventRepository.save(entity).toPortfolioEvent()
    }

    private fun matches(
        existing: PortfolioEventEntity,
        type: PortfolioEventType,
        eventDate: LocalDate,
        payload: PortfolioEventPayload,
    ): Boolean =
        existing.type == type && existing.eventDate == eventDate && existing.payload == payload

    private fun requireCurrentSource(source: InstrumentEvent) {
        val current = instrumentEventRepository.findByResourceIdForUpdate(source.id)?.toInstrumentEvent()
        if (current != source) {
            throw InstrumentEventImpactStaleException(source.id)
        }
    }

    private fun <T> mutate(
        userId: Long,
        instrumentId: InstrumentId,
        validate: () -> Unit,
        reprocessInstrumentEvents: Boolean,
        expectedSourceVersion: Instant? = null,
        write: () -> SourceMutation<T>,
    ): T {
        val attempts = if (expectedSourceVersion == null) MAX_PROJECTION_RETRIES else 1
        repeat(attempts) {
            val sourceVersion = expectedSourceVersion ?: holdingLotProjectionGate.ensureCurrent(userId, instrumentId)
            validate()
            try {
                return transactionTemplate.execute {
                    holdingLotProjectionGate.lockForMutation(userId, instrumentId, sourceVersion)
                    val mutation = write()
                    if (mutation.changed) {
                        portfolioSourceChangePublisher.publish(userId, instrumentId, reprocessInstrumentEvents)
                    }
                    mutation.value
                } ?: error("Portfolio event transaction did not return a result.")
            } catch (_: HoldingLotProjectionStaleException) {
                if (expectedSourceVersion != null) {
                    throw HoldingLotProjectionStaleException(userId, instrumentId)
                }
                // A source mutation committed between validation and the projection lock.
            }
        }
        throw HoldingLotProjectionStaleException(userId, instrumentId)
    }

    private fun validateManualEvent(
        userId: Long,
        instrumentId: InstrumentId,
        eventDate: LocalDate,
        type: PortfolioEventType,
        payload: PortfolioEventPayload,
    ) {
        requireHoldable(instrumentId)
        validateEventDate(eventDate)
        validate(type, payload)
        validateQuantityTimeline(userId, instrumentId, eventDate, payload)
    }

    private fun requireHoldable(instrumentId: InstrumentId) {
        if (!HoldablePolicy.isHoldable(instrumentId.type)) {
            throw StoxioException(PortfolioErrorCode.ERROR_INSTRUMENT_NOT_HOLDABLE)
        }
    }

    private fun validateEventDate(eventDate: LocalDate) {
        val today = clock.instant().atZone(ZoneOffset.UTC).toLocalDate()
        if (eventDate.isAfter(today)) {
            invalidEvent()
        }
    }

    private fun validate(type: PortfolioEventType, payload: PortfolioEventPayload) {
        if (payload.type != type || !payload.isValid()) {
            throw StoxioException(PortfolioErrorCode.ERROR_INVALID_PORTFOLIO_EVENT)
        }
    }

    private fun validateQuantityTimeline(
        userId: Long,
        instrumentId: InstrumentId,
        eventDate: LocalDate,
        payload: PortfolioEventPayload,
    ) {
        val quantityDelta = payload.quantityChange()
        if (quantityDelta.signum() == 0) {
            return
        }
        if (!portfolioQuantityTimeline.remainsNonNegative(userId, instrumentId, eventDate, quantityDelta)) {
            throw StoxioException(PortfolioErrorCode.ERROR_INSUFFICIENT_QUANTITY)
        }
    }

    private fun invalidEvent(): Nothing {
        throw StoxioException(PortfolioErrorCode.ERROR_INVALID_PORTFOLIO_EVENT)
    }

    companion object {
        private const val MAX_PROJECTION_RETRIES = 3
    }

    private data class SourceMutation<T>(
        val value: T,
        val changed: Boolean,
    )
}
