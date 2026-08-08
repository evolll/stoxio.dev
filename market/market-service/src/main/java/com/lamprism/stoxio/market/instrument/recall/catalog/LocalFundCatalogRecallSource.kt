package com.lamprism.stoxio.market.instrument.recall.catalog

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.instrument.InstrumentRecallCandidate
import com.lamprism.stoxio.market.instrument.InstrumentRecallCriterion
import com.lamprism.stoxio.market.instrument.recall.InstrumentRecallSource
import com.lamprism.stoxio.market.upstream.eastmoney.fund.EastMoneyFundCatalog
import com.lamprism.stoxio.market.upstream.eastmoney.fund.FundCatalogSegment
import com.lamprism.stoxio.network.health.SourceRequestContext
import org.springframework.stereotype.Component

/**
 * Degraded fund and ETF recall backed by the cached fund catalog.
 *
 * This source preserves a candidate universe when the ranking endpoint is unavailable. It does not
 * claim that catalog order is a return ranking; the recommendation scorer still evaluates local
 * daily candles before publication.
 *
 * @author RollW
 */
@Component
class LocalFundCatalogRecallSource(
    private val fundCatalog: EastMoneyFundCatalog,
) : InstrumentRecallSource {

    override val sourceName: String = "local-fund-catalog-recall"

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
            "Unsupported local fund catalog recall."
        }
        val segment = if (type == InstrumentType.ETF) {
            FundCatalogSegment.EXCHANGE_TRADED
        } else {
            FundCatalogSegment.OPEN_ENDED
        }
        return fundCatalog.page(segment, 0, limit).mapIndexed { index, entry ->
            InstrumentRecallCandidate(
                instrumentId = InstrumentId.of(type, region, entry.code),
                name = entry.name,
                sourceName = sourceName,
                sourceReference = "${criterion.name}:CATALOG:${index + 1}",
                category = entry.category,
            )
        }
    }

    companion object {
        private val SUPPORTED_TYPES = setOf(InstrumentType.FUND, InstrumentType.ETF)
        private val SUPPORTED_CRITERIA = setOf(
            InstrumentRecallCriterion.THREE_MONTH_RETURN,
            InstrumentRecallCriterion.ONE_YEAR_RETURN,
            InstrumentRecallCriterion.THREE_YEAR_RETURN,
        )
    }
}
