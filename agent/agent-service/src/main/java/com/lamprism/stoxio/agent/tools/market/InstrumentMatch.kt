package com.lamprism.stoxio.agent.tools.market

/**
 * Terse instrument match returned by the resolve tool so the model can pick an instrument id before
 * calling quote or candle tools, instead of guessing the market label.
 *
 * @param id the canonical "TYPE.REGION.code" instrument id to pass to other tools
 * @param type the instrument type name
 * @param region the market region name
 * @param name the human-readable instrument name
 *
 * @author RollW
 */
data class InstrumentMatch(
    val id: String,
    val type: String,
    val region: String,
    val name: String,
)
