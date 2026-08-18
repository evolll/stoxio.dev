package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.network.health.SourceRequestContext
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
 * Selects an outbound channel per request and retries transport failures and anti-bot HTTP statuses
 * through the remaining eligible channels.
 *
 * @author RollW
 */
class ExternalHttpRequestFactory(
    private val registry: ExternalHttpChannelRegistry,
    private val channelFailoverPolicy: ExternalChannelFailoverPolicy = ExternalChannelFailoverPolicy(),
) : ClientHttpRequestFactory {

    override fun createRequest(uri: URI, httpMethod: HttpMethod): ClientHttpRequest {
        return Request(uri, httpMethod, registry, channelFailoverPolicy)
    }

    private class Request(
        private val uri: URI,
        private val method: HttpMethod,
        private val registry: ExternalHttpChannelRegistry,
        private val channelFailoverPolicy: ExternalChannelFailoverPolicy,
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
            val channels = requestChannels()
            for (index in channels.indices) {
                val channel = channels[index]
                try {
                    val response = execute(channel, bytes)
                    if (!channelFailoverPolicy.shouldFailover(method, response.statusCode.value())) {
                        return response
                    }
                    if (index == channels.lastIndex) {
                        logger.warn(
                            "Outbound HTTP request exhausted {} channel attempt(s) for {}; " +
                                    "last channel='{}', status={}",
                            channels.size,
                            uri,
                            channel.id,
                            response.statusCode.value(),
                        )
                        return response
                    }
                    runCatching { response.close() }
                    channel.recordBlocked()
                    logger.debug(
                        "Outbound HTTP {} for {} on channel '{}' returned a retryable status; retrying via channel '{}'",
                        method,
                        uri,
                        channel.id,
                        channels[index + 1].id,
                    )
                } catch (e: IOException) {
                    if (index == channels.lastIndex) {
                        logDirectFallbackHint(channel, channels.size > 1)
                        logger.warn(
                            "Outbound HTTP request failed after {} channel attempt(s) for {}; last channel='{}', reason={}",
                            channels.size,
                            uri,
                            channel.id,
                            failureDescription(e),
                        )
                        throw e
                    }
                    logger.debug(
                        "Outbound HTTP channel '{}' failed for {}; retrying via channel '{}': {}",
                        channel.id,
                        uri,
                        channels[index + 1].id,
                        failureDescription(e),
                    )
                }
            }
            throw IOException("No outbound HTTP channel is available for $uri")
        }

        private fun logDirectFallbackHint(channel: ExternalHttpChannel, failoverWasEnabled: Boolean) {
            if (failoverWasEnabled && !channel.isDirect && !registry.fallbackToDirect()) {
                logger.warn(
                    "Outbound HTTP direct fallback is disabled after proxy channel failure; " +
                            "enable '{}' to try direct access",
                    ExternalHttpConfigKeys.PROXY_FALLBACK_TO_DIRECT.key.name,
                )
            }
        }

        private fun requestChannels(): List<ExternalHttpChannel> {
            val strictChannel = attributes[STRICT_CHANNEL_ATTRIBUTE]
            if (strictChannel is String) {
                return listOf(registry.select(strictChannel))
            }
            val configuredChannel = attributes[CHANNEL_ATTRIBUTE]
            if (configuredChannel is String) {
                return listOf(registry.select(configuredChannel))
            }

            val requestContext = requestContext()
            val selected = if (configuredChannel is ExternalHttpChannel) {
                configuredChannel
            } else {
                registry.select(requestContext?.channelId)
            }
            val candidates = registry.selectionOrder()
            return buildList {
                add(selected)
                candidates.filter { candidate -> candidate.id != selected.id }.forEach(::add)
            }.take(registry.maxChannelAttempts())
        }

        private fun execute(
            channel: ExternalHttpChannel,
            bytes: ByteArray,
        ): ClientHttpResponse {
            val startedAt = System.nanoTime()
            requestContext()?.bindChannel(channel.id)
            channel.beginRequest()
            attributes[CHANNEL_ATTRIBUTE] = channel
            val requestMode = ChannelRequestMode.of(
                redirectsEnabled = !redirectsDisabled(),
                insecureTls = registry.isInsecureTlsHost(uri.host),
            )
            val requestFactory = channel.requestFactory(requestMode)
            val request = requestFactory.createRequest(uri, method)
            request.headers.putAll(headers)
            request.body.write(bytes)
            try {
                val response = request.execute()
                channel.recordSuccess(elapsedMillis(startedAt))
                logger.debug("Outbound HTTP {} {} via channel '{}' succeeded", method, uri, channel.id)
                return response
            } catch (e: IOException) {
                channel.recordFailure(elapsedMillis(startedAt))
                throw e
            }
        }

        private fun redirectsDisabled(): Boolean {
            return attributes[DISABLE_REDIRECTS_ATTRIBUTE] == true
        }

        private fun requestContext(): SourceRequestContext? {
            return attributes[SOURCE_REQUEST_CONTEXT_ATTRIBUTE] as? SourceRequestContext
        }

        private fun failureDescription(failure: IOException): String {
            val message = failure.message?.trim()
            if (!message.isNullOrEmpty()) {
                return message.take(MAX_FAILURE_DESCRIPTION_LENGTH)
            }
            return failure.javaClass.simpleName
        }

        private fun elapsedMillis(startedAt: Long): Long {
            return max(1L, (System.nanoTime() - startedAt) / NANOS_PER_MILLI)
        }

    }

    companion object {
        const val CHANNEL_ATTRIBUTE = ExternalHttpRequestAttributes.CHANNEL
        const val STRICT_CHANNEL_ATTRIBUTE = ExternalHttpRequestAttributes.STRICT_CHANNEL
        const val SOURCE_REQUEST_CONTEXT_ATTRIBUTE = ExternalHttpRequestAttributes.SOURCE_REQUEST_CONTEXT
        const val DISABLE_REDIRECTS_ATTRIBUTE = ExternalHttpRequestAttributes.DISABLE_REDIRECTS

        private const val MAX_FAILURE_DESCRIPTION_LENGTH = 240
        private const val NANOS_PER_MILLI = 1_000_000L
        private val logger = LoggerFactory.getLogger(ExternalHttpRequestFactory::class.java)
    }
}
