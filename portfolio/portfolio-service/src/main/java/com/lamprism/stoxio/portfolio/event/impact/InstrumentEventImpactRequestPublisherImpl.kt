package com.lamprism.stoxio.portfolio.event.impact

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
class InstrumentEventImpactRequestPublisherImpl(
    private val eventPublisher: ApplicationEventPublisher,
) : InstrumentEventImpactRequestPublisher {

    @Transactional(propagation = Propagation.MANDATORY)
    override fun requestForInstrument(instrumentId: InstrumentId) {
        eventPublisher.publishEvent(InstrumentEventImpactsByInstrumentRequestedEvent(instrumentId))
    }
}
