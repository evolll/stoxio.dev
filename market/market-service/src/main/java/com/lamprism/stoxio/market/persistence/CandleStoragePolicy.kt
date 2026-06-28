package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.market.CandlePeriod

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
