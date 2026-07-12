package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.market.InstrumentId
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * Defers impact re-evaluation until the portfolio source transaction commits.
 *
 * @author RollW
 */
@Service
class InstrumentEventImpactDispatcher(
    private val eventPublisher: ApplicationEventPublisher,
) {

    @Transactional(propagation = Propagation.MANDATORY)
    fun requestForInstrument(instrumentId: InstrumentId) {
        eventPublisher.publishEvent(InstrumentEventImpactsByInstrumentRequestedEvent(instrumentId))
    }
}
