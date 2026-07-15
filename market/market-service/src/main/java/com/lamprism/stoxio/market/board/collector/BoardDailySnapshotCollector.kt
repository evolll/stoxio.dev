package com.lamprism.stoxio.market.board.collector

import java.time.LocalDate

/**
 * Collects a provider's complete board quote snapshot in one request.
 *
 * @author RollW
 */
interface BoardDailySnapshotCollector {

    val provider: String

    fun fetch(date: LocalDate): List<BoardDailySnapshot>
}
