package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.market.InstrumentId
import org.springframework.stereotype.Component

/**
 * Captures comparison chart series for multiple instruments.
 *
 * @author RollW
 */
@Component
class CompareDirectiveSnapshotFetcher(
    private val marketDataFactory: MarketSnapshotDataFactory,
) : DirectiveSnapshotFetcher {

    override val cardType: String = "compare"

    override val schemaVersion: Int = 1

    override fun fetch(userId: Long, occurrence: DirectiveOccurrence): DirectiveSnapshotData? {
        val ids = occurrence.directive.path("instrumentIds")
        if (!ids.isArray) {
            return null
        }
        val instruments = ids.mapNotNull { node -> runCatching { InstrumentId.parse(node.asString("")) }.getOrNull() }
            .take(MAX_SERIES)
        if (instruments.isEmpty()) {
            return null
        }
        val period = occurrence.directive.path("period").asString("3m")
        val limit = DirectiveSnapshotPeriods.limit(period, 90)
        val data = mapOf(
            "instrumentIds" to instruments.map { it.canonical },
            "period" to period,
            "series" to instruments.map {
                mapOf(
                    "instrumentId" to it.canonical,
                    "instrument" to marketDataFactory.instrumentData(it, 0)["instrument"],
                    "candles" to marketDataFactory.candles(it, limit),
                )
            },
        )
        return DirectiveSnapshotData(marketDataFactory.toJson(data), schemaVersion)
    }

    companion object {
        private const val MAX_SERIES = 6
    }
}
