package com.lamprism.stoxio.market.corporate.collector.eastmoney

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.corporate.CorporateAction
import com.lamprism.stoxio.market.corporate.CorporateActionCollector
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Collects corporate actions for China and Hong Kong instruments from EastMoney.
 *
 * @author RollW
 */
@Service
@Order(10)
class EastMoneyCorporateActionCollector(
    private val client: EastMoneyCorporateActionClient,
    objectMapper: ObjectMapper,
) : CorporateActionCollector {

    private val parser = EastMoneyCorporateActionParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsCorporateActions(type: InstrumentType, region: Region): Boolean {
        return type in SUPPORTED_TYPES && region in SUPPORTED_REGIONS
    }

    override fun fetchCorporateActions(
        id: InstrumentId,
        fromDate: LocalDate?,
    ): List<CorporateAction> {
        val body = client.getShareBonusDetail(id.code)
        return parser.parse(id, body)
            .filter { action -> fromDate == null || !action.effectiveDate.isBefore(fromDate) }
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney"
        private val SUPPORTED_TYPES = setOf(InstrumentType.STOCK, InstrumentType.ETF)
        private val SUPPORTED_REGIONS = setOf(Region.CN, Region.HK)
    }
}
