package com.lamprism.stoxio.market.query

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.quote.Quote
import java.math.BigDecimal
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals

class MarketQueryFetchCoordinatorTest {

    @Test
    fun `duplicate quote ids share one batch fetch`() {
        val coordinator = MarketQueryFetchCoordinator()
        val id = InstrumentId.of(InstrumentType.STOCK, Region.CN, "600519")
        val fetchCount = AtomicInteger()
        val quote = Quote(
            instrumentId = id.canonical,
            last = Money.of(BigDecimal.ONE, "CNY"),
            changePercent = 0.0,
            timestamp = Instant.EPOCH,
        )

        val result = coordinator.fetchQuotes(listOf(id, id)) { candidates ->
            fetchCount.incrementAndGet()
            candidates.associate { candidate -> candidate.canonical to quote }
        }

        assertEquals(mapOf(id.canonical to quote), result)
        assertEquals(1, fetchCount.get())
    }
}
