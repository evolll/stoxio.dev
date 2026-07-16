package com.lamprism.stoxio.agent.tools.market

import com.lamprism.stoxio.agent.tools.ToolResultText
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.facts.DailyPurchaseLimitStatus
import com.lamprism.stoxio.market.facts.FinancialReportFact
import com.lamprism.stoxio.market.facts.FinancialReportType
import com.lamprism.stoxio.market.facts.FundPurchaseAvailability
import com.lamprism.stoxio.market.facts.FundSubscriptionRuleFact
import com.lamprism.stoxio.market.facts.InstrumentFact
import com.lamprism.stoxio.market.facts.InstrumentFactStatus
import com.lamprism.stoxio.market.facts.InstrumentFactsSnapshot
import com.lamprism.stoxio.market.facts.InstrumentSnapshotType
import com.lamprism.stoxio.market.facts.ValuationFact
import com.lamprism.stoxio.market.profile.AnnualRateFeeRule
import com.lamprism.stoxio.market.profile.ByAmountFeeRule
import com.lamprism.stoxio.market.profile.ByHoldingDaysFeeRule
import com.lamprism.stoxio.market.profile.BuyClosedStatus
import com.lamprism.stoxio.market.profile.BuyLargeLimitedStatus
import com.lamprism.stoxio.market.profile.BuyOpenStatus
import com.lamprism.stoxio.market.profile.BuyStatus
import com.lamprism.stoxio.market.profile.BuyUnknownStatus
import com.lamprism.stoxio.market.profile.ClosedReason
import com.lamprism.stoxio.market.profile.FixedFeeRule
import com.lamprism.stoxio.market.profile.InstrumentContractSpecProfile
import com.lamprism.stoxio.market.profile.InstrumentFeeRule
import com.lamprism.stoxio.market.profile.InstrumentFeeScheduleProfile
import com.lamprism.stoxio.market.profile.InstrumentFeeType
import com.lamprism.stoxio.market.profile.InstrumentProfilePayload
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraintsProfile
import com.lamprism.stoxio.market.profile.SellStatus
import com.lamprism.stoxio.market.profile.TradeLargeLimitedConstraints
import com.lamprism.stoxio.market.profile.TradeOpenConstraints
import com.lamprism.stoxio.market.technical.TechnicalAnalysisSnapshot
import com.lamprism.stoxio.market.technical.TechnicalAnalysisStatus
import java.math.BigDecimal

/**
 * Renders market results as concise model-readable text.
 *
 * Example:
 * ```
 * Quote: Kweichow Moutai (STOCK.CN.600519)
 * Last: CNY1480.00
 * Day change: 1.23%
 * Observed at: 2026-07-16T10:32:00Z
 * ```
 *
 * Status-bearing results retain the stable enum code:
 * ```
 * Technical analysis: STOCK.CN.600519
 * Status: Insufficient price history [INSUFFICIENT_HISTORY]
 * Adjustment basis: Forward-adjusted prices [FORWARD_ADJUSTED]
 * ```
 *
 * Profile results use the same convention:
 * ```
 * Instrument profile: FUND.CN.161226
 * Profile type: Trading constraints [TRADE_CONSTRAINTS]
 * Buy status: Buying open [OPEN]
 * ```
 *
 * @author RollW
 */
object MarketToolResultRenderer {

    fun renderMatches(matches: List<InstrumentMatch>): String {
        if (matches.isEmpty()) {
            return "Instrument matches: none."
        }
        return buildString {
            append("Instrument matches: ")
            append(matches.size)
            for ((index, match) in matches.withIndex()) {
                append("\n")
                append(index + 1)
                append(". ")
                append(ToolResultText.inline(match.name))
                append(" | instrument ID: ")
                append(match.id)
                append(" | type: ")
                append(instrumentTypeText(match.type))
                append(" | region: ")
                append(regionText(match.region))
            }
        }
    }

    fun renderQuote(quote: QuoteSnapshot): String = buildString {
        append("Quote: ")
        append(ToolResultText.inline(quote.name))
        append(" (")
        append(quote.instrumentId)
        append(")")
        append("\nLast: ")
        append(quote.last)
        append("\nDay change: ")
        append(ToolResultText.percent(quote.changePercent))
        append("\nObserved at: ")
        append(quote.observedAt)
    }

    fun renderTechnical(snapshot: TechnicalAnalysisSnapshot): String = buildString {
        append("Technical analysis: ")
        append(snapshot.instrumentId)
        append("\nStatus: ")
        append(technicalStatusText(snapshot.status))
        append("\nAs of: ")
        append(snapshot.asOf ?: "unavailable")
        append("\nAdjustment basis: ")
        append(adjustmentBasisText(snapshot.adjustmentBasis))
        append("\nAvailable candles: ")
        append(snapshot.availableCandles)
        append("\nPolicy version: ")
        append(snapshot.policyVersion)
        if (!snapshot.warning.isNullOrBlank()) {
            append("\nWarning: ")
            append(ToolResultText.inline(snapshot.warning))
        }
        appendMoneyMap("Moving averages", snapshot.movingAverages)
        appendMoneyMap("Exponential moving averages", snapshot.exponentialMovingAverages)
        snapshot.macd?.let {
            append("\nMACD (12, 26, 9): line ")
            append(it.line.toCompactString())
            append(", signal ")
            append(it.signal.toCompactString())
            append(", histogram ")
            append(it.histogram.toCompactString())
        }
        if (snapshot.rsi.isNotEmpty()) {
            append("\nRSI: ")
            append(snapshot.rsi.toSortedMap().entries.joinToString(", ") { (period, value) ->
                "$period=${ToolResultText.decimal(value)}"
            })
        }
        snapshot.kdj?.let {
            append("\nKDJ (9, 3, 3): K ")
            append(ToolResultText.decimal(it.k))
            append(", D ")
            append(ToolResultText.decimal(it.d))
            append(", J ")
            append(ToolResultText.decimal(it.j))
        }
        snapshot.bollingerBands?.let {
            append("\nBollinger bands (20, 2): upper ")
            append(it.upper.toCompactString())
            append(", middle ")
            append(it.middle.toCompactString())
            append(", lower ")
            append(it.lower.toCompactString())
        }
    }

    fun renderFacts(snapshot: InstrumentFactsSnapshot): String = buildString {
        append("Instrument facts: ")
        append(snapshot.instrumentId)
        append("\nStatus: ")
        append(factStatusText(snapshot.status))
        append("\nGenerated at: ")
        append(snapshot.generatedAt)
        if (!snapshot.warning.isNullOrBlank()) {
            append("\nWarning: ")
            append(ToolResultText.inline(snapshot.warning))
        }
        append("\nFact count: ")
        append(snapshot.facts.size)
        for ((index, fact) in snapshot.facts.withIndex()) {
            append("\n")
            append(index + 1)
            append(". ")
            appendFact(fact)
        }
    }

    fun renderPriceRange(range: PriceRange): String = buildString {
        append("Price range: ")
        append(range.instrumentId)
        append("\nPeriod: ")
        append(range.startDate)
        append(" to ")
        append(range.endDate)
        append(" (")
        append(range.tradingDays)
        append(" trading days)")
        append("\nAdjustment basis: ")
        append(adjustmentBasisText(range.adjustmentBasis))
        append("\nFirst close: ")
        append(range.firstClose)
        append("\nLatest close: ")
        append(range.latestClose)
        append("\nHighest close: ")
        append(range.highestClose)
        append(" on ")
        append(range.highestCloseDate)
        append("\nLowest close: ")
        append(range.lowestClose)
        append(" on ")
        append(range.lowestCloseDate)
        append("\nTotal change: ")
        append(ToolResultText.percent(range.totalChangePercent))
    }

    fun renderHistoricalClose(value: HistoricalClose): String =
        "Closing price: ${value.instrumentId} on ${value.date}: ${value.close}"

    fun renderProfile(profile: InstrumentProfileBrief): String = buildString {
        append("Instrument profile: ")
        append(profile.instrumentId)
        append("\nProfile type: ")
        append(profileTypeText(profile.profileType))
        append("\nEffective date: ")
        append(profile.effectiveDate)
        appendProfile(profile.payload)
    }

    private fun StringBuilder.appendFact(fact: InstrumentFact) {
        append(factTypeText(fact.type))
        append(" | status: ")
        append(factStatusText(fact.status))
        append(" | as of: ")
        append(fact.asOf)
        append(" | source: ")
        append(ToolResultText.inline(fact.source))
        when (fact) {
            is ValuationFact -> {
                appendOptional("PE TTM", fact.peTtm)
                appendOptional("PB", fact.pb)
                fact.marketCapitalization?.let { marketCapitalization ->
                    append(" | market cap: ")
                    append(marketCapitalization.toCompactString())
                }
            }

            is FinancialReportFact -> {
                append(" | report period: ")
                append(fact.reportPeriod)
                append(" | report type: ")
                append(reportTypeText(fact.reportType))
                fact.revenue?.let { revenue ->
                    append(" | revenue: ")
                    append(revenue.toCompactString())
                }
                fact.netProfit?.let { netProfit ->
                    append(" | net profit: ")
                    append(netProfit.toCompactString())
                }
                appendOptionalPercent("ROE", fact.roePercent)
                appendOptionalPercent("revenue YoY", fact.revenueYearOverYearPercent)
                appendOptionalPercent("net profit YoY", fact.netProfitYearOverYearPercent)
                appendOptionalPercent("gross margin", fact.grossMarginPercent)
            }

            is FundSubscriptionRuleFact -> {
                append(" | channel: ")
                append(ToolResultText.inline(fact.channel))
                append(" | purchase: ")
                append(purchaseAvailabilityText(fact.purchaseAvailability))
                append(" | daily limit status: ")
                append(purchaseLimitStatusText(fact.dailyPurchaseLimitStatus))
                fact.dailyPurchaseLimit?.let { dailyPurchaseLimit ->
                    append(" | daily limit: ")
                    append(dailyPurchaseLimit.toCompactString())
                }
            }
        }
        if (!fact.warning.isNullOrBlank()) {
            append(" | warning: ")
            append(ToolResultText.inline(fact.warning))
        }
    }

    private fun StringBuilder.appendProfile(payload: InstrumentProfilePayload) {
        when (payload) {
            is InstrumentTradeConstraintsProfile -> {
                val constraints = payload.constraints
                val buyStatus = constraints.buyStatus()
                append("\nBuy status: ")
                append(buyStatusText(buyStatus))
                if (buyStatus is BuyClosedStatus) {
                    buyStatus.reason?.let { reason ->
                        append("\nClosure reason: ")
                        append(closedReasonText(reason))
                    }
                }
                append("\nSell status: ")
                append(sellStatusText(constraints.sellStatus()))
                when (constraints) {
                    is TradeOpenConstraints -> {
                        appendMoney("Minimum buy amount", constraints.minBuyAmount?.toCompactString())
                        appendMoney("Buy step amount", constraints.buyStepAmount?.toCompactString())
                        appendDecimal("Minimum sell quantity", constraints.minSellQuantity)
                        appendDecimal("Sell step quantity", constraints.sellStepQuantity)
                    }

                    is TradeLargeLimitedConstraints -> {
                        append("\nMaximum buy amount: ")
                        append(constraints.maxBuyAmount.toCompactString())
                        appendMoney("Minimum buy amount", constraints.minBuyAmount?.toCompactString())
                        appendMoney("Buy step amount", constraints.buyStepAmount?.toCompactString())
                        appendDecimal("Minimum sell quantity", constraints.minSellQuantity)
                        appendDecimal("Sell step quantity", constraints.sellStepQuantity)
                    }

                    else -> Unit
                }
            }

            is InstrumentFeeScheduleProfile -> {
                append("\nFee currency: ")
                append(payload.schedule.currency)
                append("\nFee rule count: ")
                append(payload.schedule.rules.size)
                for ((index, rule) in payload.schedule.rules.withIndex()) {
                    append("\n")
                    append(index + 1)
                    append(". ")
                    appendFeeRule(rule)
                }
            }

            is InstrumentContractSpecProfile -> {
                appendDecimal("Lot size", payload.spec.lotSize)
                appendDecimal("Price tick", payload.spec.priceTick)
                appendDecimal("Contract multiplier", payload.spec.contractMultiplier)
            }
        }
    }

    private fun StringBuilder.appendFeeRule(rule: InstrumentFeeRule) {
        append(feeTypeText(rule.type))
        when (rule) {
            is AnnualRateFeeRule -> appendRate(rule.rate)
            is ByAmountFeeRule -> {
                appendRate(rule.rate)
                appendMoneyInline("minimum fee", rule.minFeeAmount?.toCompactString())
                appendMoneyInline("maximum fee", rule.maxFeeAmount?.toCompactString())
                appendMoneyInline("minimum applicable amount", rule.minApplicableAmount?.toCompactString())
                appendMoneyInline("maximum applicable amount", rule.maxApplicableAmount?.toCompactString())
            }

            is ByHoldingDaysFeeRule -> {
                appendRate(rule.rate)
                if (rule.minHoldingDays != null) {
                    append(" | minimum holding days: ")
                    append(rule.minHoldingDays)
                }
                if (rule.maxHoldingDays != null) {
                    append(" | maximum holding days: ")
                    append(rule.maxHoldingDays)
                }
            }

            is FixedFeeRule -> {
                append(" | fixed amount: ")
                append(rule.fixedAmount.toCompactString())
            }
        }
    }

    private fun StringBuilder.appendMoneyMap(label: String, values: Map<Int, Money>) {
        if (values.isEmpty()) {
            return
        }
        append("\n")
        append(label)
        append(": ")
        append(values.toSortedMap().entries.joinToString(", ") { (period, value) ->
            "$period=${value.toCompactString()}"
        })
    }

    private fun StringBuilder.appendOptional(label: String, value: BigDecimal?) {
        if (value != null) {
            append(" | ")
            append(label)
            append(": ")
            append(value.stripTrailingZeros().toPlainString())
        }
    }

    private fun StringBuilder.appendOptionalPercent(label: String, value: Double?) {
        if (value != null) {
            append(" | ")
            append(label)
            append(": ")
            append(ToolResultText.percent(value))
        }
    }

    private fun StringBuilder.appendMoney(label: String, value: String?) {
        if (value != null) {
            append("\n")
            append(label)
            append(": ")
            append(value)
        }
    }

    private fun StringBuilder.appendMoneyInline(label: String, value: String?) {
        if (value != null) {
            append(" | ")
            append(label)
            append(": ")
            append(value)
        }
    }

    private fun StringBuilder.appendDecimal(label: String, value: BigDecimal?) {
        if (value != null) {
            append("\n")
            append(label)
            append(": ")
            append(value.stripTrailingZeros().toPlainString())
        }
    }

    private fun StringBuilder.appendRate(rate: BigDecimal) {
        append(" | rate: ")
        append(rate.multiply(PERCENT_SCALE).stripTrailingZeros().toPlainString())
        append("%")
    }

    private fun buyStatusText(status: BuyStatus): String = when (status) {
        is BuyOpenStatus -> ToolResultText.semanticCode("Buying open", "OPEN")
        is BuyLargeLimitedStatus -> ToolResultText.semanticCode("Large purchases limited", "LARGE_LIMITED")
        is BuyClosedStatus -> ToolResultText.semanticCode("Buying closed", "CLOSED")
        is BuyUnknownStatus -> ToolResultText.semanticCode("Buy availability unknown", "UNKNOWN")
    }

    private fun sellStatusText(status: SellStatus): String = when (status) {
        SellStatus.OPEN -> ToolResultText.semanticCode("Selling open", status.name)
        SellStatus.CLOSED -> ToolResultText.semanticCode("Selling closed", status.name)
        SellStatus.UNKNOWN -> ToolResultText.semanticCode("Sell availability unknown", status.name)
    }

    private fun closedReasonText(reason: ClosedReason): String = when (reason) {
        ClosedReason.SUSPENDED -> ToolResultText.semanticCode("Trading suspended", reason.name)
        ClosedReason.PERIODIC_CLOSED -> ToolResultText.semanticCode("Periodically closed", reason.name)
        ClosedReason.NOT_YET_OPEN -> ToolResultText.semanticCode("Not yet open", reason.name)
    }

    private fun technicalStatusText(status: TechnicalAnalysisStatus): String = when (status) {
        TechnicalAnalysisStatus.AVAILABLE -> ToolResultText.semanticCode("Available", status.name)
        TechnicalAnalysisStatus.INSUFFICIENT_HISTORY ->
            ToolResultText.semanticCode("Insufficient price history", status.name)

        TechnicalAnalysisStatus.UNAVAILABLE -> ToolResultText.semanticCode("Analysis unavailable", status.name)
        TechnicalAnalysisStatus.UNSUPPORTED -> ToolResultText.semanticCode("Instrument not supported", status.name)
    }

    private fun adjustmentBasisText(basis: CandleAdjustmentBasis): String = adjustmentBasisText(basis.name)

    private fun adjustmentBasisText(code: String): String = when (code) {
        CandleAdjustmentBasis.FORWARD_ADJUSTED.name -> ToolResultText.semanticCode("Forward-adjusted prices", code)
        CandleAdjustmentBasis.RAW.name -> ToolResultText.semanticCode("Raw prices", code)
        CandleAdjustmentBasis.UNIT_NAV.name -> ToolResultText.semanticCode("Unit net asset value", code)
        CandleAdjustmentBasis.TOTAL_RETURN.name -> ToolResultText.semanticCode("Total-return prices", code)
        else -> code
    }

    private fun factStatusText(status: InstrumentFactStatus): String = when (status) {
        InstrumentFactStatus.AVAILABLE -> ToolResultText.semanticCode("Available", status.name)
        InstrumentFactStatus.UNAVAILABLE -> ToolResultText.semanticCode("Unavailable", status.name)
        InstrumentFactStatus.STALE -> ToolResultText.semanticCode("Stale", status.name)
    }

    private fun factTypeText(type: InstrumentSnapshotType): String = when (type) {
        InstrumentSnapshotType.VALUATION -> ToolResultText.semanticCode("Valuation", type.name)
        InstrumentSnapshotType.FINANCIAL_REPORT -> ToolResultText.semanticCode("Financial report", type.name)
        InstrumentSnapshotType.FUND_SUBSCRIPTION_RULE ->
            ToolResultText.semanticCode("Fund subscription rules", type.name)
    }

    private fun reportTypeText(type: FinancialReportType): String = when (type) {
        FinancialReportType.ANNUAL -> ToolResultText.semanticCode("Annual report", type.name)
        FinancialReportType.INTERIM -> ToolResultText.semanticCode("Interim report", type.name)
        FinancialReportType.QUARTERLY -> ToolResultText.semanticCode("Quarterly report", type.name)
        FinancialReportType.UNKNOWN -> ToolResultText.semanticCode("Unknown report type", type.name)
    }

    private fun purchaseAvailabilityText(status: FundPurchaseAvailability): String = when (status) {
        FundPurchaseAvailability.OPEN -> ToolResultText.semanticCode("Purchasing open", status.name)
        FundPurchaseAvailability.SUSPENDED -> ToolResultText.semanticCode("Purchasing suspended", status.name)
        FundPurchaseAvailability.UNKNOWN -> ToolResultText.semanticCode("Purchase availability unknown", status.name)
    }

    private fun purchaseLimitStatusText(status: DailyPurchaseLimitStatus): String = when (status) {
        DailyPurchaseLimitStatus.LIMITED -> ToolResultText.semanticCode("Daily purchase limit applies", status.name)
        DailyPurchaseLimitStatus.UNLIMITED -> ToolResultText.semanticCode("No daily purchase limit", status.name)
        DailyPurchaseLimitStatus.UNKNOWN -> ToolResultText.semanticCode("Daily purchase limit unknown", status.name)
    }

    private fun profileTypeText(code: String): String = when (code) {
        InstrumentProfileType.TRADE_CONSTRAINTS.name -> ToolResultText.semanticCode("Trading constraints", code)
        InstrumentProfileType.FEE_SCHEDULE.name -> ToolResultText.semanticCode("Fee schedule", code)
        InstrumentProfileType.CONTRACT_SPEC.name -> ToolResultText.semanticCode("Contract specification", code)
        else -> code
    }

    private fun feeTypeText(type: InstrumentFeeType): String = when (type) {
        InstrumentFeeType.TOTAL -> ToolResultText.semanticCode("Total fee", type.name)
        InstrumentFeeType.COMMISSION -> ToolResultText.semanticCode("Commission", type.name)
        InstrumentFeeType.STAMP_DUTY -> ToolResultText.semanticCode("Stamp duty", type.name)
        InstrumentFeeType.TRANSFER_FEE -> ToolResultText.semanticCode("Transfer fee", type.name)
        InstrumentFeeType.PLATFORM_FEE -> ToolResultText.semanticCode("Platform fee", type.name)
        InstrumentFeeType.SUBSCRIPTION_FEE -> ToolResultText.semanticCode("Subscription fee", type.name)
        InstrumentFeeType.REDEMPTION_FEE -> ToolResultText.semanticCode("Redemption fee", type.name)
        InstrumentFeeType.MANAGEMENT_FEE -> ToolResultText.semanticCode("Management fee", type.name)
        InstrumentFeeType.CUSTODY_FEE -> ToolResultText.semanticCode("Custody fee", type.name)
        InstrumentFeeType.SALES_SERVICE_FEE -> ToolResultText.semanticCode("Sales service fee", type.name)
        InstrumentFeeType.TAX -> ToolResultText.semanticCode("Tax", type.name)
        InstrumentFeeType.OTHER -> ToolResultText.semanticCode("Other fee", type.name)
    }

    private fun instrumentTypeText(code: String): String = when (code) {
        "STOCK" -> ToolResultText.semanticCode("Stock", code)
        "FUND" -> ToolResultText.semanticCode("Fund", code)
        "ETF" -> ToolResultText.semanticCode("Exchange-traded fund", code)
        "INDEX" -> ToolResultText.semanticCode("Market index", code)
        "BOND" -> ToolResultText.semanticCode("Bond", code)
        "FUTURES" -> ToolResultText.semanticCode("Futures contract", code)
        "CURRENCY" -> ToolResultText.semanticCode("Currency pair", code)
        "CRYPTO" -> ToolResultText.semanticCode("Crypto asset", code)
        else -> code
    }

    private fun regionText(code: String): String = when (code) {
        "CN" -> ToolResultText.semanticCode("China", code)
        "US" -> ToolResultText.semanticCode("United States", code)
        "HK" -> ToolResultText.semanticCode("Hong Kong", code)
        "GLOBAL" -> ToolResultText.semanticCode("Global market", code)
        else -> code
    }

    private val PERCENT_SCALE = BigDecimal.valueOf(100L)
}
