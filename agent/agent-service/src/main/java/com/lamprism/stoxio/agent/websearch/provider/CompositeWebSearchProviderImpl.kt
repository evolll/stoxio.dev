package com.lamprism.stoxio.agent.websearch.provider

import com.lamprism.stoxio.agent.websearch.cache.WebSearchResultCache
import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngineResult
import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngineRunner
import com.lamprism.stoxio.agent.websearch.engine.WebSearchEngineSelector
import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import com.lamprism.stoxio.agent.websearch.model.WebSearchResult
import java.net.URI
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component

/**
 * Combines independent search engines within a fixed request budget.
 *
 * @author RollW
 */
@Component
class CompositeWebSearchProviderImpl(
    private val selector: WebSearchEngineSelector,
    private val runner: WebSearchEngineRunner,
    private val resultCache: WebSearchResultCache,
    @param:Qualifier("applicationTaskExecutor") private val executor: Executor,
) : WebSearchProvider {

    override fun search(request: WebSearchRequest): List<WebSearchResult> {
        resultCache.find(request)?.let { results -> return results }
        val results = searchUncached(request)
        resultCache.put(request, results)
        return results
    }

    private fun searchUncached(request: WebSearchRequest): List<WebSearchResult> {
        val futures = selector.select(request).map { engine ->
            CompletableFuture.supplyAsync({ runner.search(engine, request) }, executor)
        }
        if (futures.isEmpty()) {
            return emptyList()
        }
        try {
            CompletableFuture.allOf(*futures.toTypedArray()).get(SEARCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (_: TimeoutException) {
            cancel(futures)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            cancel(futures)
            return emptyList()
        } catch (_: ExecutionException) {
        }
        val candidates = futures
            .filter { future -> future.isDone && !future.isCancelled }
            .flatMap { future -> runCatching { future.getNow(emptyList()) }.getOrDefault(emptyList()) }
            .filter { result -> isHttpUrl(result.url) }
        return candidates.groupBy { result -> normalizedUrl(result.url) }
            .values
            .map(::mergeCandidates)
            .sortedByDescending(RankedWebSearchResult::score)
            .take(request.limit)
            .map(RankedWebSearchResult::result)
            .toList()
    }

    private fun cancel(futures: List<CompletableFuture<List<WebSearchEngineResult>>>) {
        for (future in futures) {
            future.cancel(true)
        }
    }

    private fun mergeCandidates(candidates: List<WebSearchEngineResult>): RankedWebSearchResult {
        val primary = candidates.maxWithOrNull(
            compareBy<WebSearchEngineResult> { candidate -> candidate.qualityWeight }
                .thenBy { candidate -> -candidate.position },
        ) ?: throw IllegalArgumentException("candidates must not be empty")
        val title = candidates.maxByOrNull { candidate -> candidate.title.length }?.title.orEmpty()
        val summary = candidates.maxByOrNull { candidate -> candidate.summary.length }?.summary.orEmpty()
        val url = candidates.firstOrNull { candidate -> isHttpsUrl(candidate.url) }?.url ?: primary.url
        val score = candidates.sumOf { candidate ->
            candidate.qualityWeight.toDouble() / (candidate.position + 1)
        }
        return RankedWebSearchResult(WebSearchResult(title, url, summary), score)
    }

    private fun isHttpUrl(value: String): Boolean = runCatching {
        val scheme = URI(value).scheme
        scheme.equals("http", ignoreCase = true) || scheme.equals("https", ignoreCase = true)
    }.getOrDefault(false)

    private fun isHttpsUrl(value: String): Boolean = runCatching {
        URI(value).scheme.equals("https", ignoreCase = true)
    }.getOrDefault(false)

    private fun normalizedUrl(value: String): String = runCatching {
        val uri = URI(value).normalize()
        buildString {
            append(uri.host?.lowercase().orEmpty())
            if (uri.port >= 0) {
                append(':')
                append(uri.port)
            }
            append(uri.rawPath.orEmpty())
            uri.rawQuery?.let { query ->
                append('?')
                append(query)
            }
            uri.rawFragment?.let { fragment ->
                append('#')
                append(fragment)
            }
        }
    }.getOrDefault(value)

    private companion object {
        private const val SEARCH_TIMEOUT_SECONDS = 8L
    }

    private data class RankedWebSearchResult(
        val result: WebSearchResult,
        val score: Double,
    )
}
