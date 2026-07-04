package com.lamprism.stoxio.market.corporate.collector

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.corporate.CorporateActionCollector
import org.springframework.stereotype.Component

/**
 * Resolves corporate action collectors by instrument type and region.
 *
 * @author RollW
 */
@Component
class CorporateActionCollectorRegistry(
    private val collectors: List<CorporateActionCollector>,
) {

    fun collectors(type: InstrumentType, region: Region): List<CorporateActionCollector> {
        return collectors.filter { it.supportsCorporateActions(type, region) }
    }
}
