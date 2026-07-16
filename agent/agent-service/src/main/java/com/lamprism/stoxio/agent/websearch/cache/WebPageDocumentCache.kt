package com.lamprism.stoxio.agent.websearch.cache

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.agent.config.WebFetchConfigKeys
import com.lamprism.stoxio.agent.websearch.fetch.WebPageDocument
import com.lamprism.stoxio.config.ConfigProvider
import org.springframework.stereotype.Component
import java.time.Duration

/**
 * Retains only extracted text needed for short-lived continuation reads.
 * Raw HTML, parsed documents, headers, and cookies are never cached here.
 *
 * @author RollW
 */
@Component
class WebPageDocumentCache(
    configProvider: ConfigProvider,
) {
    private val cache: Cache<String, WebPageDocument>? = buildCache(configProvider)

    fun find(url: String): WebPageDocument? = cache?.getIfPresent(url)

    fun put(url: String, document: WebPageDocument) {
        cache?.put(url, document)
    }

    private fun buildCache(configProvider: ConfigProvider): Cache<String, WebPageDocument>? {
        val maximumBytes = configProvider[
            WebFetchConfigKeys.CACHE_MAX_BYTES,
            WebFetchConfigKeys.DEFAULT_CACHE_MAX_BYTES,
        ].coerceAtLeast(0)
        if (maximumBytes == 0L) {
            return null
        }
        val ttlSeconds = configProvider[
            WebFetchConfigKeys.CACHE_TTL_SECONDS,
            WebFetchConfigKeys.DEFAULT_CACHE_TTL_SECONDS,
        ].coerceAtLeast(1)
        return Caffeine.newBuilder()
            .maximumWeight(maximumBytes)
            .weigher<String, WebPageDocument> { _, document -> estimatedBytes(document) }
            .expireAfterAccess(Duration.ofSeconds(ttlSeconds))
            .build()
    }

    private fun estimatedBytes(document: WebPageDocument): Int {
        val characterCount = document.content.length.toLong() + (document.title?.length ?: 0)
        return (characterCount * BYTES_PER_CHARACTER + ENTRY_OVERHEAD_BYTES)
            .coerceIn(MINIMUM_ENTRY_BYTES, Int.MAX_VALUE.toLong())
            .toInt()
    }

    private companion object {
        private const val BYTES_PER_CHARACTER = 2
        private const val ENTRY_OVERHEAD_BYTES = 512L
        private const val MINIMUM_ENTRY_BYTES = 4_096L
    }
}
