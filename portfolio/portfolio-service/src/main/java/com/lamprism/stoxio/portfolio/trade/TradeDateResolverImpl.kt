package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.Region
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import org.springframework.stereotype.Service

/**
 * Time-zone aware trade date resolver.
 *
 * @author RollW
 */
@Service
class TradeDateResolverImpl : TradeDateResolver {
    override fun resolve(instrumentId: InstrumentId, tradedAt: OffsetDateTime): LocalDate {
        return tradedAt.toInstant().atZone(zoneOf(instrumentId.region)).toLocalDate()
    }

    private fun zoneOf(region: Region): ZoneId {
        return when (region) {
            Region.CN -> ZoneId.of("Asia/Shanghai")
            Region.HK -> ZoneId.of("Asia/Hong_Kong")
            Region.US -> ZoneId.of("America/New_York")
            Region.GLOBAL -> ZoneId.of("UTC")
        }
    }
}
