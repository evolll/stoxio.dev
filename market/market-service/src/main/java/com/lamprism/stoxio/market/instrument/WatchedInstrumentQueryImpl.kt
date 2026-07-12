package com.lamprism.stoxio.market.instrument

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.instrument.persistence.InstrumentRepository
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Component

/**
 * Repository-backed watched instrument query.
 *
 * @author RollW
 */
@Component
class WatchedInstrumentQueryImpl(
    private val instrumentRepository: InstrumentRepository,
) : WatchedInstrumentQuery {

    override fun watchedIds(pageRequest: PageRequest): Page<InstrumentId> {
        return instrumentRepository.findWatchedPaged(pageRequest).map { entity -> entity.code }
    }

    override fun watchedIds(types: Collection<InstrumentType>, pageRequest: PageRequest): Page<InstrumentId> {
        return instrumentRepository.findWatchedByTypesPaged(types, pageRequest).map { entity -> entity.code }
    }
}
