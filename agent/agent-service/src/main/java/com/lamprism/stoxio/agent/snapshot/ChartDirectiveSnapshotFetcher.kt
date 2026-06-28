package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.market.InstrumentId
import org.springframework.stereotype.Component

/**
 * Captures chart directive data at terminal message time.
 *
 * @author RollW
 */
@Component
class ChartDirectiveSnapshotFetcher(
    private val marketDataFactory: MarketSnapshotDataFactory,
) : DirectiveSnapshotFetcher {

    override val cardType: String = "chart"

    override val schemaVersion: Int = 1

    override fun fetch(userId: Long, occurrence: DirectiveOccurrence): DirectiveSnapshotData? {
        val instrumentId = instrumentId(occurrence) ?: return null
        val period = occurrence.directive.path("period").asString("3m")
        val data = mapOf(
            "instrumentId" to instrumentId.canonical,
            "period" to period,
            "instrument" to marketDataFactory.instrumentData(instrumentId, 0)["instrument"],
            "quote" to marketDataFactory.quote(instrumentId),
            "candles" to marketDataFactory.candles(instrumentId, DirectiveSnapshotPeriods.limit(period, 90)),
        )
        return DirectiveSnapshotData(marketDataFactory.toJson(data), schemaVersion)
    }

    private fun instrumentId(occurrence: DirectiveOccurrence): InstrumentId? {
        val value = occurrence.directive.path("instrumentId").asString("")
        return runCatching { InstrumentId.parse(value) }.getOrNull()
    }
}
