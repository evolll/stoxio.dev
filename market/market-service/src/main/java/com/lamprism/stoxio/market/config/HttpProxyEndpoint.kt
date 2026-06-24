package com.lamprism.stoxio.market.config

import java.net.InetSocketAddress
import java.net.URI
import java.net.URISyntaxException
import org.apache.hc.client5.http.auth.UsernamePasswordCredentials
import org.apache.hc.core5.http.HttpHost
import org.slf4j.logger

/**
 * Parsed proxy endpoint with optional per-proxy credentials.
 *
 * @author RollW
 */
internal class HttpProxyEndpoint private constructor(
    val scheme: ProxyScheme,
    val hostName: String,
    val port: Int,
    val credentials: UsernamePasswordCredentials?,
    private val credentialKey: String?,
) {

    val id: String = buildId()

    val httpHost: HttpHost
        get() = HttpHost(scheme.uriScheme, hostName, port)

    val socksAddress: InetSocketAddress
        get() = InetSocketAddress(hostName, port)

    val hasCredentials: Boolean
        get() = credentials != null

    val isSocks: Boolean
        get() = scheme == ProxyScheme.SOCKS || scheme == ProxyScheme.SOCKS4 || scheme == ProxyScheme.SOCKS5

    private fun buildId(): String {
        val user = if (credentials == null) "" else "@"
        val credentialSuffix = if (credentialKey == null) "" else "#$credentialKey"
        return "${scheme.uriScheme}://$user$hostName:$port$credentialSuffix"
    }

    enum class ProxyScheme(
        val uriScheme: String,
    ) {
        HTTP("http"),
        HTTPS("https"),
        SOCKS("socks"),
        SOCKS4("socks4"),
        SOCKS5("socks5"),
    }

    companion object {
        private const val HTTP_SCHEME = "http"
        private const val HTTPS_SCHEME = "https"
        private const val SOCKS_SCHEME = "socks"
        private const val SOCKS4_SCHEME = "socks4"
        private const val SOCKS5_SCHEME = "socks5"
        private const val SCHEME_SEPARATOR = "://"

        private val logger = logger<HttpProxyEndpoint>()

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
            val proxyScheme = parseScheme(scheme)
            if (proxyScheme == null) {
                logger.warn("Ignoring proxy entry with unsupported scheme '{}'", scheme)
                return null
            }

            val hostName = uri.host
            if (hostName.isNullOrBlank()) {
                logger.warn("Ignoring proxy entry without a host")
                return null
            }
            if (uri.port <= 0) {
                logger.warn("Ignoring proxy entry without an explicit port")
                return null
            }

            val credentials = parseCredentials(uri.userInfo)
            if (proxyScheme == ProxyScheme.SOCKS || proxyScheme == ProxyScheme.SOCKS4 || proxyScheme == ProxyScheme.SOCKS5) {
                if (credentials != null) {
                    logger.warn(
                        "Ignoring SOCKS proxy credentials for {}:{}; use an HTTP proxy URI when credentials are required",
                        hostName,
                        uri.port
                    )
                    return null
                }
            }

            return HttpProxyEndpoint(proxyScheme, hostName, uri.port, credentials, credentialKey(uri.userInfo))
        }

        private fun withDefaultScheme(value: String): String {
            if (value.contains(SCHEME_SEPARATOR)) {
                return value
            }
            return "$HTTP_SCHEME$SCHEME_SEPARATOR$value"
        }

        private fun parseScheme(scheme: String?): ProxyScheme? = when (scheme) {
            HTTP_SCHEME -> ProxyScheme.HTTP
            HTTPS_SCHEME -> ProxyScheme.HTTPS
            SOCKS_SCHEME -> ProxyScheme.SOCKS
            SOCKS4_SCHEME -> ProxyScheme.SOCKS4
            SOCKS5_SCHEME -> ProxyScheme.SOCKS5
            else -> null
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

        private fun credentialKey(userInfo: String?): String? {
            if (userInfo.isNullOrEmpty()) {
                return null
            }
            return Integer.toUnsignedString(userInfo.hashCode(), 16)
        }
    }
}
