package com.lamprism.stoxio.portfolio.holding

import java.util.concurrent.ConcurrentHashMap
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
    private val refreshStates = ConcurrentHashMap<HoldingLotProjectionTarget, RefreshState>()

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async
    fun onRefreshRequested(event: HoldingLotRefreshRequestedEvent) {
        val target = HoldingLotProjectionTarget(event.userId, event.instrumentId)
        val state = refreshStates.computeIfAbsent(target) { RefreshState() }
        if (!beginRefresh(state)) {
            return
        }
        runCatching { refreshUntilCurrent(target, state) }
            .onFailure { cause ->
                completeAfterFailure(target, state)
                logger.warn(
                    "Failed to refresh holding lots for user {} and {}",
                    event.userId,
                    event.instrumentId.canonical,
                    cause,
                )
            }
    }

    private fun beginRefresh(state: RefreshState): Boolean = synchronized(state) {
        state.requestedVersion++
        if (state.running) {
            return@synchronized false
        }
        state.running = true
        true
    }

    private fun refreshUntilCurrent(target: HoldingLotProjectionTarget, state: RefreshState) {
        while (true) {
            val requestedVersion = synchronized(state) { state.requestedVersion }
            holdingLotRefresher.refresh(target.userId, target.instrumentId)
            val requiresAnotherPass = synchronized(state) {
                if (state.requestedVersion > requestedVersion) {
                    true
                } else {
                    state.running = false
                    refreshStates.remove(target, state)
                    false
                }
            }
            if (!requiresAnotherPass) {
                return
            }
        }
    }

    private fun completeAfterFailure(target: HoldingLotProjectionTarget, state: RefreshState) {
        synchronized(state) {
            state.running = false
            refreshStates.remove(target, state)
        }
    }

    private class RefreshState {
        var requestedVersion: Long = 0L
        var running: Boolean = false
    }
}
