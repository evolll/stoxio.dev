package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.composition.CompositionCompleteness
import com.lamprism.stoxio.market.fund.collector.DisclosedFundConstituent
import com.lamprism.stoxio.market.fund.collector.FundCompositionCompleteness
import com.lamprism.stoxio.market.fund.collector.FundCompositionSource
import com.lamprism.stoxio.network.health.SourceRequestContext
import org.slf4j.LoggerFactory
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * EastMoney source for fund composition disclosures.
 *
 * @author RollW
 */
@Component
@Order(10)
class EastMoneyFundCompositionSource(
    private val compositionClient: EastMoneyFundCompositionClient,
) : FundCompositionSource {

    private val compositionParser = EastMoneyFundCompositionParser()

    override val provider: String get() = PROVIDER

    private val logger = LoggerFactory.getLogger(EastMoneyFundCompositionSource::class.java)

    override fun collect(
        id: InstrumentId,
        context: SourceRequestContext?,
    ): List<DisclosedFundConstituent> {
        val bareCode = id.code
        val latest = compositionParser.parse(
            compositionClient.getConstituents(
                bareCode,
                topline = latestTopline(id),
                context = context,
            ),
        )
        if (latest.isEmpty()) {
            return emptyList()
        }
        val latestDate = latest.maxOf { it.reportDate }
        val rows = ArrayList<DisclosedFundConstituent>(latest.size)
        if (FundCompositionCompleteness.of(latestDate) == CompositionCompleteness.PARTIAL) {
            rows.addAll(latest.filter { it.reportDate == latestDate })
        }
        rows.addAll(latestFull(bareCode, id, latestDate.year, context))
        return rows
    }

    private fun latestTopline(id: InstrumentId): Int {
        if (id.type == InstrumentType.ETF) {
            return FULL_TOPLINE
        }
        return DEFAULT_TOPLINE
    }

    private fun latestFull(
        bareCode: String,
        id: InstrumentId,
        fromYear: Int,
        context: SourceRequestContext?,
    ): List<DisclosedFundConstituent> {
        var year = fromYear
        repeat(MAX_FULL_LOOKBACK_YEARS) {
            val rows =
                runCatching {
                    compositionParser.parse(
                        compositionClient.getConstituents(bareCode, year, FULL_TOPLINE, context),
                    )
                }
                    .getOrElse { cause ->
                        logger.warn("Failed to load {} composition for fund {} from {}", year, id, provider, cause)
                        emptyList()
                    }
            val fullDate = rows.filter { it.completeness == CompositionCompleteness.FULL }
                .maxOfOrNull { it.reportDate }
            if (fullDate != null) {
                return rows.filter { it.reportDate == fullDate }
            }
            year--
        }
        return emptyList()
    }

    companion object {
        private const val PROVIDER = "eastmoney-fund-composition"
        private const val DEFAULT_TOPLINE = 50
        private const val FULL_TOPLINE = 10000
        private const val MAX_FULL_LOOKBACK_YEARS = 2
    }
}
