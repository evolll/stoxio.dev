package com.lamprism.stoxio.market.profile.collection

import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import org.springframework.stereotype.Component

/**
 * Default collector registry backed by Spring-discovered profile collectors.
 *
 * @author RollW
 */
@Component
class InstrumentProfileCollectorRegistryImpl(
    private val collectors: List<InstrumentProfileCollector>,
    private val healthMonitor: SourceHealthMonitor,
) : InstrumentProfileCollectorRegistry {
    override fun collectors(
        instrumentId: InstrumentId,
        profileType: InstrumentProfileType,
    ): List<InstrumentProfileCollector> {
        return collectors.filter { collector ->
            collector.supports(instrumentId, profileType) &&
                    healthMonitor.isHealthy(InstrumentProfileCollector.healthKeyOf(collector))
        }
    }
}
