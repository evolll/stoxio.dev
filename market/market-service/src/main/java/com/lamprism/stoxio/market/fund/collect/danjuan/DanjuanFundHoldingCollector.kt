package com.lamprism.stoxio.market.fund.collect.danjuan

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.fund.FundHolding
import com.lamprism.stoxio.market.fund.collect.FundHoldingCollector
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Danjuan source for fund detail top holdings.
 *
 * @author RollW
 */
@Component
@Order(20)
class DanjuanFundHoldingCollector(
    private val client: DanjuanFundClient,
    objectMapper: ObjectMapper,
) : FundHoldingCollector {

    private val parser = DanjuanFundHoldingParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun collect(id: InstrumentId): List<FundHolding> {
        val body = client.getDetail(id.code) ?: return emptyList()
        return parser.parse(body)
    }

    companion object {
        private const val SOURCE_NAME = "danjuan-fund-holding"
    }
}
