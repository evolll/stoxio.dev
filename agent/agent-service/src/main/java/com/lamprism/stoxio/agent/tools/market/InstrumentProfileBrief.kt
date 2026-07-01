package com.lamprism.stoxio.agent.tools.market

import com.lamprism.stoxio.market.profile.InstrumentProfilePayload

/**
 * Effective instrument profile returned to the advisor.
 *
 * @author RollW
 */
data class InstrumentProfileBrief(
    val instrumentId: String,
    val profileType: String,
    val effectiveDate: String,
    val payload: InstrumentProfilePayload,
)
