package com.lamprism.stoxio.market.profile.collector

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.LocalDate

/**
 * Collects typed instrument profiles from one upstream source.
 *
 * @author RollW
 */
interface InstrumentProfileCollector {
    fun supports(
        instrumentType: InstrumentType,
        region: Region,
        profileType: InstrumentProfileType,
    ): Boolean

    fun supports(instrumentId: InstrumentId, profileType: InstrumentProfileType): Boolean {
        return supports(instrumentId.type, instrumentId.region, profileType)
    }

    fun collect(
        instrumentId: InstrumentId,
        profileType: InstrumentProfileType,
        collectedDate: LocalDate,
        context: SourceRequestContext? = null,
    ): CollectedInstrumentProfile?

    val sourceName: String

    companion object {
        fun healthKeyOf(collector: InstrumentProfileCollector): String = "$HEALTH_SCOPE:${collector.sourceName}"

        private const val HEALTH_SCOPE = "profile"
    }
}
