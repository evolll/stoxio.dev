package com.lamprism.stoxio.market.fund.collector

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.network.health.SourceRequestContext

/**
 * Ordered upstream source for disclosed fund composition rows.
 *
 * @author RollW
 */
interface FundCompositionSource {

    val provider: String

    fun collect(id: InstrumentId, context: SourceRequestContext? = null): List<DisclosedFundConstituent>
}
