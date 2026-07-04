package com.lamprism.stoxio.market.instrument

import com.lamprism.stoxio.market.InstrumentId
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest

/**
 * Reads instruments selected for scheduled market collection.
 *
 * @author RollW
 */
interface WatchedInstrumentQuery {

    fun watchedIds(pageRequest: PageRequest): Page<InstrumentId>
}
