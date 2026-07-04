package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.portfolio.event.persistence.InstrumentEventRepository
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Repository-backed due instrument event read model.
 *
 * @author RollW
 */
@Service
class DueInstrumentEventQueryImpl(
    private val instrumentEventRepository: InstrumentEventRepository,
) : DueInstrumentEventQuery {
    override fun dueOnOrBefore(date: LocalDate): List<InstrumentEvent> {
        return instrumentEventRepository.findDueOnOrBefore(date).map { it.toInstrumentEvent() }
    }
}
