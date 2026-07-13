package com.lamprism.stoxio.portfolio.projection

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlRefresher
import com.lamprism.stoxio.portfolio.event.impact.InstrumentEventImpactRequestPublisher
import com.lamprism.stoxio.portfolio.holding.projection.HoldingLotProjectionGate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager

/**
 * Notifies portfolio projections after a source fact changes in a transaction.
 *
 * @author RollW
 */
@Service
class PortfolioSourceChangePublisherImpl(
    private val holdingLotProjectionGate: HoldingLotProjectionGate,
    private val instrumentEventImpactRequestPublisher: InstrumentEventImpactRequestPublisher,
    private val dailyPnlRefresher: DailyPnlRefresher,
) : PortfolioSourceChangePublisher {
    @Transactional(propagation = Propagation.MANDATORY)
    override fun publish(userId: Long, instrumentId: InstrumentId, reprocessInstrumentEvents: Boolean) {
        holdingLotProjectionGate.markSourceChanged(userId, instrumentId)
        if (reprocessInstrumentEvents) {
            instrumentEventImpactRequestPublisher.requestForInstrument(instrumentId)
        }
        refreshDailyPnlAfterCommit(userId)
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
