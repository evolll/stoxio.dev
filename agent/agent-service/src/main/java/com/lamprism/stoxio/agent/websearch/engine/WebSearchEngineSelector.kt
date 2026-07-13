package com.lamprism.stoxio.agent.websearch.engine

import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import org.springframework.stereotype.Component

/**
 * Selects a balanced set of engines for a search request.
 *
 * @author RollW
 */
@Component
class WebSearchEngineSelector(
    engines: List<WebSearchEngine>,
) {
    private val enginesById = engines.associateBy(WebSearchEngine::id)

    fun select(request: WebSearchRequest): List<WebSearchEngine> {
        val preferredIds = if (containsHanCharacter(request.query)) CHINESE_SOURCE_ORDER else DEFAULT_SOURCE_ORDER
        return preferredIds.mapNotNull(enginesById::get)
            .filter { engine -> engine.supports(request) }
            .take(MAX_SELECTED_ENGINES)
    }

    private fun containsHanCharacter(query: String): Boolean = query.any { character ->
        Character.UnicodeScript.of(character.code) == Character.UnicodeScript.HAN
    }

    private companion object {
        private const val MAX_SELECTED_ENGINES = 3
        private val CHINESE_SOURCE_ORDER = listOf(
            "baidu",
            "bing",
            "google-custom-search",
            "brave-api",
            "duckduckgo",
            "startpage",
            "mojeek",
            "brave",
        )
        private val DEFAULT_SOURCE_ORDER = listOf(
            "google-custom-search",
            "brave-api",
            "bing",
            "duckduckgo",
            "startpage",
            "brave",
            "mojeek",
            "baidu",
        )
    }
}
