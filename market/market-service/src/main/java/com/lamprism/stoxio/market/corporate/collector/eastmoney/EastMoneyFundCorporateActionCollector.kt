package com.lamprism.stoxio.market.corporate.collector.eastmoney

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.corporate.CorporateAction
import com.lamprism.stoxio.market.corporate.CorporateActionCollector
import java.time.LocalDate
import java.time.Year
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Collects mainland fund distributions and split conversions from EastMoney fund pages.
 *
 * @author RollW
 */
@Service
@Order(15)
class EastMoneyFundCorporateActionCollector(
    private val client: EastMoneyFundCorporateActionClient,
) : CorporateActionCollector {

    private val parser = EastMoneyFundCorporateActionParser()

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsCorporateActions(type: InstrumentType, region: Region): Boolean {
        return type == InstrumentType.FUND && region == Region.CN
    }

    override fun fetchCorporateActions(
        id: InstrumentId,
        fromDate: LocalDate?,
    ): List<CorporateAction> {
        val actions = LinkedHashMap<String, CorporateAction>()
        collectDetailPage(id).forEach { action -> actions[action.sourceEventKey] = action }
        collectIndexPages(id, fromDate).forEach { action -> actions[action.sourceEventKey] = action }
        return actions.values
            .filter { action -> fromDate == null || !action.effectiveDate.isBefore(fromDate) }
            .sortedWith(compareBy<CorporateAction> { it.effectiveDate }.thenBy { it.sourceEventKey })
    }

    private fun collectDetailPage(id: InstrumentId): List<CorporateAction> {
        val body = client.getFundActionPage(id.code)
        return parser.parseDetailPage(id, body)
    }

    private fun collectIndexPages(id: InstrumentId, fromDate: LocalDate?): List<CorporateAction> {
        val years = yearsToScan(fromDate)
        val actions = ArrayList<CorporateAction>()
        for (year in years) {
            actions.addAll(parser.parseDividendIndex(id, client.getFundDividendIndex(year)))
            actions.addAll(parser.parseSplitIndex(id, client.getFundSplitIndex(year)))
        }
        return actions
    }

    private fun yearsToScan(fromDate: LocalDate?): List<Year> {
        val current = Year.now()
        val start = fromDate?.let { Year.of(it.year) } ?: current.minusYears(DEFAULT_LOOKBACK_YEARS)
        val years = ArrayList<Year>()
        var year = start
        while (!year.isAfter(current)) {
            years.add(year)
            year = year.plusYears(1)
        }
        return years
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney-fund"
        private const val DEFAULT_LOOKBACK_YEARS = 5L
    }
}
