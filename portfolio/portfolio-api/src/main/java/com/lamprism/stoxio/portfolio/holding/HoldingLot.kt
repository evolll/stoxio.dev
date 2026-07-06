package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Active inventory batch for one user and instrument.
 *
 * @param userId the owning user
 * @param instrumentId the instrument that was acquired, in canonical TYPE.REGION.code form
 * @param acquiredDate the market date this lot entered the portfolio
 * @param quantity the remaining units in this lot
 * @param costPrice the lot cost per unit, denominated in [currency]
 * @param currency the instrument's native currency the cost price is denominated in
 *
 * @author RollW
 */
data class HoldingLot(
    val userId: Long,
    val instrumentId: InstrumentId,
    val acquiredDate: LocalDate,
    val quantity: BigDecimal,
    val costPrice: BigDecimal,
    val currency: String,
)
