package com.lamprism.stoxio.market.board.collector.sws

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import tools.jackson.databind.ObjectMapper

/**
 * Guards official SWS component payload parsing.
 *
 * @author RollW
 */
class SwsBoardParserTest {

    private val parser = SwsBoardParser(ObjectMapper())

    @Test
    fun `parses component stock codes`() {
        val codes = parser.parseStockCodes(
            """
            {
              "data": {
                "results": [
                  {"stockcode": "600519", "stockname": "贵州茅台"},
                  {"stockcode": "SZ000858", "stockname": "五粮液"}
                ]
              }
            }
            """.trimIndent(),
        )

        assertEquals(setOf("600519", "000858"), codes)
    }

    @Test
    fun `rejects payload without a results array`() {
        assertFailsWith<IllegalStateException> {
            parser.parseStockCodes("""{"data":{}}""")
        }
    }

    @Test
    fun `rejects unsuccessful response envelope`() {
        assertFailsWith<IllegalStateException> {
            parser.parseStockCodes("""{"code":500,"data":{"results":[]}}""")
        }
    }
}
