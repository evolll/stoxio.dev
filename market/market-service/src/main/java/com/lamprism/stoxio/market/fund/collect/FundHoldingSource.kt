package com.lamprism.stoxio.market.fund.collect

import com.lamprism.stoxio.market.FundHolding
import com.lamprism.stoxio.market.InstrumentId

/**
 * Ordered upstream source for disclosed fund holdings.
 *
 * @author RollW
 */
interface FundHoldingSource {

    val sourceName: String

    fun collect(id: InstrumentId): List<FundHolding>
}
