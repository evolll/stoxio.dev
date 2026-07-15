package com.lamprism.stoxio.market.board.sync

/**
 * Summary of one complete board membership synchronization.
 *
 * @author RollW
 */
data class BoardCompositionSyncReport(
    val sourceName: String,
    val boardCount: Int,
    val membershipCount: Int,
)
