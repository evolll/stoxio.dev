package com.lamprism.stoxio.market.board.collector.eastmoney

import com.lamprism.stoxio.market.board.collector.BoardMembershipScope
import com.lamprism.stoxio.market.board.collector.RawBoardMembership
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses the EastMoney F10 core-conception payload into raw board memberships.
 *
 * The body is a JSON object with an `ssbk` array; each element has a `BOARD_NAME` and a numeric
 * `BOARD_CODE` that becomes the upstream code "BK" + zero-padded board code (for example board code
 * "438" maps to "BK0438"). Parsing is defensive so a malformed element is skipped rather than
 * failing the whole response.
 *
 * @author RollW
 */
class EastMoneyBoardMembershipParser(
    private val objectMapper: ObjectMapper,
) {

    /**
     * Parses [body] into the stock's board memberships. Empty when the payload has no boards.
     */
    fun parse(body: String): List<RawBoardMembership> {
        return parse(body.toByteArray(Charsets.UTF_8))
    }

    fun parse(body: ByteArray): List<RawBoardMembership> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptyList()
        val boards = root.path("ssbk")
        if (!boards.isArray) {
            return emptyList()
        }
        return boards.mapNotNull { node -> parseBoard(node) }
    }

    private fun parseBoard(node: JsonNode): RawBoardMembership? {
        val name = node.path("BOARD_NAME").asString("").trim().ifEmpty { return null }
        val boardCode = node.path("BOARD_CODE").asString("").trim().ifEmpty { return null }
        return BoardMembershipScope.normalize(
            RawBoardMembership(name = name, code = toEastMoneyBoardCode(boardCode)),
        )
    }

    /**
     * Normalizes a bare board code to EastMoney's "BK"-prefixed, four-digit form, the code shape used
     * across EastMoney's board endpoints (for example "438" becomes "BK0438").
     */
    private fun toEastMoneyBoardCode(boardCode: String): String {
        if (boardCode.startsWith("BK")) {
            return boardCode
        }
        return "BK" + boardCode.padStart(BOARD_CODE_DIGITS, '0')
    }

    companion object {
        private const val BOARD_CODE_DIGITS = 4
    }
}
