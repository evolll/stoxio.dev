package com.lamprism.stoxio.market.board.sync

import com.lamprism.stoxio.market.composition.CompositionQuality

/**
 * Full-market source for canonical board memberships.
 *
 * @author RollW
 */
interface BoardCompositionSource {

    val sourceName: String

    val provider: String

    val quality: CompositionQuality

    fun fetch(): List<BoardCompositionObservation>
}
