package com.lamprism.stoxio.market.board.sync

import com.lamprism.stoxio.market.InstrumentId

/**
 * Complete current membership observation for one canonical board.
 *
 * @author RollW
 */
data class BoardCompositionObservation(
    val canonicalBoardCode: String,
    val constituents: List<InstrumentId>,
)
