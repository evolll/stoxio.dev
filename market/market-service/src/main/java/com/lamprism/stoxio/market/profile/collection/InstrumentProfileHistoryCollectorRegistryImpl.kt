package com.lamprism.stoxio.market.profile.collection

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import org.springframework.stereotype.Component

/**
 * Default registry backed by Spring-discovered historical profile collectors.
 *
 * @author RollW
 */
@Component
class InstrumentProfileHistoryCollectorRegistryImpl(
    private val collectors: List<InstrumentProfileHistoryCollector>,
    private val healthMonitor: SourceHealthMonitor,
) : InstrumentProfileHistoryCollectorRegistry {
    override fun collectors(
        instrumentId: InstrumentId,
        profileType: InstrumentProfileType,
    ): List<InstrumentProfileHistoryCollector> {
        return collectors.filter { collector ->
            collector.supports(instrumentId, profileType) &&
                    healthMonitor.isHealthy(InstrumentProfileHistoryCollector.healthKeyOf(collector))
        }
    }
}
