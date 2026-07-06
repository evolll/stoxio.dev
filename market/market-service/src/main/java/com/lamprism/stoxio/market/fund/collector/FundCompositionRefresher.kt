package com.lamprism.stoxio.market.fund.collector

import com.lamprism.stoxio.market.InstrumentId

/**
 * Refreshes disclosed fund compositions into the shared composition archive.
 *
 * @author RollW
 */
interface FundCompositionRefresher {

    /**
     * Stores available composition disclosures for the fund [id].
     */
    fun refresh(id: InstrumentId)
}
