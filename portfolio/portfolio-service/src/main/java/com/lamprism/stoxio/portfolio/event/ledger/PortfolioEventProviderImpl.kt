package com.lamprism.stoxio.portfolio.event.ledger

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import com.lamprism.stoxio.portfolio.event.PortfolioEventProvider
import java.math.BigDecimal
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Repository-backed portfolio event provider.
 *
 * @author RollW
 */
@Service
class PortfolioEventProviderImpl(
    private val portfolioEventLog: PortfolioEventLog,
    private val portfolioEventRecorder: PortfolioEventRecorder,
) : PortfolioEventProvider {
    override fun recordCashAdjustment(
        userId: Long,
        instrumentId: InstrumentId,
        eventDate: LocalDate,
        cash: Money,
    ): PortfolioEvent {
        return portfolioEventRecorder.recordCashAdjustment(userId, instrumentId, eventDate, cash)
    }

    override fun recordQuantityAdjustment(
        userId: Long,
        instrumentId: InstrumentId,
        eventDate: LocalDate,
        quantityDelta: BigDecimal,
    ): PortfolioEvent {
        return portfolioEventRecorder.recordQuantityAdjustment(userId, instrumentId, eventDate, quantityDelta)
    }

    override fun recordManualCorrection(
        userId: Long,
        instrumentId: InstrumentId,
        eventDate: LocalDate,
        cash: Money?,
        quantityDelta: BigDecimal?,
    ): PortfolioEvent {
        return portfolioEventRecorder.recordManualCorrection(userId, instrumentId, eventDate, cash, quantityDelta)
    }

    override fun list(userId: Long, instrumentId: InstrumentId?): List<PortfolioEvent> {
        return portfolioEventLog.byUser(userId, instrumentId)
    }
}
