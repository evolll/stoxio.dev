package com.lamprism.stoxio.agent.websearch.engine

data class WebSearchEngineResult(
    val title: String,
    val url: String,
    val summary: String,
    val engineId: String = "",
    val qualityWeight: Int = 0,
    val position: Int = 0,
) {
    fun withMetadata(engineId: String, qualityWeight: Int, position: Int): WebSearchEngineResult =
        copy(engineId = engineId, qualityWeight = qualityWeight, position = position)
}
