package com.lamprism.stoxio.market.board.collector.sws

import tools.jackson.databind.ObjectMapper

/**
 * Parser for SWS Research index component payloads.
 *
 * @author RollW
 */
class SwsBoardParser(
    private val objectMapper: ObjectMapper,
) {

    fun parseStockCodes(body: String): Set<String> {
        val content = body.trimStart { character ->
            character.isWhitespace() || character == '\uFEFF'
        }
        if (content.isEmpty()) {
            throw IllegalStateException("SWS component response is empty.")
        }
        if (content.startsWith("<")) {
            throw IllegalStateException("SWS component response was HTML instead of JSON.")
        }
        val root = runCatching { objectMapper.readTree(content) }
            .getOrElse { cause ->
                throw IllegalStateException("SWS component response is not valid JSON.", cause)
            }
        val responseCode = root.path("code")
        if (!responseCode.isMissingNode && responseCode.asInt(UNKNOWN_RESPONSE_CODE) != SUCCESS_RESPONSE_CODE) {
            throw IllegalStateException("SWS component response returned code ${responseCode.asInt()}.")
        }
        val rows = root.path("data").path("results")
        if (!rows.isArray) {
            throw IllegalStateException("SWS component response has no results array.")
        }
        val codes = LinkedHashSet<String>()
        rows.forEach { row ->
            val code = normalizedStockCode(row.path("stockcode").asString(""))
                ?: normalizedStockCode(row.path("symbol").asString(""))
                ?: return@forEach
            codes.add(code)
        }
        return codes
    }

    private fun normalizedStockCode(value: String): String? {
        val trimmed = value.trim()
        if (trimmed.length < STOCK_CODE_LENGTH) {
            return null
        }
        val candidate = trimmed.takeLast(STOCK_CODE_LENGTH)
        if (!candidate.all { char -> char.isDigit() }) {
            return null
        }
        return candidate
    }

    companion object {
        private const val STOCK_CODE_LENGTH = 6
        private const val SUCCESS_RESPONSE_CODE = 200
        private const val UNKNOWN_RESPONSE_CODE = -1
    }
}
