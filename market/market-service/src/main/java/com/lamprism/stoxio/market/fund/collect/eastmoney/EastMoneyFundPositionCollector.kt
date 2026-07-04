package com.lamprism.stoxio.market.fund.collect.eastmoney

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.fund.FundHolding
import com.lamprism.stoxio.market.fund.collect.FundHoldingCollector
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
) : FundHoldingCollector {

    private val parser = EastMoneyFundPositionParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun collect(id: InstrumentId): List<FundHolding> {
        return parser.parse(client.getPositions(id.code))
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney-fund-position"
    }
}
