package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.instrument.InstrumentRegistry
import com.lamprism.stoxio.market.instrument.InstrumentWatchlist
import org.springframework.stereotype.Service

/**
 * Registers instruments bought through portfolio trades in the watchlist.
 *
 * @author RollW
 */
@Service
class InstrumentWatchCollector(
    private val instrumentRegistry: InstrumentRegistry,
    private val instrumentWatchlist: InstrumentWatchlist,
) {
    fun collect(instrumentId: InstrumentId) {
        runCatching {
            val name = instrumentRegistry.register(instrumentId)?.name?.takeIf { it.isNotBlank() } ?: instrumentId.code
            instrumentWatchlist.markWatched(instrumentId, name)
        }
    }
}
