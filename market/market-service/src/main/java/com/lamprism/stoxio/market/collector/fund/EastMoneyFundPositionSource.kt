package com.lamprism.stoxio.market.collector.fund

import com.lamprism.stoxio.market.FundHolding
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.fund.collect.FundHoldingSource
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * EastMoney mobile source for ETF-link and fund-of-funds position disclosures.
 *
 * @author RollW
 */
@Component
@Order(15)
class EastMoneyFundPositionSource(
    private val client: EastMoneyFundPositionClient,
    private val parser: EastMoneyFundPositionParser,
) : FundHoldingSource {

    override val sourceName: String get() = SOURCE_NAME

    override fun collect(id: InstrumentId): List<FundHolding> {
        return parser.parse(client.getPositions(id.code))
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney-fund-position"
    }
}
