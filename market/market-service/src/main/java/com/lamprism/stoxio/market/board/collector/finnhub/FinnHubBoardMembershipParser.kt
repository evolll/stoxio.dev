package com.lamprism.stoxio.market.board.collector.finnhub

import tools.jackson.databind.ObjectMapper

/**
 * Reads the broad industry label from FinnHub's free company profile response.
 *
 * @author RollW
 */
class FinnHubBoardMembershipParser(
    private val objectMapper: ObjectMapper,
) {

    fun parseIndustry(body: String): String? {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return null
        return root.path("finnhubIndustry").asString("").trim().ifEmpty { null }
    }
}
