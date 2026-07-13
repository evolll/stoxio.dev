package com.lamprism.stoxio.portfolio.holding.projection

import com.lamprism.stoxio.portfolio.projection.CoalescingRequestProcessor
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

/**
 * Rebuilds materialized lots only after their source facts are durable.
 *
 * @author RollW
 */
@Component
class HoldingLotRefreshListener(
    private val holdingLotRefresher: HoldingLotRefresher,
) {

    private val logger = LoggerFactory.getLogger(HoldingLotRefreshListener::class.java)
    private val refreshRequests = CoalescingRequestProcessor<HoldingLotProjectionTarget>()

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async
    fun onRefreshRequested(event: HoldingLotRefreshRequestedEvent) {
        val target = HoldingLotProjectionTarget(event.userId, event.instrumentId)
        runCatching {
            refreshRequests.process(target) {
                holdingLotRefresher.refresh(target.userId, target.instrumentId)
            }
        }
            .onFailure { cause ->
                logger.warn(
                    "Failed to refresh holding lots for user {} and {}",
                    event.userId,
                    event.instrumentId.canonical,
                    cause,
                )
            }
    }

}
