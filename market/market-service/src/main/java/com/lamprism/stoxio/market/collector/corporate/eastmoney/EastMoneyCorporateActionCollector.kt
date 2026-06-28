package com.lamprism.stoxio.market.collector.corporate.eastmoney

import com.lamprism.stoxio.market.CorporateAction
import com.lamprism.stoxio.market.CorporateActionCollector
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Collects corporate actions for China and Hong Kong instruments from EastMoney.
 *
 * @author RollW
 */
@Service
@Order(10)
class EastMoneyCorporateActionCollector(
    private val client: EastMoneyCorporateActionClient,
    private val parser: EastMoneyCorporateActionParser,
) : CorporateActionCollector {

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
