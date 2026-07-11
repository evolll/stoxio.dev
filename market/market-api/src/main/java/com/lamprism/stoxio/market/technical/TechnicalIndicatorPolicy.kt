package com.lamprism.stoxio.market.technical

/**
 * Fixed indicator parameters shared by every technical analysis consumer.
 *
 * @author RollW
 */
object TechnicalIndicatorPolicy {
    val movingAveragePeriods: List<Int> = listOf(5, 10, 20, 60)
    val exponentialMovingAveragePeriods: List<Int> = listOf(5, 10, 20, 60)
    val rsiPeriods: List<Int> = listOf(6, 14, 24)
    const val macdShortPeriod: Int = 12
    const val macdLongPeriod: Int = 26
    const val macdSignalPeriod: Int = 9
    const val kdjPeriod: Int = 9
    const val bollingerPeriod: Int = 20
    const val bollingerDeviationMultiplier: Int = 2
    const val minimumCandles: Int = 60
}
