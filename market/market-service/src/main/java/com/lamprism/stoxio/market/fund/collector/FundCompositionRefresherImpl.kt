package com.lamprism.stoxio.market.fund.collector

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.composition.CompositionArchive
import com.lamprism.stoxio.market.composition.CompositionCollectionMode
import com.lamprism.stoxio.market.composition.CompositionConstituent
import com.lamprism.stoxio.market.composition.CompositionConstituentMetadata
import com.lamprism.stoxio.market.composition.CompositionMetadata
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionQuality
import com.lamprism.stoxio.market.composition.CompositionRecorder
import com.lamprism.stoxio.market.composition.CompositionType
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
    private val compositionArchive: CompositionArchive,
    private val compositionRecorder: CompositionRecorder,
) : FundCompositionRefresher {

    private val logger = LoggerFactory.getLogger(FundCompositionRefresherImpl::class.java)

    override fun refresh(id: InstrumentId) {
        if (compositionArchive.latestCompositionDate(CompositionOwnerType.INSTRUMENT, id.canonical, CompositionType.PORTFOLIO_CONSTITUENT) != null) {
            // TODO: Move composition refresh to a dedicated background policy that compares reports.
            return
        }
        val constituentsByReport = LinkedHashMap<ReportConstituentKey, DisclosedFundConstituent>()
        for (source in compositionSources) {
            val rows = runCatching { source.collect(id) }
                .getOrElse { cause ->
                    logger.warn("Failed to load composition for fund {} from {}", id, source.provider, cause)
                    emptyList()
                }
            if (rows.isEmpty()) {
                continue
            }
            for (row in rows) {
                val key = reportConstituentKey(row) ?: continue
                constituentsByReport.putIfAbsent(key, row.copy(instrumentId = key.instrumentId))
            }
        }
        if (constituentsByReport.isNotEmpty()) {
            storeReportDates(id, constituentsByReport.values.toList())
        }
    }

    private fun storeReportDates(id: InstrumentId, constituents: List<DisclosedFundConstituent>) {
        constituents.groupBy { it.reportDate }
            .forEach { (reportDate, rows) ->
                if (rows.isEmpty()) {
                    return@forEach
                }
                val completeness = rows.first().completeness
                compositionRecorder.replaceConstituents(
                    ownerType = CompositionOwnerType.INSTRUMENT,
                    ownerId = id.canonical,
                    type = CompositionType.PORTFOLIO_CONSTITUENT,
                    asOfDate = reportDate,
                    provider = MERGED_COMPOSITION_PROVIDER,
                    quality = CompositionQuality.OFFICIAL,
                    coverage = null,
                    metadata = CompositionMetadata(
                        completeness = completeness,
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
    }
}
