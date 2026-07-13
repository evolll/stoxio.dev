package com.lamprism.stoxio.agent.websearch.metrics

import java.time.Duration

/**
 * Records operational metrics for web search sources.
 *
 * @author RollW
 */
interface WebSearchSourceMetrics {

    fun record(engineId: String, outcome: WebSearchSourceOutcome, elapsed: Duration, resultCount: Int)
}
