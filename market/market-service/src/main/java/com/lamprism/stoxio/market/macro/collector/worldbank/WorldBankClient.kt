package com.lamprism.stoxio.market.macro.collector.worldbank

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import java.net.URLEncoder
import org.springframework.stereotype.Service

/**
 * REST client for the World Bank Indicators API.
 *
 * @author RollW
 */
@Service
class WorldBankClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getIndicator(
        countryCode: String,
        indicatorCode: String,
        startYear: Int,
        endYear: Int,
        context: SourceRequestContext? = null,
    ): String? {
        val uri = URI(
            "$BASE_URL/country/${encode(countryCode)}/indicator/${encode(indicatorCode)}" +
                    "?format=json&date=$startYear:$endYear&per_page=$PER_PAGE",
        )
        return runCatching {
            sourceDefenseChain.execute(
                OutboundHttpRequests.get(uri, context),
            ).requireResponse().bodyAsString()
        }.getOrNull()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val BASE_URL = "https://api.worldbank.org/v2"
        private const val PER_PAGE = 100
        private const val MIN_REQUEST_INTERVAL_MS = 700L
    }
}
