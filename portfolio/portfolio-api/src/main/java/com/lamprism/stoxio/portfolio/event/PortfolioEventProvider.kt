package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Boundary for user-specific portfolio event commands and reads.
 *
 * @author RollW
 */
interface PortfolioEventProvider {
    fun recordCashAdjustment(
        userId: Long,
        instrumentId: InstrumentId,
        eventDate: LocalDate,
        cash: Money,
    ): PortfolioEvent

    fun recordQuantityAdjustment(
        userId: Long,
        instrumentId: InstrumentId,
        eventDate: LocalDate,
        quantityDelta: BigDecimal,
    ): PortfolioEvent

    fun recordManualCorrection(
        userId: Long,
        instrumentId: InstrumentId,
        eventDate: LocalDate,
        cash: Money?,
        quantityDelta: BigDecimal?,
    ): PortfolioEvent

    fun list(userId: Long, instrumentId: InstrumentId? = null): List<PortfolioEvent>
}
