package com.lamprism.stoxio.portfolio.event.impact

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.projection.CoalescingRequestProcessor
import java.time.Clock
import java.time.ZoneOffset
import org.slf4j.LoggerFactory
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
class InstrumentEventImpactReprocessingListener(
    private val instrumentEventImpactProcessor: InstrumentEventImpactProcessor,
    private val clock: Clock,
) {

    private val logger = LoggerFactory.getLogger(InstrumentEventImpactReprocessingListener::class.java)
    private val reprocessRequests = CoalescingRequestProcessor<String>()

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async
    fun onImpactRequested(event: InstrumentEventImpactRequestedEvent) {
        reprocessInstrument(event.instrumentEvent.instrumentId)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async
    fun onInstrumentImpactsRequested(event: InstrumentEventImpactsByInstrumentRequestedEvent) {
        reprocessInstrument(event.instrumentId)
    }

    private fun reprocessInstrument(instrumentId: InstrumentId) {
        runCatching {
            reprocessRequests.process(instrumentId.canonical) {
                val today = clock.instant().atZone(ZoneOffset.UTC).toLocalDate()
                instrumentEventImpactProcessor.processDueForInstrument(instrumentId, today)
            }
        }.onFailure { cause ->
            logger.warn("Failed to re-evaluate instrument events for {}", instrumentId.canonical, cause)
        }
    }
}
