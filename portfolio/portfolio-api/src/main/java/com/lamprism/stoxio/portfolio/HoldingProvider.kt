package com.lamprism.stoxio.portfolio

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
     * [inputCurrency] specifies the denomination of [amount]; null means the instrument's native
     * currency.
     *
     * @return the affected holdings (created lot on buy, reduced lots on sell)
     */
    fun trade(
        userId: Long,
        instrumentId: InstrumentId,
        amount: BigDecimal,
        time: OffsetDateTime = OffsetDateTime.now(),
        inputCurrency: String? = null,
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
