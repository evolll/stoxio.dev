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
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptySet()
        val rows = root.path("data").path("results")
        if (!rows.isArray) {
            return emptySet()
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
    }
}
