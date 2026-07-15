package com.lamprism.stoxio.market.fund.collector.danjuan

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.fund.collector.DisclosedFundConstituent
import com.lamprism.stoxio.market.fund.collector.FundCompositionSource
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Danjuan source for fund detail top composition constituents.
 *
 * @author RollW
 */
@Component
@Order(20)
class DanjuanFundCompositionSource(
    private val client: DanjuanFundClient,
    objectMapper: ObjectMapper,
) : FundCompositionSource {

    private val parser = DanjuanFundCompositionParser(objectMapper)

    override val provider: String get() = PROVIDER

    override fun collect(id: InstrumentId): List<DisclosedFundConstituent> {
        val body = checkNotNull(client.getDetail(id.code)) {
            "Danjuan returned no fund detail response."
        }
        return parser.parse(body)
    }

    companion object {
        private const val PROVIDER = "danjuan-fund-composition"
    }
}
