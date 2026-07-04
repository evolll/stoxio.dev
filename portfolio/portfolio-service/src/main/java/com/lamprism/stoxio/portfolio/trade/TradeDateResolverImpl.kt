package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.calendar.MarketRegion
import java.time.LocalDate
import java.time.OffsetDateTime
import org.springframework.stereotype.Service

/**
 * Time-zone aware trade date resolver.
 *
 * @author RollW
 */
@Service
class TradeDateResolverImpl : TradeDateResolver {
    override fun resolve(instrumentId: InstrumentId, tradedAt: OffsetDateTime): LocalDate {
        return MarketRegion.tradeDateOf(instrumentId.region, tradedAt.toInstant())
    }
}
