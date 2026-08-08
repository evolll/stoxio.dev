package com.lamprism.stoxio.market.instrument.recall.sina

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.instrument.InstrumentRecallCandidate
import com.lamprism.stoxio.market.instrument.InstrumentRecallCriterion
import com.lamprism.stoxio.market.instrument.recall.InstrumentRecallSource
import com.lamprism.stoxio.network.health.SourceRequestContext
import org.springframework.stereotype.Component

/**
 * Recalls the union of CSI 300, CSI 500, and CSI 1000 constituents.
 *
 * @author RollW
 */
@Component
class SinaBroadIndexRecallSource(
    private val client: SinaIndexConstituentClient,
) : InstrumentRecallSource {

    override val sourceName: String = "sina-index-constituents"

    override fun supports(
        type: InstrumentType,
        region: Region,
        criterion: InstrumentRecallCriterion,
    ): Boolean {
        return type == InstrumentType.STOCK &&
                region == Region.CN &&
                criterion == InstrumentRecallCriterion.BROAD_INDEX_CONSTITUENT
    }

    override fun recall(
        type: InstrumentType,
        region: Region,
        criterion: InstrumentRecallCriterion,
        limit: Int,
        context: SourceRequestContext?,
    ): List<InstrumentRecallCandidate> {
        require(supports(type, region, criterion)) {
            "Unsupported Sina broad-index recall."
        }
        val candidates = LinkedHashMap<String, InstrumentRecallCandidate>()
        for (indexCode in BROAD_INDEX_CODES) {
            for (constituent in client.fetch(indexCode, context)) {
                val instrumentId = InstrumentId.of(type, region, constituent.code)
                candidates.putIfAbsent(
                    instrumentId.canonical,
                    InstrumentRecallCandidate(
                        instrumentId = instrumentId,
                        name = constituent.name,
                        sourceName = sourceName,
                        sourceReference = indexCode,
                    ),
                )
            }
        }
        return candidates.values.take(limit)
    }

    companion object {
        private val BROAD_INDEX_CODES = listOf("000300", "000905", "000852")
    }
}
