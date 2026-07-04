package com.lamprism.stoxio.market.fund.collect

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.fund.FundHolding
import com.lamprism.stoxio.market.fund.persistence.FundHoldingRepository
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Default implementation of [FundHoldingCollectionService].
 *
 * @author RollW
 */
@Component
class FundHoldingCollectionServiceImpl(
    private val holdingCollectors: List<FundHoldingCollector>,
    private val fundHoldingRepository: FundHoldingRepository,
) : FundHoldingCollectionService {

    private val logger = LoggerFactory.getLogger(FundHoldingCollectionServiceImpl::class.java)

    override fun collect(id: InstrumentId) {
        if (fundHoldingRepository.latestReportDate(id) != null) {
            // TODO: Move fund holding refresh to a dedicated background policy that compares reports
            // before replacing rows.
            return
        }
        val holdings = LinkedHashMap<ReportHoldingKey, FundHolding>()
        for (collector in holdingCollectors) {
            val rows = runCatching { collector.collect(id) }
                .getOrElse { cause ->
                    logger.warn("Failed to load holdings for fund {} from {}", id, collector.sourceName, cause)
                    emptyList()
                }
            if (rows.isEmpty()) {
                continue
            }
            for (row in rows) {
                val key = reportHoldingKey(row) ?: continue
                holdings.putIfAbsent(key, row.copy(instrumentId = key.instrumentId))
            }
        }
        if (holdings.isNotEmpty()) {
            storeReportDates(id, holdings.values.toList())
        }
    }

    private fun storeReportDates(id: InstrumentId, holdings: List<FundHolding>) {
        holdings.groupBy { it.reportDate }
            .forEach { (reportDate, rows) ->
                if (rows.isEmpty()) {
                    return@forEach
                }
                fundHoldingRepository.refreshReportDate(id, reportDate, rows)
            }
    }

    private fun reportHoldingKey(row: FundHolding): ReportHoldingKey? {
        val holdingId = runCatching { InstrumentId.parse(row.instrumentId) }.getOrNull()
            ?: return null
        return ReportHoldingKey(row.reportDate, holdingId.canonical)
    }

    private data class ReportHoldingKey(
        val reportDate: LocalDate,
        val instrumentId: String,
    )
}
