package com.lamprism.stoxio.agent.tools

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Guards model-facing argument parsing.
 *
 * @author RollW
 */
class ToolArgumentsTest {

    @Test
    fun `rejects date only trade time`() {
        val instrumentId = InstrumentId.parse("STOCK.US.AAPL")

        assertNull(ToolArguments.requireTradeDateTime("2026-07-01", instrumentId))
    }

    @Test
    fun `parses local trade time in instrument timezone`() {
        val instrumentId = InstrumentId.parse("STOCK.US.AAPL")

        val parsed = assertNotNull(
            ToolArguments.requireTradeDateTime("2026-07-01 09:30:00", instrumentId),
        )

        assertEquals(LocalDateTime.of(2026, 7, 1, 9, 30), parsed.toLocalDateTime())
        assertEquals(ZoneOffset.of("-04:00"), parsed.offset)
    }

    @Test
    fun `parses iso offset trade time`() {
        val instrumentId = InstrumentId.parse("STOCK.CN.600519")

        val parsed = assertNotNull(
            ToolArguments.requireTradeDateTime("2026-07-01T09:30:00+08:00", instrumentId),
        )

        assertEquals(OffsetDateTime.parse("2026-07-01T09:30:00+08:00"), parsed)
    }
}
