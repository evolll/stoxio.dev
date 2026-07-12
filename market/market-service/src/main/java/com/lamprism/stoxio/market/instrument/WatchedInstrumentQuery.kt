package com.lamprism.stoxio.market.instrument

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest

/**
 * Reads instruments selected for scheduled market collection.
 *
 * @author RollW
 */
interface WatchedInstrumentQuery {

    fun watchedIds(pageRequest: PageRequest): Page<InstrumentId>

    fun watchedIds(types: Collection<InstrumentType>, pageRequest: PageRequest): Page<InstrumentId>
}
