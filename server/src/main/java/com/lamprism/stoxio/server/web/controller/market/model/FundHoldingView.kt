package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.fund.DisclosureLevel
import com.lamprism.stoxio.market.fund.FundHolding
import java.math.BigDecimal
import java.time.LocalDate

/**
 * One constituent instrument of a fund's disclosed portfolio. [instrumentId] is the canonical id so the
 * frontend can navigate straight to the constituent's detail page; [code] is the bare code derived
 * from it for display. [reportDate] is the disclosure's reporting date and [level] is how complete
 * that disclosure is, so the UI can label whether it is showing the timely top holdings or the full
 * portfolio. [name], [lastPrice] and [changePercent] carry the constituent's live quote, null when
 * it has no resolvable quote.
 *
 * @author RollW
 */
data class FundHoldingView(
    val instrumentId: String,
    val code: String,
    val name: String?,
    val weightPercent: Double,
    val shares: BigDecimal?,
    val marketValue: BigDecimal?,
    val reportDate: LocalDate,
    val level: DisclosureLevel,
    val lastPrice: Money?,
    val changePercent: Double?,
) {
    companion object {

        @JvmStatic
        fun from(holding: FundHolding): FundHoldingView = FundHoldingView(
            instrumentId = holding.instrumentId,
            code = runCatching { InstrumentId.parse(holding.instrumentId).code }.getOrDefault(holding.instrumentId),
            name = holding.name,
            weightPercent = holding.weightPercent,
            shares = holding.shares,
            marketValue = holding.marketValue,
            reportDate = holding.reportDate,
            level = holding.level,
            lastPrice = holding.lastPrice,
            changePercent = holding.changePercent,
        )
    }
}
