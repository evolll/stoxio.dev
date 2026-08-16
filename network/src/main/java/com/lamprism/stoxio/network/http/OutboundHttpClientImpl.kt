package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.profile.BrowserRequestProfileInterceptor
import com.lamprism.stoxio.network.profile.BrowserRequestProfileResolver
import org.springframework.http.client.ClientHttpRequest
import org.springframework.http.client.ClientHttpResponse
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient

/**
 * Default [OutboundHttpClient] built on the shared [ExternalHttpRequestFactory].
 *
 * The RestClient intentionally has no default status handler: every HTTP status reaches the caller as
 * a raw [OutboundHttpResponse], and the source defense chain owns status classification. Browser
 * profile headers are applied per host by the shared interceptor. Response bodies are read up to the
 * per-request [OutboundHttpRequest.maxResponseBytes] bound.
 *
 * @author RollW
 */
@Component
class OutboundHttpClientImpl(
    private val channelRegistry: ExternalHttpChannelRegistry,
    browserRequestProfileResolver: BrowserRequestProfileResolver,
) : OutboundHttpClient {

    private val restClient: RestClient = RestClient.builder()
        .requestFactory(ExternalHttpRequestFactory(channelRegistry))
        .requestInterceptor(BrowserRequestProfileInterceptor(browserRequestProfileResolver))
        .build()

    override fun execute(request: OutboundHttpRequest): OutboundHttpResponse {
        val spec = restClient.method(request.method)
            .uri(request.uri)
            .headers { target -> target.putAll(request.headers) }
            .attribute(
                ExternalHttpRequestFactory.DISABLE_REDIRECTS_ATTRIBUTE,
                request.disableRedirects,
            )
            .apply {
                if (request.sourceRequestContext != null) {
                    attribute(
                        ExternalHttpRequestFactory.SOURCE_REQUEST_CONTEXT_ATTRIBUTE,
                        request.sourceRequestContext,
                    )
                }
                if (request.strictChannelId != null) {
                    attribute(ExternalHttpRequestFactory.STRICT_CHANNEL_ATTRIBUTE, request.strictChannelId)
                } else if (request.sourceRequestContext == null && request.preferredChannelId != null) {
                    attribute(
                        ExternalHttpRequestFactory.CHANNEL_ATTRIBUTE,
                        channelRegistry.select(request.preferredChannelId),
                    )
                }
            }
        if (request.body.isNotEmpty()) {
            spec.body(request.body)
        }
        lateinit var observedRequest: ClientHttpRequest
        return spec
            .httpRequest { httpRequest -> observedRequest = httpRequest }
            .exchange { _, response ->
                OutboundHttpResponse(
                    statusCode = response.statusCode.value(),
                    headers = response.headers,
                    body = readBoundedBody(response, request.maxResponseBytes),
                    channelId = responseChannelId(observedRequest, request.sourceRequestContext),
                )
            }
    }

    override fun <T> executeStreaming(
        request: OutboundHttpRequest,
        handler: (OutboundHttpStream) -> T,
    ): T {
        val spec = restClient.method(request.method)
            .uri(request.uri)
            .headers { target -> target.putAll(request.headers) }
            .attribute(
                ExternalHttpRequestFactory.DISABLE_REDIRECTS_ATTRIBUTE,
                request.disableRedirects,
            )
            .apply {
                if (request.sourceRequestContext != null) {
                    attribute(
                        ExternalHttpRequestFactory.SOURCE_REQUEST_CONTEXT_ATTRIBUTE,
                        request.sourceRequestContext,
                    )
                }
                if (request.strictChannelId != null) {
                    attribute(ExternalHttpRequestFactory.STRICT_CHANNEL_ATTRIBUTE, request.strictChannelId)
                } else if (request.sourceRequestContext == null && request.preferredChannelId != null) {
                    attribute(
                        ExternalHttpRequestFactory.CHANNEL_ATTRIBUTE,
                        channelRegistry.select(request.preferredChannelId),
                    )
                }
            }
        if (request.body.isNotEmpty()) {
            spec.body(request.body)
        }
        lateinit var observedRequest: ClientHttpRequest
        return spec
            .httpRequest { httpRequest -> observedRequest = httpRequest }
            .exchange { _, response ->
                handler(
                    OutboundHttpStream(
                        statusCode = response.statusCode.value(),
                        headers = response.headers,
                        body = BoundedInputStream(response.body, request.maxResponseBytes),
                        channelId = responseChannelId(observedRequest, request.sourceRequestContext),
                    ),
                )
            }
    }

    private fun readBoundedBody(
        response: ClientHttpResponse,
        maxBytes: Int,
    ): ByteArray {
        if (response.headers.contentLength > maxBytes) {
            throw ResponseBodyTooLargeException(maxBytes)
        }
        val bytes = response.body.readNBytes(maxBytes + 1)
        if (bytes.size > maxBytes) {
            throw ResponseBodyTooLargeException(maxBytes)
        }
        return bytes
    }

    private fun responseChannelId(
        httpRequest: ClientHttpRequest,
        sourceRequestContext: SourceRequestContext?,
    ): String? {
        sourceRequestContext?.channelId?.let { channelId -> return channelId }
        return when (val channel = httpRequest.attributes[ExternalHttpRequestFactory.CHANNEL_ATTRIBUTE]) {
            is ExternalHttpChannel -> channel.id
            is String -> channel
            else -> null
        }
    }
}
