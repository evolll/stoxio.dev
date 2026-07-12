package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.market.InstrumentId
import java.time.Clock
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import org.slf4j.LoggerFactory
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

/**
 * Records portfolio impacts only after the source instrument event commits.
 *
 * @author RollW
 */
@Component
class InstrumentEventImpactListener(
    private val instrumentEventImpactProcessor: InstrumentEventImpactProcessor,
    private val instrumentEventImpactTracker: InstrumentEventImpactTracker,
    private val clock: Clock,
) {

    private val logger = LoggerFactory.getLogger(InstrumentEventImpactListener::class.java)
    private val reprocessStates = ConcurrentHashMap<String, ReprocessState>()

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async
    fun onImpactRequested(event: InstrumentEventImpactRequestedEvent) {
        reprocessInstrument(event.instrumentEvent.instrumentId)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    fun onInstrumentImpactsInvalidated(event: InstrumentEventImpactsByInstrumentRequestedEvent) {
        instrumentEventImpactTracker.invalidateInstrument(event.instrumentId)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async
    fun onInstrumentImpactsRequested(event: InstrumentEventImpactsByInstrumentRequestedEvent) {
        reprocessInstrument(event.instrumentId)
    }

    private fun reprocessInstrument(instrumentId: InstrumentId) {
        val state = reprocessStates.computeIfAbsent(instrumentId.canonical) { ReprocessState() }
        if (!beginReprocessing(state)) {
            return
        }
        runCatching {
            reprocessUntilCurrent(instrumentId, state)
        }.onFailure { cause ->
            completeAfterFailure(instrumentId, state)
            logger.warn("Failed to re-evaluate instrument events for {}", instrumentId.canonical, cause)
        }
    }

    private fun beginReprocessing(state: ReprocessState): Boolean = synchronized(state) {
        state.requestedVersion++
        if (state.running) {
            return@synchronized false
        }
        state.running = true
        true
    }

    private fun reprocessUntilCurrent(
        instrumentId: InstrumentId,
        state: ReprocessState,
    ) {
        while (true) {
            val requestedVersion = synchronized(state) { state.requestedVersion }
            val today = clock.instant().atZone(ZoneOffset.UTC).toLocalDate()
            instrumentEventImpactProcessor.processDueForInstrument(instrumentId, today)
            val requiresAnotherPass = synchronized(state) {
                if (state.requestedVersion > requestedVersion) {
                    true
                } else {
                    state.running = false
                    reprocessStates.remove(instrumentId.canonical, state)
                    false
                }
            }
            if (!requiresAnotherPass) {
                return
            }
        }
    }

    private fun completeAfterFailure(
        instrumentId: InstrumentId,
        state: ReprocessState,
    ) {
        synchronized(state) {
            state.running = false
            reprocessStates.remove(instrumentId.canonical, state)
        }
    }

    private class ReprocessState {
        var requestedVersion: Long = 0L
        var running: Boolean = false
    }
}
