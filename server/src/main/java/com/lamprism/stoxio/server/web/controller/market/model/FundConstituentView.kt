package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.composition.CompositionCompleteness
import com.lamprism.stoxio.market.composition.CompositionConstituent
import com.lamprism.stoxio.market.composition.CompositionSnapshot
import java.math.BigDecimal
import java.time.LocalDate

/**
 * One constituent instrument of a fund's disclosed portfolio. [instrumentId] is the canonical id so the
 * frontend can navigate straight to the constituent's detail page; [code] is the bare code derived
 * from it for display. [reportDate] is the disclosure's reporting date and [completeness] is how much
 * of the owner it covers, so the UI can label whether it is showing partial constituents or the full
 * portfolio. [name], [lastPrice] and [changePercent] carry the constituent's live quote, null when
 * it has no resolvable quote.
 *
 * @author RollW
 */
data class FundConstituentView(
    val instrumentId: String,
    val code: String,
    val name: String?,
    val weightPercent: Double,
    val shares: BigDecimal?,
    val marketValue: BigDecimal?,
    val reportDate: LocalDate,
    val completeness: CompositionCompleteness,
    val lastPrice: Money?,
    val changePercent: Double?,
) {
    companion object {

        @JvmStatic
        fun from(
            snapshot: CompositionSnapshot,
            constituent: CompositionConstituent,
            name: String?,
            lastPrice: Money?,
            changePercent: Double?,
        ): FundConstituentView? {
            val completeness = snapshot.metadata.completeness ?: return null
            return FundConstituentView(
                instrumentId = constituent.instrumentId,
                code = runCatching {
                    InstrumentId.parse(constituent.instrumentId).code
                }.getOrDefault(constituent.instrumentId),
                name = name,
                weightPercent = constituent.weightPercent?.toDouble() ?: 0.0,
                shares = constituent.metadata.shares,
                marketValue = constituent.metadata.marketValue,
                reportDate = snapshot.asOfDate,
                completeness = completeness,
                lastPrice = lastPrice,
                changePercent = changePercent,
            )
        }
    }
}
