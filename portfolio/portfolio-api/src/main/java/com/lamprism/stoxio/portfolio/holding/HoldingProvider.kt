package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import java.time.OffsetDateTime

/**
 * Manages a user's virtual holdings. All external operations use the canonical instrument id;
 * internal lot ids are an implementation detail never exposed to callers.
 *
 * @author RollW
 */
interface HoldingProvider {

    /**
     * Unified trade. Positive [amount] = buy (creates a lot), negative = sell (consumes lots FIFO).
     *
     * The unit price is resolved from market data at [time]; [manualPrice] overrides when provided.
     * [amount] carries both the signed cash amount and the entered currency.
     *
     * @return the affected holdings (created lot on buy, reduced lots on sell)
     */
    fun trade(
        userId: Long,
        instrumentId: InstrumentId,
        amount: Money,
        time: OffsetDateTime = OffsetDateTime.now(),
        manualPrice: BigDecimal? = null,
    ): List<Holding>

    /**
     * Removes all lots for [instrumentId] owned by [userId].
     */
    fun remove(userId: Long, instrumentId: InstrumentId)

    /**
     * Returns every active holding (quantity > 0) owned by [userId].
     */
    fun listHoldings(userId: Long): List<Holding>
}
