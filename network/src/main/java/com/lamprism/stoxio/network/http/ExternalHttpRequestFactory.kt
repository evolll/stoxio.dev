package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.network.health.SourceRequestContextHolder
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.URI
import kotlin.math.max
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.client.ClientHttpRequest
import org.springframework.http.client.ClientHttpRequestFactory
import org.springframework.http.client.ClientHttpResponse

/**
 * Selects an outbound channel per request and retries through the direct channel when configured.
 *
 * @author RollW
 */
class ExternalHttpRequestFactory(
    private val registry: ExternalHttpChannelRegistry,
    private val contextHolder: SourceRequestContextHolder,
) : ClientHttpRequestFactory {

    override fun createRequest(uri: URI, httpMethod: HttpMethod): ClientHttpRequest {
        return Request(uri, httpMethod, registry, contextHolder)
    }

    private class Request(
        private val uri: URI,
        private val method: HttpMethod,
        private val registry: ExternalHttpChannelRegistry,
        private val contextHolder: SourceRequestContextHolder,
    ) : ClientHttpRequest {

        private val headers = HttpHeaders()
        private val body = ByteArrayOutputStream()
        private val attributes = linkedMapOf<String, Any>()

        override fun getMethod(): HttpMethod {
            return method
        }

        override fun getURI(): URI {
            return uri
        }

        override fun getHeaders(): HttpHeaders {
            return headers
        }

        override fun getBody(): OutputStream {
            return body
        }

        override fun getAttributes(): MutableMap<String, Any> {
            return attributes
        }

        override fun execute(): ClientHttpResponse {
            val bytes = body.toByteArray()
            val channel = selectedChannel()
            return try {
                execute(channel, bytes)
            } catch (e: IOException) {
                val alreadyRetriedDirect = contextHolder.current()?.channelId == ExternalHttpChannelSpec.DIRECT_ID
                if (!registry.fallbackToDirect() || channel.isDirect || alreadyRetriedDirect) {
                    throw e
                }
                logger.warn("Outbound HTTP proxy channel '{}' failed for {}; retrying direct", channel.id, uri, e)
                execute(registry.direct(), bytes)
            }
        }

        private fun execute(channel: ExternalHttpChannel, bytes: ByteArray): ClientHttpResponse {
            val startedAt = System.nanoTime()
            contextHolder.current()?.let { context ->
                context.bindChannel(channel.id)
            }
            channel.beginRequest()
            attributes[CHANNEL_ATTRIBUTE] = channel
            val requestFactory = channel.requestFactory(
                redirectsEnabled = !redirectsDisabled(),
                insecureTls = registry.isInsecureTlsHost(uri.host),
            )
            val request = requestFactory.createRequest(uri, method)
            request.headers.putAll(headers)
            request.body.write(bytes)
            try {
                val response = request.execute()
                if (shouldRetryDirect(channel, response)) {
                    response.close()
                    channel.recordFailure(elapsedMillis(startedAt))
                    logger.warn(
                        "Outbound HTTP proxy channel '{}' returned proxy authentication failure for {}; retrying direct",
                        channel.id,
                        uri,
                    )
                    return execute(registry.direct(), bytes)
                }
                channel.recordSuccess(elapsedMillis(startedAt))
                logger.debug("Outbound HTTP {} {} via channel '{}' succeeded", method, uri, channel.id)
                return response
            } catch (e: IOException) {
                channel.recordFailure(elapsedMillis(startedAt))
                logger.warn("Outbound HTTP {} {} via channel '{}' failed: {}", method, uri, channel.id, e.message)
                throw e
            }
        }

        private fun selectedChannel(): ExternalHttpChannel {
            val value = attributes[CHANNEL_ATTRIBUTE]
            if (value is ExternalHttpChannel) {
                return value
            }
            if (value is String) {
                return registry.select(value)
            }
            return registry.select()
        }

        private fun redirectsDisabled(): Boolean {
            return attributes[DISABLE_REDIRECTS_ATTRIBUTE] == true
        }

        private fun shouldRetryDirect(channel: ExternalHttpChannel, response: ClientHttpResponse): Boolean {
            if (!registry.fallbackToDirect() || channel.isDirect) {
                return false
            }
            return response.statusCode.value() == PROXY_AUTHENTICATION_REQUIRED
        }

        private fun elapsedMillis(startedAt: Long): Long {
            return max(1L, (System.nanoTime() - startedAt) / NANOS_PER_MILLI)
        }
    }

    companion object {
        const val CHANNEL_ATTRIBUTE = ExternalHttpRequestAttributes.CHANNEL
        const val DISABLE_REDIRECTS_ATTRIBUTE = ExternalHttpRequestAttributes.DISABLE_REDIRECTS

        private const val PROXY_AUTHENTICATION_REQUIRED = 407
        private const val NANOS_PER_MILLI = 1_000_000L
        private val logger = LoggerFactory.getLogger(ExternalHttpRequestFactory::class.java)
    }
}
