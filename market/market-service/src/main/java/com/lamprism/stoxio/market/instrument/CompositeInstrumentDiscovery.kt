package com.lamprism.stoxio.market.instrument

import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentDiscovery
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Primary
import org.springframework.stereotype.Service

/**
 * Adds built-in instruments before delegating to upstream discovery.
 *
 * @author RollW
 */
@Service
@Primary
class CompositeInstrumentDiscovery(
    @param:Qualifier("cashInstrumentDiscovery")
    private val cashDiscovery: InstrumentDiscovery,
    @param:Qualifier("eastMoneyInstrumentDiscovery")
    private val eastMoneyDiscovery: InstrumentDiscovery,
) : InstrumentDiscovery {

    override fun search(
        keyword: String,
        type: InstrumentType?,
        region: Region?,
        offset: Int,
        limit: Int,
    ): List<Instrument> {
        if (limit <= 0 || offset < 0) {
            return emptyList()
        }
        val fetchLimit = offset + limit
        val cashMatches = cashDiscovery.search(keyword, type, region, 0, fetchLimit)
        val upstreamMatches = eastMoneyDiscovery.search(keyword, type, region, 0, fetchLimit)
        return (cashMatches + upstreamMatches)
            .distinctBy { it.id }
            .drop(offset)
            .take(limit)
    }
}
