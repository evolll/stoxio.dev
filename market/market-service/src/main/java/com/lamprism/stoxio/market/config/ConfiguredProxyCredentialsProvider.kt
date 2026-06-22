package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.config.ConfigProvider
import org.apache.hc.client5.http.auth.AuthScope
import org.apache.hc.client5.http.auth.Credentials
import org.apache.hc.client5.http.auth.CredentialsProvider
import org.apache.hc.core5.http.protocol.HttpContext

/**
 * Resolves proxy credentials from the current market HTTP proxy pool configuration.
 *
 * @author RollW
 */
internal class ConfiguredProxyCredentialsProvider(
    private val configProvider: ConfigProvider,
) : CredentialsProvider {

    override fun getCredentials(authScope: AuthScope, context: HttpContext): Credentials? {
        return HttpProxyEndpoint.configured(configProvider)
            .firstOrNull { matches(authScope, it) }
            ?.credentials
    }

    private fun matches(authScope: AuthScope, endpoint: HttpProxyEndpoint): Boolean {
        val scopeHost = authScope.host ?: return false
        return scopeHost.equals(endpoint.host.hostName, ignoreCase = true) && authScope.port == endpoint.host.port
    }
}
