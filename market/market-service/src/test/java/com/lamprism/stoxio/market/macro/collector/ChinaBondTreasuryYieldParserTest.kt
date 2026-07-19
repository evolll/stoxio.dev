package com.lamprism.stoxio.market.macro.collector

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Guards parsing of the ChinaBond history table.
 *
 * @author RollW
 */
class ChinaBondTreasuryYieldParserTest {

    private val parser = ChinaBondTreasuryYieldParser()

    @Test
    fun `parses data cells without a scope selector`() {
        val curves = parser.parse(
            """
            <div id="gjqxData">
              <table>
                <tr><td>Curve</td><td>Date</td><td>3M</td><td>6M</td><td>1Y</td><td>3Y</td><td>5Y</td><td>7Y</td><td>10Y</td><td>30Y</td></tr>
                <tr>
                  <td>中债国债收益率曲线</td>
                  <td>2026-07-17</td>
                  <td>1.0910</td>
                  <td>1.0953</td>
                  <td>1.1441</td>
                  <td>1.2887</td>
                  <td>1.4466</td>
                  <td>1.5683</td>
                  <td>1.7404</td>
                  <td>2.2425</td>
                </tr>
              </table>
            </div>
            """.trimIndent(),
        )

        val curve = curves.single()
        assertEquals(LocalDate.of(2026, 7, 17), curve.date)
        assertEquals(BigDecimal("1.0910"), curve.threeMonthPercent)
        assertEquals(BigDecimal("1.1441"), curve.oneYearPercent)
        assertEquals(BigDecimal("1.2887"), curve.threeYearPercent)
        assertEquals(BigDecimal("1.7404"), curve.tenYearPercent)
    }
}
