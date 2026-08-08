package com.lamprism.stoxio.market.instrument.recall.eastmoney

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.instrument.InstrumentRecallCandidate
import com.lamprism.stoxio.market.instrument.InstrumentRecallCriterion
import com.lamprism.stoxio.market.instrument.recall.InstrumentRecallSource
import com.lamprism.stoxio.market.upstream.eastmoney.fund.EastMoneyFundCatalog
import com.lamprism.stoxio.network.health.SourceRequestContext
import org.springframework.stereotype.Component

/**
 * Bounded fund and ETF recall backed by EastMoney's public ranking endpoint.
 *
 * @author RollW
 */
@Component
class EastMoneyFundRankRecallSource(
    private val client: EastMoneyFundRankClient,
    private val availabilityClient: EastMoneyFundAvailabilityClient,
    private val fundCatalog: EastMoneyFundCatalog,
) : InstrumentRecallSource {

    override val sourceName: String = "eastmoney-fund-ranking"

    override fun supports(
        type: InstrumentType,
        region: Region,
        criterion: InstrumentRecallCriterion,
    ): Boolean {
        return type in SUPPORTED_TYPES && region == Region.CN && criterion in SUPPORTED_CRITERIA
    }

    override fun recall(
        type: InstrumentType,
        region: Region,
        criterion: InstrumentRecallCriterion,
        limit: Int,
        context: SourceRequestContext?,
    ): List<InstrumentRecallCandidate> {
        require(supports(type, region, criterion)) {
            "Unsupported EastMoney fund ranking recall."
        }
        return recallUpstream(type, region, criterion, limit, context)
    }

    private fun recallUpstream(
        type: InstrumentType,
        region: Region,
        criterion: InstrumentRecallCriterion,
        limit: Int,
        context: SourceRequestContext?,
    ): List<InstrumentRecallCandidate> {
        val rows = if (type == InstrumentType.FUND) {
            val saleableCodes = availabilityClient.saleableCodes(context)
            client.openEndedFunds(
                criterion,
                (limit * FUND_FETCH_MULTIPLIER).coerceAtMost(MAX_FETCH_SIZE),
                context,
            ).filter { row -> row.code in saleableCodes }
                .take(limit)
        } else {
            client.exchangeTradedFunds(
                criterion,
                (limit * ETF_FETCH_MULTIPLIER).coerceAtMost(MAX_FETCH_SIZE),
                context,
            )
                .filter { row -> row.category?.contains(ETF_CATEGORY_MARKER, ignoreCase = true) == true }
                .take(limit)
        }
        return rows.mapIndexed { index, row ->
            InstrumentRecallCandidate(
                instrumentId = InstrumentId.of(type, region, row.code),
                name = row.name,
                sourceName = sourceName,
                sourceReference = "${criterion.name}:${index + 1}",
                category = row.category ?: fundCatalog.lookup(row.code)?.category,
            )
        }
    }

    companion object {
        private const val ETF_CATEGORY_MARKER = "ETF"
        private const val FUND_FETCH_MULTIPLIER = 4
        private const val ETF_FETCH_MULTIPLIER = 3
        private const val MAX_FETCH_SIZE = 1_000
        private val SUPPORTED_TYPES = setOf(InstrumentType.FUND, InstrumentType.ETF)
        private val SUPPORTED_CRITERIA = setOf(
            InstrumentRecallCriterion.THREE_MONTH_RETURN,
            InstrumentRecallCriterion.ONE_YEAR_RETURN,
            InstrumentRecallCriterion.THREE_YEAR_RETURN,
        )
    }
}
