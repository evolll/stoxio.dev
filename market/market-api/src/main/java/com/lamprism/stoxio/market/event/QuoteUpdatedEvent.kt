package com.lamprism.stoxio.market.event

import com.lamprism.stoxio.market.quote.Quote

/**
 * Published when a fresh [Quote] has just been stored for an instrument. The only event source the
 * scheduled-task engine listens to for price-cross triggers: a listener checks the cheap predicate
 * (latest price vs threshold) only for the instrument that just updated, so no polling is needed.
 *
 * Carries the full [quote] so a listener has the price, change, and timestamp without a re-read.
 * [instrumentId] is the canonical id (TYPE.REGION.code), the same routing key a price-alert task is
 * stored under.
 *
 * @author RollW
 */
data class QuoteUpdatedEvent(
    val instrumentId: String,
    val quote: Quote,
)
