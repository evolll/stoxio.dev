package com.lamprism.stoxio.market.corporate.collector.alphavantage

import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.config.MarketSourceConfigKeys
import com.lamprism.stoxio.market.corporate.CorporateAction
import com.lamprism.stoxio.market.corporate.CorporateActionCollector
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Collects overseas corporate actions from Alpha Vantage.
 *
 * @author RollW
 */
@Service
@Order(50)
class AlphaVantageCorporateActionCollector(
    private val client: AlphaVantageCorporateActionClient,
    objectMapper: ObjectMapper,
    private val configProvider: ConfigProvider,
) : CorporateActionCollector {

    private val parser = AlphaVantageCorporateActionParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsCorporateActions(type: InstrumentType, region: Region): Boolean {
        return type in SUPPORTED_TYPES && region in SUPPORTED_REGIONS && isEnabled()
    }

    override fun fetchCorporateActions(
        id: InstrumentId,
        fromDate: LocalDate?,
    ): List<CorporateAction> {
        val apiKey = apiKey() ?: return emptyList()
        val result = ArrayList<CorporateAction>()
        client.getDividends(id.code, apiKey)?.let { body ->
            result.addAll(parser.parseDividends(id, body))
        }
        client.getSplits(id.code, apiKey)?.let { body ->
            result.addAll(parser.parseSplits(id, body))
        }
        return result
            .filter { action -> fromDate == null || !action.effectiveDate.isBefore(fromDate) }
            .sortedWith(compareBy<CorporateAction> { it.effectiveDate }.thenBy { it.sourceEventKey })
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED] &&
                !apiKey().isNullOrBlank()
    }

    private fun apiKey(): String? {
        return configProvider[MarketSourceConfigKeys.ALPHA_VANTAGE_API_KEY, MarketSourceConfigKeys.DEFAULT_BLANK]
            .takeIf { it.isNotBlank() }
    }

    companion object {
        private const val SOURCE_NAME = "alphavantage"
        private val SUPPORTED_TYPES = setOf(InstrumentType.STOCK, InstrumentType.ETF)
        private val SUPPORTED_REGIONS = setOf(Region.US, Region.HK)
    }
}
