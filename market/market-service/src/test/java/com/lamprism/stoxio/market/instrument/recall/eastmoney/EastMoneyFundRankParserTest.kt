package com.lamprism.stoxio.market.instrument.recall.eastmoney

import com.lamprism.stoxio.market.instrument.recall.InstrumentRecallSourceException
import com.lamprism.stoxio.network.health.SourceFailureKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import tools.jackson.databind.ObjectMapper

/**
 * Guards EastMoney ranking response compatibility and failure classification.
 *
 * @author RollW
 */
class EastMoneyFundRankParserTest {

    private val parser = EastMoneyFundRankParser(ObjectMapper())

    @Test
    fun `parses javascript object with unquoted field names`() {
        val rows = parser.parse(
            """var rankData ={datas:["000001,Alpha Fund"]}""",
            exchangeTraded = false,
        )

        assertEquals(1, rows.size)
        assertEquals("000001", rows.single().code)
        assertEquals("Alpha Fund", rows.single().name)
    }

    @Test
    fun `classifies access denied response`() {
        val exception = assertFailsWith<InstrumentRecallSourceException> {
            parser.parse(
                """var rankData ={ErrCode:-999,Data:"denied"}""",
                exchangeTraded = false,
            )
        }

        assertEquals(SourceFailureKind.ACCESS_DENIED, exception.failureKind)
    }
}
