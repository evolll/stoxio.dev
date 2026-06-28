package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.market.InstrumentId
import org.springframework.stereotype.Component

/**
 * Captures compact instrument card data.
 *
 * @author RollW
 */
@Component
class InstrumentDirectiveSnapshotFetcher(
    private val marketDataFactory: MarketSnapshotDataFactory,
) : DirectiveSnapshotFetcher {

    override val cardType: String = "instrument"

    override val schemaVersion: Int = 1

    override fun fetch(userId: Long, occurrence: DirectiveOccurrence): DirectiveSnapshotData? {
        val value = occurrence.directive.path("instrumentId").asString("")
        val instrumentId = runCatching { InstrumentId.parse(value) }.getOrNull() ?: return null
        val data = marketDataFactory.instrumentData(instrumentId, 30)
        return DirectiveSnapshotData(marketDataFactory.toJson(data), schemaVersion)
    }
}
