package com.lamprism.stoxio.market.fund.collect.eastmoney

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.fund.DisclosureLevel
import com.lamprism.stoxio.market.fund.FundHolding
import com.lamprism.stoxio.market.fund.collect.FundHoldingCollector
import org.slf4j.LoggerFactory
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * EastMoney source for fund holding disclosures.
 *
 * @author RollW
 */
@Component
@Order(10)
class EastMoneyFundHoldingCollector(
    private val holdingClient: EastMoneyFundHoldingClient,
) : FundHoldingCollector {

    private val holdingParser = EastMoneyFundHoldingParser()

    override val sourceName: String get() = SOURCE_NAME

    private val logger = LoggerFactory.getLogger(EastMoneyFundHoldingCollector::class.java)

    override fun collect(id: InstrumentId): List<FundHolding> {
        val bareCode = id.code
        val latest = holdingParser.parse(holdingClient.getHoldings(bareCode, topline = latestTopline(id)))
        if (latest.isEmpty()) {
            return emptyList()
        }
        val latestDate = latest.maxOf { it.reportDate }
        val rows = ArrayList<FundHolding>(latest.size)
        if (DisclosureLevel.of(latestDate) == DisclosureLevel.QUARTERLY) {
            rows.addAll(latest.filter { it.reportDate == latestDate })
        }
        rows.addAll(latestFull(bareCode, id, latestDate.year))
        return rows
    }

    private fun latestTopline(id: InstrumentId): Int {
        if (id.type == InstrumentType.ETF) {
            return FULL_TOPLINE
        }
        return DEFAULT_TOPLINE
    }

    private fun latestFull(bareCode: String, id: InstrumentId, fromYear: Int): List<FundHolding> {
        var year = fromYear
        repeat(MAX_FULL_LOOKBACK_YEARS) {
            val rows = runCatching { holdingParser.parse(holdingClient.getHoldings(bareCode, year, FULL_TOPLINE)) }
                .getOrElse { cause ->
                    logger.warn("Failed to load {} holdings for fund {} from {}", year, id, sourceName, cause)
                    emptyList()
                }
            val fullDate = rows.filter { it.level == DisclosureLevel.INTERIM_ANNUAL }
                .maxOfOrNull { it.reportDate }
            if (fullDate != null) {
                return rows.filter { it.reportDate == fullDate }
            }
            year--
        }
        return emptyList()
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney-fund-holding"
        private const val DEFAULT_TOPLINE = 50
        private const val FULL_TOPLINE = 10000
        private const val MAX_FULL_LOOKBACK_YEARS = 2
    }
}
