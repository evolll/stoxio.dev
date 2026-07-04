package com.lamprism.stoxio.market.fund.collect

import com.lamprism.stoxio.market.InstrumentId

/**
 * Collects disclosed fund holdings into the fund_holding table.
 *
 * @author RollW
 */
interface FundHoldingCollectionService {

    /**
     * Stores available holding disclosures for the fund [id].
     */
    fun collect(id: InstrumentId)
}
