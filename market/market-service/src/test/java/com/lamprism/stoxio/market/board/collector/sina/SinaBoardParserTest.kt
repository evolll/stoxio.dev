package com.lamprism.stoxio.market.board.collector.sina

import com.lamprism.stoxio.market.board.BoardType
import kotlin.test.Test
import kotlin.test.assertEquals
import tools.jackson.databind.ObjectMapper

/**
 * Guards Sina's dynamic board-node and constituent payload parsing.
 *
 * @author RollW
 */
class SinaBoardParserTest {

    private val parser = SinaBoardParser(ObjectMapper())

    @Test
    fun `parses current level-one Shenwan nodes`() {
        val nodes = parser.parseNodes(
            """
            [
              ["申万一级", [
                ["煤炭", "", "sw1_270000"],
                ["电子", "", "sw1_480000"]
              ]]
            ]
            """.trimIndent(),
        )

        assertEquals(
            listOf(
                SinaBoardNode("煤炭", "sw1_270000", BoardType.INDUSTRY),
                SinaBoardNode("电子", "sw1_480000", BoardType.INDUSTRY),
            ),
            nodes,
        )
    }

    @Test
    fun `parses codes and exchange-prefixed symbols from one constituent page`() {
        val codes = parser.parseStockCodes(
            """
            [
              {"code": "600519"},
              {"symbol": "sz000858"}
            ]
            """.trimIndent(),
        )

        assertEquals(setOf("600519", "000858"), codes)
    }
}
