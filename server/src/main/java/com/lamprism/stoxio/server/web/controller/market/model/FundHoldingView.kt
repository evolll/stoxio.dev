package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.market.FundHolding
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import java.math.BigDecimal

/**
 * One constituent stock of a fund's disclosed portfolio. [instrumentId] is the canonical id so the
 * frontend can navigate straight to the constituent's detail page.
 *
 * @author RollW
 */
data class FundHoldingView(
    val instrumentId: String,
    val code: String,
    val name: String,
    val weightPercent: Double,
    val shares: BigDecimal?,
    val marketValue: BigDecimal?,
    val quarter: String,
) {
    companion object {

        @JvmStatic
        fun from(holding: FundHolding): FundHoldingView = FundHoldingView(
            instrumentId = InstrumentId.of(InstrumentType.STOCK_CN, holding.code).canonical,
            code = holding.code,
            name = holding.name,
            weightPercent = holding.weightPercent,
            shares = holding.shares,
            marketValue = holding.marketValue,
            quarter = holding.quarter,
        )
    }
}
