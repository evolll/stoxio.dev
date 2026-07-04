package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate

/**
 * Read model for user-specific portfolio event facts.
 *
 * @author RollW
 */
interface PortfolioEventLog {
    fun byUser(userId: Long, instrumentId: InstrumentId? = null): List<PortfolioEvent>

    fun byUserAndInstrumentOnOrBefore(
        userId: Long,
        instrumentId: InstrumentId,
        date: LocalDate,
    ): List<PortfolioEvent>

    fun hasSourceImpact(sourceInstrumentEventId: String, userId: Long): Boolean

    fun bySourceImpact(sourceInstrumentEventId: String, userId: Long): List<PortfolioEvent>
}
