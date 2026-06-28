package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlRefresher
import com.lamprism.stoxio.portfolio.event.persistence.PortfolioEventEntity
import com.lamprism.stoxio.portfolio.event.persistence.PortfolioEventRepository
import com.lamprism.stoxio.portfolio.holding.HoldingSnapshotRefresher
import java.math.BigDecimal
import java.time.LocalDate
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager

/**
 * Repository-backed writer for portfolio events projected from instrument events.
 *
 * @author RollW
 */
@Service
class PortfolioEventRecorderImpl(
    private val portfolioEventRepository: PortfolioEventRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val dailyPnlRefresher: DailyPnlRefresher,
    private val holdingSnapshotRefresher: HoldingSnapshotRefresher,
) : PortfolioEventRecorder {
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
}
