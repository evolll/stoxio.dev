package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.common.Money

/**
 * Correction payload for an instrument event.
 *
 * @author RollW
 */
data class InstrumentCorrectionPayload(
    override val type: InstrumentEventType = InstrumentEventType.CORRECTION,
    val cash: Money? = null,
    val split: SplitPayload? = null,
) : InstrumentEventPayload
