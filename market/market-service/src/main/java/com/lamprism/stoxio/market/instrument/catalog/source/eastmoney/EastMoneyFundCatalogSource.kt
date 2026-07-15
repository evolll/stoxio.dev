package com.lamprism.stoxio.market.instrument.catalog.source.eastmoney

import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.instrument.InstrumentCatalogDetails
import com.lamprism.stoxio.market.instrument.InstrumentCatalogItem
import com.lamprism.stoxio.market.instrument.InstrumentCatalogPage
import com.lamprism.stoxio.market.instrument.InstrumentCatalogScope
import com.lamprism.stoxio.market.instrument.InstrumentCatalogSource
import com.lamprism.stoxio.market.upstream.eastmoney.fund.EastMoneyFundCatalog
import com.lamprism.stoxio.market.upstream.eastmoney.fund.FundCatalogSegment
import org.springframework.stereotype.Component

/**
 * Complete mainland off-exchange fund and ETF catalog backed by EastMoney fundcode_search.js.
 *
 * @author RollW
 */
@Component
class EastMoneyFundCatalogSource(
    private val fundCatalog: EastMoneyFundCatalog,
) : InstrumentCatalogSource {

    override val sourceName: String = EastMoneyFundCatalog.SOURCE_NAME

    override val scopes: Set<InstrumentCatalogScope> = setOf(FUND_SCOPE, ETF_SCOPE)

    override fun minimumExpectedItemCount(scope: InstrumentCatalogScope): Int {
        require(scope in scopes) {
            "Unsupported EastMoney fund catalog scope."
        }
        return if (scope == ETF_SCOPE) MINIMUM_EXPECTED_ETF_COUNT else MINIMUM_EXPECTED_FUND_COUNT
    }

    override fun fetchPage(
        scope: InstrumentCatalogScope,
        offset: Int,
        limit: Int,
    ): InstrumentCatalogPage {
        require(scope in scopes) {
            "Unsupported EastMoney fund catalog scope."
        }
        val segment = segment(scope)
        val entries = fundCatalog.page(segment, offset, limit)
        return InstrumentCatalogPage(
            items = entries.map { entry ->
                InstrumentCatalogItem(
                    instrument = Instrument(
                        code = entry.code,
                        name = entry.name,
                        type = scope.type,
                        region = Region.CN,
                    ),
                    details = InstrumentCatalogDetails(fundCategory = entry.category),
                )
            },
            hasMore = offset + entries.size < fundCatalog.size(segment),
        )
    }

    private fun segment(scope: InstrumentCatalogScope): FundCatalogSegment = when (scope) {
        ETF_SCOPE -> FundCatalogSegment.EXCHANGE_TRADED
        FUND_SCOPE -> FundCatalogSegment.OPEN_ENDED
        else -> error("Unsupported EastMoney fund catalog scope.")
    }

    companion object {
        private const val MINIMUM_EXPECTED_FUND_COUNT = 1_000
        private const val MINIMUM_EXPECTED_ETF_COUNT = 100
        private val FUND_SCOPE = InstrumentCatalogScope(InstrumentType.FUND, Region.CN)
        private val ETF_SCOPE = InstrumentCatalogScope(InstrumentType.ETF, Region.CN)
    }
}
