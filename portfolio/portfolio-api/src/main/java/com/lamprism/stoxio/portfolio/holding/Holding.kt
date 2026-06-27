package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import java.time.LocalDate

/**
 * A user's virtual buy record (lot) for one instrument: how many units were bought, at what price,
 * and when. Each add creates a distinct lot; selling consumes lots in FIFO order.
 *
 * @param id the unique holding identifier
 * @param userId the owning user
 * @param instrumentId the instrument that was bought, in canonical TYPE.REGION.code form
 * @param quantity the number of units currently held (decreases on sell)
 * @param costPrice the price paid per unit, denominated in [currency]
 * @param currency the instrument's native currency the cost price is denominated in
 * @param buyDate the date the purchase was made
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
    val buyDate: LocalDate,
)
