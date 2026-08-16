package com.lamprism.stoxio.agent.websearch.engine

import com.lamprism.stoxio.agent.websearch.metrics.WebSearchSourceMetrics
import com.lamprism.stoxio.agent.websearch.metrics.WebSearchSourceOutcome
import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.health.SourceHealthKey
import com.lamprism.stoxio.network.health.SourceHealthMonitor
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpRequestAttributes
import com.lamprism.stoxio.network.http.ResponseBodyTooLargeException
import com.lamprism.stoxio.network.http.SourceHttpException
import com.lamprism.stoxio.network.throttle.SourceRequestGate
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.Duration
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.http.HttpStatusCode
import org.springframework.http.client.ClientHttpResponse
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient

/**
 * Executes one search engine request and records its health outcome.
 *
 * @author RollW
 */
@Component
class WebSearchEngineRunner(
    @param:Qualifier("agentWebRestClient") private val restClient: RestClient,
    private val healthMonitor: SourceHealthMonitor,
    private val requestGate: SourceRequestGate,
    private val sourceMetrics: WebSearchSourceMetrics,
    private val clock: Clock,
) {
    fun search(engine: WebSearchEngine, request: WebSearchRequest): List<WebSearchEngineResult> {
        val healthKey = SourceHealthKey(HEALTH_SCOPE, engine.id)
        if (!requestGate.tryAcquire(healthKey, engine.minimumRequestInterval)) {
            logger.debug("Web search source {} skipped by request interval.", engine.id)
            sourceMetrics.record(engine.id, WebSearchSourceOutcome.SKIPPED_BY_INTERVAL, Duration.ZERO, 0)
            return emptyList()
        }
        val requestContext = SourceRequestContext.forKey(healthKey)
        val permit = healthMonitor.tryAcquire(healthKey, requestContext)
        if (permit == null) {
            sourceMetrics.record(engine.id, WebSearchSourceOutcome.SKIPPED_BY_HEALTH, Duration.ZERO, 0)
            return emptyList()
        }
        val startedAt = clock.instant()
        return try {
            val response = execute(engine.createRequest(request), requestContext)
            if (!HttpStatusCode.valueOf(response.statusCode).is2xxSuccessful) {
                throw WebSearchSourceException(
                    failureKindFor(response.statusCode),
                    "${engine.id} returned HTTP ${response.statusCode}.",
                    response.retryAfterSeconds?.let(Duration::ofSeconds),
                )
            }
            val results = engine.parse(response).mapIndexed { position, result ->
                result.withMetadata(engine.id, engine.qualityWeight, position)
            }
            healthMonitor.recordSuccess(permit)
            sourceMetrics.record(engine.id, WebSearchSourceOutcome.SUCCESS, elapsedSince(startedAt), results.size)
            results
        } catch (cause: WebSearchSourceException) {
            healthMonitor.recordFailure(permit, cause.failureKind, cause.retryAfter)
            sourceMetrics.record(engine.id, WebSearchSourceOutcome.FAILURE, elapsedSince(startedAt), 0)
            logger.info("Web search source {} failed: {}", engine.id, cause.message)
            emptyList()
        } catch (cause: Exception) {
            healthMonitor.recordFailure(permit, SourceFailureKind.from(cause))
            sourceMetrics.record(engine.id, WebSearchSourceOutcome.FAILURE, elapsedSince(startedAt), 0)
            logger.info("Web search source {} request failed: {}", engine.id, cause.message)
            emptyList()
        }
    }

    private fun elapsedSince(startedAt: Instant): Duration = Duration.between(startedAt, clock.instant())

    private fun execute(
        request: WebSearchHttpRequest,
        requestContext: SourceRequestContext,
    ): WebSearchHttpResponse {
        var requestSpec = restClient.method(request.method)
            .uri(request.uri)
            .attribute(ExternalHttpRequestAttributes.SOURCE_REQUEST_CONTEXT, requestContext)
            .headers { headers -> request.headers.forEach(headers::set) }
        if (request.body != null) {
            requestSpec = requestSpec.body(request.body)
        }
        return requestSpec.exchange { _, response ->
            WebSearchHttpResponse(
                response.statusCode.value(),
                readBoundedText(response),
                response.headers.getFirst(RETRY_AFTER)?.toLongOrNull(),
            )
        }
    }

    private fun readBoundedText(response: ClientHttpResponse): String {
        if (response.headers.contentLength > MAX_RESPONSE_BYTES) {
            throw ResponseBodyTooLargeException(MAX_RESPONSE_BYTES)
        }
        val bytes = response.body.readNBytes(MAX_RESPONSE_BYTES + 1)
        if (bytes.size > MAX_RESPONSE_BYTES) {
            throw ResponseBodyTooLargeException(MAX_RESPONSE_BYTES)
        }
        val charset = runCatching { response.headers.contentType?.charset }.getOrNull()
            ?: StandardCharsets.UTF_8
        return String(bytes, charset)
    }

    private fun failureKindFor(statusCode: Int): SourceFailureKind =
        SourceHttpException.failureKindFor(statusCode)

    private companion object {
        private const val HEALTH_SCOPE = "web-search"
        private const val RETRY_AFTER = "Retry-After"
        private const val MAX_RESPONSE_BYTES = 1_000_000
        private val logger = LoggerFactory.getLogger(WebSearchEngineRunner::class.java)
    }
}
