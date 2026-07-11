package com.lamprism.stoxio.agent.tools.market

/**
 * One adjusted daily closing price returned for an explicitly requested date.
 *
 * @author RollW
 */
data class HistoricalClose(
    val instrumentId: String,
    val date: String,
    val close: String,
)
