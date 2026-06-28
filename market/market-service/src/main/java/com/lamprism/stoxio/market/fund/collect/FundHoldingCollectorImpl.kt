package com.lamprism.stoxio.market.fund.collect

import com.lamprism.stoxio.market.FundHolding
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.fund.persistence.FundHoldingRepository
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Default implementation of [FundHoldingCollector].
 *
 * @author RollW
 */
@Component
class FundHoldingCollectorImpl(
    private val holdingSources: List<FundHoldingSource>,
    private val fundHoldingRepository: FundHoldingRepository,
) : FundHoldingCollector {

    private val logger = LoggerFactory.getLogger(FundHoldingCollectorImpl::class.java)

    override fun collect(id: InstrumentId) {
        val holdings = LinkedHashMap<ReportHoldingKey, FundHolding>()
        for (source in holdingSources) {
            val rows = runCatching { source.collect(id) }
                .getOrElse { cause ->
                    logger.warn("Failed to load holdings for fund {} from {}", id, source.sourceName, cause)
                    emptyList()
                }
            if (rows.isEmpty()) {
                continue
            }
            for (row in rows) {
                holdings.putIfAbsent(ReportHoldingKey(row.reportDate, row.instrumentId), row)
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
                fundHoldingRepository.replaceReportDate(id, reportDate, rows)
            }
    }

    private data class ReportHoldingKey(
        val reportDate: LocalDate,
        val instrumentId: String,
    )
}
