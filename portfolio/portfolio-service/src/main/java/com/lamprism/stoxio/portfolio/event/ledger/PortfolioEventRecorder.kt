package com.lamprism.stoxio.portfolio.event.ledger

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.InstrumentEvent
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import com.lamprism.stoxio.portfolio.event.PortfolioEventPayload
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/**
 * Internal writer for user-specific portfolio event facts.
 *
 * @author RollW
 */
interface PortfolioEventRecorder {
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

    fun recordFromInstrumentEvent(
        userId: Long,
        source: InstrumentEvent,
        payload: PortfolioEventPayload,
    ): PortfolioEvent

    fun reconcileFromInstrumentEvent(
        userId: Long,
        source: InstrumentEvent,
        payload: PortfolioEventPayload?,
    ): PortfolioEvent?

    fun reconcileFromInstrumentEvent(
        userId: Long,
        source: InstrumentEvent,
        payload: PortfolioEventPayload?,
        expectedSourceVersion: Instant,
    ): PortfolioEvent?
}
