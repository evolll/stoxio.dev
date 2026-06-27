package com.lamprism.stoxio.portfolio.transaction

import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/**
 * One immutable portfolio transaction (a buy or a sell). Service-layer model; the web layer maps it
 * to its own view. Amounts are in the entered [currency], with [fxRate] the rate locked at trade
 * time to the instrument's native currency.
 *
 * @author RollW
 */
data class TransactionRecord(
    val id: String,
    val userId: Long,
    val instrumentId: InstrumentId,
    val type: TransactionType,
    val quantity: BigDecimal,
    val price: BigDecimal,
    val currency: String,
    val fxRate: BigDecimal,
    val txDate: LocalDate,
    val createdAt: Instant,
)
