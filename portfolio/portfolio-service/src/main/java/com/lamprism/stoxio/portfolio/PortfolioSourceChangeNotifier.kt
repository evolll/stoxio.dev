package com.lamprism.stoxio.portfolio

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlRefresher
import com.lamprism.stoxio.portfolio.event.InstrumentEventImpactDispatcher
import com.lamprism.stoxio.portfolio.holding.HoldingLotProjectionGate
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
class PortfolioSourceChangeNotifier(
    private val holdingLotProjectionGate: HoldingLotProjectionGate,
    private val instrumentEventImpactDispatcher: InstrumentEventImpactDispatcher,
    private val dailyPnlRefresher: DailyPnlRefresher,
) {
    @Transactional(propagation = Propagation.MANDATORY)
    fun publish(userId: Long, instrumentId: InstrumentId, reprocessInstrumentEvents: Boolean) {
        holdingLotProjectionGate.markSourceChanged(userId, instrumentId)
        if (reprocessInstrumentEvents) {
            instrumentEventImpactDispatcher.requestForInstrument(instrumentId)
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
