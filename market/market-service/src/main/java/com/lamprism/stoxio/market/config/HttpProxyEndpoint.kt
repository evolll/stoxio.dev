package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.config.ConfigProvider
import java.net.URI
import java.net.URISyntaxException
import org.apache.hc.client5.http.auth.UsernamePasswordCredentials
import org.apache.hc.core5.http.HttpHost
import org.slf4j.logger

/**
 * Parsed HTTP proxy endpoint with optional per-proxy credentials.
 *
 * @author RollW
 */
internal class HttpProxyEndpoint private constructor(
    val host: HttpHost,
    val credentials: UsernamePasswordCredentials?,
) {

    companion object {
        private const val HTTP_SCHEME = "http"
        private const val HTTPS_SCHEME = "https"
        private const val SCHEME_SEPARATOR = "://"

        private val logger = logger<HttpProxyEndpoint>()

        fun configured(configProvider: ConfigProvider): List<HttpProxyEndpoint> {
            return (configProvider[MarketHttpConfigKeys.PROXIES] ?: emptySet())
                .asSequence()
                .map { it.trim() }
                .mapNotNull { parse(it) }
                .toList()
        }

        fun parse(value: String): HttpProxyEndpoint? {
            if (value.isEmpty()) {
                return null
            }

            val uri = try {
                URI(withDefaultScheme(value))
            } catch (e: URISyntaxException) {
                logger.debug("Ignoring invalid HTTP proxy entry", e)
                return null
            } catch (e: IllegalArgumentException) {
                logger.debug("Ignoring invalid HTTP proxy entry", e)
                return null
            }

            val scheme = uri.scheme?.lowercase()
            if (scheme != HTTP_SCHEME && scheme != HTTPS_SCHEME) {
                logger.debug("Ignoring HTTP proxy entry with unsupported scheme '{}'", scheme)
                return null
            }

            val hostName = uri.host
            if (hostName.isNullOrBlank()) {
                logger.debug("Ignoring HTTP proxy entry without a host")
                return null
            }
            if (uri.port <= 0) {
                logger.debug("Ignoring HTTP proxy entry without an explicit port")
                return null
            }

            val host = HttpHost(scheme, hostName, uri.port)
            return HttpProxyEndpoint(host, parseCredentials(uri.userInfo))
        }

        private fun withDefaultScheme(value: String): String {
            if (value.contains(SCHEME_SEPARATOR)) {
                return value
            }
            return "$HTTP_SCHEME$SCHEME_SEPARATOR$value"
        }

        private fun parseCredentials(userInfo: String?): UsernamePasswordCredentials? {
            if (userInfo.isNullOrEmpty()) {
                return null
            }

            val separator = userInfo.indexOf(':')
            val username = if (separator >= 0) userInfo.substring(0, separator) else userInfo
            val password = if (separator >= 0) userInfo.substring(separator + 1) else ""
            if (username.isEmpty()) {
                return null
            }

            return UsernamePasswordCredentials(username, password.toCharArray())
        }
    }
}
