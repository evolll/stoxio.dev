package com.lamprism.stoxio.portfolio.event

import java.math.BigDecimal

/**
 * Split ratio payload for an instrument event.
 *
 * @author RollW
 */
data class SplitPayload(
    override val type: InstrumentEventType,
    val numerator: BigDecimal,
    val denominator: BigDecimal,
) : InstrumentEventPayload
