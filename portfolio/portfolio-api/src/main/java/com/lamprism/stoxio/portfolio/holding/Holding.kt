package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal

/**
 * Current position snapshot for one user and instrument.
 *
 * @param id the unique holding identifier
 * @param userId the owning user
 * @param instrumentId the instrument that was bought, in canonical TYPE.REGION.code form
 * @param quantity the number of units currently held
 * @param costPrice the weighted average cost per unit, denominated in [currency]
 * @param currency the instrument's native currency the cost price is denominated in
 *
 * @author RollW
 */
data class Holding(
    val id: String,
    val userId: Long,
    val instrumentId: InstrumentId,
    val quantity: BigDecimal,
    val costPrice: BigDecimal,
    val currency: String,
)
