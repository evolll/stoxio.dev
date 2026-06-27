package com.lamprism.stoxio.portfolio.analysis.pnl

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Native-currency daily portfolio P/L fact used outside daily P/L persistence.
 *
 * @author RollW
 */
data class DailyPnlEntry(
    val instrumentId: String,
    val date: LocalDate,
    val profitLoss: BigDecimal,
    val closeValue: BigDecimal,
    val currency: String,
)
