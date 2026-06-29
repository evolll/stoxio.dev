package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlRefresher
import com.lamprism.stoxio.portfolio.event.persistence.PortfolioEventEntity
import com.lamprism.stoxio.portfolio.event.persistence.PortfolioEventRepository
import com.lamprism.stoxio.portfolio.holding.HoldablePolicy
import com.lamprism.stoxio.portfolio.holding.HoldingSnapshotRefresher
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import com.lamprism.stoxio.portfolio.trade.TradeSide
import com.lamprism.stoxio.portfolio.trade.persistence.TradeRepository
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager

/**
 * Repository-backed writer for portfolio event facts.
 *
 * @author RollW
 */
@Service
class PortfolioEventRecorderImpl(
    private val portfolioEventRepository: PortfolioEventRepository,
    private val tradeRepository: TradeRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val dailyPnlRefresher: DailyPnlRefresher,
    private val holdingSnapshotRefresher: HoldingSnapshotRefresher,
    private val tradeDateResolver: TradeDateResolver,
    private val clock: Clock,
) : PortfolioEventRecorder {
    @Transactional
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

    @Transactional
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

    @Transactional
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

    @Transactional
    override fun recordFromInstrumentEvent(
        userId: Long,
        source: InstrumentEvent,
        payload: PortfolioEventPayload,
    ): PortfolioEvent {
        return record(
            userId = userId,
            instrumentId = source.instrumentId,
            type = payload.type,
            eventDate = source.effectiveDate,
            sourceInstrumentEventId = source.id,
            payload = payload,
        )
    }

    private fun recordManualEvent(
        userId: Long,
        instrumentId: InstrumentId,
        type: PortfolioEventType,
        eventDate: LocalDate,
        payload: PortfolioEventPayload,
    ): PortfolioEvent {
        validateManualEvent(userId, instrumentId, eventDate, type, payload)
        val event = createEvent(
            userId = userId,
            instrumentId = instrumentId,
            type = type,
            eventDate = eventDate,
            sourceInstrumentEventId = null,
            payload = payload,
        )
        holdingSnapshotRefresher.refresh(userId, instrumentId)
        refreshDailyPnlAfterCommit(userId)
        return event
    }

    private fun record(
        userId: Long,
        instrumentId: InstrumentId,
        type: PortfolioEventType,
        eventDate: LocalDate,
        sourceInstrumentEventId: String,
        payload: PortfolioEventPayload,
    ): PortfolioEvent {
        validate(type, payload)
        val existing = existingBySource(userId, sourceInstrumentEventId)
        if (existing != null) {
            return existing
        }
        val entity = PortfolioEventEntity().apply {
            resourceId = identifierGenerator.nextId()
            this.userId = userId
            this.instrumentId = instrumentId.canonical
            this.type = type
            this.eventDate = eventDate
            this.sourceInstrumentEventId = sourceInstrumentEventId
            this.payload = payload
        }
        val event = save(entity, userId, sourceInstrumentEventId)
        holdingSnapshotRefresher.refresh(userId, instrumentId)
        refreshDailyPnlAfterCommit(userId)
        return event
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

    private fun save(
        entity: PortfolioEventEntity,
        userId: Long,
        sourceInstrumentEventId: String,
    ): PortfolioEvent {
        return runCatching { portfolioEventRepository.savePortfolioEvent(entity).toPortfolioEvent() }
            .getOrElse { cause ->
                if (cause !is DataIntegrityViolationException) {
                    throw cause
                }
                existingBySource(userId, sourceInstrumentEventId) ?: throw cause
            }
    }

    private fun existingBySource(userId: Long, sourceInstrumentEventId: String): PortfolioEvent? {
        return portfolioEventRepository.findBySourceInstrumentEventAndUser(sourceInstrumentEventId, userId)
            ?.toPortfolioEvent()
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
        if (payload.type != type) {
            throw StoxioException(PortfolioErrorCode.ERROR_INVALID_PORTFOLIO_EVENT)
        }
        when (type) {
            PortfolioEventType.CASH_ADJUSTMENT -> validateCashAdjustment(payload)
            PortfolioEventType.QUANTITY_ADJUSTMENT -> validateQuantityAdjustment(payload)
            PortfolioEventType.CORRECTION -> validateCorrection(payload)
        }
    }

    private fun validateCashAdjustment(payload: PortfolioEventPayload) {
        val adjustment = payload as? CashAdjustmentPayload ?: invalidEvent()
        if (adjustment.cash.isZero()) {
            invalidEvent()
        }
    }

    private fun validateQuantityAdjustment(payload: PortfolioEventPayload) {
        val adjustment = payload as? QuantityAdjustmentPayload ?: invalidEvent()
        if (adjustment.quantityDelta.compareTo(BigDecimal.ZERO) == 0) {
            invalidEvent()
        }
    }

    private fun validateCorrection(payload: PortfolioEventPayload) {
        val correction = payload as? CorrectionPayload ?: invalidEvent()
        if (hasCashEffect(correction.cash) || hasQuantityEffect(correction.quantityDelta)) {
            return
        }
        invalidEvent()
    }

    private fun hasCashEffect(cash: Money?): Boolean {
        return cash != null && !cash.isZero()
    }

    private fun hasQuantityEffect(quantityDelta: BigDecimal?): Boolean {
        return quantityDelta != null && quantityDelta.compareTo(BigDecimal.ZERO) != 0
    }

    private fun validateQuantityTimeline(
        userId: Long,
        instrumentId: InstrumentId,
        eventDate: LocalDate,
        payload: PortfolioEventPayload,
    ) {
        val quantityDelta = quantityDeltaOf(payload) ?: return
        val actions = quantityActions(userId, instrumentId)
        val newAction = QuantityAction(eventDate, EVENT_PRIORITY, quantityDelta)
        if (!remainsNonNegative(actions, newAction)) {
            throw StoxioException(PortfolioErrorCode.ERROR_INSUFFICIENT_QUANTITY)
        }
    }

    private fun remainsNonNegative(existingActions: List<QuantityAction>, newAction: QuantityAction): Boolean {
        val actions = ArrayList<QuantityAction>(existingActions.size + 1)
        actions.addAll(existingActions)
        actions.add(newAction)
        actions.sortWith(compareBy<QuantityAction> { it.date }.thenBy { it.priority })
        var quantity = BigDecimal.ZERO
        for (action in actions) {
            quantity = quantity.add(action.quantityDelta)
            if (quantity.signum() < 0) {
                return false
            }
        }
        return true
    }

    private fun quantityActions(userId: Long, instrumentId: InstrumentId): MutableList<QuantityAction> {
        val actions = ArrayList<QuantityAction>()
        tradeRepository.findSettledByUserAndInstrument(userId, instrumentId)
            .mapTo(actions) { trade ->
                val quantity = trade.quantity ?: BigDecimal.ZERO
                val signedQuantity = if (trade.side == TradeSide.SELL) {
                    quantity.negate()
                } else {
                    quantity
                }
                QuantityAction(tradeDateResolver.resolve(instrumentId, trade.tradedAt), TRADE_PRIORITY, signedQuantity)
            }
        portfolioEventRepository.findByUser(userId, instrumentId)
            .mapTo(actions) { event ->
                val quantityDelta = quantityDeltaOf(event.payload ?: invalidEvent()) ?: BigDecimal.ZERO
                QuantityAction(event.eventDate, EVENT_PRIORITY, quantityDelta)
            }
        return actions
    }

    private fun quantityDeltaOf(payload: PortfolioEventPayload): BigDecimal? {
        if (payload is QuantityAdjustmentPayload) {
            return payload.quantityDelta
        }
        if (payload is CorrectionPayload) {
            return payload.quantityDelta
        }
        return null
    }

    private fun invalidEvent(): Nothing {
        throw StoxioException(PortfolioErrorCode.ERROR_INVALID_PORTFOLIO_EVENT)
    }

    private fun refreshDailyPnlAfterCommit(userId: Long) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            dailyPnlRefresher.refresh(userId)
            return
        }
        TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
            override fun afterCommit() {
                dailyPnlRefresher.refresh(userId)
            }
        })
    }

    companion object {
        private const val EVENT_PRIORITY = 0
        private const val TRADE_PRIORITY = 1
    }
}
