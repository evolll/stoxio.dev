package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.http.ExternalHttpChannelRegistry
import com.lamprism.stoxio.network.http.ExternalHttpRequestFactory
import com.lamprism.stoxio.network.http.ResponseBodyTooLargeException
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.client.ClientHttpResponse
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient

/**
 * Default [ChannelBoundHttpClient].
 *
 * The channel id is passed as a string attribute, which the shared request factory treats as a strict
 * single channel without transport failover. Recovery work therefore never crosses proxies.
 * Response bodies are read with a fixed size bound so recovery requests cannot retain unbounded pages.
 *
 * @author RollW
 */
@Component
class ChannelBoundHttpClientImpl(
    channelRegistry: ExternalHttpChannelRegistry,
) : ChannelBoundHttpClient {

    private val restClient = RestClient.builder()
        .requestFactory(ExternalHttpRequestFactory(channelRegistry))
        .build()

    override fun get(
        channelId: String,
        uri: URI,
        headers: Map<String, String>,
    ): ChannelBoundHttpResponse =
        restClient.get()
            .uri(uri)
            .attribute(ExternalHttpRequestFactory.STRICT_CHANNEL_ATTRIBUTE, channelId)
            .headers { target -> applyHeaders(target, headers) }
            .exchange { _, response ->
                ChannelBoundHttpResponse(
                    response.statusCode.value(),
                    readBoundedText(response),
                    response.headers,
                )
            }

    override fun postForm(
        channelId: String,
        uri: URI,
        form: Map<String, String>,
        headers: Map<String, String>,
    ): ChannelBoundHttpResponse {
        val body = form.entries.joinToString(PARAMETER_SEPARATOR) { entry ->
            "${encode(entry.key)}=${encode(entry.value)}"
        }
        return restClient.post()
            .uri(uri)
            .attribute(ExternalHttpRequestFactory.STRICT_CHANNEL_ATTRIBUTE, channelId)
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .headers { target -> applyHeaders(target, headers) }
            .body(body)
            .exchange { _, response ->
                ChannelBoundHttpResponse(
                    response.statusCode.value(),
                    readBoundedText(response),
                    response.headers,
                )
            }
    }

    override fun getStatus(
        channelId: String,
        uri: URI,
        headers: Map<String, String>,
    ): ChannelBoundHttpStatus =
        restClient.get()
            .uri(uri)
            .attribute(ExternalHttpRequestFactory.STRICT_CHANNEL_ATTRIBUTE, channelId)
            .headers { target -> applyHeaders(target, headers) }
            .exchange { _, response ->
                ChannelBoundHttpStatus(response.statusCode.value(), response.headers)
            }

    private fun readBoundedText(response: ClientHttpResponse): String {
        val bytes = readBoundedBytes(response)
        return String(bytes, charsetOf(response))
    }

    private fun charsetOf(response: ClientHttpResponse): Charset =
        runCatching { response.headers.contentType?.charset }.getOrNull() ?: StandardCharsets.UTF_8

    private fun readBoundedBytes(response: ClientHttpResponse): ByteArray {
        if (response.headers.contentLength > MAX_RESPONSE_BYTES) {
            throw ResponseBodyTooLargeException(MAX_RESPONSE_BYTES)
        }
        val bytes = response.body.readNBytes(MAX_RESPONSE_BYTES + 1)
        if (bytes.size > MAX_RESPONSE_BYTES) {
            throw ResponseBodyTooLargeException(MAX_RESPONSE_BYTES)
        }
        return bytes
    }

    private fun applyHeaders(target: HttpHeaders, headers: Map<String, String>) {
        for ((name, value) in headers) {
            target.set(name, value)
        }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8)

    companion object {
        private const val PARAMETER_SEPARATOR = "&"
        private const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024
    }
}
