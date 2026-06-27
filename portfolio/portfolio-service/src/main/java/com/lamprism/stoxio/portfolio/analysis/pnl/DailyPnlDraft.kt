package com.lamprism.stoxio.portfolio.analysis.pnl

import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Native daily P/L row prepared before persistence assigns storage metadata.
 *
 * @author RollW
 */
data class DailyPnlDraft(
    val userId: Long,
    val instrumentId: InstrumentId,
    val date: LocalDate,
    val profitLoss: BigDecimal,
    val closeValue: BigDecimal,
    val currency: String,
)
