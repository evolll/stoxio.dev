package com.lamprism.stoxio.portfolio.event.ledger

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.PortfolioEvent

/**
 * Read model for user-specific portfolio event facts.
 *
 * @author RollW
 */
interface PortfolioEventLog {
    fun byUser(userId: Long, instrumentId: InstrumentId? = null): List<PortfolioEvent>

    fun byUserAndInstrumentAfter(
        userId: Long,
        instrumentId: InstrumentId,
        after: PortfolioEvent?,
        limit: Int,
    ): List<PortfolioEvent>

    fun firstByUserAndInstrument(userId: Long, instrumentId: InstrumentId): PortfolioEvent?

    fun firstByInstrument(instrumentId: InstrumentId): PortfolioEvent?

    fun instrumentIdsByUserAfter(userId: Long, afterInstrumentId: String?, limit: Int): List<InstrumentId>

    fun instrumentIdsAfter(afterInstrumentId: String?, limit: Int): List<InstrumentId>

    fun userIdsAfter(afterUserId: Long?, limit: Int): List<Long>

    fun userIdsBySourceImpactAfter(sourceInstrumentEventId: String, afterUserId: Long?, limit: Int): List<Long>
}
