package com.lamprism.stoxio.network.http

import java.net.InetAddress
import java.net.URI

/**
 * Guards server-side HTTP fetching from private-network and non-web targets.
 *
 * @author RollW
 */
class ExternalUrlPolicy {

    fun resolveAllowed(rawUrl: String?): URI? {
        return resolveAllowedTarget(rawUrl)?.uri
    }

    fun resolveAllowedTarget(rawUrl: String?): ExternalUrlTarget? {
        if (rawUrl.isNullOrBlank()) {
            return null
        }
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return null
        return resolveAllowedTarget(uri)
    }

    fun resolveAllowedRedirect(current: URI, location: String?): URI? {
        return resolveAllowedRedirectTarget(current, location)?.uri
    }

    fun resolveAllowedRedirectTarget(current: URI, location: String?): ExternalUrlTarget? {
        if (location.isNullOrBlank()) {
            return null
        }
        val redirected = runCatching { current.resolve(location.trim()) }.getOrNull() ?: return null
        return resolveAllowedTarget(redirected)
    }

    private fun resolveAllowedTarget(uri: URI): ExternalUrlTarget? {
        if (!isAllowedScheme(uri) || !uri.userInfo.isNullOrBlank() || !isAllowedPort(uri)) {
            return null
        }
        val host = uri.host ?: return null
        if (isLocalHostName(host)) {
            return null
        }
        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull() ?: return null
        if (addresses.isEmpty() || addresses.any(::isBlockedAddress)) {
            return null
        }
        return ExternalUrlTarget(uri, addresses.toList())
    }

    private fun isAllowedScheme(uri: URI): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        return scheme == HTTP_SCHEME || scheme == HTTPS_SCHEME
    }

    private fun isAllowedPort(uri: URI): Boolean {
        val port = uri.port
        return port == DEFAULT_PORT || port == HTTP_PORT || port == HTTPS_PORT
    }

    private fun isLocalHostName(host: String): Boolean {
        val normalized = host.trimEnd('.').lowercase()
        return normalized == LOCALHOST || normalized.endsWith(LOCALHOST_SUFFIX)
    }

    private fun isBlockedAddress(address: InetAddress): Boolean {
        return address.isAnyLocalAddress ||
                address.isLoopbackAddress ||
                address.isLinkLocalAddress ||
                address.isSiteLocalAddress ||
                address.isMulticastAddress ||
                address.isUniqueLocalAddress() ||
                address.isCloudMetadataAddress()
    }

    private fun InetAddress.isUniqueLocalAddress(): Boolean {
        val bytes = address
        if (bytes.size != IPV6_BYTES) {
            return false
        }
        val first = bytes[0].toInt() and BYTE_MASK
        return first in IPV6_UNIQUE_LOCAL_START..IPV6_UNIQUE_LOCAL_END
    }

    private fun InetAddress.isCloudMetadataAddress(): Boolean {
        val bytes = address
        if (bytes.size != IPV4_BYTES) {
            return false
        }
        val first = bytes[0].toInt() and BYTE_MASK
        val second = bytes[1].toInt() and BYTE_MASK
        val third = bytes[2].toInt() and BYTE_MASK
        val fourth = bytes[3].toInt() and BYTE_MASK
        return first == CLOUD_METADATA_FIRST &&
                second == CLOUD_METADATA_SECOND &&
                third == CLOUD_METADATA_THIRD &&
                fourth == CLOUD_METADATA_FOURTH
    }

    private companion object {
        private const val HTTP_SCHEME = "http"
        private const val HTTPS_SCHEME = "https"
        private const val DEFAULT_PORT = -1
        private const val HTTP_PORT = 80
        private const val HTTPS_PORT = 443
        private const val LOCALHOST = "localhost"
        private const val LOCALHOST_SUFFIX = ".localhost"
        private const val IPV4_BYTES = 4
        private const val IPV6_BYTES = 16
        private const val BYTE_MASK = 0xff
        private const val IPV6_UNIQUE_LOCAL_START = 0xfc
        private const val IPV6_UNIQUE_LOCAL_END = 0xfd
        private const val CLOUD_METADATA_FIRST = 169
        private const val CLOUD_METADATA_SECOND = 254
        private const val CLOUD_METADATA_THIRD = 169
        private const val CLOUD_METADATA_FOURTH = 254
    }
}
