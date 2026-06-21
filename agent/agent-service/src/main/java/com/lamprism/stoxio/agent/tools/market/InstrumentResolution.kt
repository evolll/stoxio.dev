package com.lamprism.stoxio.agent.tools.market

import com.lamprism.stoxio.market.InstrumentId

/**
 * Outcome of parsing a canonical instrument id string into an [InstrumentId].
 *
 * Either [instrumentId] is set (the input resolved) or [error] is set (the input was rejected). This
 * lets a tool turn a rejected argument into a model readable error brief instead of throwing a 500 or
 * silently defaulting to the wrong market.
 *
 * @param instrumentId the resolved identifier when validation succeeded, otherwise null
 * @param error a model readable explanation when validation failed, otherwise null
 *
 * @author RollW
 */
data class InstrumentResolution(
    val instrumentId: InstrumentId?,
    val error: String?,
) {

    val isValid: Boolean
        get() = instrumentId != null

    companion object {

        @JvmStatic
        fun resolved(instrumentId: InstrumentId): InstrumentResolution =
            InstrumentResolution(instrumentId, null)

        @JvmStatic
        fun rejected(error: String): InstrumentResolution =
            InstrumentResolution(null, error)
    }
}
