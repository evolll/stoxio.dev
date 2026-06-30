package com.lamprism.stoxio.market.profile.collection

/**
 * Periodically collects profile facts for watched instruments.
 *
 * @author RollW
 */
interface InstrumentProfileCollectScheduler {
    fun collect()
}
