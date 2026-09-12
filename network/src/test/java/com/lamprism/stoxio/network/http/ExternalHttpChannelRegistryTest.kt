package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.config.ConfigReader
import com.lamprism.stoxio.config.ConfigSource
import com.lamprism.stoxio.config.ConfigSpecification
import com.lamprism.stoxio.config.ConfigValue
import com.lamprism.stoxio.config.ReadonlyConfigProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.apache.hc.client5.http.cookie.BasicCookieStore

/**
 * Verifies the read model exposed for outbound HTTP channels.
 *
 * @author RollW
 */
class ExternalHttpChannelRegistryTest {

    @Test
    fun `lists configured channels and direct fallback without exposing credentials`() {
        val registry = registry(
            proxies = setOf("http://user:secret@proxy.example:8080"),
            fallbackToDirect = true,
        )

        try {
            val channels = registry.listAll()
            val proxy = channels.single { !it.direct }

            assertEquals(2, channels.size)
            assertEquals("http", proxy.scheme)
            assertEquals("proxy.example", proxy.host)
            assertEquals(8080, proxy.port)
            assertTrue(proxy.hasCredentials)
            assertFalse(proxy.id.contains("secret"))
            assertTrue(channels.any { it.direct && it.id == ExternalHttpChannelSpec.DIRECT_ID })
        } finally {
            registry.destroy()
        }
    }

    @Test
    fun `lists direct channel when no proxy is configured`() {
        val registry = registry(proxies = emptySet(), fallbackToDirect = false)

        try {
            assertEquals(
                listOf(ExternalHttpChannelSpec.DIRECT_ID),
                registry.listAll().map { it.id },
            )
        } finally {
            registry.destroy()
        }
    }

    private fun registry(proxies: Set<String>, fallbackToDirect: Boolean): ExternalHttpChannelRegistry {
        return ExternalHttpChannelRegistry(
            ReadonlyConfigProvider(TestConfigReader(proxies, fallbackToDirect)),
            EmptyCookieStoreProvider(),
            emptyList(),
            PinnedDnsRoutingImpl(),
        )
    }

    private class TestConfigReader(
        private val proxies: Set<String>,
        private val fallbackToDirect: Boolean,
    ) : ConfigReader {
        override val metadata: ConfigReader.Metadata = ConfigReader.Metadata("test")

        override fun get(key: String): String? = null

        override fun get(key: String, defaultValue: String?): String? = defaultValue

        @Suppress("UNCHECKED_CAST")
        override fun <T, V> get(specification: ConfigSpecification<T, V>): T? {
            return when (specification.key.name) {
                ExternalHttpConfigKeys.PROXIES.key.name -> proxies as T
                ExternalHttpConfigKeys.PROXY_FALLBACK_TO_DIRECT.key.name -> fallbackToDirect as T
                else -> null
            }
        }

        override fun <T, V> get(specification: ConfigSpecification<T, V>, defaultValue: T): T {
            return get(specification) ?: defaultValue
        }

        override fun <T, V> getValue(specification: ConfigSpecification<T, V>): ConfigValue<T, V> {
            return com.lamprism.stoxio.config.SnapshotConfigValue(
                get(specification),
                ConfigSource.LOCAL,
                specification,
            )
        }

        override fun list(specifications: List<ConfigSpecification<*, *>>): List<ConfigValue<*, *>> {
            return specifications.map { specification -> getValue(specification) }
        }
    }

    private class EmptyCookieStoreProvider : ExternalHttpCookieStoreProvider {
        override fun cookieStore(channelId: String): BasicCookieStore = BasicCookieStore()

        override fun removeCookies(channelId: String, host: String) = Unit
    }
}
