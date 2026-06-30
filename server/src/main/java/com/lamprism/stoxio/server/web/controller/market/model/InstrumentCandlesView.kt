package com.lamprism.stoxio.server.web.controller.market.model

/**
 * Candles for one instrument inside the candles collection resource.
 *
 * @author RollW
 */
data class InstrumentCandlesView(
    val instrumentId: String,
    val candles: List<CandleView>,
)
