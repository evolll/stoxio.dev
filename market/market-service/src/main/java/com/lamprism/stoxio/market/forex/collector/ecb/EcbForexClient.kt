package com.lamprism.stoxio.market.forex.collector.ecb

import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.net.URI
import java.net.URLEncoder
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * REST client for the ECB Data Portal SDMX API.
 *
 * @author RollW
 */
@Service
class EcbForexClient(
    private val restClient: RestClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS)

    fun getCsv(flow: String, key: String, observations: Int): String? {
        val uri = URI(
            "$BASE_URL/${encode(flow)}/${encode(key)}" +
                    "?lastNObservations=$observations&format=csvdata",
        )
        return rateLimiter.throttled {
            runCatching {
                restClient.get()
                    .uri(uri)
                    .retrieve()
                    .body(String::class.java)
            }.getOrNull()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val BASE_URL = "https://data-api.ecb.europa.eu/service/data"
        private const val MIN_REQUEST_INTERVAL_MS = 700L
    }
}
