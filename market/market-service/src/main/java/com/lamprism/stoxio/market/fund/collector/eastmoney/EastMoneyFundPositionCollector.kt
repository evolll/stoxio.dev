package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.fund.collector.DisclosedFundConstituent
import com.lamprism.stoxio.market.fund.collector.FundCompositionSource
import com.lamprism.stoxio.network.health.SourceRequestContext
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * EastMoney mobile source for ETF-link and fund-of-funds position disclosures.
 *
 * @author RollW
 */
@Component
@Order(15)
class EastMoneyFundPositionCollector(
    private val client: EastMoneyFundPositionClient,
    objectMapper: ObjectMapper,
) : FundCompositionSource {

    private val parser = EastMoneyFundPositionParser(objectMapper)

    override val provider: String get() = PROVIDER

    override fun collect(
        id: InstrumentId,
        context: SourceRequestContext?,
    ): List<DisclosedFundConstituent> {
        return parser.parse(client.getPositions(id.code, context))
    }

    companion object {
        private const val PROVIDER = "eastmoney-fund-position"
    }
}
