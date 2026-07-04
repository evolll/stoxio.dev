package com.lamprism.stoxio.market.fund.collect

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.fund.FundHolding

/**
 * Ordered upstream collector for disclosed fund holdings.
 *
 * @author RollW
 */
interface FundHoldingCollector {

    val sourceName: String

    fun collect(id: InstrumentId): List<FundHolding>
}
