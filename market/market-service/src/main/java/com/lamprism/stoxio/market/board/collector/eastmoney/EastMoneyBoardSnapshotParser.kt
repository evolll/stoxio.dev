package com.lamprism.stoxio.market.board.collector.eastmoney

import com.lamprism.stoxio.market.board.BoardType
import com.lamprism.stoxio.market.board.collector.BoardDailyClose
import com.lamprism.stoxio.market.board.collector.BoardDailySnapshot
import com.lamprism.stoxio.market.board.collector.RawBoardMembership
import java.math.BigDecimal
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses EastMoney's market-wide industry-board quote response.
 *
 * @author RollW
 */
class EastMoneyBoardSnapshotParser(
    private val objectMapper: ObjectMapper,
) {

    fun parse(body: String): List<BoardDailySnapshot> {
        return parse(body.toByteArray(Charsets.UTF_8))
    }

    fun parse(body: ByteArray): List<BoardDailySnapshot> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptyList()
        val rows = root.path("data").path("diff")
        if (!rows.isArray) {
            return emptyList()
        }
        return rows.mapNotNull(::parseRow)
    }

    private fun parseRow(row: JsonNode): BoardDailySnapshot? {
        val code = row.path("f12").asString("").trim().ifEmpty { return null }
        val name = row.path("f14").asString("").trim().ifEmpty { return null }
        val closeValue = decimalValue(row.path("f2")) ?: return null
        val changePercent = row.path("f3").asDouble(Double.NaN)
        if (closeValue.signum() <= 0 || !changePercent.isFinite()) {
            return null
        }
        return BoardDailySnapshot(
            board = RawBoardMembership(name, code, BoardType.INDUSTRY),
            close = BoardDailyClose(
                closeValue = closeValue,
                changePercent = changePercent,
                currency = CNY,
                quality = OFFICIAL_QUALITY,
            ),
        )
    }

    private fun decimalValue(node: JsonNode): BigDecimal? =
        node.asString("").trim().toBigDecimalOrNull()

    companion object {
        private const val CNY = "CNY"
        private const val OFFICIAL_QUALITY = "OFFICIAL"
    }
}
