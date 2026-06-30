package com.lamprism.stoxio.market.profile

import java.math.BigDecimal

/**
 * Exchange or contract facts that affect notional and quantity.
 *
 * @author RollW
 */
data class InstrumentContractSpec(
    val lotSize: BigDecimal? = null,
    val priceTick: BigDecimal? = null,
    val contractMultiplier: BigDecimal? = null,
)
