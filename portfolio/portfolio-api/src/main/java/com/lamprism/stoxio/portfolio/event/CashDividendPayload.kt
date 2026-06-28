package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.common.Money

/**
 * Per-unit cash dividend payload for an instrument event.
 *
 * @author RollW
 */
data class CashDividendPayload(
    override val type: InstrumentEventType = InstrumentEventType.CASH_DIVIDEND,
    val cash: Money,
) : InstrumentEventPayload
