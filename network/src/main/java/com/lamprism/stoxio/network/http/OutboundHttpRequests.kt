package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.network.health.SourceRequestContext
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType

/**
 * Factories for the [OutboundHttpRequest] intents used by source defense chain callers.
 *
 * @author RollW
 */
object OutboundHttpRequests {

    @JvmStatic
    fun get(
        uri: URI,
        context: SourceRequestContext? = null,
        headers: Map<String, String> = emptyMap(),
    ): OutboundHttpRequest =
        OutboundHttpRequest(
            uri = uri,
            method = HttpMethod.GET,
            headers = headersOf(headers),
            preferredChannelId = context?.channelId,
            sourceRequestContext = context,
        )

    @JvmStatic
    fun postForm(
        uri: URI,
        form: Map<String, String>,
        context: SourceRequestContext? = null,
        headers: Map<String, String> = emptyMap(),
    ): OutboundHttpRequest {
        val requestHeaders = headersOf(headers)
        requestHeaders.contentType = MediaType.APPLICATION_FORM_URLENCODED
        return OutboundHttpRequest(
            uri = uri,
            method = HttpMethod.POST,
            headers = requestHeaders,
            body = formBody(form).toByteArray(StandardCharsets.UTF_8),
            preferredChannelId = context?.channelId,
            sourceRequestContext = context,
        )
    }

    private fun headersOf(headers: Map<String, String>): HttpHeaders =
        HttpHeaders().apply {
            for ((name, value) in headers) {
                set(name, value)
            }
        }

    private fun formBody(form: Map<String, String>): String =
        form.entries.joinToString(PARAMETER_SEPARATOR) { entry ->
            "${encode(entry.key)}=${encode(entry.value)}"
        }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8)

    private const val PARAMETER_SEPARATOR = "&"
}
