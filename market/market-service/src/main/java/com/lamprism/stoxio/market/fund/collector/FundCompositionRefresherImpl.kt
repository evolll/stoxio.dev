package com.lamprism.stoxio.market.fund.collector

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.composition.CompositionCollectionMode
import com.lamprism.stoxio.market.composition.CompositionConstituent
import com.lamprism.stoxio.market.composition.CompositionConstituentMetadata
import com.lamprism.stoxio.market.composition.CompositionMetadata
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionQuality
import com.lamprism.stoxio.market.composition.CompositionRecorder
import com.lamprism.stoxio.market.composition.CompositionType
import com.lamprism.stoxio.market.config.MarketSourceHealth
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Default implementation of [FundCompositionRefresher].
 *
 * @author RollW
 */
@Component
class FundCompositionRefresherImpl(
    private val compositionSources: List<FundCompositionSource>,
    private val compositionRecorder: CompositionRecorder,
    private val sourceHealth: MarketSourceHealth,
) : FundCompositionRefresher {

    private val logger = LoggerFactory.getLogger(FundCompositionRefresherImpl::class.java)

    override fun refresh(id: InstrumentId) {
        val constituentsByReport = LinkedHashMap<LocalDate, LinkedHashMap<String, DisclosedFundConstituent>>()
        for (source in compositionSources) {
            val permit = sourceHealth.tryAcquire(healthKeyOf(source)) ?: continue
            val loaded = runCatching { source.collect(id, permit.requestContext) }
            if (loaded.isFailure) {
                sourceHealth.recordFailure(permit)
                logger.warn(
                    "Failed to load composition for fund {} from {}",
                    id,
                    source.provider,
                    loaded.exceptionOrNull()
                )
                continue
            }
            sourceHealth.recordSuccess(permit)
            val rows = loaded.getOrThrow()
            if (rows.isEmpty()) {
                continue
            }
            for (row in rows) {
                val key = reportConstituentKey(row) ?: continue
                constituentsByReport
                    .getOrPut(key.reportDate) { LinkedHashMap() }
                    .putIfAbsent(key.instrumentId, row.copy(instrumentId = key.instrumentId))
            }
        }
        if (constituentsByReport.isNotEmpty()) {
            storeReportDates(id, constituentsByReport)
        }
    }

    private fun storeReportDates(
        id: InstrumentId,
        constituentsByReport: Map<LocalDate, Map<String, DisclosedFundConstituent>>,
    ) {
        for ((reportDate, rowsByInstrument) in constituentsByReport) {
            if (rowsByInstrument.isEmpty()) {
                continue
            }
            val rows = rowsByInstrument.values
            compositionRecorder.replaceConstituents(
                ownerType = CompositionOwnerType.INSTRUMENT,
                ownerId = id.canonical,
                type = CompositionType.PORTFOLIO_CONSTITUENT,
                asOfDate = reportDate,
                provider = MERGED_COMPOSITION_PROVIDER,
                quality = CompositionQuality.OFFICIAL,
                coverage = null,
                metadata = CompositionMetadata(
                    completeness = rows.first().completeness,
                    collectionMode = CompositionCollectionMode.REPLACEMENT,
                ),
                constituents = rows.map { row -> row.toCompositionConstituent() },
            )
        }
    }

    private fun reportConstituentKey(row: DisclosedFundConstituent): ReportConstituentKey? {
        val constituentId = runCatching { InstrumentId.parse(row.instrumentId) }.getOrNull()
            ?: return null
        return ReportConstituentKey(row.reportDate, constituentId.canonical)
    }

    private fun healthKeyOf(source: FundCompositionSource): String = "$HEALTH_SCOPE:${source.provider}"

    private fun DisclosedFundConstituent.toCompositionConstituent(): CompositionConstituent =
        CompositionConstituent(
            instrumentId = instrumentId,
            weightPercent = weightPercent,
            metadata = constituentMetadata(),
        )

    private fun DisclosedFundConstituent.constituentMetadata(): CompositionConstituentMetadata =
        CompositionConstituentMetadata(
            shares = shares,
            marketValue = marketValue,
        )

    private data class ReportConstituentKey(
        val reportDate: LocalDate,
        val instrumentId: String,
    )

    companion object {
        private const val MERGED_COMPOSITION_PROVIDER = "fund-composition"
        private const val HEALTH_SCOPE = "fund-composition"
    }
}
