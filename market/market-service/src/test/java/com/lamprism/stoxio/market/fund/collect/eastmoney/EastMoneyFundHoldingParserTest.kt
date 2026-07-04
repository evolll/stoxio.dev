package com.lamprism.stoxio.market.fund.collect.eastmoney

import com.lamprism.stoxio.market.fund.DisclosureLevel
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Guards EastMoney fund/ETF holding table parsing.
 *
 * @author RollW
 */
class EastMoneyFundHoldingParserTest {

    private val parser = EastMoneyFundHoldingParser()

    @Test
    fun `parses ETF constituent holdings without storing names`() {
        val holdings = parser.parse(
            "var apidata={ content:\"<div class='boxitem'><h4 class='t'>" +
                    "<label>2026年1季度股票投资明细</label><font>2026-03-31</font></h4>" +
                    "<table><thead><tr><th>序号</th><th>股票代码</th><th>股票名称</th>" +
                    "<th>占净值<br />比例</th><th>持股数<br />（万股）</th><th>持仓市值<br />（万元）</th>" +
                    "</tr></thead><tbody><tr><td>11*</td>" +
                    "<td><a href='//quote.eastmoney.com/unify/r/0.300750'>300750</a></td>" +
                    "<td>宁德时代</td><td>4.27%</td><td>2,126.97</td><td>854,404.57</td></tr>" +
                    "<tr><td>12*</td><td><a href='//quote.eastmoney.com/unify/r/116.00700'>00700</a></td>" +
                    "<td>腾讯控股</td><td>3.20%</td><td>10.50</td><td>20.00</td></tr>" +
                    "</tbody></table></div>\",arryear:[2026],curyear:2026};"
        )

        assertEquals(2, holdings.size)

        val cnHolding = holdings[0]
        assertEquals("STOCK.CN.300750", cnHolding.instrumentId)
        assertNull(cnHolding.name)
        assertEquals(4.27, cnHolding.weightPercent)
        assertEquals(BigDecimal("2126.97"), cnHolding.shares)
        assertEquals(BigDecimal("854404.57"), cnHolding.marketValue)
        assertEquals(LocalDate.of(2026, 3, 31), cnHolding.reportDate)
        assertEquals(DisclosureLevel.QUARTERLY, cnHolding.level)

        val hkHolding = holdings[1]
        assertEquals("STOCK.HK.00700", hkHolding.instrumentId)
        assertNull(hkHolding.name)
    }
}
