package com.lamprism.stoxio.market.candle.persistence

import com.lamprism.stoxio.market.candle.CandlePeriod

/**
 * Central policy for which candle periods are persisted.
 *
 * @author RollW
 */
object CandleStoragePolicy {

    fun shouldPersist(period: CandlePeriod): Boolean {
        return period == CandlePeriod.MIN_60 || period == CandlePeriod.DAILY
    }
}
