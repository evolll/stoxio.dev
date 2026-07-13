package com.lamprism.stoxio.portfolio.event.impact

import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

/**
 * Invalidates cached impact markers before an instrument's replacement impact pass starts.
 *
 * @author RollW
 */
@Component
class InstrumentEventImpactInvalidationListener(
    private val instrumentEventImpactTracker: InstrumentEventImpactTracker,
) {

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    fun onInstrumentImpactsInvalidated(event: InstrumentEventImpactsByInstrumentRequestedEvent) {
        instrumentEventImpactTracker.invalidateInstrument(event.instrumentId)
    }
}
