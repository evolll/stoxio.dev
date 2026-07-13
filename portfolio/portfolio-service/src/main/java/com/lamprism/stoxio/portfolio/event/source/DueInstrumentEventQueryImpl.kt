package com.lamprism.stoxio.portfolio.event.source

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.InstrumentEvent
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
    override fun dueBatchOnOrBefore(
        date: LocalDate,
        after: InstrumentEvent?,
        limit: Int,
    ): List<InstrumentEvent> {
        return instrumentEventRepository.findDueBatch(
            date = date,
            afterEffectiveDate = after?.effectiveDate,
            afterCreatedAt = after?.createdAt,
            afterResourceId = after?.id,
            limit = limit,
        ).map { entity -> entity.toInstrumentEvent() }
    }

    override fun dueBatchByInstrument(
        instrumentId: InstrumentId,
        date: LocalDate,
        after: InstrumentEvent?,
        limit: Int,
    ): List<InstrumentEvent> = instrumentEventRepository.findDueByInstrumentBatch(
        instrumentId,
        date,
        after,
        limit,
    ).map { entity -> entity.toInstrumentEvent() }
}
