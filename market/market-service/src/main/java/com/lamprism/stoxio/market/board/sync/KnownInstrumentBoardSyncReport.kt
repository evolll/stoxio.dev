package com.lamprism.stoxio.market.board.sync

/**
 * Summary of canonical board synchronization for known instruments.
 *
 * @author RollW
 */
data class KnownInstrumentBoardSyncReport(
    val instrumentCount: Int,
    val membershipCount: Int,
)
