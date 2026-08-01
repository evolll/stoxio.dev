package com.lamprism.stoxio.portfolio.projection

import com.lamprism.stoxio.portfolio.event.ledger.PortfolioEventLog
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingLotRepository
import com.lamprism.stoxio.portfolio.trade.SettledTradeQuery
import kotlin.test.Test
import kotlin.test.assertEquals
import org.mockito.Mockito

/**
 * Verifies that projection reconciliation can discover users from every durable source.
 *
 * @author RollW
 */
class ActivePortfolioUserCursorImplTest {
    @Test
    fun `merges durable user sources in stable order`() {
        val holdingLotRepository = Mockito.mock(HoldingLotRepository::class.java)
        val portfolioEventLog = Mockito.mock(PortfolioEventLog::class.java)
        val settledTradeQuery = Mockito.mock(SettledTradeQuery::class.java)
        Mockito.`when`(holdingLotRepository.findActiveUserIdsAfter(10L, 4)).thenReturn(listOf(12L, 15L))
        Mockito.`when`(portfolioEventLog.userIdsAfter(10L, 4)).thenReturn(listOf(11L, 15L))
        Mockito.`when`(settledTradeQuery.userIdsAfter(10L, 4)).thenReturn(listOf(13L, 14L))
        val cursor = ActivePortfolioUserCursorImpl(
            holdingLotRepository,
            portfolioEventLog,
            settledTradeQuery,
        )

        val users = cursor.after(10L, 4)

        assertEquals(listOf(11L, 12L, 13L, 14L), users)
    }
}
