package com.lamprism.stoxio.agent.websearch.metrics

import io.micrometer.core.instrument.DistributionSummary
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import java.time.Duration
import org.springframework.stereotype.Component

/**
 * Publishes bounded-cardinality web search source metrics through Micrometer.
 *
 * @author RollW
 */
@Component
class WebSearchSourceMetricsImpl(
    private val meterRegistry: MeterRegistry,
) : WebSearchSourceMetrics {

    override fun record(engineId: String, outcome: WebSearchSourceOutcome, elapsed: Duration, resultCount: Int) {
        val tags = arrayOf(ENGINE_TAG, engineId, OUTCOME_TAG, outcome.name)
        meterRegistry.counter(REQUESTS_METRIC, *tags).increment()
        Timer.builder(LATENCY_METRIC)
            .tags(*tags)
            .register(meterRegistry)
            .record(elapsed)
        if (outcome == WebSearchSourceOutcome.SUCCESS) {
            DistributionSummary.builder(RESULTS_METRIC)
                .tag(ENGINE_TAG, engineId)
                .register(meterRegistry)
                .record(resultCount.toDouble())
        }
    }

    private companion object {
        private const val REQUESTS_METRIC = "stoxio.web.search.source.requests"
        private const val LATENCY_METRIC = "stoxio.web.search.source.latency"
        private const val RESULTS_METRIC = "stoxio.web.search.source.results"
        private const val ENGINE_TAG = "engine"
        private const val OUTCOME_TAG = "outcome"
    }
}
