package com.lamprism.stoxio.market.profile.collector

/**
 * Periodically collects profile facts for watched instruments.
 *
 * @author RollW
 */
interface InstrumentProfileCollectScheduler {
    fun collect()
}
