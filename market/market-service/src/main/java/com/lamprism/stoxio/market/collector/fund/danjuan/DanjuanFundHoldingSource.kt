package com.lamprism.stoxio.market.collector.fund.danjuan

import com.lamprism.stoxio.market.FundHolding
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.fund.collect.FundHoldingSource
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * Danjuan source for fund detail top holdings.
 *
 * @author RollW
 */
@Component
@Order(20)
class DanjuanFundHoldingSource(
    private val client: DanjuanFundClient,
    private val parser: DanjuanFundHoldingParser,
) : FundHoldingSource {

    override val sourceName: String get() = SOURCE_NAME

    override fun collect(id: InstrumentId): List<FundHolding> {
        val body = client.getDetail(id.code) ?: return emptyList()
        return parser.parse(body)
    }

    companion object {
        private const val SOURCE_NAME = "danjuan-fund-holding"
    }
}
